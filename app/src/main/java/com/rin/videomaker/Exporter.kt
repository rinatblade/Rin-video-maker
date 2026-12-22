package com.rin.videomaker

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.GLES20
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow
import kotlin.math.roundToInt

/** shortSide 0 means "as the largest source". */
data class ExportSettings(val shortSide: Int = 1080, val fps: Int = 30, val hevc: Boolean = false, val maxQuality: Boolean = true,
                          val tv: Boolean = false)  // tv: plain H.264 High@4.1/4.2, Full HD at most, 30 fps at most, moderate bitrate

object ExportMath {
    fun size(p: Project, shortSide: Int): Pair<Int, Int> {
        var s = shortSide
        if (s == 0) s = (p.clips.maxOfOrNull { minOf(it.width, it.height) } ?: 1080).coerceIn(480, 2160)
        val r = p.aspectRatio
        var w = if (r >= 1f) (s * r).roundToInt() else s
        var h = if (r >= 1f) s else (s / r).roundToInt()
        w = (w + 8) / 16 * 16
        h = if (h == 1080) 1080 else (h + 8) / 16 * 16
        if (s == 1080 && r > 1.7f) w = 1920
        if (s == 1080 && r < 0.6f) { w = 1080; h = 1920 }
        return w to h
    }

    fun bitrate(w: Int, h: Int, fps: Int, set: ExportSettings): Int {
        var v = 28_000_000.0 * (w.toDouble() * h * fps / (1920.0 * 1080 * 30)).pow(0.8)
        if (set.hevc) v *= 0.65
        if (!set.maxQuality) v *= 0.5
        if (set.tv) v = minOf(v, if (fps > 30) 20_000_000.0 else 16_000_000.0)
        return v.toInt()
    }
}

class Exporter(
    private val context: Context,
    private val project: Project,
    private val settings: ExportSettings,
    private val onProgress: (Float, Bitmap?) -> Unit
) {
    class Result(val uri: Uri, val description: String)
    class Cancelled : Exception()

    @Volatile var cancelled = false

    private class Out(val w: Int, val h: Int, val fps: Int, val mime: String, val codec: MediaCodec, val surface: Surface)

    private var muxer: MediaMuxer? = null
    private var videoTrack = -1
    private var audioTrack = -1
    private var muxing = false
    private val pending = ArrayList<Triple<Boolean, ByteBuffer, MediaCodec.BufferInfo>>()
    private var videoDone = false
    private var audioDone = false

    /** Opens the best encoder mode the phone accepts, stepping down only if it refuses. */
    private fun openVideo(): Out {
        val tries = ArrayList<Triple<Int, Int, String>>()   // short side, fps, mime
        val tv = settings.tv
        val shortSide = if (tv && (settings.shortSide == 0 || settings.shortSide > 1080)) 1080 else settings.shortSide
        val (fullW, fullH) = ExportMath.size(project, shortSide)
        val wanted = if (settings.hevc && !tv) MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC
        val side = minOf(fullW, fullH)
        for (s in listOf(side, 1080, 720, 480).filter { it <= side || it == side }.distinct())
            for (f in listOf(if (tv) minOf(settings.fps, 30) else settings.fps, minOf(settings.fps, 30)).distinct())
                for (m in (if (tv) listOf(wanted) else listOf(wanted, MediaFormat.MIMETYPE_VIDEO_HEVC, MediaFormat.MIMETYPE_VIDEO_AVC)).distinct())
                    tries.add(Triple(s, f, m))
        var last: Exception? = null
        for ((s, fps, mime) in tries) {
            val (w, h) = if (s == side) fullW to fullH else ExportMath.size(project, s)
            var codec: MediaCodec? = null
            try {
                codec = MediaCodec.createEncoderByType(mime)
                val caps = codec.codecInfo.getCapabilitiesForType(mime)
                val format = MediaFormat.createVideoFormat(mime, w, h).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, caps.videoCapabilities.bitrateRange.clamp(
                        ExportMath.bitrate(w, h, fps, settings.copy(hevc = mime == MediaFormat.MIMETYPE_VIDEO_HEVC))))
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                    setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
                    setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
                    setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
                    if (tv && mime == MediaFormat.MIMETYPE_VIDEO_AVC) {
                        setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
                    }
                }
                val tvFormat = if (tv && mime == MediaFormat.MIMETYPE_VIDEO_AVC) MediaFormat(format).apply {
                    setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
                    setInteger(MediaFormat.KEY_LEVEL, if (w.toLong() * h * fps > 1920L * 1088 * 30) MediaCodecInfo.CodecProfileLevel.AVCLevel42 else MediaCodecInfo.CodecProfileLevel.AVCLevel41)
                } else null
                try {
                    codec.configure(tvFormat ?: format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                } catch (e: Exception) {
                    if (tvFormat == null) throw e
                    Diag.log("encoder ${codec.name} refused High profile level, trying without: ${e.message}")
                    codec.release()
                    codec = MediaCodec.createEncoderByType(mime)
                    codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                }
                Diag.log("encoder ${codec.name} ${w}x$h@$fps $mime ${format.getInteger(MediaFormat.KEY_BIT_RATE) / 1000} kbit/s" + (if (tvFormat != null) " High profile" else ""))
                val surface = codec.createInputSurface()
                codec.start()
                return Out(w, h, fps, mime, codec, surface)
            } catch (e: Exception) {
                Diag.log("encoder refused ${w}x$h@$fps $mime: ${e.message}")
                codec?.release()
                last = e
            }
        }
        throw IllegalStateException("Телефон не смог открыть кодировщик видео: ${last?.message}")
    }

    private fun startMuxer() {
        val m = muxer!!
        if (muxing || videoTrack < 0 || audioTrack < 0) return
        m.start()
        muxing = true
        for ((video, data, info) in pending) m.writeSampleData(if (video) videoTrack else audioTrack, data, info)
        pending.clear()
    }

    private fun drain(codec: MediaCodec, video: Boolean, waitUs: Long) {
        val info = MediaCodec.BufferInfo()
        while (true) {
            val i = codec.dequeueOutputBuffer(info, waitUs)
            if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (video) videoTrack = muxer!!.addTrack(codec.outputFormat) else audioTrack = muxer!!.addTrack(codec.outputFormat)
                startMuxer()
                continue
            }
            if (i < 0) return
            val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                val data = codec.getOutputBuffer(i)!!
                data.position(info.offset).limit(info.offset + info.size)
                if (muxing) muxer!!.writeSampleData(if (video) videoTrack else audioTrack, data, info)
                else {
                    val copy = ByteBuffer.allocateDirect(info.size)
                    copy.put(data).flip()
                    val ci = MediaCodec.BufferInfo().apply { set(0, info.size, info.presentationTimeUs, info.flags) }
                    pending.add(Triple(video, copy, ci))
                }
            }
            codec.releaseOutputBuffer(i, false)
            if (eos) { if (video) videoDone = true else audioDone = true; return }
        }
    }

    fun run(): Result {
        check(project.clips.isNotEmpty()) { "Добавьте фото или видео" }
        val total = project.durationUs()
        Diag.log("export start: $settings, clips=${project.clips.size}, duration=${total / 1000} ms, " +
            project.clips.take(8).joinToString { "${it.width}x${it.height}${if (it.isVideo) "v" else "p"}" })
        val resolver = context.contentResolver
        val name = "Rin_" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date()) + ".mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Rin-video maker")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: error("Не удалось создать файл")

        var out: Out? = null
        var audioCodec: MediaCodec? = null
        var egl: Egl? = null
        var renderer: Renderer? = null
        var mixer: Mixer? = null
        var success = false
        val pfd = resolver.openFileDescriptor(uri, "rw") ?: error("Не удалось открыть файл")
        try {
            muxer = MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val video = openVideo().also { out = it }
            val audio = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).also { audioCodec = it }
            audio.configure(MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 320_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            audio.start()

            egl = Egl().also { it.setWindow(video.surface) }
            renderer = Renderer(context, video.w, video.h)
            mixer = Mixer(context, project)

            val block = FloatArray(2048)
            var audioFrame = 0L
            val audioTotal = mixer.totalFrames
            var audioEos = false
            fun feedAudio(untilUs: Long) {
                while (!audioEos && audioFrame * 1_000_000L / RATE <= untilUs) {
                    val i = audio.dequeueInputBuffer(10_000)
                    if (i < 0) { drain(audio, false, 0); continue }
                    val ts = audioFrame * 1_000_000L / RATE
                    if (audioFrame >= audioTotal) {
                        audio.queueInputBuffer(i, 0, 0, ts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        audioEos = true
                    } else {
                        mixer!!.mix(audioFrame, block)
                        val frames = minOf((audioTotal - audioFrame).toInt(), block.size / 2)
                        val b = audio.getInputBuffer(i)!!
                        b.clear()
                        val sh = b.order(ByteOrder.nativeOrder()).asShortBuffer()
                        for (k in 0 until frames * 2) sh.put((block[k] * 32767f).roundToInt().coerceIn(-32768, 32767).toShort())
                        audio.queueInputBuffer(i, 0, frames * 4, ts, 0)
                        audioFrame += frames
                    }
                    drain(audio, false, 0)
                }
            }

            val count = maxOf(1L, total * video.fps / 1_000_000L)
            var shownAt = 0L
            for (n in 0 until count) {
                if (cancelled) throw Cancelled()
                val t = n * 1_000_000L / video.fps
                renderer.draw(project, t)
                var preview: Bitmap? = null
                val now = System.currentTimeMillis()
                if (now - shownAt > 700) { shownAt = now; preview = grab(video.w, video.h) }
                egl.swap(t * 1000)
                drain(video.codec, true, 0)
                feedAudio(t + 300_000)
                if (preview != null || n % 10 == 0L) onProgress(n.toFloat() / count, preview)
            }
            video.codec.signalEndOfInputStream()
            var guard = 0
            while (!videoDone && guard++ < 1000) drain(video.codec, true, 10_000)
            feedAudio(Long.MAX_VALUE / 4)
            guard = 0
            while (!audioDone && guard++ < 1000) drain(audio, false, 10_000)
            check(muxing) { "Кодировщик не выдал данные" }
            muxer!!.stop()
            success = true
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            onProgress(1f, null)
            Diag.log("export done\n" + try { Diag.analyze(context, uri) } catch (e: Throwable) { "analysis failed: $e" })
            val codecName = if (video.mime == MediaFormat.MIMETYPE_VIDEO_HEVC) "H.265" else "H.264"
            return Result(uri, "${video.w}×${video.h}, ${video.fps} кадр/с, $codecName\nФайл: Movies/Rin-video maker/$name")
        } finally {
            mixer?.release()
            renderer?.release()
            egl?.release()
            try { out?.codec?.stop() } catch (e: Exception) { }
            out?.codec?.release()
            out?.surface?.release()
            try { audioCodec?.stop() } catch (e: Exception) { }
            audioCodec?.release()
            try { muxer?.release() } catch (e: Exception) { }
            pfd.close()
            if (!success) resolver.delete(uri, null, null)
        }
    }

    /** Small copy of the frame just drawn, shown while the video is being created. */
    private fun grab(w: Int, h: Int): Bitmap {
        val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        val full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        full.copyPixelsFromBuffer(buf)
        val s = 480f / maxOf(w, h)
        val m = Matrix().apply { postScale(s, -s) }
        val small = Bitmap.createBitmap(full, 0, 0, w, h, m, true)
        if (small != full) full.recycle()
        return small
    }
}

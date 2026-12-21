package com.rin.videomaker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

fun decodeBitmap(c: Context, uri: Uri, maxSide: Int): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
        val s = maxSide.toFloat() / maxOf(info.size.width, info.size.height)
        if (s < 1f) d.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        d.setTargetColorSpace(android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB))
    }.let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }

interface Source {
    val texture: Int
    val external: Boolean
    val matrix: FloatArray
    val width: Int
    val height: Int
    fun release()
}

class PhotoSource(c: Context, uri: Uri, maxSide: Int) : Source {
    override val texture = createTexture()
    override val external = false
    // bitmaps are stored top row first
    override val matrix = floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 1f)
    override var width = 1
    override var height = 1

    init {
        try {
            val b = decodeBitmap(c, uri, maxSide)
            width = b.width; height = b.height
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0)
            b.recycle()
        } catch (e: Throwable) {
            Log.e("RinVM", "photo $uri", e)
        }
    }

    override fun release() = deleteTexture(texture)
}

private object FrameThread {
    val handler: Handler by lazy { HandlerThread("frames").apply { start() }.let { Handler(it.looper) } }
}

/** Decodes a video into an external texture; frameAt() moves it to the requested moment. */
class VideoSource(c: Context, uri: Uri) : Source {
    override val texture = createTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
    override val external = true
    override val matrix = FloatArray(16).also { android.opengl.Matrix.setIdentityM(it, 0) }
    override var width = 16
    override var height = 9

    private val surfaceTexture = SurfaceTexture(texture)
    private val surface = Surface(surfaceTexture)
    private val arrived = Semaphore(0)
    private val extractor = MediaExtractor()
    private var codec: MediaCodec? = null
    private val info = MediaCodec.BufferInfo()
    private var shownUs = -1L
    private var inputDone = false
    private var outputDone = false
    private var frameUs = 33_333L
    private var durationUs = 0L
    var hasFrame = false
        private set

    init {
        surfaceTexture.setOnFrameAvailableListener({ arrived.release() }, FrameThread.handler)
        try {
            extractor.setDataSource(c, uri, null)
            val track = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("video/")
            }
            extractor.selectTrack(track)
            val f = extractor.getTrackFormat(track)
            width = f.getInteger(MediaFormat.KEY_WIDTH)
            height = f.getInteger(MediaFormat.KEY_HEIGHT)
            if (f.containsKey(MediaFormat.KEY_DURATION)) durationUs = f.getLong(MediaFormat.KEY_DURATION)
            if (f.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                val r = try { f.getInteger(MediaFormat.KEY_FRAME_RATE) } catch (e: ClassCastException) { f.getFloat(MediaFormat.KEY_FRAME_RATE).toInt() }
                if (r in 1..240) frameUs = 1_000_000L / r
            }
            f.setInteger("rotation-degrees", 0) // rotation is applied by the renderer
            if (Build.VERSION.SDK_INT >= 31 && f.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
                val t = f.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
                if (t == MediaFormat.COLOR_TRANSFER_HLG || t == MediaFormat.COLOR_TRANSFER_ST2084)
                    f.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            }
            codec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!).apply {
                configure(f, surface, null, 0)
                start()
            }
        } catch (e: Exception) {
            Log.e("RinVM", "video $uri", e)
        }
    }

    fun frameAt(targetUs: Long) {
        val d = codec ?: return
        var target = targetUs.coerceAtLeast(0)
        if (durationUs > 0) target = target.coerceAtMost((durationUs - frameUs).coerceAtLeast(0))
        if (hasFrame && target <= shownUs + frameUs / 2 && target >= shownUs - frameUs) return
        try {
            if (shownUs < 0 && target > 1_000_000 || shownUs >= 0 && (target < shownUs - frameUs || target > shownUs + 2_000_000)) {
                extractor.seekTo(target, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                d.flush()
                inputDone = false; outputDone = false; shownUs = -1
            }
            var idle = 0
            while (!outputDone && idle < 300) {
                if (!inputDone) {
                    val i = d.dequeueInputBuffer(0)
                    if (i >= 0) {
                        val n = extractor.readSampleData(d.getInputBuffer(i)!!, 0)
                        if (n < 0) {
                            d.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            d.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = d.dequeueOutputBuffer(info, 5_000)
                if (o < 0) { idle++; continue }
                idle = 0
                val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                val pts = info.presentationTimeUs
                val show = info.size > 0 && (pts >= target - frameUs / 2 || eos || (durationUs > 0 && pts >= durationUs - 2 * frameUs))
                arrived.drainPermits()
                d.releaseOutputBuffer(o, show)
                if (eos) outputDone = true
                if (show) {
                    if (arrived.tryAcquire(500, TimeUnit.MILLISECONDS)) {
                        surfaceTexture.updateTexImage()
                        surfaceTexture.getTransformMatrix(matrix)
                        hasFrame = true
                    }
                    shownUs = pts
                    return
                }
            }
        } catch (e: Exception) {
            Log.e("RinVM", "decode", e)
        }
    }

    override fun release() {
        try { codec?.stop() } catch (e: Exception) { }
        codec?.release()
        codec = null
        extractor.release()
        surface.release()
        surfaceTexture.release()
        deleteTexture(texture)
    }
}

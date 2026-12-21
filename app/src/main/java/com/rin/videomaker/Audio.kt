package com.rin.videomaker

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import java.nio.ByteOrder

const val RATE = 48000

/** Streams the audio of a file as 48 kHz stereo float. */
class PcmReader(context: Context, uri: Uri) {
    private val extractor = MediaExtractor()
    private var codec: MediaCodec? = null
    private val info = MediaCodec.BufferInfo()
    private var srcRate = RATE
    private var channels = 2
    private var floatPcm = false
    private var buf = FloatArray(16384)
    private var count = 0          // stereo frames in buf
    private var pos = 1.0          // read position in buf (frame 0 is history)
    private var inputDone = false
    private var outputDone = false
    private var seekUs = 0L
    private var skip = -1L
    var nextFrame = -1L            // timeline frame expected next, kept by the mixer

    init {
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/")
            }
            if (track != null) {
                extractor.selectTrack(track)
                val f = extractor.getTrackFormat(track)
                srcRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                codec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!).apply {
                    configure(f, null, null, 0)
                    start()
                }
            }
        } catch (e: Exception) {
            Log.e("RinVM", "audio $uri", e)
        }
    }

    fun seek(us: Long) {
        val d = codec ?: return
        extractor.seekTo(us, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        d.flush()
        count = 1; pos = 1.0; buf[0] = 0f; buf[1] = 0f
        inputDone = false; outputDone = false
        seekUs = us; skip = -1
    }

    private fun decode(): Boolean {
        val d = codec ?: return false
        var idle = 0
        while (!outputDone && idle < 200) {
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
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val f = d.outputFormat
                srcRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                floatPcm = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                continue
            }
            if (o < 0) { idle++; continue }
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
            var added = false
            if (info.size > 0) {
                val bytes = d.getOutputBuffer(o)!!
                bytes.position(info.offset).limit(info.offset + info.size)
                val data = bytes.slice().order(ByteOrder.nativeOrder())
                val frames = info.size / (channels * if (floatPcm) 4 else 2)
                if (skip < 0) skip = ((seekUs - info.presentationTimeUs) * srcRate / 1_000_000L).coerceAtLeast(0)
                val from = minOf(skip, frames.toLong()).toInt()
                skip -= from
                append(data, from, frames)
                added = frames > from
            }
            d.releaseOutputBuffer(o, false)
            if (added) return true
        }
        return false
    }

    private fun append(data: java.nio.ByteBuffer, from: Int, to: Int) {
        // drop what has already been played, keeping one frame of history
        val drop = (pos.toInt() - 1).coerceIn(0, count)
        if (drop > 0) {
            System.arraycopy(buf, drop * 2, buf, 0, (count - drop) * 2)
            count -= drop; pos -= drop
        }
        val need = (count + to - from) * 2
        if (need > buf.size) buf = buf.copyOf(need * 2)
        val floats = if (floatPcm) data.asFloatBuffer() else null
        val shorts = if (floatPcm) null else data.asShortBuffer()
        fun sample(frame: Int, ch: Int): Float {
            val i = frame * channels + ch
            return floats?.get(i) ?: (shorts!!.get(i) / 32768f)
        }
        for (f in from until to) {
            var l = sample(f, 0)
            var r = if (channels > 1) sample(f, 1) else l
            if (channels >= 6) {
                val centre = sample(f, 2) * 0.707f
                l += centre; r += centre
            }
            buf[count * 2] = l; buf[count * 2 + 1] = r
            count++
        }
    }

    /** Adds [frames] frames into [out] starting at [offset], multiplied by the gain of each frame. */
    fun mixInto(out: FloatArray, offset: Int, frames: Int, gain: (Int) -> Float) {
        for (n in 0 until frames) {
            while (pos.toInt() + 2 >= count) if (!decode()) return
            val i = pos.toInt()
            val t = (pos - i).toFloat()
            val g = gain(n)
            for (ch in 0..1) {
                val p0 = buf[(i - 1).coerceAtLeast(0) * 2 + ch]
                val p1 = buf[i * 2 + ch]
                val p2 = buf[(i + 1) * 2 + ch]
                val p3 = buf[(i + 2) * 2 + ch]
                val v = if (t == 0f) p1 else
                    p1 + 0.5f * t * (p2 - p0 + t * (2 * p0 - 5 * p1 + 4 * p2 - p3 + t * (3 * (p1 - p2) + p3 - p0)))
                out[(offset + n) * 2 + ch] += v * g
            }
            pos += srcRate.toDouble() / RATE
        }
    }

    fun release() {
        try { codec?.stop() } catch (e: Exception) { }
        codec?.release()
        codec = null
        extractor.release()
    }
}

/** Mixes the sound of the video clips with the added music. */
class Mixer(private val context: Context, project: Project) {
    private class Item(
        val uri: Uri, val start: Long, val end: Long, val source: Long,
        val volume: Float, val fadeIn: Long, val fadeOut: Long
    ) { var reader: PcmReader? = null }

    private val items = ArrayList<Item>()
    val totalFrames: Long

    private fun frames(us: Long) = us * RATE / 1_000_000L

    init {
        val segs = project.segments()
        totalFrames = frames(project.durationUs())
        for ((i, s) in segs.withIndex()) {
            val c = s.clip
            if (!c.isVideo || c.volume <= 0f) continue
            val next = segs.getOrNull(i + 1)?.transUs ?: 0L
            items.add(Item(Uri.parse(c.uri), frames(s.startUs), frames(s.endUs), c.trimStartMs * 1000, c.volume,
                frames(maxOf(s.transUs, 20_000)), frames(maxOf(next, 20_000))))
        }
        if (project.music.isNotEmpty() && project.musicVolume > 0f) {
            var at = 0L
            var k = 0
            while (at < totalFrames && k < 500) {
                val t = project.music[k % project.music.size]
                val len = frames(t.durationMs.coerceAtLeast(1000) * 1000)
                val end = minOf(at + len, totalFrames)
                items.add(Item(Uri.parse(t.uri), at, end, 0, project.musicVolume,
                    if (k == 0) RATE / 2L else 960L, if (end >= totalFrames) RATE * 2L else 960L))
                at += len
                k++
            }
        }
    }

    /** Fills [out] (stereo) with the sound starting at timeline frame [start]. */
    fun mix(start: Long, out: FloatArray) {
        out.fill(0f)
        val n = out.size / 2
        for (item in items) {
            if (item.end <= start || item.start >= start + n) {
                if (item.end <= start) { item.reader?.release(); item.reader = null }
                continue
            }
            val from = maxOf(item.start, start)
            val to = minOf(item.end, start + n)
            val r = item.reader ?: PcmReader(context, item.uri).also { item.reader = it }
            if (r.nextFrame != from) r.seek(item.source + (from - item.start) * 1_000_000L / RATE)
            r.mixInto(out, (from - start).toInt(), (to - from).toInt()) { i ->
                val f = from + i
                val up = ((f - item.start).toFloat() / item.fadeIn).coerceIn(0f, 1f)
                val down = ((item.end - f).toFloat() / item.fadeOut).coerceIn(0f, 1f)
                item.volume * minOf(up, down)
            }
            r.nextFrame = to
        }
        // only touch peaks that would otherwise clip
        for (i in out.indices) {
            val v = out[i]
            if (v > 0.95f) out[i] = 0.95f + 0.05f * kotlin.math.tanh((v - 0.95f) / 0.05f)
            else if (v < -0.95f) out[i] = -0.95f + 0.05f * kotlin.math.tanh((v + 0.95f) / 0.05f)
        }
    }

    fun release() {
        items.forEach { it.reader?.release(); it.reader = null }
    }
}

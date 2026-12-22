package com.rin.videomaker

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Surface

/** Live preview: video on its own GL thread, sound on an audio thread that is also the clock. */
class Player(private val context: Context) {
    private val thread = HandlerThread("preview").apply { start() }
    private val gl = Handler(thread.looper)
    private val ui = Handler(Looper.getMainLooper())

    private var egl: Egl? = null
    private var renderer: Renderer? = null
    private var width = 0
    private var height = 0
    private var project = Project()
    private var positionUs = 0L
    private var stopAtUs = -1L   // preview of one part: stop here
    private var audio: AudioRun? = null
    @Volatile var playing = false
        private set
    var onPosition: (Long, Boolean) -> Unit = { _, _ -> }
    var onError: (String) -> Unit = { }

    private inner class AudioRun(private val snapshot: Project, private val startUs: Long) : Thread("audio") {
        @Volatile var stopped = false
        @Volatile private var track: AudioTrack? = null
        private val startedAt = SystemClock.elapsedRealtime()

        fun positionUs(): Long {
            val t = track ?: return startUs
            val head = t.playbackHeadPosition.toLong() and 0xffffffffL
            // fall back to the wall clock on devices with no working audio output
            if (head == 0L && SystemClock.elapsedRealtime() - startedAt > 1500)
                return startUs + (SystemClock.elapsedRealtime() - startedAt - 1500) * 1000
            return startUs + head * 1_000_000L / RATE
        }

        override fun run() {
            val mixer = Mixer(context, snapshot)
            var out: AudioTrack? = null
            try {
                val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
                out = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build())
                    .setBufferSizeInBytes(maxOf(min * 2, RATE))
                    .build()
                val block = FloatArray(4096)
                var frame = startUs * RATE / 1_000_000L
                mixer.mix(frame, block)
                out.play()
                track = out
                while (!stopped) {
                    var off = 0
                    while (off < block.size && !stopped) {
                        val n = out.write(block, off, block.size - off, AudioTrack.WRITE_NON_BLOCKING)
                        if (n < 0) return
                        off += n
                        if (off < block.size) sleep(10)
                    }
                    frame += block.size / 2
                    mixer.mix(frame, block)
                }
            } catch (e: Exception) {
                Log.e("RinVM", "audio", e)
            } finally {
                track = null
                try { out?.pause(); out?.flush() } catch (e: Exception) { }
                out?.release()
                mixer.release()
            }
        }
    }

    private val loop = object : Runnable {
        override fun run() {
            if (!playing) return
            val total = project.durationUs()
            positionUs = audio?.positionUs() ?: positionUs
            if (stopAtUs in 0..positionUs) {
                stopAtUs = -1
                stopAudio()
                playing = false
                render()
                report()
                return
            }
            if (positionUs >= total) {
                positionUs = total
                stopAudio()
                playing = false
                report()
                return
            }
            render()
            report()
            gl.postDelayed(this, 8)
        }
    }

    private fun report() {
        val p = positionUs
        val on = playing
        ui.post { onPosition(p, on) }
    }

    private fun render() {
        val e = egl ?: return
        if (!e.hasWindow || width == 0) return
        try {
            val r = renderer ?: Renderer(context, width, height).also { renderer = it }
            r.draw(project, positionUs.coerceAtMost((project.durationUs() - 1000).coerceAtLeast(0)))
            e.swap()
        } catch (ex: Throwable) {
            Log.e("RinVM", "render", ex)
            val m = ex.message ?: ex.javaClass.simpleName
            ui.post { onError(m) }
        }
    }

    private fun stopAudio() {
        audio?.let { it.stopped = true; it.join(1000) }
        audio = null
    }

    private fun startAudio() {
        stopAudio()
        audio = AudioRun(project, positionUs).also { it.start() }
    }

    fun attach(surface: Surface, w: Int, h: Int) = gl.post {
        try {
            val e = egl ?: Egl().also { egl = it }
            renderer?.let { if (w != width || h != height) { it.release(); renderer = null } }
            width = w; height = h
            e.setWindow(surface)
            render()
        } catch (ex: Exception) {
            Log.e("RinVM", "attach", ex)
        }
    }

    fun detach() = gl.post { egl?.setWindow(null) }

    fun setProject(p: Project) = gl.post {
        project = p
        positionUs = positionUs.coerceIn(0, p.durationUs())
        if (playing) startAudio()
        render()
        report()
    }

    /** Plays only the part from..to and stops there. */
    fun playRange(fromUs: Long, toUs: Long) = gl.post {
        if (project.clips.isEmpty()) return@post
        positionUs = fromUs.coerceIn(0, project.durationUs())
        stopAtUs = toUs
        playing = true
        startAudio()
        gl.removeCallbacks(loop)
        gl.post(loop)
    }

    fun play() = gl.post {
        stopAtUs = -1
        if (project.clips.isEmpty()) return@post
        if (positionUs >= project.durationUs() - 100_000) positionUs = 0
        playing = true
        startAudio()
        gl.removeCallbacks(loop)
        gl.post(loop)
    }

    fun pause() = gl.post {
        playing = false
        stopAudio()
        report()
    }

    fun toggle() { if (playing) pause() else play() }

    fun seek(us: Long) = gl.post {
        stopAtUs = -1
        positionUs = us.coerceIn(0, project.durationUs())
        if (playing) startAudio()
        render()
        report()
    }

    /** Stops playback and frees the hardware decoders (before export or when hidden). */
    fun suspendPlayback() = gl.post {
        playing = false
        stopAudio()
        egl?.makeOffscreen()
        report()
        renderer?.release()
        renderer = null
    }

    fun restoreSurface(surface: Surface?, w: Int, h: Int) { if (surface != null) attach(surface, w, h) }

    fun release() = gl.post {
        playing = false
        stopAudio()
        renderer?.release()
        renderer = null
        egl?.release()
        egl = null
        thread.quitSafely()
    }
}

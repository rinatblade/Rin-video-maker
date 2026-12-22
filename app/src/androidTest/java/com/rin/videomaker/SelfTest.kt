package com.rin.videomaker

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.GLES20
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class SelfTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context get() = inst.targetContext

    private fun photo(name: String, w: Int, h: Int, color: Int): String {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(color)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE; textSize = h / 3f; textAlign = Paint.Align.CENTER }
        c.drawText(name, w / 2f, h * 0.6f, p)
        val f = File(context.filesDir, "$name.png")
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Uri.fromFile(f).toString()
    }

    private fun tone(): String {
        val n = 44100 * 3
        val b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + n * 2).put("WAVEfmt ".toByteArray()).putInt(16)
        b.putShort(1).putShort(1).putInt(44100).putInt(88200).putShort(2).putShort(16).put("data".toByteArray()).putInt(n * 2)
        for (i in 0 until n) b.putShort((Math.sin(i * 2 * Math.PI * 440 / 44100) * 9000).toInt().toShort())
        val f = File(context.filesDir, "tone.wav")
        f.writeBytes(b.array())
        return Uri.fromFile(f).toString()
    }

    private fun photoProject() = Project().apply {
        clips.add(Clip(id = 1, uri = photo("A", 1600, 900, Color.rgb(190, 60, 40)), width = 1600, height = 900, photoMs = 2000, effect = "Зима|Снегопад"))
        clips.add(Clip(id = 2, uri = photo("B", 900, 1600, Color.rgb(30, 90, 170)), width = 900, height = 1600, photoMs = 2000, transition = "3D|Куб влево"))
        music.add(Track(tone(), "tone", 3000))
        title = "Проверка"
    }

    private class Info(val video: Boolean, val audio: Boolean, val us: Long, val width: Int, val height: Int)

    private fun inspect(uri: Uri): Info {
        val ex = MediaExtractor()
        ex.setDataSource(context, uri, null)
        var v = false; var a = false; var us = 0L; var w = 0; var h = 0
        for (i in 0 until ex.trackCount) {
            val f = ex.getTrackFormat(i)
            if (f.getString(MediaFormat.KEY_MIME)!!.startsWith("video/")) {
                v = true; us = f.getLong(MediaFormat.KEY_DURATION)
                w = f.getInteger(MediaFormat.KEY_WIDTH); h = f.getInteger(MediaFormat.KEY_HEIGHT)
            } else a = true
        }
        ex.release()
        return Info(v, a, us, w, h)
    }

    private fun export(p: Project): Uri {
        val started = System.currentTimeMillis()
        val r = Exporter(context, p, ExportSettings(480, 24, false, true, tv = true)) { _, _ -> }.run()
        val report = Diag.analyze(context, r.uri)
        Log.i("RinTest", "diag: $report")
        assertTrue("diag: $report", report.contains("Первый кадр читается: true") && report.contains("moov"))
        val info = inspect(r.uri)
        Log.i("RinTest", "export ${r.description} in ${System.currentTimeMillis() - started} ms, ${info.us} us, ${info.width}x${info.height}")
        assertTrue("video track", info.video)
        assertTrue("audio track", info.audio)
        assertTrue("duration ${info.us} vs ${p.durationUs()}", Math.abs(info.us - p.durationUs()) < 300_000)
        return r.uri
    }

    @Test
    fun a_catalogAndShaders() {
        Catalog.load(context)
        assertTrue("effects ${Catalog.effects.size}", Catalog.effects.size >= 416)
        assertTrue("transitions ${Catalog.transitions.size}", Catalog.transitions.size >= 368)
        assertEquals("duplicate names", Catalog.transitions.size, Catalog.transitions.map { it.id }.toSet().size)
        val egl = Egl()
        val r = Renderer(context, 160, 96)
        val p = photoProject()
        p.clips[0].effect = ""
        // drawing builds every shader, so each one is compiled and run exactly as in the app
        for ((i, t) in Catalog.transitions.withIndex()) {
            p.clips[1].transition = t.id
            val t0 = System.currentTimeMillis()
            Log.i("RinTest", "T $i ${t.id}")
            r.draw(p, 1_500_000)
            GLES20.glFinish()
            Log.i("RinTest", "T $i done ${System.currentTimeMillis() - t0} ms")
            assertEquals(t.id, GLES20.GL_NO_ERROR, GLES20.glGetError())
            if (i % 50 == 0) Log.i("RinTest", "transition $i of ${Catalog.transitions.size}")
        }
        assertTrue("rejected transitions: ${r.broken}", r.broken.isEmpty())
        // effects that share a shader are drawn one after another
        // the shader is specialised per (particle, light, mode); the rest are uniforms, so one effect per variant
        val effects = Catalog.effects.distinctBy { "${it.part[0]} ${it.light} ${it.grade[8]}" }.filterIndexed { i, _ -> i % 16 == 0 }
        Log.i("RinTest", "effect variants: ${effects.size}")
        for ((i, e) in effects.withIndex()) {
            p.clips[0].effect = e.id
            r.draw(p, 500_000)
            GLES20.glFinish()
            assertEquals(e.id, GLES20.GL_NO_ERROR, GLES20.glGetError())
            Log.i("RinTest", "effect $i ${e.id} of ${effects.size}")
        }
        r.release()
        egl.release()
    }

    @Test
    fun b_exportPhotosAndVideo() {
        Catalog.load(context)
        val first = export(photoProject())
        // the exported file becomes a source video of a second project
        val clip = Importer.clip(context, first)!!
        assertTrue(clip.isVideo)
        clip.id = 1
        clip.trimStartMs = 500
        val p = photoProject()
        p.music.clear()
        p.clips.removeAt(0)
        p.clips.add(0, clip)
        p.aspect = 1
        val second = export(p)
        // the sound of the source video must survive
        val mixer = Mixer(context, p)
        val block = FloatArray(4096)
        mixer.mix(48000, block)
        mixer.release()
        assertTrue("clip audio is silent", block.maxOf { Math.abs(it) } > 0.05f)
        context.contentResolver.delete(first, null, null)
        context.contentResolver.delete(second, null, null)
    }

    /** A portrait phone video is stored sideways with a rotation flag; it must come out upright. */
    @Test
    fun d_rotatedVideoAndPhotoStayUpright() {
        Catalog.load(context)
        // left half red, right half blue
        val b = Bitmap.createBitmap(848, 480, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.BLUE)
        c.drawRect(0f, 0f, 424f, 480f, Paint().apply { color = Color.RED })
        val png = File(context.filesDir, "halves.png")
        png.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val photo = Importer.clip(context, Uri.fromFile(png))!!.apply { id = 1; photoMs = 1000; motion = false }
        val flat = export(Project().apply { clips.add(photo) })
        frame(flat).let {
            assertTrue("photo left", isRed(it.getPixel(it.width / 4, it.height / 2)))
            assertTrue("photo right", isBlue(it.getPixel(it.width * 3 / 4, it.height / 2)))
        }

        val turned = File(context.filesDir, "turned.mp4")
        val ex = MediaExtractor().apply { setDataSource(context, flat, null) }
        val mux = MediaMuxer(turned.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val video = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("video/") }
        ex.selectTrack(video)
        val out = mux.addTrack(ex.getTrackFormat(video))
        mux.setOrientationHint(90)
        mux.start()
        val buf = ByteBuffer.allocate(4 * 1024 * 1024)
        val info = MediaCodec.BufferInfo()
        while (true) {
            val n = ex.readSampleData(buf, 0)
            if (n < 0) break
            info.set(0, n, ex.sampleTime, if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
            mux.writeSampleData(out, buf, info)
            ex.advance()
        }
        mux.stop(); mux.release(); ex.release()

        val clip = Importer.clip(context, Uri.fromFile(turned))!!.apply { id = 1 }
        assertEquals(90, clip.rotation)
        val result = export(Project().apply { clips.add(clip); aspect = 1 })
        frame(result).let {
            // turned clockwise by 90 degrees: the left half is now on top
            assertTrue("video top", isRed(it.getPixel(it.width / 2, it.height / 4)))
            assertTrue("video bottom", isBlue(it.getPixel(it.width / 2, it.height * 3 / 4)))
        }
        context.contentResolver.delete(flat, null, null)
        context.contentResolver.delete(result, null, null)
    }

    private fun isRed(p: Int) = Color.red(p) > 170 && Color.blue(p) < 90
    private fun isBlue(p: Int) = Color.blue(p) > 170 && Color.red(p) < 90

    private fun frame(uri: Uri): Bitmap {
        val r = MediaMetadataRetriever()
        r.setDataSource(context, uri)
        val f = r.getFrameAtTime(500_000, MediaMetadataRetriever.OPTION_CLOSEST)!!
        r.release()
        return f
    }

    private fun find(v: View, text: String): View? {
        if (v is TextView && v.text.toString().startsWith(text)) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), text)?.let { return it }
        return null
    }

    private fun findDialogButton(text: String): View {
        val global = Class.forName("android.view.inspector.WindowInspector")
        @Suppress("UNCHECKED_CAST")
        val views = global.getMethod("getGlobalWindowViews").invoke(null) as List<View>
        return views.asReversed().firstNotNullOf { find(it, text) }
    }

    private fun shot(name: String) {
        Thread.sleep(2500)
        val b = inst.uiAutomation.takeScreenshot() ?: return
        File(context.filesDir, "shot_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun c_screens() {
        Catalog.load(context)
        val p = photoProject()
        p.save(context)
        val started = System.currentTimeMillis()
        // if the screen is slow to appear, record what the main thread is busy with
        val watch = Thread {
            try {
                repeat(8) {
                    Thread.sleep(5000)
                    Log.i("RinTest", "main thread: " + android.os.Looper.getMainLooper().thread.stackTrace.take(14).joinToString(" < "))
                }
            } catch (e: InterruptedException) { }
        }.apply { start() }
        val activity = inst.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        watch.interrupt()
        Log.i("RinTest", "screen opened in ${System.currentTimeMillis() - started} ms")
        fun click(text: String) {
            inst.runOnMainSync { (find(activity.window.decorView, text) ?: findDialogButton(text)).performClick() }
            inst.waitForIdleSync()
        }
        Thread.sleep(3000)
        shot("1_main")
        click("Переходы"); click("Куб вправо"); shot("2_transitions")
        click("Эффекты"); click("Метель"); shot("3_effects")
        // the effect preview is already playing; let it run to its end
        Thread.sleep(1500)
        inst.runOnMainSync { find(activity.window.decorView, "▶")?.performClick() }
        Thread.sleep(1000)
        click("Сохранить видео"); shot("4_export")
        // save through the real button and the background service
        inst.runOnMainSync { findDialogButton("Создать видео").performClick() }
        Thread.sleep(3000)
        shot("6_progress")
        var waited = 0
        while (ExportState.running && waited++ < 600) Thread.sleep(500)
        assertTrue("service export failed: ${ExportState.message}", ExportState.result != null)
        shot("7_done")
        context.contentResolver.delete(ExportState.result!!, null, null)
        click("Закрыть")
        click("Стиль"); shot("5_style")
        activity.finish()
    }
}

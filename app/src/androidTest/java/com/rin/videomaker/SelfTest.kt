package com.rin.videomaker

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaExtractor
import android.media.MediaFormat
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
        val r = Exporter(context, p, ExportSettings(480, 24, false, true)) { _, _ -> }.run()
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
        assertTrue(Catalog.effects.size >= 200)
        Catalog.transitions.groupBy { it.category }.forEach { assertTrue(it.key, it.value.size >= 40) }
        val egl = Egl()
        val r = Renderer(context, 320, 180)
        r.compileAll()
        val p = photoProject()
        for ((i, t) in Catalog.transitions.withIndex()) {
            p.clips[1].transition = t.id
            p.clips[0].effect = Catalog.effects[i % Catalog.effects.size].id
            r.draw(p, 1_500_000)
            assertEquals(t.id, GLES20.GL_NO_ERROR, GLES20.glGetError())
        }
        for (e in Catalog.effects) {
            p.clips[0].effect = e.id
            r.draw(p, 500_000)
            assertEquals(e.id, GLES20.GL_NO_ERROR, GLES20.glGetError())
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

    private fun find(v: View, text: String): View? {
        if (v is TextView && v.text.toString().startsWith(text)) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), text)?.let { return it }
        return null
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
        val activity = inst.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        fun click(text: String) {
            inst.runOnMainSync { find(activity.window.decorView, text)!!.performClick() }
            inst.waitForIdleSync()
        }
        Thread.sleep(3000)
        shot("1_main")
        click("Переходы"); click("Куб вправо"); shot("2_transitions")
        click("Эффекты"); click("Метель"); shot("3_effects")
        click("▶"); Thread.sleep(1000)
        click("Сохранить видео"); shot("4_export")
        inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        click("Стиль"); shot("5_style")
        activity.finish()
    }
}

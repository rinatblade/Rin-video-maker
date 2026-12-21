package com.rin.videomaker

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

class TransitionDef(val category: String, val name: String, val shader: String, val params: FloatArray, val c1: FloatArray, val c2: FloatArray) {
    val id get() = "$category|$name"
}

class EffectDef(
    val category: String, val name: String, val grade: FloatArray, val part: FloatArray,
    val partColor: FloatArray, val light: Float, val lightColor: FloatArray
) {
    val id get() = "$category|$name"
}

object Catalog {
    var transitions: List<TransitionDef> = emptyList()
    var effects: List<EffectDef> = emptyList()
    private var trMap: Map<String, TransitionDef> = emptyMap()
    private var fxMap: Map<String, EffectDef> = emptyMap()

    fun transition(id: String) = trMap[id]
    fun effect(id: String) = fxMap[id]

    private fun rgb(h: String) = FloatArray(3) { h.substring(it * 2, it * 2 + 2).toInt(16) / 255f }
    private fun nums(s: String) = s.trim().split(" ").map { it.toFloat() }.toFloatArray()

    @Synchronized
    fun load(c: Context) {
        if (transitions.isNotEmpty()) return
        effects = c.assets.open("effects.txt").bufferedReader().readLines().filter { it.isNotBlank() }.map { line ->
            val f = line.split("|")
            val p = f[3].split(" ")
            val l = f[4].split(" ")
            EffectDef(f[0], f[1], nums(f[2]), FloatArray(4) { p[it].toFloat() }, rgb(p[4]), l[0].toFloat(), rgb(l[1]))
        }
        fxMap = effects.associateBy { it.id }
        transitions = listOf("transitions.txt", "transitions_gl.txt").flatMap { c.assets.open(it).bufferedReader().readLines() }
            .filter { it.isNotBlank() }.map { line ->
            val f = line.split("|")
            val col = f[4].split(" ")
            TransitionDef(f[0], f[1], f[2], nums(f[3]), rgb(col[0]), rgb(col[1]))
        }
        trMap = transitions.associateBy { it.id }
    }
}

data class Clip(
    var id: Long = 0,
    var uri: String = "",
    var isVideo: Boolean = false,
    var width: Int = 0,
    var height: Int = 0,
    var rotation: Int = 0,          // rotation stored in the video file
    var userRotation: Int = 0,
    var photoMs: Long = 3000,
    var sourceMs: Long = 0,
    var trimStartMs: Long = 0,
    var trimEndMs: Long = 0,
    var fps: Int = 30,
    var transition: String = "",    // transition INTO this clip
    var transitionMs: Long = 1000,
    var effect: String = "",
    var strength: Float = 1f,
    var volume: Float = 1f,
    var caption: String = "",
    var motion: Boolean = true
) {
    val durationMs: Long get() = if (isVideo) (trimEndMs - trimStartMs).coerceAtLeast(200) else photoMs

    fun toJson(): JSONObject = JSONObject().put("id", id).put("uri", uri).put("video", isVideo).put("w", width).put("h", height)
        .put("rot", rotation).put("urot", userRotation).put("photo", photoMs).put("src", sourceMs).put("ts", trimStartMs)
        .put("te", trimEndMs).put("fps", fps).put("tr", transition).put("trms", transitionMs).put("fx", effect)
        .put("str", strength.toDouble()).put("vol", volume.toDouble()).put("cap", caption).put("mot", motion)

    companion object {
        fun fromJson(o: JSONObject) = Clip(
            o.getLong("id"), o.getString("uri"), o.getBoolean("video"), o.getInt("w"), o.getInt("h"), o.getInt("rot"),
            o.getInt("urot"), o.getLong("photo"), o.getLong("src"), o.getLong("ts"), o.getLong("te"), o.getInt("fps"),
            o.getString("tr"), o.getLong("trms"), o.getString("fx"), o.getDouble("str").toFloat(),
            o.getDouble("vol").toFloat(), o.getString("cap"), o.getBoolean("mot")
        )
    }
}

data class Track(var uri: String, var name: String, var durationMs: Long)

/** Position of a clip on the timeline, in microseconds. */
class Segment(val index: Int, val clip: Clip, val startUs: Long, val endUs: Long, val transUs: Long)

class Project {
    val clips = ArrayList<Clip>()
    val music = ArrayList<Track>()
    var musicVolume = 1f
    var aspect = 0      // 16:9, 9:16, 1:1, 4:5
    var fit = 0         // blurred background, black bars, fill
    var title = ""
    var titlePos = 1    // top, centre, bottom
    var titleColor = -1
    var font = 0

    val aspectRatio: Float get() = when (aspect) { 1 -> 9f / 16f; 2 -> 1f; 3 -> 4f / 5f; else -> 16f / 9f }

    fun segments(): List<Segment> {
        val out = ArrayList<Segment>()
        var end = 0L
        for ((i, c) in clips.withIndex()) {
            var trans = 0L
            if (i > 0 && c.transition.isNotEmpty())
                trans = minOf(c.transitionMs, clips[i - 1].durationMs / 2, c.durationMs / 2) * 1000
            val start = end - trans
            end = start + c.durationMs * 1000
            out.add(Segment(i, c, start, end, trans))
        }
        return out
    }

    fun durationUs(): Long = segments().lastOrNull()?.endUs ?: 0L

    fun snapshot(): Project = Project().also { p ->
        p.clips.addAll(clips.map { it.copy() })
        p.music.addAll(music.map { it.copy() })
        p.musicVolume = musicVolume; p.aspect = aspect; p.fit = fit; p.title = title
        p.titlePos = titlePos; p.titleColor = titleColor; p.font = font
    }

    fun save(c: Context) {
        val o = JSONObject().put("clips", JSONArray(clips.map { it.toJson() }))
            .put("music", JSONArray(music.map { JSONObject().put("uri", it.uri).put("name", it.name).put("ms", it.durationMs) }))
            .put("mvol", musicVolume.toDouble()).put("aspect", aspect).put("fit", fit).put("title", title)
            .put("tpos", titlePos).put("tcol", titleColor).put("font", font)
        c.getSharedPreferences("project", 0).edit().putString("json", o.toString()).apply()
    }

    companion object {
        private fun readable(c: Context, uri: String) = try {
            c.contentResolver.openAssetFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false
        } catch (e: Exception) { false }

        fun load(c: Context): Project {
            val p = Project()
            try {
                val o = JSONObject(c.getSharedPreferences("project", 0).getString("json", null) ?: return p)
                val a = o.getJSONArray("clips")
                for (i in 0 until a.length()) Clip.fromJson(a.getJSONObject(i)).let { if (readable(c, it.uri)) p.clips.add(it) }
                val m = o.getJSONArray("music")
                for (i in 0 until m.length()) m.getJSONObject(i).let {
                    if (readable(c, it.getString("uri"))) p.music.add(Track(it.getString("uri"), it.getString("name"), it.getLong("ms")))
                }
                p.musicVolume = o.getDouble("mvol").toFloat(); p.aspect = o.getInt("aspect"); p.fit = o.getInt("fit")
                p.title = o.getString("title"); p.titlePos = o.getInt("tpos"); p.titleColor = o.getInt("tcol"); p.font = o.getInt("font")
            } catch (e: Exception) {
                android.util.Log.w("RinVM", "project load", e)
            }
            return p
        }
    }
}

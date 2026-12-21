package com.rin.videomaker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log

private const val VERTEX = """
attribute vec2 aPos;
attribute vec2 aUv;
uniform mat4 uTex;
varying vec2 vUv;
void main(){ vUv = (uTex * vec4(aUv, 0.0, 1.0)).xy; gl_Position = vec4(aPos, 0.0, 1.0); }
"""
private const val COPY = """
precision mediump float;
varying vec2 vUv;
uniform sampler2D uA;
uniform float uAlpha;
void main(){ gl_FragColor = texture2D(uA, vUv) * uAlpha; }
"""
private const val COPY_OES = """
#extension GL_OES_EGL_image_external : require
precision mediump float;
varying vec2 vUv;
uniform samplerExternalOES uA;
uniform float uAlpha;
void main(){ gl_FragColor = vec4(texture2D(uA, vUv).rgb, 1.0) * uAlpha; }
"""
private const val BLUR = """
precision mediump float;
varying vec2 vUv;
uniform sampler2D uA;
uniform vec4 uStep;
void main(){
  vec3 c = vec3(0.0);
  for(int y=-2;y<=2;y++) for(int x=-2;x<=2;x++) c += texture2D(uA, vUv + vec2(float(x),float(y))*uStep.xy).rgb;
  gl_FragColor = vec4(c / 25.0 * 0.5, 1.0);
}
"""
private val IDENTITY = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)

/** Draws one frame of the project. The preview and the export both use this class. */
class Renderer(private val context: Context, private val width: Int, private val height: Int) {
    private val programs = LinkedHashMap<String, Program>(48, 0.75f, true)   // least recently used first
    private val a = Fbo(width, height)
    private val b = Fbo(width, height)
    private val fxA = Fbo(width, height)
    private val fxB = Fbo(width, height)
    private val small = Fbo((width / 8).coerceAtLeast(2), (height / 8).coerceAtLeast(2))
    private val tiny = Fbo((width / 32).coerceAtLeast(2), (height / 32).coerceAtLeast(2))
    private val sources = LinkedHashMap<String, Source>(8, 0.75f, true)
    private val texts = LinkedHashMap<String, Int>(8, 0.75f, true)

    private fun asset(n: String) = context.assets.open("shaders/$n.glsl").bufferedReader().readText()

    /** Only the recently used shaders are kept: browsing hundreds of effects must not fill the memory. */
    private fun program(key: String): Program {
        programs[key]?.let { return it }
        val made = build(key)
        programs[key] = made
        while (programs.size > 24) {
            val oldest = programs.keys.first()
            programs.remove(oldest)?.let { GLES20.glDeleteProgram(it.id) }
        }
        return made
    }

    private fun build(key: String): Program = when (key) {
            "copy" -> Program(VERTEX, COPY)
            "oes" -> Program(VERTEX, COPY_OES)
            "blur" -> Program(VERTEX, BLUR)
            // one small program per combination of particles, overlay and filter
            else -> if (key.startsWith("fx:")) {
                val (part, light, mode) = key.substring(3).split(":")
                Program(VERTEX, "#define PART $part\n#define LIGHT $light\n#define MODE $mode\n" + asset("fx"))
            }
            // transitions from gl-transitions are complete shaders of their own
            else if (key.startsWith("gl/")) Program(VERTEX, asset(key))
                else Program(VERTEX, asset("tr_common") + asset("tr_$key") + asset("tr_main"))
        }

    private val broken = HashSet<String>()

    /** A shader that a particular graphics chip rejects is replaced by a plain cross-fade. */
    private fun transitionProgram(def: TransitionDef): Pair<Program, FloatArray> {
        if (def.shader !in broken) {
            try { return program(def.shader) to def.params }
            catch (e: IllegalStateException) { Log.w("RinVM", "transition ${def.id}", e); broken.add(def.shader) }
        }
        return program("simple") to FloatArray(4)
    }
    private fun fxKey(e: EffectDef) = "fx:${e.part[0].toInt()}:${e.light.toInt()}:${e.grade[8].toInt()}"

    /** Compiles every shader and returns the ones that failed; used by the self test. */
    fun compileAll(): List<String> {
        val keys = listOf("copy", "oes", "blur") + Catalog.effects.map { fxKey(it) }.distinct() + Catalog.transitions.map { it.shader }.distinct()
        return keys.mapNotNull { k -> try { program(k); null } catch (e: IllegalStateException) { "$k: ${e.message}" } }
    }

    private fun key(c: Clip) = if (c.isVideo) "v${c.id}" else "p${c.id}:${c.uri}"

    private fun source(c: Clip): Source {
        sources[key(c)]?.let { return it }
        val s: Source = if (c.isVideo) VideoSource(context, Uri.parse(c.uri))
        else PhotoSource(context, Uri.parse(c.uri), (maxOf(width, height) * 1.25f).toInt().coerceAtMost(4096))
        sources[key(c)] = s
        return s
    }

    /** Keeps decoders only for clips that are on screen, plus one recent one. */
    private fun trim(used: Set<String>) {
        val spare = sources.keys.filter { it !in used }
        val videos = used.count { it.startsWith("v") }
        var keep = if (videos >= 2) 0 else 1
        for (k in spare.asReversed()) {
            if (keep > 0) { keep--; continue }
            sources.remove(k)?.release()
        }
    }

    private fun toScreen() {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, width, height)
    }

    private fun copy(tex: Int) {
        val p = program("copy")
        p.use(); p.matrix("uTex", IDENTITY); p.texture("uA", 0, tex); p.float("uAlpha", 1f); p.draw()
    }

    private fun drawSource(s: Source, rotation: Int, halfW: Float, halfH: Float, dx: Float, dy: Float) {
        val p = program(if (s.external) "oes" else "copy")
        p.use()
        p.matrix("uTex", s.matrix)
        p.texture("uA", 0, s.texture, if (s.external) GLES11Ext.GL_TEXTURE_EXTERNAL_OES else GLES20.GL_TEXTURE_2D)
        p.float("uAlpha", 1f)
        val uv = FloatArray(8)
        for (i in 0 until 4) {
            val x = Quad.UV[i * 2]
            val y = Quad.UV[i * 2 + 1]
            when (rotation) {
                90 -> { uv[i * 2] = 1 - y; uv[i * 2 + 1] = x }
                180 -> { uv[i * 2] = 1 - x; uv[i * 2 + 1] = 1 - y }
                270 -> { uv[i * 2] = y; uv[i * 2 + 1] = 1 - x }
                else -> { uv[i * 2] = x; uv[i * 2 + 1] = y }
            }
        }
        val pos = floatArrayOf(dx - halfW, dy - halfH, dx + halfW, dy - halfH, dx - halfW, dy + halfH, dx + halfW, dy + halfH)
        p.draw(pos, uv)
    }

    private fun drawClip(project: Project, seg: Segment, tUs: Long, raw: Fbo, fx: Fbo): Int {
        val c = seg.clip
        val s = source(c)
        val local = (tUs - seg.startUs).coerceIn(0, seg.endUs - seg.startUs)
        var ready = true
        if (s is VideoSource) {
            s.frameAt(c.trimStartMs * 1000 + local)
            ready = s.hasFrame
        }
        val rot = ((c.rotation * (if (c.isVideo) 1 else 0) + c.userRotation) % 360 + 360) % 360
        val turned = rot == 90 || rot == 270
        val sw = (if (turned) s.height else s.width).toFloat()
        val sh = (if (turned) s.width else s.height).toFloat()
        val fill = maxOf(width / sw, height / sh)
        val fit = minOf(width / sw, height / sh)
        val bars = sw * fit < width - 2 || sh * fit < height - 2

        if (ready && project.fit == 0 && bars) {
            small.bind(); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            drawSource(s, rot, sw * fill / width, sh * fill / height, 0f, 0f)
            tiny.bind(); copy(small.texture)
        }
        raw.bind()
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        if (ready) {
            if (project.fit == 0 && bars) {
                val p = program("blur")
                p.use(); p.matrix("uTex", IDENTITY); p.texture("uA", 0, tiny.texture)
                p.vec4("uStep", floatArrayOf(1.2f / tiny.width, 1.2f / tiny.height, 0f, 0f))
                p.draw()
            }
            var scale = if (project.fit == 2) fill else fit
            var dx = 0f
            var dy = 0f
            if (!c.isVideo && c.motion) {
                val k = local.toFloat() / (seg.endUs - seg.startUs)
                val e = if (c.id % 2 == 0L) k else 1f - k
                scale *= 1f + 0.1f * e
                dx = ((c.id % 3) - 1) * 0.025f * e
                dy = ((c.id / 3 % 3) - 1) * 0.02f * e
            }
            drawSource(s, rot, sw * scale / width, sh * scale / height, dx, dy)
        }

        val e = Catalog.effect(c.effect) ?: return raw.texture
        fx.bind()
        val p = program(fxKey(e))
        p.use(); p.matrix("uTex", IDENTITY); p.texture("uA", 0, raw.texture)
        p.float("uTime", (tUs % 600_000_000L) / 1_000_000f)
        p.float("uRatio", width.toFloat() / height)
        p.float("uStrength", c.strength)
        p.vec4("uGrade1", e.grade, 0)
        p.vec4("uGrade2", e.grade, 4)
        p.vec4("uPart", e.part)
        p.vec3("uPColor", e.partColor)
        p.vec3("uLColor", e.lightColor)
        p.draw()
        return fx.texture
    }

    fun draw(project: Project, tUs: Long) {
        val segs = project.segments()
        GLES20.glDisable(GLES20.GL_BLEND)
        val cur = segs.lastOrNull { tUs >= it.startUs }
        if (cur == null) {
            toScreen(); GLES20.glClearColor(0f, 0f, 0f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            return
        }
        val def = Catalog.transition(cur.clip.transition)
        if (def != null && cur.transUs > 0 && tUs < cur.startUs + cur.transUs) {
            val prev = segs[cur.index - 1]
            trim(setOf(key(prev.clip), key(cur.clip)))
            val ta = drawClip(project, prev, tUs, a, fxA)
            val tb = drawClip(project, cur, tUs, b, fxB)
            toScreen()
            val (p, params) = transitionProgram(def)
            p.use(); p.matrix("uTex", IDENTITY)
            p.texture("uA", 0, ta); p.texture("uB", 1, tb)
            p.float("uProgress", (tUs - cur.startUs).toFloat() / cur.transUs)
            p.float("uRatio", width.toFloat() / height)
            p.vec4("uParams", params)
            p.vec3("uC1", def.c1); p.vec3("uC2", def.c2)
            p.draw()
        } else {
            trim(setOf(key(cur.clip)))
            val tex = drawClip(project, cur, tUs, a, fxA)
            toScreen()
            copy(tex)
        }

        if (project.title.isNotBlank() && tUs < 4_000_000)
            drawText(project, project.title, project.titlePos, 0.1f, fade(tUs, 0, 4_000_000))
        if (cur.clip.caption.isNotBlank())
            drawText(project, cur.clip.caption, 2, 0.058f, fade(tUs, cur.startUs, cur.endUs))
    }

    private fun fade(t: Long, start: Long, end: Long) =
        (minOf(t - start, end - t) / 500_000f).coerceIn(0f, 1f)

    private fun drawText(project: Project, text: String, pos: Int, size: Float, alpha: Float) {
        if (alpha <= 0f) return
        val w = width
        val h = (height * 0.34f).toInt()
        val k = "$text|$size|${project.font}|${project.titleColor}"
        val tex = texts[k] ?: run {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Fonts.get(context, project.font)
                color = project.titleColor
                textSize = minOf(width, height) * size
                setShadowLayer(textSize * 0.12f, textSize * 0.04f, textSize * 0.04f, Color.argb(220, 0, 0, 0))
            }
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, (w * 0.9f).toInt())
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            canvas.translate(w * 0.05f, (h - layout.height) / 2f)
            layout.draw(canvas)
            val t = createTexture()
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
            bmp.recycle()
            texts[k] = t
            if (texts.size > 6) texts.keys.first().let { old -> texts.remove(old)?.let { deleteTexture(it) } }
            t
        }
        val hh = h.toFloat() / height
        val cy = when (pos) { 0 -> 1f - hh; 2 -> -1f + hh; else -> 0f }
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        val p = program("copy")
        p.use(); p.matrix("uTex", IDENTITY); p.texture("uA", 0, tex); p.float("uAlpha", alpha)
        p.draw(floatArrayOf(-1f, cy - hh, 1f, cy - hh, -1f, cy + hh, 1f, cy + hh),
            floatArrayOf(0f, 1f, 1f, 1f, 0f, 0f, 1f, 0f))
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    fun release() {
        sources.values.forEach { it.release() }
        sources.clear()
        texts.values.forEach { deleteTexture(it) }
        texts.clear()
        programs.values.forEach { GLES20.glDeleteProgram(it.id) }
        programs.clear()
        listOf(a, b, fxA, fxB, small, tiny).forEach { it.release() }
    }
}

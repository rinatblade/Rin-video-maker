package com.rin.videomaker

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.GLES20
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

class Egl {
    private var display = EGL14.EGL_NO_DISPLAY
    private var context = EGL14.EGL_NO_CONTEXT
    private var surface = EGL14.EGL_NO_SURFACE
    private var pbuffer = EGL14.EGL_NO_SURFACE
    private val config: EGLConfig

    init {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val v = IntArray(2)
        check(EGL14.eglInitialize(display, v, 0, v, 1)) { "eglInitialize" }
        val configs = arrayOfNulls<EGLConfig>(1)
        val num = IntArray(1)
        val base = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT
        )
        val recordable = base + intArrayOf(0x3142, 1, EGL14.EGL_NONE) // EGL_RECORDABLE_ANDROID
        if (!EGL14.eglChooseConfig(display, recordable, 0, configs, 0, 1, num, 0) || num[0] == 0)
            check(EGL14.eglChooseConfig(display, base + intArrayOf(EGL14.EGL_NONE), 0, configs, 0, 1, num, 0) && num[0] > 0) { "eglChooseConfig" }
        config = configs[0]!!
        context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext" }
        pbuffer = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        makeOffscreen()
    }

    fun makeOffscreen() {
        EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)
    }

    fun setWindow(s: Surface?) {
        makeOffscreen()
        if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
        surface = EGL14.EGL_NO_SURFACE
        if (s != null && s.isValid) {
            surface = EGL14.eglCreateWindowSurface(display, config, s, intArrayOf(EGL14.EGL_NONE), 0)
            check(surface != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface" }
            EGL14.eglMakeCurrent(display, surface, surface, context)
        }
    }

    val hasWindow get() = surface != EGL14.EGL_NO_SURFACE

    fun swap(presentationNs: Long = -1) {
        if (!hasWindow) return
        if (presentationNs >= 0) EGLExt.eglPresentationTimeANDROID(display, surface, presentationNs)
        EGL14.eglSwapBuffers(display, surface)
    }

    fun release() {
        setWindow(null)
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, pbuffer)
        EGL14.eglDestroyContext(display, context)
        EGL14.eglReleaseThread()
    }
}

class Program(vertex: String, fragment: String) {
    val id: Int
    private val uniforms = HashMap<String, Int>()
    private val aPos: Int
    private val aUv: Int

    init {
        fun compile(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, src)
            GLES20.glCompileShader(s)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "shader: " + GLES20.glGetShaderInfoLog(s) }
            return s
        }
        id = GLES20.glCreateProgram()
        val v = compile(GLES20.GL_VERTEX_SHADER, vertex)
        val f = compile(GLES20.GL_FRAGMENT_SHADER, fragment)
        GLES20.glAttachShader(id, v)
        GLES20.glAttachShader(id, f)
        GLES20.glLinkProgram(id)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "link: " + GLES20.glGetProgramInfoLog(id) }
        GLES20.glDeleteShader(v)
        GLES20.glDeleteShader(f)
        aPos = GLES20.glGetAttribLocation(id, "aPos")
        aUv = GLES20.glGetAttribLocation(id, "aUv")
    }

    fun use() = GLES20.glUseProgram(id)
    private fun loc(n: String) = uniforms.getOrPut(n) { GLES20.glGetUniformLocation(id, n) }
    fun int(n: String, v: Int) = GLES20.glUniform1i(loc(n), v)
    fun float(n: String, v: Float) = GLES20.glUniform1f(loc(n), v)
    fun vec3(n: String, v: FloatArray) = GLES20.glUniform3fv(loc(n), 1, v, 0)
    fun vec4(n: String, v: FloatArray, off: Int = 0) = GLES20.glUniform4fv(loc(n), 1, v, off)
    fun matrix(n: String, m: FloatArray) = GLES20.glUniformMatrix4fv(loc(n), 1, false, m, 0)

    fun texture(n: String, unit: Int, tex: Int, target: Int = GLES20.GL_TEXTURE_2D) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
        GLES20.glBindTexture(target, tex)
        int(n, unit)
    }

    fun draw(pos: FloatArray = Quad.POS, uv: FloatArray = Quad.UV) {
        Quad.posBuf.clear(); Quad.posBuf.put(pos).position(0)
        Quad.uvBuf.get().let { b ->
            b.clear(); b.put(uv).position(0)
            GLES20.glEnableVertexAttribArray(aUv)
            GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 0, b)
        }
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, Quad.posBuf)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }
}

object Quad {
    val POS = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    val UV = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)
    private fun buffer() = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val pos = object : ThreadLocal<FloatBuffer>() { override fun initialValue(): FloatBuffer = buffer() }
    private val uvs = object : ThreadLocal<FloatBuffer>() { override fun initialValue(): FloatBuffer = buffer() }
    val posBuf: FloatBuffer get() = pos.get()!!
    val uvBuf: ThreadLocal<FloatBuffer> get() = uvs
}

fun createTexture(target: Int = GLES20.GL_TEXTURE_2D): Int {
    val t = IntArray(1)
    GLES20.glGenTextures(1, t, 0)
    GLES20.glBindTexture(target, t[0])
    GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
    GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    return t[0]
}

fun deleteTexture(t: Int) = GLES20.glDeleteTextures(1, intArrayOf(t), 0)

class Fbo(val width: Int, val height: Int) {
    val texture = createTexture()
    private val fb = IntArray(1)

    init {
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        GLES20.glGenFramebuffers(1, fb, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fb[0])
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, texture, 0)
        check(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE) { "framebuffer ${width}x$height" }
    }

    fun bind() {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fb[0])
        GLES20.glViewport(0, 0, width, height)
    }

    fun release() {
        GLES20.glDeleteFramebuffers(1, fb, 0)
        deleteTexture(texture)
    }
}

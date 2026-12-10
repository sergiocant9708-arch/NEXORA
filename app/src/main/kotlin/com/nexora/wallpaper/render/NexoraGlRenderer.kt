package com.nexora.wallpaper.render

import android.opengl.EGL14
import android.opengl.GLES20
import android.view.Surface
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/** EGL14/OpenGL ES 2.0 renderer. All GL calls stay on this worker thread. */
internal class NexoraGlRenderer(private val surface: Surface, private val targetFps: Int) : Thread("NEXORA-GL-RenderThread") {
    private val running = AtomicBoolean(true)
    private val visible = AtomicBoolean(true)
    private val frameIntervalNs = 1_000_000_000L / targetFps.coerceIn(1, 120)

    fun setVisible(value: Boolean) { visible.set(value); interrupt() }
    fun requestStop() { running.set(false); interrupt() }

    override fun run() {
        var display = EGL14.EGL_NO_DISPLAY
        var context = EGL14.EGL_NO_CONTEXT
        var eglSurface = EGL14.EGL_NO_SURFACE
        var program = 0
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(display != EGL14.EGL_NO_DISPLAY) { "Unable to get EGL display" }
            val versions = IntArray(2)
            check(EGL14.eglInitialize(display, versions, 0, versions, 1)) { "EGL initialization failed" }
            val attrs = intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 0, EGL14.EGL_STENCIL_SIZE, 0, EGL14.EGL_NONE)
            val configs = arrayOfNulls<android.opengl.EGLConfig>(1)
            val count = IntArray(1)
            check(EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, count, 0) && count[0] > 0) { "No EGL config" }
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            check(context != EGL14.EGL_NO_CONTEXT) { "EGL context creation failed" }
            eglSurface = EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
            check(eglSurface != EGL14.EGL_NO_SURFACE) { "EGL window surface creation failed" }
            check(EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) { "EGL make-current failed" }

            val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
            val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
            program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vs); GLES20.glAttachShader(program, fs); GLES20.glLinkProgram(program)
            val linked = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
            check(linked[0] == GLES20.GL_TRUE) { "Shader program link failed" }
            GLES20.glDeleteShader(vs); GLES20.glDeleteShader(fs)

            val position = GLES20.glGetAttribLocation(program, "aPosition")
            val color = GLES20.glGetUniformLocation(program, "uColor")
            val vertices = floatArrayOf(-1f, -1f, 1f, -1f, 0f, 1f)
            val buffer = java.nio.ByteBuffer.allocateDirect(vertices.size * 4)
                .order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer()
            buffer.put(vertices).position(0)
            val start = System.nanoTime()

            while (running.get()) {
                if (!visible.get()) {
                    try { sleep(200) } catch (_: InterruptedException) { }
                    continue
                }
                val frameStart = System.nanoTime()
                val pulse = (kotlin.math.sin((frameStart - start) / 1_000_000_000.0 * 0.7).toFloat() + 1f) * 0.5f
                val w = IntArray(1); val h = IntArray(1)
                EGL14.eglQuerySurface(display, eglSurface, EGL14.EGL_WIDTH, w, 0)
                EGL14.eglQuerySurface(display, eglSurface, EGL14.EGL_HEIGHT, h, 0)
                GLES20.glViewport(0, 0, w[0].coerceAtLeast(1), h[0].coerceAtLeast(1))
                GLES20.glClearColor(0.025f + pulse * 0.025f, 0.045f, 0.12f + pulse * 0.12f, 1f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                GLES20.glUseProgram(program)
                GLES20.glEnableVertexAttribArray(position)
                GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, buffer)
                GLES20.glUniform4f(color, 0.15f, 0.55f + pulse * 0.25f, 0.95f, 1f)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
                GLES20.glDisableVertexAttribArray(position)
                if (!EGL14.eglSwapBuffers(display, eglSurface)) {
                    val error = EGL14.eglGetError()
                    if (error == EGL14.EGL_CONTEXT_LOST || error == EGL14.EGL_BAD_SURFACE) break
                }
                val remaining = frameIntervalNs - (System.nanoTime() - frameStart)
                if (remaining > 0) try { sleep(max(1L, remaining / 1_000_000L)) } catch (_: InterruptedException) { }
            }
        } finally {
            if (display != EGL14.EGL_NO_DISPLAY) {
                if (program != 0 && context != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)
                    GLES20.glDeleteProgram(program)
                }
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, eglSurface)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
            }
        }
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source); GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        check(status[0] == GLES20.GL_TRUE) { "Shader compilation failed" }
        return shader
    }

    private companion object {
        const val VERTEX_SHADER = "attribute vec4 aPosition; void main() { gl_Position = aPosition; }"
        const val FRAGMENT_SHADER = "precision mediump float; uniform vec4 uColor; void main() { gl_FragColor = uColor; }"
    }
}
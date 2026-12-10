package com.nexora.wallpaper.render

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.util.Log
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

/**
 * Owns one EGL context and all GL resources on this worker thread.
 * The owning WallpaperService must stop and join this thread before releasing its Surface.
 */
internal class NexoraGlRenderer(
    private val surface: Surface,
    targetFps: Int,
    initialWidth: Int,
    initialHeight: Int,
    private val onUnexpectedStop: () -> Unit
) : Thread("NEXORA-GL-RenderThread") {
    private val running = AtomicBoolean(true)
    private val visible = AtomicBoolean(false)
    private val width = AtomicInteger(initialWidth.coerceAtLeast(1))
    private val height = AtomicInteger(initialHeight.coerceAtLeast(1))
    private val frameIntervalNs = 1_000_000_000L / targetFps.coerceIn(1, 120)

    fun setVisible(value: Boolean) {
        visible.set(value)
        interrupt()
    }

    fun setSize(newWidth: Int, newHeight: Int) {
        width.set(newWidth.coerceAtLeast(1))
        height.set(newHeight.coerceAtLeast(1))
        interrupt()
    }

    fun requestStop() {
        running.set(false)
        interrupt()
    }

    override fun run() {
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        var context = EGL14.EGL_NO_CONTEXT
        var program = 0
        var vertexShader = 0
        var fragmentShader = 0
        var initialized = false

        try {
            check(surface.isValid) { "Android surface is no longer valid" }
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(display != EGL14.EGL_NO_DISPLAY) { "Unable to get EGL display: ${eglError()}" }
            val versions = IntArray(2)
            check(EGL14.eglInitialize(display, versions, 0, versions, 1)) {
                "EGL initialization failed: ${eglError()}"
            }
            initialized = true

            val configAttributes = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_DEPTH_SIZE, 0,
                EGL14.EGL_STENCIL_SIZE, 0,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val configCount = IntArray(1)
            check(EGL14.eglChooseConfig(
                display, configAttributes, 0, configs, 0, configs.size, configCount, 0
            ) && configCount[0] > 0 && configs[0] != null) {
                "No compatible EGL config: ${eglError()}"
            }
            val config = requireNotNull(configs[0])

            context = EGL14.eglCreateContext(
                display,
                config,
                EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
                0
            )
            check(context != EGL14.EGL_NO_CONTEXT) { "EGL context creation failed: ${eglError()}" }

            eglSurface = EGL14.eglCreateWindowSurface(
                display, config, surface, intArrayOf(EGL14.EGL_NONE), 0
            )
            check(eglSurface != EGL14.EGL_NO_SURFACE) {
                "EGL window surface creation failed: ${eglError()}"
            }
            check(EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) {
                "EGL make-current failed: ${eglError()}"
            }

            vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
            fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
            program = GLES20.glCreateProgram()
            check(program != 0) { "OpenGL failed to create shader program" }
            GLES20.glAttachShader(program, vertexShader)
            GLES20.glAttachShader(program, fragmentShader)
            GLES20.glLinkProgram(program)
            val linkStatus = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
            if (linkStatus[0] != GLES20.GL_TRUE) {
                val log = GLES20.glGetProgramInfoLog(program)
                throw IllegalStateException("Shader program link failed: $log")
            }

            val positionLocation = GLES20.glGetAttribLocation(program, "aPosition")
            val colorLocation = GLES20.glGetUniformLocation(program, "uColor")
            check(positionLocation >= 0 && colorLocation >= 0) {
                "Required shader attribute or uniform was optimized out or not found"
            }

            val vertices = floatArrayOf(-1f, -1f, 1f, -1f, 0f, 1f)
            val vertexBuffer = ByteBuffer.allocateDirect(vertices.size * Float.SIZE_BYTES)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply { put(vertices); position(0) }
            val startNs = System.nanoTime()

            while (running.get()) {
                if (!visible.get()) {
                    try {
                        sleep(200L)
                    } catch (_: InterruptedException) {
                        // Visibility and stop signals are checked at the top of the loop.
                    }
                    continue
                }

                val frameStartNs = System.nanoTime()
                val elapsedSeconds = (frameStartNs - startNs) / 1_000_000_000.0
                val pulse = (kotlin.math.sin(elapsedSeconds * 0.7).toFloat() + 1f) * 0.5f

                GLES20.glViewport(0, 0, width.get(), height.get())
                GLES20.glClearColor(
                    0.025f + pulse * 0.025f,
                    0.045f,
                    0.12f + pulse * 0.12f,
                    1f
                )
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                GLES20.glUseProgram(program)
                GLES20.glEnableVertexAttribArray(positionLocation)
                GLES20.glVertexAttribPointer(
                    positionLocation, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer
                )
                GLES20.glUniform4f(colorLocation, 0.15f, 0.55f + pulse * 0.25f, 0.95f, 1f)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
                GLES20.glDisableVertexAttribArray(positionLocation)

                if (!EGL14.eglSwapBuffers(display, eglSurface)) {
                    val error = EGL14.eglGetError()
                    if (error == EGL14.EGL_CONTEXT_LOST || error == EGL14.EGL_BAD_SURFACE ||
                        error == EGL14.EGL_BAD_NATIVE_WINDOW
                    ) {
                        throw IllegalStateException("EGL surface/context lost: 0x${error.toString(16)}")
                    }
                    throw IllegalStateException("eglSwapBuffers failed: 0x${error.toString(16)}")
                }

                val remainingNs = frameIntervalNs - (System.nanoTime() - frameStartNs)
                if (remainingNs > 0L) {
                    try {
                        sleep(remainingNs / 1_000_000L, (remainingNs % 1_000_000L).toInt())
                    } catch (_: InterruptedException) {
                        // Re-check visibility and running state immediately.
                    }
                }
            }
        } catch (failure: Exception) {
            if (running.get()) Log.e(TAG, "Renderer stopped after an EGL/OpenGL failure", failure)
        } finally {
            // GL objects are deleted only while their context is current on this thread.
            if (display != EGL14.EGL_NO_DISPLAY) {
                if (initialized) {
                    if (context != EGL14.EGL_NO_CONTEXT && eglSurface != EGL14.EGL_NO_SURFACE) {
                        if (EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) {
                            if (program != 0) GLES20.glDeleteProgram(program)
                            if (vertexShader != 0) GLES20.glDeleteShader(vertexShader)
                            if (fragmentShader != 0) GLES20.glDeleteShader(fragmentShader)
                        }
                    }
                    EGL14.eglMakeCurrent(
                        display,
                        EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_CONTEXT
                    )
                    if (eglSurface != EGL14.EGL_NO_SURFACE) {
                        EGL14.eglDestroySurface(display, eglSurface)
                    }
                    if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                }
                // Also release a display handle when eglInitialize itself failed.
                EGL14.eglTerminate(display)
            }
            EGL14.eglReleaseThread()
            if (running.get()) {
                try {
                    onUnexpectedStop()
                } catch (callbackFailure: RuntimeException) {
                    Log.e(TAG, "Renderer failure callback failed", callbackFailure)
                }
            }
        }
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        check(shader != 0) { "OpenGL failed to allocate shader" }
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("Shader compilation failed: $log")
        }
        return shader
    }

    private fun eglError(): String = "0x${EGL14.eglGetError().toString(16)}"

    private companion object {
        const val TAG = "NEXORA-Renderer"
        const val VERTEX_SHADER =
            "attribute vec4 aPosition; void main() { gl_Position = aPosition; }"
        const val FRAGMENT_SHADER =
            "precision mediump float; uniform vec4 uColor; void main() { gl_FragColor = uColor; }"
    }
}

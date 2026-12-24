package com.nexora.wallpaper.render

import android.content.ContentResolver
import android.os.ParcelFileDescriptor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLES11Ext
import android.opengl.GLUtils
import android.opengl.Matrix
import android.net.Uri
import android.util.Log
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Owns one EGL context and all GL resources on this worker thread. */
internal class NexoraGlRenderer(
    private val surface: Surface,
    targetFps: Int,
    initialWidth: Int,
    initialHeight: Int,
    private val contentResolver: ContentResolver,
    private val imageUri: String?,
    private val imageMimeType: String?,
    private val muteVideoAudio: Boolean,
    private val onUnexpectedStop: () -> Unit
) : Thread("NEXORA-GL-RenderThread") {
    private val running = AtomicBoolean(true)
    private val visible = AtomicBoolean(false)
    private val width = AtomicInteger(initialWidth.coerceAtLeast(1))
    private val height = AtomicInteger(initialHeight.coerceAtLeast(1))
    private val frameIntervalNs = 1_000_000_000L / targetFps.coerceIn(1, 120)

    fun setVisible(value: Boolean) { visible.set(value); interrupt() }
    fun setSize(newWidth: Int, newHeight: Int) {
        width.set(newWidth.coerceAtLeast(1)); height.set(newHeight.coerceAtLeast(1)); interrupt()
    }
    fun requestStop() { running.set(false); interrupt() }

    override fun run() {
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        var context = EGL14.EGL_NO_CONTEXT
        var program = 0
        var vertexShader = 0
        var fragmentShader = 0
        var textureId = 0
        var videoTextureId = 0
        var backdropTextureId = 0
        var videoSurfaceTexture: SurfaceTexture? = null
        var videoSurface: Surface? = null
        var mediaPlayer: MediaPlayer? = null
        var videoFileDescriptor: ParcelFileDescriptor? = null
        val isVideo = imageMimeType?.startsWith("video/") == true
        var initialized = false
        var bitmap: Bitmap? = null
        var gifMovie: Movie? = null
        var gifBitmap: Bitmap? = null
        var gifCanvas: Canvas? = null
        var gifDurationMs = 0
        var gifStartNs = 0L
        var isGif = imageMimeType.equals("image/gif", ignoreCase = true) ||
            imageUri?.substringBefore('?')?.endsWith(".gif", ignoreCase = true) == true

        try {
            // Decode media away from the UI thread. Use a fresh stream for each decoder:
            // Movie may consume its stream, so BitmapFactory must never share that stream.
            if (imageUri != null && !isVideo) {
                val uri = Uri.parse(imageUri)
                if (isGif) {
                    try {
                        contentResolver.openInputStream(uri)?.use { input ->
                            gifMovie = Movie.decodeStream(input)
                        }
                        if (gifMovie == null || gifMovie?.width() ?: 0 <= 0 || gifMovie?.height() ?: 0 <= 0) {
                            Log.w(TAG, "GIF decoder returned no frames; trying static image fallback")
                            gifMovie = null
                            isGif = false
                        }
                    } catch (failure: Exception) {
                        Log.w(TAG, "GIF decode failed; trying static image fallback", failure)
                        gifMovie = null
                        isGif = false
                    }
                }
                if (gifMovie == null) {
                    try {
                        if (android.os.Build.VERSION.SDK_INT >= 28) {
                            bitmap = android.graphics.ImageDecoder.decodeBitmap(
                                android.graphics.ImageDecoder.createSource(contentResolver, uri)
                            ) { decoder, info, _ ->
                                decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                                val largest = maxOf(info.size.width, info.size.height)
                                if (largest > MAX_GIF_DIMENSION) {
                                    decoder.setTargetSampleSize((largest + MAX_GIF_DIMENSION - 1) / MAX_GIF_DIMENSION)
                                }
                            }
                        } else contentResolver.openInputStream(uri)?.use { input ->
                            bitmap = BitmapFactory.decodeStream(input)
                        }
                        if (bitmap == null) Log.e(TAG, "Selected image decoder returned null for $uri")
                    } catch (failure: Exception) {
                        Log.w(TAG, "Selected image could not be decoded; using diagnostic fallback", failure)
                    }
                }
            }
            if (gifMovie != null) {
                val movie = requireNotNull(gifMovie)
                val scale = minOf(1f, MAX_GIF_DIMENSION.toFloat() / maxOf(movie.width(), movie.height()))
                val frameWidth = (movie.width() * scale).toInt().coerceAtLeast(1)
                val frameHeight = (movie.height() * scale).toInt().coerceAtLeast(1)
                gifBitmap = Bitmap.createBitmap(frameWidth, frameHeight, Bitmap.Config.ARGB_8888)
                gifCanvas = Canvas(requireNotNull(gifBitmap))
                gifCanvas?.scale(scale, scale)
                gifDurationMs = movie.duration().takeIf { it > 0 }?.coerceIn(MIN_GIF_DURATION_MS, MAX_GIF_DURATION_MS) ?: DEFAULT_GIF_DURATION_MS
                gifStartNs = System.nanoTime()
                gifCanvas?.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
                movie.setTime(0)
                movie.draw(requireNotNull(gifCanvas), 0f, 0f, gifPaint)
            }

            check(surface.isValid) { "Android surface is no longer valid" }
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(display != EGL14.EGL_NO_DISPLAY) { "Unable to get EGL display: ${eglError()}" }
            val versions = IntArray(2)
            check(EGL14.eglInitialize(display, versions, 0, versions, 1)) { "EGL initialization failed: ${eglError()}" }
            initialized = true

            val configAttributes = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 0, EGL14.EGL_STENCIL_SIZE, 0,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val configCount = IntArray(1)
            check(EGL14.eglChooseConfig(display, configAttributes, 0, configs, 0, configs.size, configCount, 0) &&
                configCount[0] > 0 && configs[0] != null) { "No compatible EGL config: ${eglError()}" }
            val config = requireNotNull(configs[0])
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            check(context != EGL14.EGL_NO_CONTEXT) { "EGL context creation failed: ${eglError()}" }
            eglSurface = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
            check(eglSurface != EGL14.EGL_NO_SURFACE) { "EGL window surface creation failed: ${eglError()}" }
            check(EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) { "EGL make-current failed: ${eglError()}" }

            vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
            fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
            program = GLES20.glCreateProgram()
            check(program != 0) { "OpenGL failed to create shader program" }
            GLES20.glAttachShader(program, vertexShader)
            GLES20.glAttachShader(program, fragmentShader)
            GLES20.glLinkProgram(program)
            val linkStatus = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
            check(linkStatus[0] == GLES20.GL_TRUE) { "Shader program link failed: ${GLES20.glGetProgramInfoLog(program)}" }

            val positionLocation = GLES20.glGetAttribLocation(program, "aPosition")
            val uvLocation = GLES20.glGetAttribLocation(program, "aTexCoord")
            val colorLocation = GLES20.glGetUniformLocation(program, "uColor")
            val samplerLocation = GLES20.glGetUniformLocation(program, "uTexture")
            val hasTextureLocation = GLES20.glGetUniformLocation(program, "uHasTexture")
            val videoSamplerLocation = GLES20.glGetUniformLocation(program, "uVideoTexture")
            val isVideoLocation = GLES20.glGetUniformLocation(program, "uIsVideo")
            val cropLocation = GLES20.glGetUniformLocation(program, "uCrop")
            val videoMatrixLocation = GLES20.glGetUniformLocation(program, "uVideoMatrix")
            check(cropLocation >= 0 && videoMatrixLocation >= 0) { "Required shader input not found" }
            check(positionLocation >= 0 && uvLocation >= 0 && colorLocation >= 0 &&
                samplerLocation >= 0 && hasTextureLocation >= 0 &&
                videoSamplerLocation >= 0 && isVideoLocation >= 0) { "Required shader input not found" }

            if (isVideo && imageUri != null) {
                val ids = IntArray(1)
                GLES20.glGenTextures(1, ids, 0)
                videoTextureId = ids[0]
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTextureId)
                GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                videoSurfaceTexture = SurfaceTexture(videoTextureId)
                videoSurface = Surface(videoSurfaceTexture)
                mediaPlayer = MediaPlayer().apply {
                    videoFileDescriptor = contentResolver.openFileDescriptor(Uri.parse(imageUri), "r")
                        ?: error("Unable to open selected video")
                    setDataSource(requireNotNull(videoFileDescriptor).fileDescriptor)
                    setSurface(videoSurface)
                    if (muteVideoAudio) setVolume(0f, 0f)
                    isLooping = true
                    prepare()
                }
            }

            val initialFrame = gifBitmap ?: bitmap
            val imageWidth = initialFrame?.width ?: 0
            val imageHeight = initialFrame?.height ?: 0
            val videoMatrix = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
            val fillLocation = GLES20.glGetUniformLocation(program, "uFill")
            val backdropLocation = GLES20.glGetUniformLocation(program, "uBackdrop")
            check(fillLocation >= 0 && backdropLocation >= 0) { "Required shader input not found" }
            if (initialFrame != null) {
                val backdrop = blurredBackdrop(initialFrame)
                val ids = IntArray(1)
                GLES20.glGenTextures(1, ids, 0)
                backdropTextureId = ids[0]
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, backdropTextureId)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, backdrop, 0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
                backdrop.recycle()
            }
            if (initialFrame != null) {
                val ids = IntArray(1)
                GLES20.glGenTextures(1, ids, 0)
                textureId = ids[0]
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, initialFrame, 0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            }
            bitmap?.recycle()
            bitmap = null

            val vertices = floatArrayOf(
                -1f, -1f, 0f, 1f,  1f, -1f, 1f, 1f,
                -1f, 1f, 0f, 0f,   1f, 1f, 1f, 0f
            )
            val buffer = ByteBuffer.allocateDirect(vertices.size * Float.SIZE_BYTES)
                .order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(vertices); position(0) }

            while (running.get()) {
                if (!visible.get()) {
                    mediaPlayer?.let { if (it.isPlaying) it.pause() }
                    try { sleep(200L) } catch (_: InterruptedException) { }
                    continue
                }
                mediaPlayer?.let { if (!it.isPlaying) it.start() }
                val frameStartNs = System.nanoTime()
                if (isVideo) {
                    try {
                        videoSurfaceTexture?.updateTexImage()
                        videoSurfaceTexture?.getTransformMatrix(videoMatrix)
                    }
                    catch (failure: RuntimeException) { Log.w(TAG, "Video frame update failed", failure) }
                }
                val gifFrame = gifBitmap
                val movie = gifMovie
                if (gifFrame != null && movie != null && textureId != 0) {
                    val elapsedMs = ((frameStartNs - gifStartNs) / 1_000_000L).coerceAtLeast(0L)
                    val frameTime = (elapsedMs % gifDurationMs).toInt()
                    movie.setTime(frameTime)
                    val canvas = requireNotNull(gifCanvas)
                    canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
                    movie.draw(canvas, 0f, 0f, gifPaint)
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
                    GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, gifFrame)
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
                }

                val pulse = (kotlin.math.sin((frameStartNs - (gifStartNs.takeIf { it != 0L } ?: frameStartNs)) / 1_000_000_000.0 * 0.7).toFloat() + 1f) * 0.5f
                GLES20.glViewport(0, 0, width.get(), height.get())
                GLES20.glClearColor(0.025f, 0.045f, 0.12f, 1f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                GLES20.glUseProgram(program)
                buffer.position(0)
                GLES20.glEnableVertexAttribArray(positionLocation)
                GLES20.glVertexAttribPointer(positionLocation, 2, GLES20.GL_FLOAT, false, 4 * Float.SIZE_BYTES, buffer)
                buffer.position(2)
                GLES20.glEnableVertexAttribArray(uvLocation)
                GLES20.glVertexAttribPointer(uvLocation, 2, GLES20.GL_FLOAT, false, 4 * Float.SIZE_BYTES, buffer)
                GLES20.glUniform4f(colorLocation, 0.15f, 0.55f + pulse * 0.25f, 0.95f, 1f)
                GLES20.glUniform1f(hasTextureLocation, if (textureId != 0 || videoTextureId != 0) 1f else 0f)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
                GLES20.glUniform1i(samplerLocation, 0)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTextureId)
                GLES20.glUniform1i(videoSamplerLocation, 1)
                GLES20.glUniform1f(isVideoLocation, if (isVideo) 1f else 0f)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                val mediaWidth = if (isVideo) mediaPlayer?.videoWidth ?: 0 else imageWidth
                val mediaHeight = if (isVideo) mediaPlayer?.videoHeight ?: 0 else imageHeight
                var cropX = 1f
                var cropY = 1f
                if (mediaWidth > 0 && mediaHeight > 0) {
                    val mediaRatio = mediaWidth.toFloat() / mediaHeight
                    val screenRatio = width.get().toFloat() / height.get()
                    if (isVideo) {
                        if (mediaRatio > screenRatio) cropX = screenRatio / mediaRatio
                        else cropY = mediaRatio / screenRatio
                    } else {
                        // Valores mayores que 1 dejan franjas negras y muestran la imagen entera.
                        if (mediaRatio > screenRatio) cropY = mediaRatio / screenRatio
                        else cropX = screenRatio / mediaRatio
                    }
                }
                GLES20.glUniform2f(cropLocation, cropX, cropY)
                // El relleno borroso cubre toda la pantalla recortandose al centro.
                GLES20.glUniform2f(fillLocation, minOf(1f, 1f / cropY), minOf(1f, 1f / cropX))
                GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, backdropTextureId)
                GLES20.glUniform1i(backdropLocation, 2)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glUniformMatrix4fv(videoMatrixLocation, 1, false, videoMatrix, 0)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glDisableVertexAttribArray(positionLocation)
                GLES20.glDisableVertexAttribArray(uvLocation)

                if (!EGL14.eglSwapBuffers(display, eglSurface)) {
                    val error = EGL14.eglGetError()
                    throw IllegalStateException("eglSwapBuffers failed: 0x${error.toString(16)}")
                }
                val remainingNs = frameIntervalNs - (System.nanoTime() - frameStartNs)
                if (remainingNs > 0L) try {
                    sleep(remainingNs / 1_000_000L, (remainingNs % 1_000_000L).toInt())
                } catch (_: InterruptedException) { }
            }
        } catch (failure: Exception) {
            if (running.get()) Log.e(TAG, "Renderer stopped after an EGL/OpenGL failure", failure)
        } finally {
            try { mediaPlayer?.stop() } catch (_: IllegalStateException) { }
            mediaPlayer?.release()
            videoFileDescriptor?.close()
            videoSurface?.release()
            videoSurfaceTexture?.release()
            bitmap?.recycle()
            gifBitmap?.recycle()
            if (display != EGL14.EGL_NO_DISPLAY) {
                if (initialized) {
                    if (context != EGL14.EGL_NO_CONTEXT && eglSurface != EGL14.EGL_NO_SURFACE &&
                        EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) {
                        if (textureId != 0) GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
                        if (videoTextureId != 0) GLES20.glDeleteTextures(1, intArrayOf(videoTextureId), 0)
                        if (backdropTextureId != 0) GLES20.glDeleteTextures(1, intArrayOf(backdropTextureId), 0)
                        if (program != 0) GLES20.glDeleteProgram(program)
                        if (vertexShader != 0) GLES20.glDeleteShader(vertexShader)
                        if (fragmentShader != 0) GLES20.glDeleteShader(fragmentShader)
                    }
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, eglSurface)
                    if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                }
                EGL14.eglTerminate(display)
            }
            EGL14.eglReleaseThread()
            if (running.get()) try { onUnexpectedStop() } catch (callbackFailure: RuntimeException) {
                Log.e(TAG, "Renderer failure callback failed", callbackFailure)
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
        const val MAX_GIF_DIMENSION = 2048
        const val MIN_GIF_DURATION_MS = 100
        const val MAX_GIF_DURATION_MS = 120_000
        const val DEFAULT_GIF_DURATION_MS = 1_000
        val gifPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        const val VERTEX_SHADER = "attribute vec4 aPosition; attribute vec2 aTexCoord; " +
            "uniform vec2 uCrop; uniform mat4 uVideoMatrix; uniform vec2 uFill; varying vec2 vImageCoord; varying vec2 vVideoCoord; varying vec2 vFillCoord; " +
            "void main(){ gl_Position=aPosition; vec2 c=(aTexCoord-0.5)*uCrop+0.5; vImageCoord=c; vFillCoord=(aTexCoord-0.5)*uFill+0.5; " +
            "vVideoCoord=(uVideoMatrix*vec4(c.x,1.0-c.y,0.0,1.0)).xy; }"
        const val FRAGMENT_SHADER = "#extension GL_OES_EGL_image_external : require\n" +
            "precision mediump float; uniform vec4 uColor; uniform sampler2D uTexture; " +
            "uniform samplerExternalOES uVideoTexture; uniform float uHasTexture; uniform float uIsVideo; " +
            "uniform sampler2D uBackdrop; varying vec2 vImageCoord; varying vec2 vVideoCoord; varying vec2 vFillCoord; " +
            "void main(){ vec2 inside=step(vec2(0.0),vImageCoord)*step(vImageCoord,vec2(1.0)); " +
            "vec4 imageColor=mix(texture2D(uBackdrop,vFillCoord),texture2D(uTexture,vImageCoord),inside.x*inside.y); " +
            "vec4 videoColor=texture2D(uVideoTexture,vVideoCoord); " +
            "vec4 mediaColor=mix(imageColor,videoColor,uIsVideo); gl_FragColor=mix(uColor,mediaColor,uHasTexture); }"
    }
}

package com.nexora.wallpaper

import android.content.Context
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.MediaPlayer
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout

/** Introduccion en video a pantalla completa. Un toque la salta. */
class IntroView(context: Context, private val onFinished: () -> Unit) : FrameLayout(context) {
    private val video = TextureView(context).apply { isOpaque = false }
    private val edgeColor = Color.rgb(10, 10, 32)
    private val topFade = fade(GradientDrawable.Orientation.TOP_BOTTOM)
    private val bottomFade = fade(GradientDrawable.Orientation.BOTTOM_TOP)
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var videoWidth = 720
    private var videoHeight = 1280
    private var prepared = false
    private var paused = false
    private var finished = false

    private val frame = object : Runnable {
        override fun run() {
            if (finished) return
            fit()
            postOnAnimation(this)
        }
    }

    init {
        setBackgroundColor(edgeColor)
        isClickable = true
        contentDescription = "Introducción de NEXORA. Toca para saltar."
        setOnClickListener { dismiss() }
        addView(video, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        val height = (48 * resources.displayMetrics.density).toInt()
        addView(topFade, LayoutParams(LayoutParams.MATCH_PARENT, height, Gravity.TOP))
        addView(bottomFade, LayoutParams(LayoutParams.MATCH_PARENT, height, Gravity.TOP))
        video.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) = open(texture)
            override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = fit()
            override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                release()
                return true
            }
            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
        }
    }

    private fun fade(orientation: GradientDrawable.Orientation) = View(context).apply {
        background = GradientDrawable(orientation, intArrayOf(edgeColor, edgeColor and 0x00FFFFFF))
        visibility = View.INVISIBLE
    }

    private fun open(texture: SurfaceTexture) {
        if (finished) return
        val output = Surface(texture).also { surface = it }
        val media = MediaPlayer()
        player = media
        try {
            resources.openRawResourceFd(R.raw.intro).use {
                media.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            media.setSurface(output)
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) media.setVolume(0f, 0f)
            media.setOnPreparedListener {
                prepared = true
                videoWidth = it.videoWidth.coerceAtLeast(1)
                videoHeight = it.videoHeight.coerceAtLeast(1)
                fit()
                if (!paused) it.start()
                postOnAnimation(frame)
            }
            media.setOnCompletionListener { dismiss() }
            media.setOnErrorListener { _, _, _ -> dismiss(); true }
            media.prepareAsync()
        } catch (error: Exception) {
            dismiss()
        }
    }

    /**
     * Mientras se ve el nombre no se recorta mas de lo que dejan las letras;
     * despues el video se acerca suavemente hasta cubrir toda la pantalla.
     */
    private fun fit() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || !prepared) return
        val cover = maxOf(w / videoWidth, h / videoHeight)
        val whole = minOf(cover, w / (videoWidth * TITLE_WIDTH))
        val position = player?.currentPosition ?: 0
        val p = ((position - ZOOM_FROM) / (ZOOM_TO - ZOOM_FROM).toFloat()).coerceIn(0f, 1f)
        val scale = whole + (cover - whole) * p * p * (3f - 2f * p)
        val shownWidth = videoWidth * scale
        val shownHeight = videoHeight * scale
        video.setTransform(Matrix().apply { setScale(shownWidth / w, shownHeight / h, w / 2f, h / 2f) })

        val margin = (h - shownHeight) / 2f
        val visibility = if (margin > 1f) View.VISIBLE else View.INVISIBLE
        topFade.visibility = visibility
        bottomFade.visibility = visibility
        topFade.translationY = margin
        bottomFade.translationY = h - margin - bottomFade.height
    }

    fun pause() {
        paused = true
        if (prepared) player?.pause()
    }

    fun resume() {
        if (!paused) return
        paused = false
        if (prepared && !finished) player?.start()
    }

    private fun release() {
        prepared = false
        player?.release()
        player = null
        surface?.release()
        surface = null
    }

    override fun onDetachedFromWindow() {
        finished = true
        removeCallbacks(frame)
        release()
        super.onDetachedFromWindow()
    }

    private fun dismiss() {
        if (finished) return
        finished = true
        release()
        post(onFinished)
    }

    private companion object {
        /** Parte del ancho del video que ocupa el nombre con su brillo. */
        const val TITLE_WIDTH = 0.86f
        const val ZOOM_FROM = 5800
        const val ZOOM_TO = 7000
    }
}

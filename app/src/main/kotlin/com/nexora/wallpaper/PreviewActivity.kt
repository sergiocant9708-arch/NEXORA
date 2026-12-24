package com.nexora.wallpaper

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.nexora.core.EngineConfig
import com.nexora.wallpaper.library.MediaLibrary
import com.nexora.wallpaper.render.EffectLayer
import com.nexora.wallpaper.render.NexoraGlRenderer
import com.nexora.wallpaper.wallpaper.NexoraWallpaperService

/** Muestra un fondo a pantalla completa antes de aplicarlo. */
class PreviewActivity : Activity() {
    private var renderer: NexoraGlRenderer? = null
    private lateinit var library: MediaLibrary
    private var itemUri: String? = null
    private var player: MediaPlayer? = null
    private var videoSurface: Surface? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        library = MediaLibrary(this)
        itemUri = intent.getStringExtra(EXTRA_URI)
        val item = library.items().firstOrNull { it.uri == itemUri }
        if (item == null) {
            finish()
            return
        }

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val full = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        if (item.mimeType.startsWith("video/")) {
            root.addView(videoView(library.isVideoMuted(item.uri)), full)
        } else {
            val effects = library.effects(item.uri)
            val view = if (effects.isEmpty()) imageView(Uri.parse(item.uri))
                else animatedView(item.uri, item.mimeType, effects)
            root.addView(view, full)
        }

        val buttons = LinearLayout(this).apply { setPadding(dp(20), dp(12), dp(20), dp(36)) }
        buttons.addView(button("Volver", Color.argb(200, 23, 29, 42), Color.WHITE) { finish() },
            LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(10) })
        buttons.addView(button("Aplicar fondo", Color.rgb(105, 231, 207), Color.rgb(8, 29, 28)) { applyWallpaper() },
            LinearLayout.LayoutParams(0, dp(52), 2f))
        root.addView(buttons, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM
        ))
        setContentView(root)
        // Sin barras del sistema, para ver el fondo tal como cubrira la pantalla.
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }

    /** El mismo motor del fondo de pantalla, para ver el movimiento antes de aplicarlo. */
    private fun animatedView(uri: String, mimeType: String, effects: List<EffectLayer>): View = SurfaceView(this).apply {
        holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) = Unit

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                renderer?.let { it.setSize(width, height); return }
                renderer = NexoraGlRenderer(
                    surface = holder.surface,
                    targetFps = EngineConfig().targetFramesPerSecond,
                    initialWidth = width,
                    initialHeight = height,
                    contentResolver = this@PreviewActivity.contentResolver,
                    imageUri = uri,
                    imageMimeType = mimeType,
                    muteVideoAudio = true,
                    focusX = library.focusX(uri),
                    effects = effects,
                    motion = library.motion(uri),
                    onUnexpectedStop = {}
                ).apply { setVisible(true); start() }
            }

            // El hilo debe terminar antes de que Android destruya la superficie.
            override fun surfaceDestroyed(holder: SurfaceHolder) = stopRenderer()
        })
    }

    private fun stopRenderer() {
        val current = renderer ?: return
        renderer = null
        current.requestStop()
        try { current.join() } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
    }

    private fun videoView(muted: Boolean): View = TextureView(this).apply {
        val view = this
        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                try {
                    val surface = Surface(texture)
                    videoSurface = surface
                    player = MediaPlayer().apply {
                        setDataSource(this@PreviewActivity, Uri.parse(itemUri))
                        setSurface(surface)
                        isLooping = true
                        if (muted) setVolume(0f, 0f)
                        setOnVideoSizeChangedListener { _, videoWidth, videoHeight ->
                            centerCrop(view, videoWidth, videoHeight)
                        }
                        setOnPreparedListener { it.start() }
                        prepareAsync()
                    }
                } catch (_: Exception) {
                    Toast.makeText(this@PreviewActivity, "No se pudo reproducir el video.", Toast.LENGTH_LONG).show()
                }
            }

            override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
                player?.let { centerCrop(view, it.videoWidth, it.videoHeight) }
            }

            override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                releasePlayer()
                return true
            }

            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
        }
    }

    /** TextureView estira el video; se escala para llenar la pantalla sin deformarlo. */
    private fun centerCrop(view: TextureView, videoWidth: Int, videoHeight: Int) {
        if (videoWidth <= 0 || videoHeight <= 0 || view.width <= 0 || view.height <= 0) return
        val videoRatio = videoWidth.toFloat() / videoHeight
        val viewRatio = view.width.toFloat() / view.height
        val matrix = Matrix()
        matrix.setScale(
            maxOf(1f, videoRatio / viewRatio), maxOf(1f, viewRatio / videoRatio),
            view.width / 2f, view.height / 2f
        )
        view.setTransform(matrix)
    }

    private fun imageView(uri: Uri): ImageView = ImageView(this).apply {
        scaleType = ImageView.ScaleType.MATRIX
        val focus = library.focusX(uri.toString())
        addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fillScreen(this, focus) }
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
                    val largest = maxOf(info.size.width, info.size.height)
                    if (largest > 2400) decoder.setTargetSampleSize((largest + 2399) / 2400)
                }
                setImageDrawable(drawable)
                (drawable as? AnimatedImageDrawable)?.start()
            } else {
                setImageURI(uri)
            }
        } catch (_: Exception) {
            Toast.makeText(this@PreviewActivity, "No se pudo abrir la imagen.", Toast.LENGTH_LONG).show()
        }
    }

    /** Escala la imagen hasta cubrir la vista y la desplaza hacia su protagonista. */
    private fun fillScreen(view: ImageView, focus: Float) {
        val image = view.drawable ?: return
        val width = image.intrinsicWidth.toFloat()
        val height = image.intrinsicHeight.toFloat()
        if (width <= 0f || height <= 0f || view.width <= 0 || view.height <= 0) return
        val scale = maxOf(view.width / width, view.height / height)
        val left = (view.width / 2f - focus * width * scale).coerceIn(view.width - width * scale, 0f)
        view.imageMatrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(left, (view.height - height * scale) / 2f)
        }
    }

    private fun applyWallpaper() {
        try {
            val uri = itemUri ?: return
            library.select(uri)
            // Si NEXORA ya es el fondo activo, el servicio se recarga solo.
            if (WallpaperManager.getInstance(this).wallpaperInfo?.packageName == packageName) {
                Toast.makeText(this, "Fondo aplicado.", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                    putExtra(
                        WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                        ComponentName(this@PreviewActivity, NexoraWallpaperService::class.java)
                    )
                })
            }
            finish()
        } catch (failure: Exception) {
            Toast.makeText(this, failure.message ?: "No se pudo aplicar el fondo.", Toast.LENGTH_LONG).show()
        }
    }

    private fun button(value: String, color: Int, foreground: Int, click: () -> Unit) = TextView(this).apply {
        text = value
        textSize = 15f
        gravity = Gravity.CENTER
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setTextColor(foreground)
        background = GradientDrawable().apply { setColor(color); cornerRadius = dp(16).toFloat() }
        setOnClickListener { click() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun releasePlayer() {
        player?.release()
        player = null
        videoSurface?.release()
        videoSurface = null
    }

    override fun onStop() {
        player?.takeIf { it.isPlaying }?.pause()
        super.onStop()
    }

    override fun onRestart() {
        super.onRestart()
        player?.start()
    }

    override fun onDestroy() {
        releasePlayer()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URI = "uri"
    }
}

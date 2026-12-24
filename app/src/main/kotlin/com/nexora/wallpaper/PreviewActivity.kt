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
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.animation.Animation
import android.view.animation.ScaleAnimation
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.nexora.wallpaper.library.MediaLibrary
import com.nexora.wallpaper.library.OfflineWallpaper
import com.nexora.wallpaper.library.OfflineWallpaperCatalog
import com.nexora.wallpaper.wallpaper.NexoraWallpaperService

/** Muestra un fondo a pantalla completa antes de aplicarlo. */
class PreviewActivity : Activity() {
    private lateinit var library: MediaLibrary
    private var bundled: OfflineWallpaper? = null
    private var itemUri: String? = null
    private var player: MediaPlayer? = null
    private var videoSurface: Surface? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        library = MediaLibrary(this)
        val bundledId = intent.getStringExtra(EXTRA_BUNDLED_ID)
        bundled = OfflineWallpaperCatalog(this).categories().flatMap { it.items }.firstOrNull { it.id == bundledId }
        itemUri = intent.getStringExtra(EXTRA_URI)
        val item = library.items().firstOrNull { it.uri == itemUri }
        if (bundled == null && item == null) {
            finish()
            return
        }

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val full = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        if (bundled != null || item?.mimeType?.startsWith("video/") == true) {
            root.addView(videoView(item?.uri?.let(library::isVideoMuted) == true), full)
        } else if (item != null) {
            root.addView(imageView(Uri.parse(item.uri), item.mimeType), full)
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
    }

    private fun videoView(muted: Boolean): View = TextureView(this).apply {
        val view = this
        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                try {
                    val surface = Surface(texture)
                    videoSurface = surface
                    player = MediaPlayer().apply {
                        val asset = bundled?.assetPath
                        if (asset != null) {
                            assets.openFd(asset).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                        } else {
                            setDataSource(this@PreviewActivity, Uri.parse(itemUri))
                        }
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

    private fun imageView(uri: Uri, mimeType: String): ImageView = ImageView(this).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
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
            if (mimeType != "image/gif" && library.hasMotion(uri.toString())) {
                startAnimation(ScaleAnimation(
                    1f, 1.18f, 1f, 1.18f,
                    Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f
                ).apply {
                    duration = 12_000
                    repeatCount = Animation.INFINITE
                    repeatMode = Animation.REVERSE
                })
            }
        } catch (_: Exception) {
            Toast.makeText(this@PreviewActivity, "No se pudo abrir la imagen.", Toast.LENGTH_LONG).show()
        }
    }

    private fun applyWallpaper() {
        try {
            val uri = bundled?.let { library.addBundled(it).uri } ?: itemUri ?: return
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
        const val EXTRA_BUNDLED_ID = "bundled_id"
        const val EXTRA_URI = "uri"
    }
}

package com.nexora.wallpaper.wallpaper

import com.nexora.wallpaper.library.MediaLibrary
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import com.nexora.core.EngineConfig
import com.nexora.wallpaper.render.NexoraGlRenderer

/** Android owns the surface lifecycle; EGL/GLES work runs on a dedicated thread. */
class NexoraWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = NexoraEngine()

    private inner class NexoraEngine : Engine() {
        private val mainHandler = Handler(Looper.getMainLooper())
        private var renderer: NexoraGlRenderer? = null
        private var surfaceAvailable = false
        private var isVisibleToUser = false
        private var surfaceWidth = 1
        private var surfaceHeight = 1
        private var restartAttempts = 0

        // SharedPreferences guarda referencias debiles: el listener debe vivir en un campo.
        private val selectionListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (MediaLibrary.affectsWallpaper(key) && surfaceAvailable) {
                stopRenderer()
                restartAttempts = 0
                startRenderer(surfaceHolder)
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            MediaLibrary(this@NexoraWallpaperService).observe(selectionListener)
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            surfaceAvailable = true
            restartAttempts = 0
            surfaceWidth = holder.surfaceFrame.width().coerceAtLeast(1)
            surfaceHeight = holder.surfaceFrame.height().coerceAtLeast(1)
            startRenderer(holder)
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceWidth = width.coerceAtLeast(1)
            surfaceHeight = height.coerceAtLeast(1)
            val current = renderer
            if (current?.isAlive == true) {
                current.setSize(surfaceWidth, surfaceHeight)
            } else {
                renderer = null
                if (surfaceAvailable) startRenderer(holder)
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            isVisibleToUser = visible
            val current = renderer
            if (current?.isAlive == true) {
                current.setVisible(visible)
            } else {
                renderer = null
                if (visible && surfaceAvailable) {
                    restartAttempts = 0
                    startRenderer(surfaceHolder)
                }
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            surfaceAvailable = false
            stopRenderer()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            MediaLibrary(this@NexoraWallpaperService).stopObserving(selectionListener)
            surfaceAvailable = false
            stopRenderer()
            super.onDestroy()
        }

        private fun startRenderer(holder: SurfaceHolder) {
            if (!surfaceAvailable || !holder.surface.isValid) return
            if (renderer?.isAlive == true) return
            renderer = null

            val mediaLibrary = MediaLibrary(this@NexoraWallpaperService)
            val selectedUri = mediaLibrary.selectedUri()
            val selectedMimeType = mediaLibrary.selectedItem()?.mimeType ?: selectedUri?.let { uri ->
                contentResolver.getType(android.net.Uri.parse(uri))
            }
            val muteSelectedVideo = selectedUri?.let(mediaLibrary::isVideoMuted) == true

            lateinit var candidate: NexoraGlRenderer
            candidate = NexoraGlRenderer(
                surface = holder.surface,
                targetFps = EngineConfig().targetFramesPerSecond,
                contentResolver = this@NexoraWallpaperService.contentResolver,
                // Keep the original persisted URI as the source of truth for backward compatibility.
                imageUri = selectedUri,
                imageMimeType = selectedMimeType,
                muteVideoAudio = muteSelectedVideo,
                effects = selectedUri?.let(mediaLibrary::effects).orEmpty(),
                motion = selectedUri?.let(mediaLibrary::motion),
                focusX = selectedUri?.let(mediaLibrary::focusX) ?: 0.5f,
                initialWidth = surfaceWidth,
                initialHeight = surfaceHeight,
                onUnexpectedStop = { scheduleRendererRestart(candidate) }
            )
            renderer = candidate
            candidate.setVisible(isVisibleToUser)
            try {
                candidate.start()
            } catch (failure: RuntimeException) {
                renderer = null
                Log.e(TAG, "Unable to start rendering thread", failure)
            }
        }

        private fun scheduleRendererRestart(failedRenderer: NexoraGlRenderer) {
            mainHandler.post {
                if (renderer !== failedRenderer || !surfaceAvailable || !isVisibleToUser) return@post
                renderer = null
                if (restartAttempts >= MAX_RESTART_ATTEMPTS) {
                    Log.e(TAG, "Renderer restart limit reached; waiting for next lifecycle event")
                    return@post
                }
                restartAttempts += 1
                val delayMs = RESTART_BASE_DELAY_MS * restartAttempts
                mainHandler.postDelayed({
                    if (renderer == null && surfaceAvailable && isVisibleToUser) {
                        startRenderer(surfaceHolder)
                    }
                }, delayMs)
            }
        }

        /**
         * A destroyed Surface must not be used by the GL thread. Join fully before returning
         * from onSurfaceDestroyed; preserve interruption only after the worker has terminated.
         */
        private fun stopRenderer() {
            val current = renderer ?: return
            renderer = null
            current.requestStop()
            var interrupted = false
            while (current.isAlive) {
                try {
                    current.join()
                } catch (_: InterruptedException) {
                    interrupted = true
                    current.requestStop()
                }
            }
            if (interrupted) Thread.currentThread().interrupt()
        }
    }

    private companion object {
        const val TAG = "NEXORA-Wallpaper"
        const val MAX_RESTART_ATTEMPTS = 3
        const val RESTART_BASE_DELAY_MS = 500L
    }
}

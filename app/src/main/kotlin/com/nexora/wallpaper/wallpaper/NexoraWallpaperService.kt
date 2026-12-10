package com.nexora.wallpaper.wallpaper

import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import com.nexora.wallpaper.render.NexoraGlRenderer

/** Android owns the surface lifecycle; EGL/GLES work runs on a dedicated thread. */
class NexoraWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = NexoraEngine()

    private inner class NexoraEngine : Engine() {
        private var renderer: NexoraGlRenderer? = null
        private var surfaceAvailable = false
        private var isVisibleToUser = false

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            surfaceAvailable = true
            startRenderer(holder)
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            if (renderer == null) startRenderer(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            isVisibleToUser = visible
            renderer?.setVisible(visible)
            if (visible && surfaceAvailable && renderer == null) startRenderer(surfaceHolder)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            surfaceAvailable = false
            stopRenderer()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            surfaceAvailable = false
            stopRenderer()
            super.onDestroy()
        }

        private fun startRenderer(holder: SurfaceHolder) {
            if (!surfaceAvailable || renderer?.isAlive == true) return
            val surface = holder.surface
            if (!surface.isValid) return
            renderer = NexoraGlRenderer(surface, targetFps = 30).also {
                it.setVisible(isVisibleToUser)
                it.start()
            }
        }

        private fun stopRenderer() {
            val current = renderer ?: return
            renderer = null
            current.requestStop()
            if (Thread.currentThread() !== current) {
                try { current.join(1_000L) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
            }
        }
    }
}
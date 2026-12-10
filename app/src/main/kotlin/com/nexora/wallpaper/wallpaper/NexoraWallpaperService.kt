package com.nexora.wallpaper.wallpaper

import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

/**
 * Android live-wallpaper integration point.
 * A dedicated renderer and lifecycle/thread management are implemented in the next milestone.
 */
class NexoraWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = NexoraEngine()

    private inner class NexoraEngine : Engine() {
        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            // Visibility-aware renderer lifecycle will be connected in milestone 0.2.
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            // Forward surface dimensions to the renderer in milestone 0.2.
        }

        override fun onDestroy() {
            // Release renderer resources here once the renderer is installed.
            super.onDestroy()
        }
    }
}

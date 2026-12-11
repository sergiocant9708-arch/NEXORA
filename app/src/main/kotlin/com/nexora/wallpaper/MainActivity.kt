package com.nexora.wallpaper

import android.app.Activity
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.nexora.wallpaper.library.MediaItem
import com.nexora.wallpaper.library.MediaLibrary
import com.nexora.wallpaper.wallpaper.NexoraWallpaperService

/** Main entry point for the wallpaper preview and the first local media-library workflow. */
class MainActivity : Activity() {
    private lateinit var library: MediaLibrary
    private lateinit var libraryContent: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        library = MediaLibrary(this)

        val title = TextView(this).apply {
            text = "NEXORA"
            textSize = 28f
            gravity = Gravity.CENTER
        }
        val description = TextView(this).apply {
            text = "Your screen. Your universe. Your rules.\n\nLocal library — images and animated GIFs"
            textSize = 16f
            gravity = Gravity.CENTER
        }
        val importImage = Button(this).apply {
            text = "Import image"
            setOnClickListener { openImagePicker() }
        }
        val importGif = Button(this).apply {
            text = "Import animated GIF"
            setOnClickListener { openMediaPicker("image/gif", REQUEST_GIF) }
        }
        val openPreview = Button(this).apply {
            text = "Preview live wallpaper"
            setOnClickListener { openWallpaperPreview() }
        }
        libraryContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(32, 32, 32, 32)
            addView(title, matchWrap())
            addView(description, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 16 })
            addView(importImage, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 20 })
            addView(importGif, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8 })
            addView(openPreview, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8 })
            addView(TextView(this@MainActivity).apply {
                text = "MY LIBRARY"
                textSize = 14f
                setPadding(0, 24, 0, 8)
            }, matchWrap())
            addView(libraryContent, matchWrap())
        }
        setContentView(content)
        renderLibrary()
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun openImagePicker() = openMediaPicker("image/*", REQUEST_IMAGE)

    private fun openMediaPicker(mimeType: String, requestCode: Int) {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeType
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try {
            startActivityForResult(picker, requestCode)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No document picker is available on this device.", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Uses the platform document picker result contract for broad Android compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if ((requestCode != REQUEST_IMAGE && requestCode != REQUEST_GIF) || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        val grantedFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        if (data.flags and grantedFlags == 0) {
            Toast.makeText(this, "The selected image did not grant read access.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            contentResolver.takePersistableUriPermission(uri, grantedFlags)
            library.add(uri)
            Toast.makeText(this, "Image added to your NEXORA library.", Toast.LENGTH_SHORT).show()
        } catch (failure: Exception) {
            Toast.makeText(this, failure.message ?: "Could not import this image.", Toast.LENGTH_LONG).show()
        }
        renderLibrary()
    }

    private fun renderLibrary() {
        libraryContent.removeAllViews()
        val items = library.items()
        if (items.isEmpty()) {
            libraryContent.addView(TextView(this).apply {
                text = "No images imported yet."
                textSize = 14f
            })
            return
        }
        items.forEach { item -> libraryContent.addView(createItemRow(item), matchWrap()) }
    }

    private fun createItemRow(item: MediaItem): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val name = TextView(this@MainActivity).apply {
            text = if (library.selectedUri() == item.uri) "✓ ${item.name}" else item.name
            textSize = 14f
            maxLines = 2
        }
        addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(Button(this@MainActivity).apply {
            text = "Use"
            setOnClickListener {
                try {
                    library.select(item.uri)
                    Toast.makeText(this@MainActivity, "Wallpaper selected. Open preview to apply it.", Toast.LENGTH_LONG).show()
                    renderLibrary()
                } catch (failure: Exception) {
                    Toast.makeText(this@MainActivity, failure.message ?: "Could not select image.", Toast.LENGTH_LONG).show()
                }
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(Button(this@MainActivity).apply {
            text = "Remove"
            setOnClickListener {
                library.remove(item.uri)
                renderLibrary()
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun openWallpaperPreview() {
        val wallpaper = ComponentName(this, NexoraWallpaperService::class.java)
        val previewIntent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, wallpaper)
        }
        try {
            startActivity(previewIntent)
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "This device does not provide a live-wallpaper picker.", Toast.LENGTH_LONG).show()
            }
        }
    }

    companion object {
        private const val REQUEST_IMAGE = 4101
        private const val REQUEST_GIF = 4102
    }
}

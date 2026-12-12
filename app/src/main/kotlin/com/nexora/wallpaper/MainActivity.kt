package com.nexora.wallpaper

import android.app.Activity
import android.app.WallpaperManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.nexora.wallpaper.library.MediaItem
import com.nexora.wallpaper.library.MediaLibrary
import com.nexora.wallpaper.wallpaper.NexoraWallpaperService

class MainActivity : Activity() {
    private lateinit var library: MediaLibrary
    private lateinit var libraryContent: LinearLayout
    private lateinit var categoryBar: LinearLayout
    private var selectedCategory = "Todo"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        library = MediaLibrary(this)
        val title = TextView(this).apply { text = "NEXORA"; textSize = 28f; gravity = Gravity.CENTER }
        val description = TextView(this).apply {
            text = "Fondos animados para tu pantalla\n\nFotos, GIF y videos desde tu galería"
            textSize = 16f; gravity = Gravity.CENTER
        }
        val gallery = Button(this).apply {
            text = "Elegir fotos o videos de la galería"
            setOnClickListener { openGalleryPicker() }
        }
        val video = Button(this).apply {
            text = "Importar video"
            setOnClickListener { openMediaPicker("video/*", REQUEST_VIDEO) }
        }
        val gif = Button(this).apply {
            text = "Importar GIF animado"
            setOnClickListener { openMediaPicker("image/gif", REQUEST_GIF) }
        }
        val preview = Button(this).apply {
            text = "Vista previa del fondo animado"
            setOnClickListener { openWallpaperPreview() }
        }
        libraryContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.TOP; setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.rgb(18, 20, 24))
            addView(title, matchWrap())
            addView(description, matchWrap().apply { topMargin = 16 })
            addView(gallery, matchWrap().apply { topMargin = 20 })
            addView(video, matchWrap().apply { topMargin = 8 })
            addView(gif, matchWrap().apply { topMargin = 8 })
            addView(preview, matchWrap().apply { topMargin = 8 })
            addView(TextView(this@MainActivity).apply {
                text = "MI BIBLIOTECA"; textSize = 14f; setTextColor(Color.LTGRAY); setPadding(0, 24, 0, 8)
            }, matchWrap())
            categoryBar = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            addView(categoryBar, matchWrap().apply { bottomMargin = 12 })
            addView(libraryContent, matchWrap())
        }
        setContentView(content)
        renderLibrary()
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun openGalleryPicker() {
        val picker = Intent(MediaStore.ACTION_PICK_IMAGES).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
        }
        try {
            startActivityForResult(picker, REQUEST_GALLERY)
        } catch (_: Exception) {
            openMediaPicker("*/*", REQUEST_GALLERY, arrayOf("image/*", "video/*"))
        }
    }

    private fun openMediaPicker(type: String, request: Int, accepted: Array<String>? = null) {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); this.type = type
            if (accepted != null) putExtra(Intent.EXTRA_MIME_TYPES, accepted)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try { startActivityForResult(picker, request) }
        catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No hay selector multimedia disponible.", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Uses platform picker result for Android compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode !in setOf(REQUEST_GALLERY, REQUEST_VIDEO, REQUEST_GIF) || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        try {
            if (requestCode != REQUEST_GALLERY && data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0) {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val item = library.add(uri)
            Toast.makeText(this, "Añadido: " + item.name, Toast.LENGTH_SHORT).show()
        } catch (failure: Exception) {
            Toast.makeText(this, failure.message ?: "No se pudo importar el archivo.", Toast.LENGTH_LONG).show()
        }
        renderLibrary()
    }

    private fun renderLibrary() {
        val all = library.items()
        val categories = listOf("Todo", "Fotos", "GIF", "Videos")
        categoryBar.removeAllViews()
        categories.forEach { category ->
            val count = when (category) {
                "Todo" -> all.size
                "Fotos" -> all.count { !it.mimeType.startsWith("video/") && it.mimeType != "image/gif" }
                "GIF" -> all.count { it.mimeType == "image/gif" }
                else -> all.count { it.mimeType.startsWith("video/") }
            }
            val tab = TextView(this).apply {
                text = "$category  $count"
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(12, 12, 12, 12)
                setTextColor(if (selectedCategory == category) Color.rgb(15, 30, 30) else Color.LTGRAY)
                background = GradientDrawable().apply {
                    setColor(if (selectedCategory == category) Color.rgb(112, 211, 199) else Color.rgb(48, 54, 62))
                    cornerRadius = 28f
                }
                setOnClickListener { selectedCategory = category; renderLibrary() }
            }
            categoryBar.addView(tab, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (category != "Todo") marginStart = 6
            })
        }
        val visible = when (selectedCategory) {
            "Fotos" -> all.filter { !it.mimeType.startsWith("video/") && it.mimeType != "image/gif" }
            "GIF" -> all.filter { it.mimeType == "image/gif" }
            "Videos" -> all.filter { it.mimeType.startsWith("video/") }
            else -> all
        }
        libraryContent.removeAllViews()
        if (visible.isEmpty()) {
            libraryContent.addView(TextView(this).apply {
                text = if (all.isEmpty()) "Tu biblioteca está vacía. Añade fotos, GIF o videos." else "No hay archivos en esta categoría."
                textSize = 14f
                setTextColor(Color.LTGRAY)
                setPadding(16, 24, 16, 24)
                background = GradientDrawable().apply { setColor(Color.rgb(39, 44, 52)); cornerRadius = 20f }
            })
        } else visible.forEach { libraryContent.addView(createItemRow(it), matchWrap()) }
    }

    private fun createItemRow(item: MediaItem): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(16, 14, 16, 14)
        background = GradientDrawable().apply { setColor(Color.rgb(39, 44, 52)); cornerRadius = 22f }

        val actions = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val name = TextView(this@MainActivity).apply {
            val prefix = if (library.selectedUri() == item.uri) "✓ " else ""
            val kind = if (item.mimeType.startsWith("video/")) "▶ " else if (item.mimeType == "image/gif") "GIF " else "▧ "
            text = prefix + kind + item.name
            textSize = 14f
            setTextColor(Color.WHITE)
            maxLines = 2
        }
        actions.addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(Button(this@MainActivity).apply {
            text = "Usar"
            setOnClickListener {
                try { library.select(item.uri); renderLibrary() }
                catch (failure: Exception) { Toast.makeText(this@MainActivity, failure.message ?: "Error", Toast.LENGTH_LONG).show() }
            }
        })
        actions.addView(Button(this@MainActivity).apply {
            text = "Quitar"
            setOnClickListener { library.remove(item.uri); renderLibrary() }
        })
        addView(actions, matchWrap())

        if (item.mimeType.startsWith("video/")) {
            addView(Switch(this@MainActivity).apply {
                text = "Silenciar audio del video"
                setTextColor(Color.LTGRAY)
                isChecked = library.isVideoMuted(item.uri)
                setOnCheckedChangeListener { _, muted ->
                    try {
                        library.setVideoMuted(item.uri, muted)
                        Toast.makeText(
                            this@MainActivity,
                            if (muted) "Video silenciado" else "Audio del video activado",
                            Toast.LENGTH_SHORT
                        ).show()
                    } catch (failure: Exception) {
                        isChecked = !muted
                        Toast.makeText(this@MainActivity, failure.message ?: "No se pudo guardar la opción", Toast.LENGTH_LONG).show()
                    }
                }
            }, matchWrap())
        }
    }

    private fun openWallpaperPreview() {
        val component = ComponentName(this, NexoraWallpaperService::class.java)
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
        }
        try { startActivity(intent) }
        catch (_: ActivityNotFoundException) {
            try { startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) }
            catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "Este dispositivo no ofrece selector de fondos animados.", Toast.LENGTH_LONG).show()
            }
        }
    }

    companion object {
        private const val REQUEST_GALLERY = 4101
        private const val REQUEST_GIF = 4102
        private const val REQUEST_VIDEO = 4103
    }
}

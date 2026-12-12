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
        val title = TextView(this).apply { text = "NEXORA"; textSize = 30f; letterSpacing = .14f; gravity = Gravity.CENTER; setTextColor(Color.WHITE) }
        val description = TextView(this).apply {
            text = "Dale vida a tu pantalla\nTus fotos, GIF y videos como fondos animados."
            textSize = 15f; gravity = Gravity.CENTER; setTextColor(Color.LTGRAY)
        }
        val gallery = Button(this).apply {
            text = "＋  Elegir desde la galería"
            setOnClickListener { openGalleryPicker() }
        }
        val video = Button(this).apply {
            text = "＋  Importar video"
            setOnClickListener { openMediaPicker("video/*", REQUEST_VIDEO) }
        }
        val gif = Button(this).apply {
            text = "＋  Importar GIF"
            setOnClickListener { openMediaPicker("image/gif", REQUEST_GIF) }
        }
        val preview = Button(this).apply {
            text = "▶  Vista previa y aplicar fondo"
            setOnClickListener { openWallpaperPreview() }
        }
        libraryContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.TOP; setPadding(24, 24, 24, 28)
            setBackgroundColor(Color.rgb(15, 18, 23))
            addView(title, matchWrap())
            addView(description, matchWrap().apply { topMargin = 16 })
            addView(gallery, matchWrap().apply { topMargin = 20 })
            addView(video, matchWrap().apply { topMargin = 8 })
            addView(gif, matchWrap().apply { topMargin = 8 })
            addView(preview, matchWrap().apply { topMargin = 8 })
            addView(TextView(this@MainActivity).apply {
                text = "MI BIBLIOTECA"; textSize = 21f; setTextColor(Color.WHITE); setPadding(0, 28, 0, 12)
            }, matchWrap())
            categoryBar = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            addView(categoryBar, matchWrap().apply { bottomMargin = 12 })
            addView(libraryContent, matchWrap())
        }
        window.statusBarColor = Color.rgb(15, 18, 23)
        window.navigationBarColor = Color.rgb(15, 18, 23)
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
                setPadding(16, 10, 16, 10)
                setTextColor(if (selectedCategory == category) Color.rgb(12, 31, 30) else Color.rgb(158, 170, 183))
                background = GradientDrawable().apply {
                    setColor(if (selectedCategory == category) Color.rgb(105, 220, 202) else Color.rgb(27, 32, 40))
                    cornerRadius = 40f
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
                setPadding(20, 28, 20, 28)
                background = GradientDrawable().apply { setColor(Color.rgb(27, 32, 40)); cornerRadius = 24f }
            })
        } else visible.forEach { libraryContent.addView(createItemRow(it), matchWrap()) }
    }

    private fun createItemRow(item: MediaItem): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(16, 16, 16, 16)
        background = GradientDrawable().apply { setColor(Color.rgb(27, 32, 40)); cornerRadius = 24f }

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
                text = "Silenciar audio"
                setTextColor(Color.rgb(158, 170, 183))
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

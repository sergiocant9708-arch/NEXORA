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
    /** Posicion horizontal de cada fila, para no perderla al redibujar. */
    private val rowScroll = HashMap<String, Int>()
    private val thumbnails = HashMap<String, android.graphics.Bitmap>()

    private val bg = Color.rgb(10, 13, 20)
    private val panel = Color.rgb(23, 29, 42)
    private val accent = Color.rgb(105, 231, 207)
    private val muted = Color.rgb(158, 171, 190)
    private lateinit var selectedPreview: android.widget.ImageView
    private lateinit var countSummary: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        library = MediaLibrary(this)
        library.removeBundled()
        library.importDefaults()
        // Solo al abrir la app, no al rotar ni al volver a ella.
        if (savedInstanceState == null) {
            setContentView(IntroView(this) {
                if (isDestroyed) return@IntroView
                setFullScreen(false)
                buildUi()
            })
            setFullScreen(true)
        } else buildUi()
    }

    @Suppress("DEPRECATION")
    private fun setFullScreen(enabled: Boolean) {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val controller = window.decorView.windowInsetsController ?: return
            val bars = android.view.WindowInsets.Type.systemBars()
            if (enabled) controller.hide(bars) else controller.show(bars)
        } else {
            window.decorView.systemUiVisibility = if (enabled) {
                android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            } else 0
        }
    }

    private fun buildUi() {
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg) }
        val scroll = android.widget.ScrollView(this).apply { clipToPadding = false; setPadding(0, 0, 0, dp(20)) }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(24))
        }
        val brand = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        brand.addView(label("NEXORA", 27f, Color.WHITE, true), LinearLayout.LayoutParams(0, dp(42), 1f))
        brand.addView(label("LIVE WALLPAPER", 10f, accent, true))
        page.addView(brand, matchWrap())
        page.addView(label("Tu pantalla,\ntu estilo.", 31f, Color.WHITE, true).apply {
            setPadding(0, dp(22), 0, dp(5))
        }, matchWrap())
        page.addView(label("Tus fotos, GIF y videos como fondos animados.", 14f, muted).apply {
            setPadding(0, 0, 0, dp(18))
        }, matchWrap())

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(panel, 24)
        }
        hero.addView(label("FONDO ACTUAL   •   LIVE", 10f, accent, true), matchWrap())
        selectedPreview = android.widget.ImageView(this).apply {
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            background = rounded(Color.rgb(12, 17, 27), 16)
        }
        val heroFrame = android.widget.FrameLayout(this).apply {
            background = rounded(Color.rgb(12, 17, 27), 16)
            clipToOutline = true
        }
        heroFrame.addView(selectedPreview, android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        hero.addView(heroFrame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)).apply {
            topMargin = dp(12)
        })
        hero.addView(action("Vista previa y aplicar", accent, Color.rgb(8, 29, 28)) {
            openWallpaperPreview()
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)))
        page.addView(hero, matchWrap())

        page.addView(section("AÑADIR CONTENIDO", "Importa tus archivos"), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(25); bottomMargin = dp(12) })
        val imports = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        imports.addView(importTile("▧", "Fotos") { openGalleryPicker() },
            LinearLayout.LayoutParams(0, dp(100), 1f).apply { marginEnd = dp(5) })
        imports.addView(importTile("▶", "Videos") { openMediaPicker("video/*", REQUEST_VIDEO) },
            LinearLayout.LayoutParams(0, dp(100), 1f).apply { leftMargin = dp(5); rightMargin = dp(5) })
        imports.addView(importTile("GIF", "Animados") { openMediaPicker("image/gif", REQUEST_GIF) },
            LinearLayout.LayoutParams(0, dp(100), 1f).apply { marginStart = dp(5) })
        page.addView(imports, matchWrap())

        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("Mi biblioteca", 22f, Color.WHITE, true),
            LinearLayout.LayoutParams(0, dp(38), 1f))
        countSummary = label("0 ELEMENTOS", 10f, muted, true)
        header.addView(countSummary)
        page.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(27); bottomMargin = dp(10) })
        libraryContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(libraryContent, matchWrap())
        scroll.addView(page)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        renderLibrary()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )
    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }
    private fun action(value: String, color: Int, foreground: Int, click: () -> Unit) =
        TextView(this).apply {
            text = value
            textSize = 14f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(foreground)
            background = rounded(color, 14)
            isClickable = true
            isFocusable = true
            setOnClickListener { click() }
        }
    private fun section(eyebrow: String, title: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(label(eyebrow, 10f, accent, true))
        addView(label(title, 21f, Color.WHITE, true).apply { setPadding(0, dp(3), 0, 0) })
    }
    private fun importTile(symbol: String, title: String, click: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = rounded(panel, 18)
            isClickable = true
            isFocusable = true
            addView(label(symbol, if (symbol == "GIF") 16f else 25f, accent, true).apply {
                gravity = Gravity.CENTER
            })
            addView(label(title, 12f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(7), 0, 0)
            })
            setOnClickListener { click() }
        }

    @android.annotation.TargetApi(28)
    private fun showAnimated(target: android.widget.ImageView, source: android.graphics.ImageDecoder.Source) {
        val drawable = android.graphics.ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
            val largest = maxOf(info.size.width, info.size.height)
            if (largest > 720) decoder.setTargetSampleSize((largest + 719) / 720)
        }
        target.setImageDrawable(drawable)
        (drawable as? android.graphics.drawable.AnimatedImageDrawable)?.start()
    }

    /** Vista previa animada de los GIF. */
    private fun animatePreview(item: MediaItem, target: android.widget.ImageView) {
        target.animate().cancel()
        target.clearAnimation()
        try {
            if (item.mimeType == "image/gif" && android.os.Build.VERSION.SDK_INT >= 28) {
                showAnimated(target, android.graphics.ImageDecoder.createSource(contentResolver, Uri.parse(item.uri)))
            }
        } catch (_: Exception) {
            // La imagen fija ya cargada se conserva.
        }
    }

    private fun openPreview(extra: String, value: String) {
        startActivity(Intent(this, PreviewActivity::class.java).putExtra(extra, value))
    }

    override fun onResume() {
        super.onResume()
        if (::libraryContent.isInitialized) renderLibrary()
    }

    private fun openGalleryPicker() {
        if (android.os.Build.VERSION.SDK_INT < 33) {
            openMediaPicker("*/*", REQUEST_GALLERY, arrayOf("image/*", "video/*"))
            return
        }
        val picker = Intent(MediaStore.ACTION_PICK_IMAGES).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
            putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, MediaStore.getPickImagesMaxLimit())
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
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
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
        // Con varios archivos llegan en clipData; con uno solo, en data.
        val clip = data?.clipData
        val uris = if (clip != null) (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
            else listOfNotNull(data?.data)
        var added = 0
        var temporary = 0
        var failed = 0
        uris.forEach { uri ->
            // Sin esto el acceso se pierde al reiniciar. Algunos selectores no lo permiten.
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
                temporary++
            }
            try {
                library.add(uri)
                added++
            } catch (_: Exception) {
                failed++
            }
        }
        val message = buildString {
            append("Añadidos: $added")
            if (failed > 0) append(" · No se pudieron importar: $failed")
            if (temporary > 0) append(" · Disponibles solo temporalmente: $temporary")
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        renderLibrary()
    }

    private fun renderLibrary() {
        val all = library.items()
        countSummary.text = "${all.size} ELEMENTOS"
        val selected = library.selectedItem()
        selectedPreview.clearAnimation()
        if (selected != null) {
            loadPreview(selected)
            animatePreview(selected, selectedPreview)
        } else selectedPreview.setImageDrawable(null)

        libraryContent.removeAllViews()
        if (all.isEmpty()) {
            libraryContent.addView(label("Tu biblioteca está vacía. Añade fotos, GIF o videos.", 14f, muted))
            return
        }
        val defaultsPrefix = Uri.fromFile(java.io.File(filesDir, "defaults")).toString() + "/"
        val groups = all.groupBy { categoryOf(it, defaultsPrefix) }
        // Lo del usuario va en su propio bloque, separado de lo que trae la app.
        listOf("MIS ARCHIVOS" to MY_CATEGORIES, "FONDOS INCLUIDOS" to CATEGORIES).forEach { (title, categories) ->
            if (categories.none { it in groups }) return@forEach
            libraryContent.addView(label(title, 11f, accent, true), matchWrap().apply {
                topMargin = dp(6); bottomMargin = dp(12)
            })
            categories.forEach { category ->
                val items = groups[category] ?: return@forEach
                libraryContent.addView(categoryRow(category, items), matchWrap().apply { bottomMargin = dp(20) })
            }
        }
    }

    private fun categoryOf(item: MediaItem, defaultsPrefix: String): String {
        val mine = when {
            item.mimeType.startsWith("video/") -> MY_VIDEOS
            item.mimeType == "image/gif" -> MY_GIFS
            else -> MY_PHOTOS
        }
        if (!item.uri.startsWith(defaultsPrefix)) return mine
        val number = item.name.substringAfter("fondo-", "").toIntOrNull() ?: return mine
        return when (number) {
            in 1..9 -> "Universo"
            in 10..22 -> "Carros"
            in 23..29 -> "Navidad"
            in 30..37 -> "Anime"
            in 38..46 -> "Dibujos animados"
            else -> mine
        }
    }

    /** Titulo de la categoria y sus fondos en una fila que se desliza de lado. */
    private fun categoryRow(category: String, items: List<MediaItem>) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val header = LinearLayout(this@MainActivity).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label(category, 18f, Color.WHITE, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(label("${items.size}  ›", 12f, accent, true))
        addView(header, matchWrap().apply { bottomMargin = dp(8) })

        if (category == MY_PHOTOS) {
            addView(action("Borrar todas mis fotos (${items.size})", Color.rgb(43, 37, 48),
                Color.rgb(255, 164, 174)) { confirmRemovePhotos(items) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply { bottomMargin = dp(10) })
        }

        val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEach { item ->
            row.addView(createItemCard(item, category in MY_CATEGORIES),
                LinearLayout.LayoutParams(dp(136), ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(10) })
        }
        val scroller = android.widget.HorizontalScrollView(this@MainActivity).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
            setOnScrollChangeListener { _, x, _, _, _ -> rowScroll[category] = x }
        }
        rowScroll[category]?.let { x -> scroller.post { scroller.scrollTo(x, 0) } }
        addView(scroller, matchWrap())
    }

    private fun confirmRemovePhotos(photos: List<MediaItem>) {
        android.app.AlertDialog.Builder(this)
            .setTitle("¿Borrar ${photos.size} fotos?")
            .setMessage("Se quitan de NEXORA. Las originales siguen en tu galería.")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Borrar") { _, _ ->
                photos.forEach { library.remove(it.uri) }
                thumbnails.clear()
                renderLibrary()
            }
            .show()
    }

    private fun loadPreview(item: MediaItem) {
        try {
            val uri = Uri.parse(item.uri)
            if (item.mimeType.startsWith("video/")) {
                val retriever = android.media.MediaMetadataRetriever()
                try {
                    retriever.setDataSource(this, uri)
                    selectedPreview.setImageBitmap(retriever.getFrameAtTime(0))
                } finally {
                    retriever.release()
                }
            } else if (uri.scheme == "file") {
                selectedPreview.setImageBitmap(fileThumbnail(uri))
            } else if (android.os.Build.VERSION.SDK_INT >= 29) {
                selectedPreview.setImageBitmap(contentResolver.loadThumbnail(uri, android.util.Size(dp(420), dp(220)), null))
            } else {
                contentResolver.openInputStream(uri)?.use {
                    selectedPreview.setImageBitmap(android.graphics.BitmapFactory.decodeStream(it))
                }
            }
        } catch (_: Exception) {
            selectedPreview.setImageResource(android.R.drawable.ic_menu_report_image)
        }
    }

    private fun createItemCard(item: MediaItem, removable: Boolean) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val isSelected = library.selectedUri() == item.uri
        val frame = android.widget.FrameLayout(this@MainActivity).apply {
            background = rounded(panel, 14)
            clipToOutline = true
        }
        val thumbnail = android.widget.ImageView(this@MainActivity).apply {
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            contentDescription = "Vista previa del archivo"
        }
        frame.addView(thumbnail, android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        val tag = when {
            isSelected -> "EN USO"
            item.mimeType.startsWith("video/") -> "▶ VIDEO"
            item.mimeType == "image/gif" -> "GIF"
            else -> null
        }
        if (tag != null) {
            frame.addView(label(tag, 10f, if (isSelected) Color.rgb(8, 29, 28) else Color.WHITE, true).apply {
                setPadding(dp(8), dp(5), dp(8), dp(5))
                background = rounded(if (isSelected) accent else Color.rgb(12, 18, 28), 9)
            }, android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START
            ).apply { leftMargin = dp(8); topMargin = dp(8) })
        }
        // Proporcion 9:16, la de las imagenes: se ven completas.
        addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(242)))
        loadLibraryThumbnail(item, thumbnail)
        animatePreview(item, thumbnail)
        frame.setOnClickListener { openPreview(PreviewActivity.EXTRA_URI, item.uri) }

        addView(action(if (isSelected) "Seleccionado" else "Usar fondo",
            if (isSelected) Color.rgb(43, 57, 69) else accent,
            if (isSelected) Color.WHITE else Color.rgb(8, 29, 28)) {
            try {
                library.select(item.uri)
                renderLibrary()
            } catch (failure: Exception) {
                Toast.makeText(this@MainActivity, failure.message ?: "No se pudo seleccionar", Toast.LENGTH_LONG).show()
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)).apply { topMargin = dp(6) })

        if (removable) {
            addView(action("Quitar", Color.rgb(43, 37, 48), Color.rgb(255, 164, 174)) {
                library.remove(item.uri)
                renderLibrary()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32)).apply { topMargin = dp(6) })
        }
        if (item.mimeType.startsWith("video/")) {
            addView(Switch(this@MainActivity).apply {
                text = "Silenciar"
                textSize = 12f
                setTextColor(muted)
                isChecked = library.isVideoMuted(item.uri)
                setOnCheckedChangeListener { _, isMuted ->
                    try {
                        library.setVideoMuted(item.uri, isMuted)
                    } catch (failure: Exception) {
                        isChecked = !isMuted
                        Toast.makeText(this@MainActivity, failure.message ?: "No se pudo guardar", Toast.LENGTH_LONG).show()
                    }
                }
            }, matchWrap())
        }
    }

    /**
     * La vista principal usa la resolucion completa. Las tarjetas de la lista son pequenas y son muchas,
     * asi que se decodifican a la mitad para no agotar la memoria; el archivo no se modifica.
     */
    private fun fileThumbnail(uri: Uri, sample: Int = 1): android.graphics.Bitmap? {
        val key = "$sample:$uri"
        thumbnails[key]?.let { return it }
        val path = uri.path ?: return null
        val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        return android.graphics.BitmapFactory.decodeFile(path, options)?.also { thumbnails[key] = it }
    }

    private fun loadLibraryThumbnail(item: MediaItem, target: android.widget.ImageView) {
        try {
            val uri = Uri.parse(item.uri)
            if (android.os.Build.VERSION.SDK_INT >= 29 && uri.scheme == "content") {
                target.setImageBitmap(contentResolver.loadThumbnail(uri, android.util.Size(dp(480), dp(300)), null))
            } else if (item.mimeType.startsWith("video/")) {
                val retriever = android.media.MediaMetadataRetriever()
                try {
                    retriever.setDataSource(this, uri)
                    target.setImageBitmap(retriever.getFrameAtTime(0))
                } finally {
                    retriever.release()
                }
            } else if (item.mimeType == "image/gif") {
                contentResolver.openInputStream(uri)?.use { stream ->
                    val movie = android.graphics.Movie.decodeStream(stream)
                    if (movie != null) {
                        val bitmap = android.graphics.Bitmap.createBitmap(
                            dp(480), dp(300), android.graphics.Bitmap.Config.ARGB_8888
                        )
                        val canvas = android.graphics.Canvas(bitmap)
                        val scale = minOf(dp(480).toFloat() / movie.width(), dp(300).toFloat() / movie.height())
                        canvas.save()
                        canvas.scale(scale, scale)
                        movie.draw(canvas, 0f, 0f)
                        canvas.restore()
                        target.setImageBitmap(bitmap)
                    }
                }
            } else if (uri.scheme == "file") {
                target.setImageBitmap(fileThumbnail(uri, 2))
            } else {
                contentResolver.openInputStream(uri)?.use {
                    target.setImageBitmap(android.graphics.BitmapFactory.decodeStream(it))
                }
            }
        } catch (_: Exception) {
            target.setImageResource(android.R.drawable.ic_menu_report_image)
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
        private const val MY_PHOTOS = "Mis fotos"
        private const val MY_VIDEOS = "Mis videos"
        private const val MY_GIFS = "Mis GIF"
        private val MY_CATEGORIES = listOf(MY_PHOTOS, MY_VIDEOS, MY_GIFS)
        private val CATEGORIES = listOf("Carros", "Universo", "Dibujos animados", "Anime", "Navidad")
        private const val REQUEST_GALLERY = 4101
        private const val REQUEST_GIF = 4102
        private const val REQUEST_VIDEO = 4103
    }
}

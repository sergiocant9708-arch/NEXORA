package com.nexora.wallpaper

import android.app.Activity
import android.app.WallpaperManager
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.ScrollView
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.nexora.core.EngineConfig
import com.nexora.wallpaper.library.MediaItem
import com.nexora.wallpaper.library.MediaLibrary
import com.nexora.wallpaper.render.NexoraGlRenderer
import com.nexora.wallpaper.wallpaper.NexoraWallpaperService

class MainActivity : Activity() {
    private lateinit var library: MediaLibrary
    private lateinit var libraryContent: LinearLayout
    /** Posicion horizontal de cada fila, para no perderla al redibujar. */
    private val rowScroll = HashMap<String, Int>()
    private val thumbnails = HashMap<String, android.graphics.Bitmap>()

    private val panel = Ui.surface
    private val muted = Ui.muted
    private lateinit var heroVideo: TextureView
    private var heroSurface: Surface? = null
    private var heroRenderer: NexoraGlRenderer? = null
    private var heroKey: String? = null
    private var heroOnScreen = true
    private var started = false
    /** Fila de cada categoria, para saltar a ella desde los accesos de arriba. */
    private val rows = HashMap<String, View>()
    private lateinit var pageScroll: ScrollView
    private lateinit var chips: LinearLayout
    private lateinit var selectedPreview: android.widget.ImageView
    private lateinit var countSummary: TextView

    private var intro: IntroView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        library = MediaLibrary(this)
        library.removeBundled()
        library.importDefaults()
        // Solo al abrir la app, no al rotar ni al volver a ella.
        if (savedInstanceState == null) {
            val view = IntroView(this) {
                if (isDestroyed) return@IntroView
                intro = null
                setFullScreen(false)
                buildUi()
            }
            intro = view
            setContentView(view)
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
        window.statusBarColor = Ui.background
        window.navigationBarColor = Ui.background

        val root = FrameLayout(this)
        val fill = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        root.addView(AuroraView(this), fill)
        pageScroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(36))
        }

        val brand = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val name = label("NEXORA", 30f, Color.WHITE, true).apply { letterSpacing = 0.12f }
        Ui.gradientText(name, Ui.rainbow)
        brand.addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        brand.addView(label("✦ LIVE", 11f, Color.WHITE, true).apply {
            setPadding(dp(14), dp(7), dp(14), dp(7))
            background = Ui.gradient(context, Ui.brand, 20)
        })
        page.addView(brand, matchWrap())
        page.addView(label("Tu pantalla,\ncobra vida.", 34f, Color.WHITE, true).apply {
            setLineSpacing(0f, 0.95f)
            setPadding(0, dp(18), 0, dp(6))
        }, matchWrap())
        page.addView(label("Fondos animados con movimiento, luz y partículas.", 14f, muted), matchWrap())

        page.addView(buildHero(), matchWrap().apply { topMargin = dp(20) })

        chips = LinearLayout(this)
        page.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chips)
        }, matchWrap().apply { topMargin = dp(24) })

        page.addView(section("AÑADIR CONTENIDO", "Importa lo tuyo"), matchWrap().apply {
            topMargin = dp(24); bottomMargin = dp(12)
        })
        val imports = LinearLayout(this)
        imports.addView(importTile("📷", "Fotos", intArrayOf(Ui.violet, Color.rgb(79, 70, 229))) { openGalleryPicker() },
            LinearLayout.LayoutParams(0, dp(108), 1f).apply { marginEnd = dp(6) })
        imports.addView(importTile("🎬", "Videos", intArrayOf(Ui.pink, Color.rgb(190, 24, 93))) {
            openMediaPicker("video/*", REQUEST_VIDEO)
        }, LinearLayout.LayoutParams(0, dp(108), 1f).apply { leftMargin = dp(6); rightMargin = dp(6) })
        imports.addView(importTile("✨", "GIF", intArrayOf(Color.rgb(8, 145, 178), Color.rgb(37, 99, 235))) {
            openMediaPicker("image/gif", REQUEST_GIF)
        }, LinearLayout.LayoutParams(0, dp(108), 1f).apply { marginStart = dp(6) })
        page.addView(imports, matchWrap())

        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("Mi biblioteca", 24f, Color.WHITE, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        countSummary = label("0 FONDOS", 11f, Color.WHITE, true).apply {
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = Ui.rounded(context, panel, 14, Ui.stroke)
        }
        header.addView(countSummary)
        page.addView(header, matchWrap().apply { topMargin = dp(30); bottomMargin = dp(14) })
        libraryContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(libraryContent, matchWrap())

        pageScroll.addView(page)
        pageScroll.setOnScrollChangeListener { _, _, y, _, _ ->
            // Si la vista previa ya no se ve, deja de dibujarse para ahorrar bateria.
            val hero = heroVideo.parent as View
            val card = hero.parent as View
            heroOnScreen = y < card.top + hero.bottom
            heroRenderer?.setVisible(started && heroOnScreen)
        }
        root.addView(pageScroll, fill)
        // En Android 15 o superior la app ocupa tambien las barras del sistema.
        pageScroll.setOnApplyWindowInsetsListener { view, insets ->
            @Suppress("DEPRECATION")
            view.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
            insets
        }
        setContentView(root)
        renderLibrary()
        for (index in 0 until page.childCount) {
            page.getChildAt(index).apply {
                alpha = 0f
                translationY = dp(28).toFloat()
                animate().alpha(1f).translationY(0f).setStartDelay(index * 60L).setDuration(420).start()
            }
        }
    }

    /** El fondo actual, en movimiento y con la forma de la pantalla del celular. */
    private fun buildHero() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(16), dp(18), dp(16), dp(16))
        background = Ui.rounded(context, Color.argb(215, 21, 21, 44), 30, Ui.stroke)

        val metrics = resources.displayMetrics
        val ratio = maxOf(metrics.heightPixels, metrics.widthPixels).toFloat() /
            minOf(metrics.heightPixels, metrics.widthPixels)
        val width = dp(216)

        val phone = FrameLayout(context).apply {
            background = Ui.gradient(context, Ui.rainbow, 32)
            setPadding(dp(3), dp(3), dp(3), dp(3))
            elevation = dp(14).toFloat()
        }
        val screen = FrameLayout(context).apply {
            background = Ui.rounded(context, Color.BLACK, 29)
            clipToOutline = true
        }
        val fill = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        selectedPreview = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        screen.addView(selectedPreview, fill)
        heroVideo = TextureView(context).apply {
            isOpaque = false
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) = startHero()
                override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
                    heroRenderer?.setSize(width, height)
                }
                override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                    stopHero()
                    return true
                }
                override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
            }
            setOnClickListener { library.selectedUri()?.let { openPreview(PreviewActivity.EXTRA_URI, it) } }
        }
        screen.addView(heroVideo, fill)
        phone.addView(screen, fill)
        addView(phone, LinearLayout.LayoutParams(width, (width * ratio).toInt()))

        addView(label("● EN USO AHORA", 11f, Ui.cyan, true).apply { letterSpacing = 0.1f },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) })
        addView(action("Aplicar en mi pantalla", Ui.brand) { openWallpaperPreview() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)).apply { topMargin = dp(12) })
    }

    private fun startHero() {
        val item = library.selectedItem() ?: return
        val texture = heroVideo.surfaceTexture ?: return
        if (heroRenderer != null && heroKey == item.uri) return
        stopHero()
        val surface = Surface(texture)
        heroSurface = surface
        heroKey = item.uri
        heroRenderer = NexoraGlRenderer(
            surface = surface,
            targetFps = EngineConfig().targetFramesPerSecond,
            initialWidth = heroVideo.width,
            initialHeight = heroVideo.height,
            contentResolver = contentResolver,
            imageUri = item.uri,
            imageMimeType = item.mimeType,
            muteVideoAudio = true,
            focusX = library.focusX(item.uri),
            effects = library.effects(item.uri),
            motion = library.motion(item.uri),
            onUnexpectedStop = {}
        ).apply { setVisible(started && heroOnScreen); start() }
    }

    private fun stopHero() {
        heroRenderer?.let { current ->
            current.requestStop()
            try { current.join() } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        }
        heroRenderer = null
        heroKey = null
        heroSurface?.release()
        heroSurface = null
    }

    override fun onStart() {
        super.onStart()
        started = true
        intro?.resume()
        heroRenderer?.setVisible(heroOnScreen)
    }

    override fun onStop() {
        started = false
        intro?.pause()
        heroRenderer?.setVisible(false)
        super.onStop()
    }

    override fun onDestroy() {
        stopHero()
        super.onDestroy()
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
    private fun action(value: String, colors: IntArray, foreground: Int = Color.WHITE, click: () -> Unit) =
        TextView(this).apply {
            text = value
            textSize = 14f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(foreground)
            background = Ui.gradient(context, colors, 18)
            isClickable = true
            isFocusable = true
            Ui.pressable(this, 18)
            setOnClickListener { click() }
        }
    private fun section(eyebrow: String, title: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(label(eyebrow, 11f, Ui.cyan, true).apply { letterSpacing = 0.12f })
        addView(label(title, 24f, Color.WHITE, true).apply { setPadding(0, dp(3), 0, 0) })
    }
    private fun importTile(symbol: String, title: String, colors: IntArray, click: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = Ui.gradient(context, colors, 24)
            isClickable = true
            isFocusable = true
            addView(label(symbol, 28f, Color.WHITE).apply { gravity = Gravity.CENTER })
            addView(label(title, 13f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, 0)
            })
            Ui.pressable(this, 24)
            setOnClickListener { click() }
        }

    private fun chip(category: String, count: Int) = label("${iconOf(category)}  $category  $count", 13f, Color.WHITE, true).apply {
        setPadding(dp(16), dp(10), dp(16), dp(10))
        background = Ui.rounded(context, panel, 22, Ui.stroke)
        isClickable = true
        isFocusable = true
        Ui.pressable(this, 22)
        setOnClickListener {
            val row = rows[category] ?: return@setOnClickListener
            val position = android.graphics.Rect()
            row.getDrawingRect(position)
            pageScroll.offsetDescendantRectToMyCoords(row, position)
            pageScroll.smoothScrollTo(0, position.top - dp(12))
        }
    }

    private fun iconOf(category: String) = when (category) {
        "Carros" -> "🏎️"
        "Universo" -> "🌌"
        "Dibujos animados" -> "🧸"
        "Anime" -> "⚔️"
        "Navidad" -> "🎄"
        MY_VIDEOS -> "🎬"
        MY_GIFS -> "✨"
        else -> "📷"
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
        countSummary.text = "${all.size} FONDOS"
        val selected = library.selectedItem()
        if (selected != null) {
            if (heroKey != selected.uri) {
                stopHero()
                loadPreview(selected)
                if (heroVideo.isAvailable) startHero()
            }
        } else {
            stopHero()
            selectedPreview.setImageDrawable(null)
        }

        libraryContent.removeAllViews()
        chips.removeAllViews()
        rows.clear()
        if (all.isEmpty()) {
            libraryContent.addView(label("Tu biblioteca está vacía. Añade fotos, GIF o videos.", 14f, muted))
            return
        }
        val defaultsPrefix = Uri.fromFile(java.io.File(filesDir, "defaults")).toString() + "/"
        val groups = all.groupBy { categoryOf(it, defaultsPrefix) }
        // Lo del usuario va en su propio bloque, separado de lo que trae la app.
        listOf("MIS ARCHIVOS" to MY_CATEGORIES, "FONDOS INCLUIDOS" to CATEGORIES).forEach { (title, categories) ->
            if (categories.none { it in groups }) return@forEach
            libraryContent.addView(label(title, 11f, Ui.cyan, true).apply { letterSpacing = 0.12f }, matchWrap().apply {
                topMargin = dp(6); bottomMargin = dp(12)
            })
            categories.forEach { category ->
                val items = groups[category] ?: return@forEach
                val row = categoryRow(category, items)
                rows[category] = row
                libraryContent.addView(row, matchWrap().apply { bottomMargin = dp(26) })
                chips.addView(chip(category, items.size), LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) })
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
        header.addView(label("${iconOf(category)}  $category", 20f, Color.WHITE, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(label("${items.size}  ›", 13f, Ui.pink, true))
        addView(header, matchWrap().apply { bottomMargin = dp(7) })
        addView(View(context).apply { background = Ui.gradient(context, Ui.rainbow, 2) },
            LinearLayout.LayoutParams(dp(54), dp(3)).apply { bottomMargin = dp(12) })

        if (category == MY_PHOTOS) {
            addView(action("Borrar todas mis fotos (${items.size})", DANGER_COLORS,
                Ui.danger) { confirmRemovePhotos(items) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)).apply { bottomMargin = dp(10) })
        }

        val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEach { item ->
            row.addView(createItemCard(item, category in MY_CATEGORIES),
                LinearLayout.LayoutParams(dp(150), ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(12) })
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
        // El borde de color marca el fondo en uso.
        val border = FrameLayout(context).apply {
            background = if (isSelected) Ui.gradient(context, Ui.rainbow, 24)
                else Ui.rounded(context, Ui.stroke, 24)
            val edge = if (isSelected) dp(3) else dp(1)
            setPadding(edge, edge, edge, edge)
        }
        val frame = FrameLayout(context).apply {
            background = Ui.rounded(context, panel, 22)
            clipToOutline = true
        }
        val thumbnail = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Vista previa del archivo"
        }
        frame.addView(thumbnail, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        border.addView(frame, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        val tag = when {
            isSelected -> "✓ EN USO"
            item.mimeType.startsWith("video/") -> "▶ VIDEO"
            item.mimeType == "image/gif" -> "GIF"
            else -> null
        }
        if (tag != null) {
            frame.addView(label(tag, 10f, Color.WHITE, true).apply {
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = if (isSelected) Ui.gradient(context, Ui.brand, 12)
                    else Ui.rounded(context, Color.argb(200, 7, 7, 20), 12)
            }, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START
            ).apply { leftMargin = dp(8); topMargin = dp(8) })
        }
        // Proporcion 9:16, la de las imagenes: se ven completas.
        addView(border, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(267)))
        loadLibraryThumbnail(item, thumbnail)
        animatePreview(item, thumbnail)
        Ui.pressable(border, 24)
        border.setOnClickListener { openPreview(PreviewActivity.EXTRA_URI, item.uri) }

        addView(action(if (isSelected) "Seleccionado" else "Usar fondo",
            if (isSelected) QUIET_COLORS else Ui.brand) {
            try {
                library.select(item.uri)
                renderLibrary()
            } catch (failure: Exception) {
                Toast.makeText(this@MainActivity, failure.message ?: "No se pudo seleccionar", Toast.LENGTH_LONG).show()
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)).apply { topMargin = dp(8) })

        if (removable) {
            addView(action("Quitar", DANGER_COLORS, Ui.danger) {
                library.remove(item.uri)
                renderLibrary()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)).apply { topMargin = dp(6) })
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
        private val QUIET_COLORS = intArrayOf(Color.rgb(44, 42, 82), Color.rgb(44, 42, 82))
        private val DANGER_COLORS = intArrayOf(Color.rgb(52, 26, 48), Color.rgb(52, 26, 48))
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

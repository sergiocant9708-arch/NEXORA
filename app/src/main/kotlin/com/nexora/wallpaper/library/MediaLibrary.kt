package com.nexora.wallpaper.library

import com.nexora.wallpaper.render.EffectLayer
import com.nexora.wallpaper.render.Effects
import com.nexora.wallpaper.render.Motion
import com.nexora.wallpaper.render.MotionSpec
import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Persistent catalog of user-selected images, GIFs and videos. */
class MediaLibrary(context: Context) {
    private val appContext = context.applicationContext
    private val resolver: ContentResolver = appContext.contentResolver
    private val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    @Synchronized
    fun items(): List<MediaItem> {
        val raw = preferences.getString(KEY_ITEMS, "[]") ?: "[]"
        return try {
            val json = JSONArray(raw)
            buildList {
                for (index in 0 until json.length()) {
                    val entry = json.optJSONObject(index) ?: continue
                    val uri = entry.optString("uri").takeIf(String::isNotBlank) ?: continue
                    add(MediaItem(uri, entry.optString("name", "Media"), entry.optString("mime", "image/*")))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun add(uri: Uri): MediaItem {
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        require(mime.startsWith("image/") || mime.startsWith("video/")) { "Choose an image or video file." }
        val name = queryDisplayName(uri) ?: "NEXORA media"
        val item = MediaItem(uri.toString(), name, mime)
        val current = items()
        if (current.any { it.uri == item.uri }) return item
        save(current + item)
        return item
    }

    /** Borra las copias de los fondos que antes venian con la app. No toca los archivos del usuario. */
    @Synchronized
    fun removeBundled() {
        val folder = File(appContext.filesDir, "offline")
        if (!folder.exists()) return
        val prefix = Uri.fromFile(folder).toString().trimEnd('/') + "/"
        val current = items()
        val kept = current.filterNot { it.uri.startsWith(prefix) }
        if (kept.size != current.size) save(kept)
        if (selectedUri()?.startsWith(prefix) == true) clearSelected()
        folder.deleteRecursively()
    }

    /**
     * Punto horizontal (0 a 1) que debe quedar visible al llenar la pantalla. Las imagenes incluidas
     * tienen uno propio para no cortar al protagonista; las del usuario se centran.
     */
    fun focusX(uriString: String): Float {
        val name = Uri.parse(uriString).lastPathSegment ?: return 0.5f
        val number = Regex("nexora-(\\d+)\\.jpg").matchEntire(name)?.groupValues?.get(1)?.toInt() ?: return 0.5f
        return DEFAULT_FOCUS.getOrElse(number - 1) { 0.5f }
    }

    /** Movimiento de un fondo incluido; los archivos del usuario no llevan ninguno. */
    fun effects(uriString: String): List<EffectLayer> =
        defaultNumber(uriString)?.let(Effects::forDefault).orEmpty()

    /** Que partes de la imagen se mueven; solo para los fondos incluidos. */
    fun motion(uriString: String): MotionSpec? {
        val number = defaultNumber(uriString) ?: return null
        return try {
            appContext.assets.open(MOTION).bufferedReader().useLines { lines ->
                lines.firstOrNull { it.startsWith("$number|") }?.let(Motion::parse)?.second
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun defaultNumber(uriString: String): Int? {
        val folder = Uri.fromFile(File(appContext.filesDir, DEFAULTS)).toString() + "/"
        if (!uriString.startsWith(folder)) return null
        return uriString.substringAfterLast("fondo-", "").substringBefore('.').toIntOrNull()
    }

    /**
     * Agrega a la biblioteca las imagenes incluidas en assets/defaults. Cada una se importa una sola
     * vez: si el usuario la quita, no vuelve a aparecer.
     */
    @Synchronized
    fun importDefaults() {
        val names = appContext.assets.list(DEFAULTS).orEmpty()
        removeRetiredDefaults(names.toSet())
        val done = preferences.getStringSet(KEY_DEFAULTS_DONE, emptySet()).orEmpty()
        // Si una actualizacion cambia una imagen ya copiada, se reemplaza la copia (no revive las quitadas).
        val kept = items().map { it.uri }.toSet()
        names.filter { it in done }.forEach { name ->
            val copy = File(File(appContext.filesDir, DEFAULTS), name)
            if (Uri.fromFile(copy).toString() !in kept) return@forEach
            val size = appContext.assets.openFd("$DEFAULTS/$name").use { it.length }
            if (copy.length() != size) {
                appContext.assets.open("$DEFAULTS/$name").use { input -> copy.outputStream().use { input.copyTo(it) } }
            }
        }
        val pending = names.filterNot { it in done }.sorted()
        if (pending.isEmpty()) return
        val folder = File(appContext.filesDir, DEFAULTS).apply { mkdirs() }
        val added = pending.map { name ->
            val target = File(folder, name)
            appContext.assets.open("$DEFAULTS/$name").use { input ->
                target.outputStream().use { input.copyTo(it) }
            }
            val mime = when (target.extension.lowercase()) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                "mp4" -> "video/mp4"
                else -> "image/jpeg"
            }
            MediaItem(Uri.fromFile(target).toString(), target.nameWithoutExtension, mime)
        }
        val current = items()
        save(current + added.filterNot { item -> current.any { it.uri == item.uri } })
        if (selectedUri() == null) added.firstOrNull()?.let { select(it.uri) }
        preferences.edit().putStringSet(KEY_DEFAULTS_DONE, done + pending).apply()
    }

    /** Borra las imagenes incluidas que una actualizacion ya no trae, para poder reemplazarlas. */
    private fun removeRetiredDefaults(names: Set<String>) {
        val folder = File(appContext.filesDir, DEFAULTS)
        val retired = folder.listFiles().orEmpty().filterNot { it.name in names }
        val done = preferences.getStringSet(KEY_DEFAULTS_DONE, emptySet()).orEmpty()
        preferences.edit().putStringSet(KEY_DEFAULTS_DONE, done.filter { it in names }.toSet()).apply()
        retired.forEach { file ->
            remove(Uri.fromFile(file).toString())
            file.delete()
        }
    }

    fun observe(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        preferences.registerOnSharedPreferenceChangeListener(listener)

    fun stopObserving(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        preferences.unregisterOnSharedPreferenceChangeListener(listener)

    @Synchronized
    fun remove(uriString: String) {
        val current = items()
        save(current.filterNot { it.uri == uriString })
        if (selectedUri() == uriString) clearSelected()
        try {
            resolver.releasePersistableUriPermission(Uri.parse(uriString), android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) {
        }
    }

    fun selectedUri(): String? = preferences.getString(KEY_SELECTED_URI, null)

    fun selectedItem(): MediaItem? {
        val selected = selectedUri() ?: return null
        return items().firstOrNull { it.uri == selected }
    }

    @Synchronized
    fun select(uriString: String) {
        require(items().any { it.uri == uriString }) { "Media is not in the NEXORA library." }
        check(preferences.edit().putString(KEY_SELECTED_URI, uriString).commit()) {
            "Unable to save the selected wallpaper."
        }
    }

    @Synchronized
    fun clearSelected() {
        check(preferences.edit().remove(KEY_SELECTED_URI).commit()) {
            "Unable to clear the selected wallpaper."
        }
    }

    fun isVideoMuted(uriString: String): Boolean =
        preferences.getStringSet(KEY_MUTED_VIDEO_URIS, emptySet())?.contains(uriString) == true

    @Synchronized
    fun setVideoMuted(uriString: String, muted: Boolean) {
        val mutedUris = preferences.getStringSet(KEY_MUTED_VIDEO_URIS, emptySet())
            ?.toMutableSet() ?: mutableSetOf()
        if (muted) mutedUris.add(uriString) else mutedUris.remove(uriString)
        check(preferences.edit().putStringSet(KEY_MUTED_VIDEO_URIS, mutedUris).commit()) {
            "Unable to save video audio preference."
        }
    }

    fun canRead(item: MediaItem): Boolean = try {
        resolver.openFileDescriptor(Uri.parse(item.uri), "r")?.use { true } ?: false
    } catch (_: Exception) {
        false
    }

    private fun queryDisplayName(uri: Uri): String? = try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }

    private fun save(items: List<MediaItem>) {
        val json = JSONArray()
        items.forEach { item ->
            json.put(JSONObject().put("uri", item.uri).put("name", item.name).put("mime", item.mimeType))
        }
        check(preferences.edit().putString(KEY_ITEMS, json.toString()).commit()) {
            "Unable to save the media library."
        }
    }

    companion object {
        private const val PREFERENCES = "nexora_media_library"
        private const val KEY_ITEMS = "items"
        private const val KEY_SELECTED_URI = "selected_wallpaper_uri"
        private const val KEY_MUTED_VIDEO_URIS = "muted_video_uris"
        private const val DEFAULTS = "defaults"
        private const val MOTION = "motion.txt"
        private val DEFAULT_FOCUS = floatArrayOf()
        private const val KEY_DEFAULTS_DONE = "imported_defaults"

        fun affectsWallpaper(key: String?): Boolean =
            key == KEY_SELECTED_URI || key == KEY_MUTED_VIDEO_URIS
    }
}

data class MediaItem(val uri: String, val name: String, val mimeType: String)

package com.nexora.wallpaper.library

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

    /** Copia un video incluido en la app a almacenamiento privado y lo agrega a la biblioteca. */
    @Synchronized
    fun addBundled(wallpaper: OfflineWallpaper): MediaItem {
        val folder = File(appContext.filesDir, "offline").apply { mkdirs() }
        val target = File(folder, "${wallpaper.id}.mp4")
        val size = appContext.assets.openFd(wallpaper.assetPath).use { it.length }
        if (target.length() != size) {
            val partial = File(folder, "${wallpaper.id}.tmp")
            appContext.assets.open(wallpaper.assetPath).use { input ->
                partial.outputStream().use { input.copyTo(it) }
            }
            check(partial.renameTo(target)) { "No se pudo guardar el video." }
        }
        val item = MediaItem(Uri.fromFile(target).toString(), wallpaper.title, "video/mp4")
        val current = items()
        if (current.none { it.uri == item.uri }) save(current + item)
        return item
    }

    fun bundledId(item: MediaItem): String? {
        val path = Uri.parse(item.uri).takeIf { it.scheme == "file" }?.path ?: return null
        val file = File(path)
        return file.nameWithoutExtension.takeIf { file.parentFile == File(appContext.filesDir, "offline") }
    }

    fun hasMotion(uriString: String): Boolean =
        preferences.getStringSet(KEY_STILL_URIS, emptySet())?.contains(uriString) != true

    @Synchronized
    fun setMotion(uriString: String, enabled: Boolean) {
        val still = preferences.getStringSet(KEY_STILL_URIS, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (enabled) still.remove(uriString) else still.add(uriString)
        preferences.edit().putStringSet(KEY_STILL_URIS, still).apply()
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
        private const val KEY_STILL_URIS = "still_image_uris"

        fun affectsWallpaper(key: String?): Boolean =
            key == KEY_SELECTED_URI || key == KEY_MUTED_VIDEO_URIS || key == KEY_STILL_URIS
    }
}

data class MediaItem(val uri: String, val name: String, val mimeType: String)

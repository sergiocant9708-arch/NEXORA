package com.nexora.wallpaper.library

import android.content.Context
import org.json.JSONObject

/**
 * Reads the bundled, offline wallpaper catalog from app assets.
 *
 * Each item must reference a video packaged under assets/offline-wallpapers/.
 * The manifest is deliberately validated so every populated category contains
 * between 9 and 18 videos. Empty categories remain visible during catalog
 * preparation, but are never presented as having bundled videos.
 */
class OfflineWallpaperCatalog(context: Context) {
    private val appContext = context.applicationContext

    fun categories(): List<OfflineWallpaperCategory> {
        val json = appContext.assets.open(MANIFEST).bufferedReader().use { it.readText() }
        val root = JSONObject(json)
        require(root.optInt("schemaVersion") == 1) { "Unsupported offline catalog version." }
        require(root.optBoolean("offline")) { "Bundled catalog must be offline." }

        val array = root.getJSONArray("categories")
        return buildList {
            for (index in 0 until array.length()) {
                val category = array.getJSONObject(index)
                val id = category.getString("id")
                val title = category.getString("title")
                val minimum = category.getInt("minimum")
                val maximum = category.getInt("maximum")
                require(minimum == MIN_ITEMS && maximum == MAX_ITEMS) {
                    "Category $id must allow $MIN_ITEMS to $MAX_ITEMS videos."
                }
                val itemsJson = category.getJSONArray("items")
                val items = buildList {
                    for (itemIndex in 0 until itemsJson.length()) {
                        val item = itemsJson.getJSONObject(itemIndex)
                        val asset = item.getString("asset")
                        require(asset.startsWith(ASSET_PREFIX) && asset.endsWith(".mp4")) {
                            "Offline video must be an MP4 inside $ASSET_PREFIX."
                        }
                        add(
                            OfflineWallpaper(
                                id = item.getString("id"),
                                title = item.getString("title"),
                                assetPath = asset,
                                license = item.getString("license"),
                                source = item.getString("source"),
                                attribution = item.optString("attribution")
                            )
                        )
                    }
                }
                require(items.size <= maximum) { "Category $id exceeds $maximum videos." }
                if (items.isNotEmpty()) {
                    require(items.size >= minimum) {
                        "Category $id must contain at least $minimum videos when published."
                    }
                    require(items.map { it.id }.distinct().size == items.size) {
                        "Duplicate video IDs in category $id."
                    }
                    require(items.all { it.license.isNotBlank() && it.source.isNotBlank() }) {
                        "Every bundled video must include license and source metadata."
                    }
                }
                add(OfflineWallpaperCategory(id, title, minimum, maximum, items))
            }
        }
    }

    companion object {
        private const val MANIFEST = "offline-wallpapers/catalog.json"
        private const val ASSET_PREFIX = "offline-wallpapers/videos/"
        const val MIN_ITEMS = 9
        const val MAX_ITEMS = 18
    }
}

data class OfflineWallpaperCategory(
    val id: String,
    val title: String,
    val minimum: Int,
    val maximum: Int,
    val items: List<OfflineWallpaper>
)

data class OfflineWallpaper(
    val id: String,
    val title: String,
    val assetPath: String,
    val license: String,
    val source: String,
    val attribution: String
)

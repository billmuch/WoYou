package com.neal.suping.engine

import org.json.JSONArray

data class Wallpaper(
    val id: String,
    val file: String,
    val title: String,
    val orientation: Orientation,
    /** true=assets 内置包(相对路径);false=外置资源包(绝对路径) */
    val fromAssets: Boolean = true
) {
    enum class Orientation { V, H, S }
}

object WallpaperCatalog {
    /** 解析 assets/wallpapers/wallpapers.json。 */
    fun load(json: String): List<Wallpaper> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Wallpaper(
                id = o.getString("id"),
                file = o.getString("file"),
                title = o.optString("title"),
                orientation = Wallpaper.Orientation.valueOf(o.getString("orientation"))
            )
        }
    }
}

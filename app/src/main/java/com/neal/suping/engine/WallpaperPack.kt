package com.neal.suping.engine

import android.content.Context
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 外置资源包:目录内 pack.json + images/。
 * 目录位置:getExternalFilesDir/packs 与 filesDir/packs(adb 可直达前者)。
 * 包格式见 docs/pack-format.md;替换/删除目录后重启应用生效。
 */
object WallpaperPack {

    data class Pack(val id: String, val name: String, val entries: List<Wallpaper>)

    /** 解析 pack.json 文本(纯逻辑,JVM 可测)。dir 为该包根目录,用于拼绝对路径。 */
    fun parse(json: String, dir: File): Pack {
        val root = JSONObject(json)
        val packId = root.optString("pack", dir.name)
        val name = root.optString("name", packId)
        val arr = root.optJSONArray("entries") ?: JSONArray()
        val list = mutableListOf<Wallpaper>()
        for (i in 0 until arr.length()) {
            val e = arr.getJSONObject(i)
            val file = e.optString("file") ?: continue
            val orientationToken = e.optString("orientation", "S")
            val orientation = runCatching {
                Wallpaper.Orientation.valueOf(orientationToken)
            }.getOrDefault(Wallpaper.Orientation.S)
            list.add(
                Wallpaper(
                    id = e.optString("id", "${packId}-${i}"),
                    file = File(dir, "images/$file").absolutePath,
                    title = e.optString("title", ""),
                    orientation = orientation,
                    fromAssets = false
                )
            )
        }
        return Pack(packId, name, list)
    }

    /** 扫描 packs 根目录下的所有包(每个子目录含 pack.json)。 */
    fun scanPacksDir(packsRoot: File): List<Pack> =
        packsRoot.listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { dir ->
                val manifest = File(dir, "pack.json")
                if (!manifest.isFile) return@mapNotNull null
                runCatching { parse(manifest.readText(), dir) }.getOrNull()
            }
            .orEmpty()

    /**
     * 合并目录:内置 assets 包在前,外置包按包名排序追加;跨包重复 id 去重。
     * 图片方向缺省时按文件实际尺寸推断(书法/画作包生成时已写入,此处兜底)。
     */
    fun loadMerged(context: Context, assetsCatalog: List<Wallpaper>): List<Wallpaper> {
        val merged = mutableListOf<Wallpaper>().apply { addAll(assetsCatalog) }
        val seen = assetsCatalog.map { it.id }.toHashSet()
        val roots = buildList {
            context.getExternalFilesDir(null)?.let { add(File(it, "packs")) }
            add(File(context.filesDir, "packs"))
        }
        for (root in roots) {
            for (pack in scanPacksDir(root).sortedBy { it.id }) {
                for (w in pack.entries) {
                    if (w.id in seen) continue
                    if (!File(w.file).isFile) continue
                    seen.add(w.id)
                    merged.add(inferOrientationIfNeeded(context, w))
                }
            }
        }
        return merged
    }

    private fun inferOrientationIfNeeded(context: Context, w: Wallpaper): Wallpaper {
        if (w.title.isNotEmpty() && w.orientation != Wallpaper.Orientation.S) return w
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val ok = runCatching {
            java.io.FileInputStream(w.file).use { BitmapFactory.decodeStream(it, null, opts) }
        }.isSuccess
        if (!ok || opts.outWidth <= 0) return w
        val inferred = if (opts.outHeight > opts.outWidth * 1.15f) Wallpaper.Orientation.V
        else if (opts.outWidth > opts.outHeight * 1.15f) Wallpaper.Orientation.H
        else Wallpaper.Orientation.S
        if (inferred == w.orientation) return w
        return w.copy(orientation = inferred)
    }
}

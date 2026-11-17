package com.neal.suping.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/**
 * 外置资源包 v2(zip 投递制):
 *
 *   adb push <pack>.zip /sdcard/Android/data/com.neal.suping/files/packs-inbox/
 *   → 强停重启应用 → 应用自行解包到内部存储并合并目录
 *
 * 背景:部分 ROM(vivo 实测)对 shell(adb)创建的目录拒绝应用访问
 * (listFiles=null、canRead=false),因此 shell 只投递「文件」(zip),
 * 所有目录均由应用自建自管。zip 内容:pack.json 与 images 目录下的 jpg。
 * (见 docs/pack-format.md)。替换包=覆盖同名 zip 后重启;删除=删 zip 与已解包目录后重启。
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
            val orientation = runCatching {
                Wallpaper.Orientation.valueOf(e.optString("orientation", "S"))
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

    /** 解包 zip 到目标目录(应用所有)。防 Zip-Slip:条目 canonical 路径必须落在目标目录内。 */
    fun unzipTo(zip: File, dir: File) {
        dir.mkdirs()
        val canonicalRoot = dir.canonicalPath + File.separator
        ZipInputStream(FileInputStream(zip).buffered()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val out = File(dir, entry.name)
                if (!out.canonicalPath.startsWith(canonicalRoot)) {
                    throw SecurityException("Zip-Slip 拦截: ${entry.name}")
                }
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { zis.copyTo(it) }
                }
                zis.closeEntry()
            }
        }
        // 记录来源指纹,zip 更新后重启可感知变化
        File(dir, ".source").writeText("${zip.absolutePath}|${zip.length()}|${zip.lastModified()}")
    }

    private fun sourceStamp(zip: File) = "${zip.absolutePath}|${zip.length()}|${zip.lastModified()}"

    private fun unpackedDirFor(unpackRoot: File, zip: File): File =
        File(unpackRoot, zip.name.removeSuffix(".zip"))

    /**
     * 合并目录:内置 assets 包在前,外置包按包名排序追加;跨包重复 id 去重。
     * zip 投递:inbox 中新 zip / 变更过的 zip 自动(重)解包。
     */
    fun loadMerged(context: Context, assetsCatalog: List<Wallpaper>): List<Wallpaper> {
        val unpackRoot = File(context.filesDir, "packs-unpacked").apply { mkdirs() }
        val inboxes = buildList {
            context.getExternalFilesDir(null)?.let { add(File(it, "packs-inbox").apply { mkdirs() }) }
            add(File(context.filesDir, "packs-inbox").apply { mkdirs() })
        }
        // 1. 解包 inbox 中所有 zip(新包解包,变更过的重解)
        for (inbox in inboxes) {
            val zips = inbox.listFiles()?.filter { it.isFile && it.name.endsWith(".zip") } ?: continue
            val zipInfo = zips.joinToString { z -> z.name + "(" + z.length() + ")" }
            android.util.Log.e("SUPING-PACK", "inbox=" + inbox.path + " zips=" + zipInfo)
            for (zip in zips) {
                val target = unpackedDirFor(unpackRoot, zip)
                val stamp = File(target, ".source")
                if (!stamp.isFile || stamp.readText() != sourceStamp(zip)) {
                    val r = runCatching {
                        target.deleteRecursively()
                        unzipTo(zip, target)
                    }
                    android.util.Log.e("SUPING-PACK", "unpack ${zip.name}: ${r.isSuccess} ${r.exceptionOrNull()?.toString() ?: ""}")
                }
            }
        }
        // 2. 扫描已解包目录并合并
        val merged = mutableListOf<Wallpaper>().apply { addAll(assetsCatalog) }
        val seen = assetsCatalog.map { it.id }.toHashSet()
        for (dir0 in (unpackRoot.listFiles()?.filter { it.isDirectory } ?: emptyList()).sortedBy { it.name }) {
            // 兼容两种 zip 布局:根级 pack.json 或唯一子目录内 pack.json
            val dir = if (File(dir0, "pack.json").isFile) dir0
            else dir0.listFiles()?.singleOrNull()?.takeIf { it.isDirectory && File(it, "pack.json").isFile } ?: dir0
            val manifest = File(dir, "pack.json")
            if (!manifest.isFile) {
                android.util.Log.e("SUPING-PACK", "skip ${dir0.name}: no pack.json")
                continue
            }
            val pack = runCatching { parse(manifest.readText(), dir) }.getOrNull() ?: continue
            var used = 0
            for (w in pack.entries) {
                if (w.id in seen) continue
                if (!File(w.file).isFile) continue
                seen.add(w.id)
                merged.add(w)
                used++
            }
            android.util.Log.e("SUPING-PACK", "pack=${pack.id} entries=${pack.entries.size} used=$used")
        }
        android.util.Log.e("SUPING-PACK", "total merged=${merged.size}")
        return merged
    }
}

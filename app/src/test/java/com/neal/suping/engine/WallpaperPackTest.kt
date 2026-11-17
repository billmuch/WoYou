package com.neal.suping.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream

class WallpaperPackTest {

    private val dir = File("/packs/testpack")

    @Test
    fun `解析 pack json 基本字段`() {
        val json = """
            {"pack":"testpack","name":"测试包","entries":[
              {"id":"tp-1","file":"a.jpg","title":"溪山","author":"佚名","orientation":"V"},
              {"id":"tp-2","file":"b.jpg","title":"兰亭","orientation":"H"}
            ]}
        """.trimIndent()
        val pack = WallpaperPack.parse(json, dir)
        assertEquals("testpack", pack.id)
        assertEquals("测试包", pack.name)
        assertEquals(2, pack.entries.size)
        val first = pack.entries[0]
        assertEquals("tp-1", first.id)
        assertEquals(Wallpaper.Orientation.V, first.orientation)
        assertFalse(first.fromAssets)
        assertTrue(first.file.endsWith("images/a.jpg"))
        assertTrue(File(first.file).isAbsolute)
    }

    @Test
    fun `非法方向回退 S,缺省 id 用包名序号`() {
        val json = """
            {"pack":"tp","name":"x","entries":[
              {"file":"c.jpg","title":"t","orientation":"X"}
            ]}
        """.trimIndent()
        val pack = WallpaperPack.parse(json, dir)
        assertEquals(Wallpaper.Orientation.S, pack.entries[0].orientation)
        assertEquals("tp-0", pack.entries[0].id)
    }

    @Test
    fun `空 entries 与缺 entries 不崩溃`() {
        assertEquals(0, WallpaperPack.parse("""{"pack":"a","name":"b","entries":[]}""", dir).entries.size)
        assertEquals(0, WallpaperPack.parse("""{"pack":"a","name":"b"}""", dir).entries.size)
    }
}

class WallpaperPackUnzipTest {

    @Test
    fun `解包 zip 并解析条目`() {
        val tmp = kotlin.io.path.createTempDirectory("pack").toFile()
        val zip = File(tmp, "p.zip")
        java.util.zip.ZipOutputStream(FileOutputStream(zip)).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("pack.json"))
            zos.write("""{"pack":"z","name":"Z","entries":[{"id":"z-1","file":"a.jpg","title":"t","orientation":"H"}]}""".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(java.util.zip.ZipEntry("images/a.jpg"))
            zos.write(byteArrayOf(1, 2, 3))
            zos.closeEntry()
        }
        val dir = File(tmp, "out")
        WallpaperPack.unzipTo(zip, dir)
        assertTrue(File(dir, "pack.json").isFile)
        assertTrue(File(dir, "images/a.jpg").isFile)
        assertTrue(File(dir, ".source").isFile)
        val pack = WallpaperPack.parse(File(dir, "pack.json").readText(), dir)
        assertEquals(1, pack.entries.size)
        assertTrue(File(pack.entries[0].file).isFile)
    }

    @Test
    fun `Zip-Slip 路径穿越被拦截`() {
        val tmp = kotlin.io.path.createTempDirectory("slip").toFile()
        val zip = File(tmp, "evil.zip")
        java.util.zip.ZipOutputStream(FileOutputStream(zip)).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("../evil.txt"))
            zos.write("x".toByteArray())
            zos.closeEntry()
        }
        val dir = File(tmp, "out")
        var thrown = false
        try {
            WallpaperPack.unzipTo(zip, dir)
        } catch (e: SecurityException) {
            thrown = true
        }
        assertTrue(thrown)
    }
}

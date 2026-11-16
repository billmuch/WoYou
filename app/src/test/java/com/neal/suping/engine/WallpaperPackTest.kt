package com.neal.suping.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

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

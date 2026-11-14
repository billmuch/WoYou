package com.neal.suping.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class WallpaperCatalogTest {

    @Test
    fun `解析目录必填字段画幅映射与缺省标题`() {
        val json = """
            [
              {"id": "a", "file": "a.jpg", "title": "甲", "orientation": "V"},
              {"id": "b", "file": "b.jpg", "orientation": "S"}
            ]
        """.trimIndent()
        val list = WallpaperCatalog.load(json)
        assertEquals(2, list.size)
        assertEquals(Wallpaper("a", "a.jpg", "甲", Wallpaper.Orientation.V), list[0])
        assertEquals(Wallpaper("b", "b.jpg", "", Wallpaper.Orientation.S), list[1])
    }
}

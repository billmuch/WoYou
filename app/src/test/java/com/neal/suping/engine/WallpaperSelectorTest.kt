package com.neal.suping.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WallpaperSelectorTest {

    private val catalog = listOf(
        Wallpaper("a", "a.jpg", "甲", Wallpaper.Orientation.V),
        Wallpaper("b", "b.jpg", "乙", Wallpaper.Orientation.H),
        Wallpaper("c", "c.jpg", "丙", Wallpaper.Orientation.V),
        Wallpaper("d", "d.jpg", "丁", Wallpaper.Orientation.H),
        Wallpaper("e", "e.jpg", "戊", Wallpaper.Orientation.S)
    )
    private val all = setOf(
        Wallpaper.Orientation.V, Wallpaper.Orientation.H, Wallpaper.Orientation.S
    )

    @Test
    fun `一轮之内不重复`() {
        val sel = WallpaperSelector(catalog, random = Random(42))
        val drawn = (1..5).map { sel.next(all).id }
        assertEquals(catalog.size, drawn.toSet().size)
    }

    @Test
    fun `竖屏形态优先取 V 或 S`() {
        val sel = WallpaperSelector(catalog, random = Random(7))
        val preferred = setOf(Wallpaper.Orientation.V, Wallpaper.Orientation.S)
        repeat(3) {
            assertTrue(sel.next(preferred).orientation != Wallpaper.Orientation.H)
        }
    }

    @Test
    fun `方向耗尽回退队首`() {
        val sel = WallpaperSelector(catalog, queue = mutableListOf("b", "d"), random = Random(1))
        assertEquals("b", sel.next(setOf(Wallpaper.Orientation.V)).id)
    }

    @Test
    fun `持久化恢复并继续消耗队列`() {
        val sel = WallpaperSelector(catalog, queue = mutableListOf("a", "b"), random = Random(1))
        assertEquals(listOf("a", "b"), sel.remaining)
        sel.next(all)
        assertEquals(listOf("b"), sel.remaining)
    }

    @Test
    fun `队列取尽自动重新洗牌`() {
        val sel = WallpaperSelector(catalog, random = Random(3))
        repeat(5) { sel.next(all) }
        assertEquals(0, sel.remaining.size)
        val again = sel.next(all)
        assertTrue(catalog.any { it.id == again.id })
    }

    @Test
    fun `交替形态取满一轮不重复`() {
        val sel = WallpaperSelector(catalog, random = Random(5))
        val vs = setOf(Wallpaper.Orientation.V, Wallpaper.Orientation.S)
        val sh = setOf(Wallpaper.Orientation.S, Wallpaper.Orientation.H)
        val drawn = (0 until 5).map { i -> sel.next(if (i % 2 == 0) vs else sh).id }
        assertEquals(catalog.size, drawn.toSet().size)
    }

    @Test
    fun `队列含陈旧 id 时跳过并继续`() {
        val sel = WallpaperSelector(catalog, queue = mutableListOf("old-1", "b", "d"), random = Random(1))
        assertEquals(listOf("b", "d"), sel.remaining)   // 陈旧 id 已在构造时清除
        assertEquals("b", sel.next(setOf(Wallpaper.Orientation.V, Wallpaper.Orientation.S)).id) // 方向耗尽回退队首
        assertEquals("d", sel.next(all).id)
    }

    @Test
    fun `全陈旧队列重新洗牌不崩溃`() {
        val sel = WallpaperSelector(catalog, queue = mutableListOf("old-1", "old-2"), random = Random(2))
        val drawn = sel.next(all)
        assertTrue(catalog.any { it.id == drawn.id })
    }
}

package com.neal.suping.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class OrientationPolicyTest {

    @Test
    fun `折叠外屏 1172x2748 取 V 与 S`() {
        assertEquals(
            setOf(Wallpaper.Orientation.V, Wallpaper.Orientation.S),
            OrientationPolicy.preferredFor(1172, 2748)
        )
    }

    @Test
    fun `展开内屏 2200x2480 取 S 与 H`() {
        assertEquals(
            setOf(Wallpaper.Orientation.S, Wallpaper.Orientation.H),
            OrientationPolicy.preferredFor(2200, 2480)
        )
    }

    @Test
    fun `宽高比 0_75 为界`() {
        assertEquals(
            setOf(Wallpaper.Orientation.S, Wallpaper.Orientation.H),
            OrientationPolicy.preferredFor(750, 1000)
        )
        assertEquals(
            setOf(Wallpaper.Orientation.V, Wallpaper.Orientation.S),
            OrientationPolicy.preferredFor(749, 1000)
        )
    }
}

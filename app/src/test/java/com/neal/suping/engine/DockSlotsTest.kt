package com.neal.suping.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class DockSlotsTest {

    @Test
    fun `parse null 给 5 空槽`() {
        assertEquals(List(5) { "" }, DockSlots.parse(null))
    }

    @Test
    fun `parse 不足补空`() {
        assertEquals(listOf("a", "b", "", "", ""), DockSlots.parse("a,b"))
    }

    @Test
    fun `parse 超出截断`() {
        assertEquals(listOf("a", "b", "c", "d", "e"), DockSlots.parse("a,b,c,d,e,f"))
    }

    @Test
    fun `parse 去除首尾空白`() {
        assertEquals(listOf("a", "b", "", "", ""), DockSlots.parse(" a , b "))
    }

    @Test
    fun `parse 容忍尾逗号`() {
        assertEquals(listOf("a", "b", "", "", ""), DockSlots.parse("a,b,"))
    }

    @Test
    fun `serialize 往返`() {
        val slots = listOf("com.x.y", "", "com.z", "", "")
        assertEquals(slots, DockSlots.parse(DockSlots.serialize(slots)))
    }
}

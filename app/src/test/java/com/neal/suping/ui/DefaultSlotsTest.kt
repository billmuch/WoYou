package com.neal.suping.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultSlotsTest {

    @Test
    fun allPresent_yieldsDialerCameraWechatSettingsEmpty() {
        val slots = defaultSlotsFor(
            has = { true },
            dialerPkg = "org.custom.dialer",
            cameraPkg = "org.custom.camera"
        )
        assertEquals(
            listOf("org.custom.dialer", "org.custom.camera", "com.tencent.mm", "com.android.settings", ""),
            slots
        )
        assertEquals(5, slots.size)
    }

    @Test
    fun dialerNull_fallsBackToCandidate() {
        val slots = defaultSlotsFor(
            has = { it == "com.android.contacts" || it == "org.custom.camera" },
            dialerPkg = null,
            cameraPkg = "org.custom.camera"
        )
        assertEquals("com.android.contacts", slots[0])
        assertEquals("org.custom.camera", slots[1])
        assertEquals(5, slots.size)
    }

    @Test
    fun dialerPresentButAbsent_fallsToCandidatesThenEmpty() {
        val slots = defaultSlotsFor(
            has = { it == "com.android.camera2" || it == "com.tencent.mm" || it == "com.android.settings" },
            dialerPkg = "org.gone.dialer",
            cameraPkg = "com.android.camera2"
        )
        assertEquals("", slots[0]) // 解析结果 has()==false,候选也全缺 → 置空
        assertEquals("com.android.camera2", slots[1])
        assertEquals(5, slots.size)
    }

    @Test
    fun wechatMissing_index2Empty_othersUnaffected() {
        val slots = defaultSlotsFor(
            has = { it != "com.tencent.mm" },
            dialerPkg = "org.custom.dialer",
            cameraPkg = "org.custom.camera"
        )
        assertEquals(
            listOf("org.custom.dialer", "org.custom.camera", "", "com.android.settings", ""),
            slots
        )
        assertEquals(5, slots.size)
    }
}

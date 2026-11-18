package com.neal.suping

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * 滑动方向与响应性回归(spec 2026-11-18 §5.1):
 * 左滑=目录序前一张,右滑=下一张;第二滑不被上一滑的慢壁纸同步卡住。
 */
class BrowseDirectionTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun readId(): String {
        val node = rule.onAllNodesWithText("id=", substring = true)[0].fetchSemanticsNode()
        val txt = node.config[SemanticsProperties.Text].joinToString { it.text }
        return Regex("id=([^ ]+)").find(txt)!!.groupValues[1]
    }

    private fun catalogIds(): List<String> =
        (rule.activity.application as SupingApp).rotationController.catalogIds

    /** 等 id 稳定(覆盖启动恢复/灭屏轮换收尾),超时返回当前值。 */
    private fun waitStableId(timeoutMs: Long = 8000): String {
        var last = readId()
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(400)
            val cur = readId()
            if (cur == last) return cur
            last = cur
        }
        return last
    }

    /** 左滑=前一张,右滑=下一张(右滑后应回到基准画)。 */
    @Test
    fun swipeLeftShowsPreviousSwipeRightShowsNext() {
        rule.waitForIdle()
        Thread.sleep(3000)
        val ids = catalogIds()
        val base = waitStableId()
        val baseIdx = ids.indexOf(base)
        assertEquals("基准画应在目录内", true, baseIdx >= 0)

        rule.onRoot().performTouchInput {
            swipe(start = Offset(width * 0.8f, height * 0.5f), end = Offset(width * 0.2f, height * 0.5f), durationMillis = 300)
        }
        Thread.sleep(1000)
        assertEquals("左滑应为前一张", ids[(baseIdx - 1).mod(ids.size)], waitStableId())

        rule.onRoot().performTouchInput {
            swipe(start = Offset(width * 0.2f, height * 0.5f), end = Offset(width * 0.8f, height * 0.5f), durationMillis = 300)
        }
        Thread.sleep(1000)
        assertEquals("右滑应回到基准画", base, waitStableId())
    }

    /** 响应性回归:连滑两张,第二滑不被第一滑的慢同步(实测>3s)卡住。 */
    @Test
    fun secondSwipeNotBlockedBySlowSync() {
        rule.waitForIdle()
        Thread.sleep(3000)
        val ids = catalogIds()
        val base = waitStableId()
        val baseIdx = ids.indexOf(base)

        repeat(2) {
            rule.onRoot().performTouchInput {
                swipe(start = Offset(width * 0.2f, height * 0.5f), end = Offset(width * 0.8f, height * 0.5f), durationMillis = 250)
            }
        }
        Thread.sleep(1500)
        assertEquals("两次右滑应即时落到下一张的下一张", ids[(baseIdx + 2).mod(ids.size)], readId())
    }
}

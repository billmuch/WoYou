package com.neal.suping

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/**
 * 滑动方向与响应性回归(spec 2026-11-18 §5.1):
 * 左滑=目录序前一张,右滑=下一张;第二滑不被上一滑的慢壁纸同步卡住。
 * 观测依赖 debug 浮层文本(id= 前缀)与 RotationController.catalogIds。
 */
class BrowseDirectionTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    /** 响应性预算:已知坏例(旧实现第二滑被慢壁纸写入卡住)实测 >3s,取其一半;
     *  新实现快路径毫秒级落地,余量充足。 */
    private companion object {
        const val RESPONSIVENESS_BUDGET_MS = 1500L
        const val STABLE_WINDOW_MS = 2000L
    }

    private fun readId(): String {
        val node = rule.onAllNodesWithText("id=", substring = true)[0].fetchSemanticsNode()
        val txt = node.config[SemanticsProperties.Text].joinToString { it.text }
        return Regex("id=([^ ]+)").find(txt)!!.groupValues[1]
    }

    private fun catalogIds(): List<String> =
        (rule.activity.application as SupingApp).rotationController.catalogIds

    /** 等 id 稳定:两次读数相隔 [STABLE_WINDOW_MS] 相等才判稳(跨过启动恢复/轮换收尾窗口);
     *  超时直接失败,不返回可能过期的读数。 */
    private fun waitStableId(timeoutMs: Long = 12_000): String {
        var last = readId()
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() + STABLE_WINDOW_MS < deadline) {
            Thread.sleep(STABLE_WINDOW_MS)
            val cur = readId()
            if (cur == last) return cur
            last = cur
        }
        throw AssertionError("id 未在 ${timeoutMs}ms 内稳定(最后读数 $last)")
    }

    /** 左滑=前一张,右滑=下一张(右滑后应回到基准画)。 */
    @Test
    fun swipeLeftShowsPreviousSwipeRightShowsNext() {
        rule.waitForIdle()
        Thread.sleep(3000)
        val ids = catalogIds()
        assumeTrue("目录至少3幅", ids.size >= 3)
        val base = waitStableId()
        val baseIdx = ids.indexOf(base)
        assertTrue("基准画应在目录内", baseIdx >= 0)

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
        assumeTrue("目录至少3幅", ids.size >= 3)
        val base = waitStableId()
        val baseIdx = ids.indexOf(base)
        assertTrue("基准画应在目录内", baseIdx >= 0)

        repeat(2) {
            rule.onRoot().performTouchInput {
                swipe(start = Offset(width * 0.2f, height * 0.5f), end = Offset(width * 0.8f, height * 0.5f), durationMillis = 250)
            }
        }
        Thread.sleep(RESPONSIVENESS_BUDGET_MS)
        assertEquals("两次右滑应即时落到下一张的下一张", ids[(baseIdx + 2).mod(ids.size)], readId())
    }

    /** 放大态顶到边界继续左拉 = 后退(方向翻转的另一半路径)。
     *  手势构造复用 PanBoundaryTest:捏合放大后连续单指左拖。
     *  每个手势至多触发一次翻页(松手结算),累计 1..5 步;只断言净方向为后退,不断言精确步数。 */
    @Test
    fun zoomedEdgeDragLeftGoesBackward() {
        rule.waitForIdle()
        Thread.sleep(3000)
        val ids = catalogIds()
        assumeTrue("目录至少3幅", ids.size >= 3)
        val base = waitStableId()
        val baseIdx = ids.indexOf(base)
        assertTrue("基准画应在目录内", baseIdx >= 0)

        rule.onRoot().performTouchInput {
            val w = width.toFloat()
            val h = height.toFloat()
            pinch(
                start0 = Offset(w * 0.45f, h * 0.5f),
                end0 = Offset(w * 0.08f, h * 0.5f),
                start1 = Offset(w * 0.55f, h * 0.5f),
                end1 = Offset(w * 0.92f, h * 0.5f),
                durationMillis = 1200
            )
        }
        Thread.sleep(1500)

        repeat(5) {
            rule.onRoot().performTouchInput {
                swipe(start = Offset(width * 0.85f, height * 0.5f), end = Offset(width * 0.1f, height * 0.5f), durationMillis = 400)
            }
            Thread.sleep(500)
        }
        Thread.sleep(1500)

        val after = waitStableId()
        assertTrue("放大态左拉应触发换画", after != base)
        val backwardSteps = (baseIdx - ids.indexOf(after)).mod(ids.size)
        assertTrue("左拉净方向应为后退,实际位移 $backwardSteps 步", backwardSteps in 1..5)
    }
}

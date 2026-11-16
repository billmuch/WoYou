package com.neal.suping

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * 复现:深度放大后平移,画面边界外出现黑边(应为画作其余部分)。
 */
class PanBoundaryTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        val bmp: Bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.filesDir
        File(dir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun readZ(): Pair<Float, Float> {
        val node = rule.onAllNodesWithText("z=", substring = true)[0].fetchSemanticsNode()
        val txt = node.config[SemanticsProperties.Text].joinToString { it.text }
        val z = Regex("z=([0-9.]+)").find(txt)!!.groupValues[1].toFloat()
        val zc = Regex("zcover=([0-9.]+)").find(txt)!!.groupValues[1].toFloat()
        return z to zc
    }

    /** 双指一起平移(模拟平移手势) */
    private fun twoFingerPan(dx: Float, dy: Float) {
        rule.onRoot().performTouchInput {
            val cx = width / 2f
            val cy = height / 2f
            advanceEventTime(100)
            down(0, Offset(cx - 100f, cy))
            down(1, Offset(cx + 100f, cy))
            advanceEventTime(50)
            // 分多步移动,模拟真实拖拽
            val steps = 20
            repeat(steps) { i ->
                val t = (i + 1) / steps.toFloat()
                moveTo(0, Offset(cx - 100f + dx * t, cy + dy * t))
                moveTo(1, Offset(cx + 100f + dx * t, cy + dy * t))
                advanceEventTime(30)
            }
            advanceEventTime(50)
            up(0)
            up(1)
        }
        Thread.sleep(800)
    }

    @Test
    fun zoomDeepThenPan() {
        Thread.sleep(3000)
        // 放大到接近 6x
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
        Thread.sleep(1800)
        val (z0, zc) = readZ()
        assertTrue("放大后 z=$z0 应>zcover=$zc", z0 > zc + 0.05f)
        shot("pan_0_zoomed.png")

        // 双指平移到极限
        twoFingerPan(-600f, 0f)
        shot("pan_1_right.png")
        twoFingerPan(-600f, 0f)
        shot("pan_2_right.png")
        twoFingerPan(0f, -600f)
        shot("pan_3_down.png")
        twoFingerPan(0f, -600f)
        shot("pan_4_down.png")
        Thread.sleep(500)
    }

    /** 放大态:单指平移;顶到边界继续横向拉 = 翻页。 */
    @Test
    fun singleFingerPanAndEdgeBrowse() {
        Thread.sleep(3000)
        // 放大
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
        Thread.sleep(1800)
        val (z0, zc0) = readZ()
        assertTrue("放大后 z=$z0 应>zcover=$zc0", z0 > zc0 + 0.05f)

        // 单指小拖:应平移(偏移变化)且不翻页
        rule.onRoot().performTouchInput {
            swipe(start = Offset(width * 0.5f, height * 0.5f), end = Offset(width * 0.35f, height * 0.5f), durationMillis = 400)
        }
        Thread.sleep(800)
        val (z1, zc1) = readZ()
        assertTrue("单指拖后仍应放大 z=$z1 zc=$zc1", z1 > zc1 + 0.05f)
        shot("sf_pan_1.png")

        // 单指连续大力向左拖:累积到边界后溢出 → 翻页 → 新画复位铺满(z==zcover)
        repeat(5) {
            rule.onRoot().performTouchInput {
                swipe(start = Offset(width * 0.85f, height * 0.5f), end = Offset(width * 0.1f, height * 0.5f), durationMillis = 400)
            }
            Thread.sleep(600)
        }
        Thread.sleep(1500)
        val (z2, zc2) = readZ()
        assertTrue("顶边翻页后应复位铺满 z=$z2 zc=$zc2", z2 <= zc2 + 0.05f)
        shot("sf_browse.png")
    }
}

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
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * 模拟器手势回归:双指捏合到下限应整幅入屏。
 * 断言:捏合后 zoomScale == 该画下限(contain/cover)。
 */
class PinchZoomTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        val bmp: Bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.filesDir
        File(dir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** 解析调试浮层 "scale=... img=...x... canvas=...x..." */
    private fun readOverlay(): Triple<Float, Pair<Int, Int>, Pair<Int, Int>> {
        val node = rule.onAllNodesWithText("scale=", substring = true)[0].fetchSemanticsNode()
        val txt = node.config[SemanticsProperties.Text].joinToString { it.text }
        val scale = Regex("scale=([0-9.]+)").find(txt)!!.groupValues[1].toFloat()
        val img = Regex("img=(\\d+)x(\\d+)").find(txt)!!.groupValues.let { it[1].toInt() to it[2].toInt() }
        val canvas = Regex("canvas=(\\d+)x(\\d+)").find(txt)!!.groupValues.let { it[1].toInt() to it[2].toInt() }
        return Triple(scale, img, canvas)
    }

    private fun pinchOutToFloor() {
        rule.onRoot().performTouchInput {
            val w = width.toFloat()
            val h = height.toFloat()
            pinch(
                start0 = Offset(w * 0.08f, h * 0.5f),
                end0 = Offset(w * 0.45f, h * 0.5f),
                start1 = Offset(w * 0.92f, h * 0.5f),
                end1 = Offset(w * 0.55f, h * 0.5f),
                durationMillis = 1500
            )
        }
        Thread.sleep(1500)
    }

    private fun assertAtFloor(tag: String) {
        val (scale, img, canvas) = readOverlay()
        val cover = max(canvas.first / img.first.toFloat(), canvas.second / img.second.toFloat())
        val contain = min(canvas.first / img.first.toFloat(), canvas.second / img.second.toFloat())
        val minScale = (contain / cover).coerceIn(0.2f, 1f)
        val msg = "$tag scale=$scale minScale=$minScale img=$img canvas=$canvas"
        println("PINCH_ASSERT $msg")
        assertTrue(msg, scale >= minScale - 0.02f && scale <= minScale + 0.02f)
    }

    @Test
    fun pinchOutAcrossPaintings() {
        Thread.sleep(3000)

        pinchOutToFloor()
        assertAtFloor("P0")
        shot("pinch_0.png")

        for (i in 1..5) {
            rule.onRoot().performTouchInput {
                swipeLeft(startX = width * 0.8f, endX = width * 0.2f, durationMillis = 300)
            }
            Thread.sleep(2500)
            pinchOutToFloor()
            assertAtFloor("P$i")
            shot("pinch_$i.png")
        }
        Thread.sleep(500)
    }

    /** 用户真实路径:先放大过 1.5x(触发 HD 层),再捏合到最小。 */
    @Test
    fun zoomInThenOutWithHdTier() {
        Thread.sleep(3000)
        // 放大到 ~2.6x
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
        Thread.sleep(1800) // HD 解码窗口
        var (s1, _, _) = readOverlay()
        assertTrue("放大后应>1.5 实际 $s1", s1 > 1.5f)
        shot("hd_in.png")

        pinchOutToFloor()
        assertAtFloor("HD")
        shot("hd_out.png")
    }
}

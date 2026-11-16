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

/**
 * 模拟器手势回归:缩放模型以「整幅入屏」为 z=1。
 * 断言:捏合缩小松手后 z==1(整幅);放大后 z>zcover。
 */
class PinchZoomTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        val bmp: Bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.filesDir
        File(dir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** 解析调试浮层 "z=... zcover=... img=...x... canvas=...x..." */
    private fun readOverlay(): Triple<Float, Float, String> {
        val node = rule.onAllNodesWithText("z=", substring = true)[0].fetchSemanticsNode()
        val txt = node.config[SemanticsProperties.Text].joinToString { it.text }
        val z = Regex("z=([0-9.]+)").find(txt)!!.groupValues[1].toFloat()
        val zcover = Regex("zcover=([0-9.]+)").find(txt)!!.groupValues[1].toFloat()
        val dims = Regex("img=(\\d+x\\d+) canvas=(\\d+x\\d+)").find(txt)!!.groupValues.let { it[1] + "/" + it[2] }
        return Triple(z, zcover, dims)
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

    private fun assertAtFit(tag: String) {
        val (z, zcover, dims) = readOverlay()
        val msg = "$tag z=$z zcover=$zcover $dims"
        println("PINCH_ASSERT $msg")
        assertTrue(msg, z >= 0.98f && z <= 1.02f)
    }

    @Test
    fun pinchOutAcrossPaintings() {
        Thread.sleep(3000)

        pinchOutToFloor()
        assertAtFit("P0")
        shot("pinch_0.png")

        for (i in 1..5) {
            rule.onRoot().performTouchInput {
                swipeLeft(startX = width * 0.8f, endX = width * 0.2f, durationMillis = 300)
            }
            Thread.sleep(2500)
            pinchOutToFloor()
            assertAtFit("P$i")
            shot("pinch_$i.png")
        }
        Thread.sleep(500)
    }

    /** 用户真实路径:先放大(触发 HD 层),再捏合缩小。 */
    @Test
    fun zoomInThenOutWithHdTier() {
        Thread.sleep(3000)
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
        val (z1, zc, _) = readOverlay()
        assertTrue("放大后应超过铺满 实际 z=$z1 zcover=$zc", z1 > zc + 0.05f)
        shot("hd_in.png")

        pinchOutToFloor()
        assertAtFit("HD")
        shot("hd_out.png")
    }
}

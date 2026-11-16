package com.neal.suping.ui

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 墨色底:壁纸缺位/渐隐时的兜底背景。 */
internal val Ink = Color(0xFF161310)

@Composable
internal fun DockBar(
    slots: List<String>,
    compact: Boolean,
    onSlotClick: (Int) -> Unit,
    onLongPressSlot: (Int) -> Unit
) {
    val iconSize = if (compact) 22.dp else 24.dp
    val hitSize = if (compact) 44.dp else 48.dp // 触控区保持,视觉小不影响点按
    val spacing = if (compact) 24.dp else 30.dp
    Row(
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.widthIn(max = if (compact) Dp.Unspecified else 560.dp)
    ) {
        slots.forEachIndexed { i, pkg ->
            DockIcon(
                pkg = pkg,
                size = iconSize,
                hitSize = hitSize,
                onClick = { onSlotClick(i) },
                onLongClick = { onLongPressSlot(i) }
            )
        }
    }
}

@Composable
private fun DockIcon(
    pkg: String,
    size: Dp,
    hitSize: Dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val context = LocalContext.current
    // 显式像素尺寸:畸形第三方图标(超大/≤0 内在尺寸)不至于崩溃或 OOM
    val px = with(LocalDensity.current) { size.roundToPx() }
    val drawable by produceState<Drawable?>(null, pkg) {
        value = null // 先清旧图标,避免 A→B 替换时短暂显示 A 的图
        value = if (pkg.isEmpty()) null
        else withContext(Dispatchers.IO) { iconFor(context, pkg) }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(hitSize)
            .pointerInput(pkg) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = { onLongClick() }
                )
            }
    ) {
        when {
            pkg.isEmpty() -> DashedAddCircle(size)
            drawable != null -> Image(
                bitmap = drawable!!.toBitmap(px, px).asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                // 圆形遮罩:自适应图标不再方角直出,更圆润柔和
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
            else -> Box(
                Modifier
                    .size(size)
                    .background(Color.DarkGray.copy(alpha = 0.5f), CircleShape)
            )
        }
    }
}

@Composable
private fun DashedAddCircle(size: Dp) {
    val tint = Color.White.copy(alpha = 0.85f)
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        val strokePx = with(LocalDensity.current) { 2.dp.toPx() }
        Canvas(Modifier.size(size)) {
            // DrawScope.size(Size)会遮蔽 Dp 参数,用 this.size 推导
            val radius = this.size.minDimension / 2 - strokePx
            drawCircle(
                color = tint,
                radius = radius,
                center = Offset(this.size.width / 2, this.size.height / 2),
                style = Stroke(
                    width = strokePx,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                )
            )
        }
        Icon(Icons.Default.Add, contentDescription = "添加应用", tint = tint)
    }
}

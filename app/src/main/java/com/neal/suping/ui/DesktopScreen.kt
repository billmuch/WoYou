package com.neal.suping.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neal.suping.SupingApp
import com.neal.suping.engine.AssetDecoder
import com.neal.suping.engine.DockSlots
import com.neal.suping.engine.Wallpaper
import kotlinx.coroutines.Dispatchers
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DesktopScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as SupingApp
    val wallpaper by app.rotationController.current.collectAsState()

    val repo = app.settingsRepo
    val scope = rememberCoroutineScope()
    var slots by remember { mutableStateOf(List(DockSlots.SIZE) { "" }) }
    var pickerSlot by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        val saved = repo.loadDock()
        slots = saved ?: defaultSlots(context).also { repo.saveDock(it) }
    }

    fun updateSlot(index: Int, pkg: String) {
        slots = slots.toMutableList().also { it[index] = pkg }
        scope.launch { repo.saveDock(slots) }
    }

    var showExitDialog by remember { mutableStateOf(false) }
    var totalDrag by remember { mutableFloatStateOf(0f) }
    var totalDx by remember { mutableFloatStateOf(0f) }
    val thresholdPx = with(LocalDensity.current) { 80.dp.toPx() }
    var iconsVisible by remember { mutableStateOf(true) }

    // 双指缩放/平移壁纸,赏画局部
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var zoomOffset by remember { mutableStateOf(Offset.Zero) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var imgDims by remember { mutableStateOf(IntSize.Zero) }
    val animScope = rememberCoroutineScope()
    var snapJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val config = LocalConfiguration.current

    // 渲染钳制:无论状态历史如何(吸附动画/换画竞态/HD切换),显示值永远落在 [整幅, 6x]
    val minScale = if (imgDims.width > 0 && canvasSize.width > 0) {
        val cover = max(
            canvasSize.width / imgDims.width.toFloat(),
            canvasSize.height / imgDims.height.toFloat()
        )
        val contain = min(
            canvasSize.width / imgDims.width.toFloat(),
            canvasSize.height / imgDims.height.toFloat()
        )
        (contain / cover).coerceIn(0.2f, 1f)
    } else 1f
    val renderScale = zoomScale.coerceIn(minScale, 6f)
    val renderMaxX = if (imgDims.width > 0 && canvasSize.width > 0) {
        val cover = max(
            canvasSize.width / imgDims.width.toFloat(),
            canvasSize.height / imgDims.height.toFloat()
        )
        ((imgDims.width * cover * renderScale - canvasSize.width) / 2f).coerceAtLeast(0f)
    } else 0f
    val renderMaxY = if (imgDims.width > 0 && canvasSize.width > 0) {
        val cover = max(
            canvasSize.width / imgDims.width.toFloat(),
            canvasSize.height / imgDims.height.toFloat()
        )
        ((imgDims.height * cover * renderScale - canvasSize.height) / 2f).coerceAtLeast(0f)
    } else 0f
    val renderOffset = Offset(
        zoomOffset.x.coerceIn(-renderMaxX, renderMaxX),
        zoomOffset.y.coerceIn(-renderMaxY, renderMaxY)
    )
    // 换画或折叠形态变化时复位
    LaunchedEffect(wallpaper?.id, config) {
        android.util.Log.d("ZDBG", "reset: wp=${wallpaper?.id}")
        zoomScale = 1f
        zoomOffset = Offset.Zero
    }
    // 图像/画布尺寸更新时,按新下限重新钳制(修复换画瞬间用旧尺寸算下限的残留)
    LaunchedEffect(imgDims, canvasSize) {
        if (imgDims.width > 0 && canvasSize.width > 0) {
            val cover = max(
                canvasSize.width / imgDims.width.toFloat(),
                canvasSize.height / imgDims.height.toFloat()
            )
            val contain = min(
                canvasSize.width / imgDims.width.toFloat(),
                canvasSize.height / imgDims.height.toFloat()
            )
            val minScale = (contain / cover).coerceIn(0.2f, 1f)
            android.util.Log.d("ZDBG", "heal: $zoomScale -> ${zoomScale.coerceIn(minScale, 6f)} min=$minScale dims=$imgDims")
            zoomScale = zoomScale.coerceIn(minScale, 6f)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink)
            .onSizeChanged { canvasSize = it }
    ) {
        // 手势挂壁纸层,且 dock 条吸收竖向拖动:dock 区域上滑不触发退出
        WallpaperLayer(
            wallpaper = wallpaper,
            zoomScale = renderScale,
            zoomOffset = renderOffset,
            onBitmap = { imgDims = it },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    // 双指变换:捏合缩放 + 双指拖移;单指事件不消费,留给退出/点按手势
                    // 缩放下限 = 整幅入屏(横幅长卷可缩小看全画),上限 6x 看局部
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var twoFinger = false
                        var gestureStartScale = 1f
                        do {
                            val event = awaitPointerEvent()
                            if (event.changes.count { it.pressed } >= 2) {
                                if (!twoFinger) {
                                    snapJob?.cancel()
                                    twoFinger = true
                                    gestureStartScale = zoomScale
                                }
                                var newScale = zoomScale * event.calculateZoom()
                                if (imgDims.width > 0 && canvasSize.width > 0) {
                                    val cover = max(
                                        canvasSize.width / imgDims.width.toFloat(),
                                        canvasSize.height / imgDims.height.toFloat()
                                    )
                                    val contain = min(
                                        canvasSize.width / imgDims.width.toFloat(),
                                        canvasSize.height / imgDims.height.toFloat()
                                    )
                                    val minScale = (contain / cover).coerceIn(0.2f, 1f)
                                    newScale = newScale.coerceIn(minScale, 6f)
                                    zoomScale = newScale
                                    val paintedW = imgDims.width * cover * newScale
                                    val paintedH = imgDims.height * cover * newScale
                                    val maxX = ((paintedW - canvasSize.width) / 2f).coerceAtLeast(0f)
                                    val maxY = ((paintedH - canvasSize.height) / 2f).coerceAtLeast(0f)
                                    val pan = event.calculatePan()
                                    zoomOffset = Offset(
                                        (zoomOffset.x + pan.x).coerceIn(-maxX, maxX),
                                        (zoomOffset.y + pan.y).coerceIn(-maxY, maxY)
                                    )
                                } else {
                                    zoomScale = newScale.coerceIn(1f, 6f)
                                }
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        // 松手吸附:按手势净方向判定——净缩小→整幅,净放大→铺满(与落点数值无关,避免边界抖动)
                        if (twoFinger && imgDims.width > 0 && canvasSize.width > 0 && zoomScale < 1.01f) {
                            val cover = max(
                                canvasSize.width / imgDims.width.toFloat(),
                                canvasSize.height / imgDims.height.toFloat()
                            )
                            val contain = min(
                                canvasSize.width / imgDims.width.toFloat(),
                                canvasSize.height / imgDims.height.toFloat()
                            )
                            val minScale = (contain / cover).coerceIn(0.2f, 1f)
                            val target = if (zoomScale < gestureStartScale) minScale else 1f
                            if (target < 1f) zoomOffset = Offset.Zero
                            val from = zoomScale
                            snapJob = animScope.launch {
                                androidx.compose.animation.core.animate(
                                    initialValue = from,
                                    targetValue = target,
                                    animationSpec = androidx.compose.animation.core.tween(250)
                                ) { v, _ -> zoomScale = v }
                            }
                        }
                    }
                }
                .pointerInput(thresholdPx) {
                    detectVerticalDragGestures(
                        onDragStart = { totalDrag = 0f },
                        onDragEnd = {
                            if (-totalDrag >= thresholdPx) showExitDialog = true
                            totalDrag = 0f
                        },
                        onDragCancel = { totalDrag = 0f }
                    ) { _, dy -> totalDrag += dy }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { totalDx = 0f },
                        onDragEnd = {
                            // 1 倍时左右滑动按目录序换图;放大时单指横滑不动作(平移是双指)
                            if (zoomScale <= 1.01f) {
                                if (totalDx <= -thresholdPx) app.rotationController.browse(+1)
                                else if (totalDx >= thresholdPx) app.rotationController.browse(-1)
                            }
                            totalDx = 0f
                        },
                        onDragCancel = { totalDx = 0f }
                    ) { _, dx -> totalDx += dx }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        // 单击壁纸:切换 dock 图标显示/隐藏(纯净模式)
                        onTap = { iconsVisible = !iconsVisible },
                        // 双击:复位缩放与位置
                        onDoubleTap = {
                            zoomScale = 1f
                            zoomOffset = Offset.Zero
                        },
                        onLongPress = {
                            val empty = slots.indexOfFirst { it.isEmpty() }
                            if (empty >= 0) {
                                pickerSlot = empty
                            } else {
                                Toast.makeText(context, "位置已满,长按要替换的图标", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
        )

        AnimatedVisibility(
            visible = iconsVisible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f))
                        )
                    )
                    // 吸收 dock 条(含图标)上起手的竖向拖动,事件不再落回壁纸层手势
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { _, _ -> }
                    }
                    .navigationBarsPadding()
                    .padding(vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                val compact = LocalConfiguration.current.screenWidthDp < 480
                DockBar(
                    slots = slots,
                    compact = compact,
                    onSlotClick = { i ->
                        val pkg = slots[i]
                        if (pkg.isEmpty()) pickerSlot = i
                        else launchAppOrToast(context, pkg)
                    },
                    onLongPressSlot = { i -> pickerSlot = i }
                )
            }
            }
        }
    }

    // 调试浮层:诊断缩放(仅 debug 构建;androidTest 依赖此文本读数)
    if (com.neal.suping.BuildConfig.DEBUG) {
        Text(
            text = "scale=${"%.3f".format(renderScale)} img=${imgDims.width}x${imgDims.height} canvas=${canvasSize.width}x${canvasSize.height}",
            color = Color.Yellow,
            fontSize = 12.sp,
            modifier = Modifier.statusBarsPadding().padding(start = 8.dp)
        )
    }

    if (showExitDialog) {
        ExitConfirmDialog(
            onConfirm = {
                showExitDialog = false
                openHomeSettings(context)
            },
            onDismiss = { showExitDialog = false }
        )
    }

    pickerSlot?.let { slotIdx ->
        AppPickerSheet(
            showClear = slots.getOrNull(slotIdx)?.isNotEmpty() == true,
            onPick = { pkg -> updateSlot(slotIdx, pkg); pickerSlot = null },
            onClear = { updateSlot(slotIdx, ""); pickerSlot = null },
            onDismiss = { pickerSlot = null }
        )
    }
}

@Composable
private fun WallpaperLayer(
    wallpaper: Wallpaper?,
    zoomScale: Float,
    zoomOffset: Offset,
    onBitmap: (IntSize) -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    Crossfade(targetState = wallpaper, animationSpec = tween(900), label = "wallpaper") { wp ->
        val target = with(LocalDensity.current) {
            maxOf(config.screenWidthDp, config.screenHeightDp).dp.toPx().toInt()
        }
        // 放大超过 1.5x 切换原图解码(相册式渐进清晰);退回低倍时自动回落省内存
        val hd = zoomScale > 1.5f
        val bitmap by produceState<ImageBitmap?>(null, wp?.id, target, hd) {
            value = wp?.let {
                withContext(Dispatchers.IO) {
                    var bmp = if (hd) AssetDecoder.decode(context, it, 8192, hd = true) else null
                    if (bmp == null) bmp = AssetDecoder.decode(context, it, target)
                    bmp?.asImageBitmap()
                }?.also {
                    android.util.Log.d("ZDBG", "dims: ${it.width}x${it.height}")
                    onBitmap(IntSize(it.width, it.height))
                }
            }
        }
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = wp?.title,
                contentScale = ContentScale.Crop,
                modifier = modifier.graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = zoomOffset.x
                    translationY = zoomOffset.y
                }
            )
        } else {
            Box(modifier = modifier.background(Ink))
        }
    }
}

@Composable
private fun ExitConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("回到系统桌面?") },
        text = { Text("将打开系统默认桌面选择页,选择 OriginOS 桌面即可退出素屏。") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("前往") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

private fun openHomeSettings(context: Context) {
    val primary = Intent(Settings.ACTION_HOME_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(primary)
    } catch (e: ActivityNotFoundException) {
        val fallback = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(fallback)
        } catch (_: Exception) {
            Toast.makeText(context, "无法打开默认桌面设置", Toast.LENGTH_SHORT).show()
        }
    }
}

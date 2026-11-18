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
import androidx.compose.ui.input.pointer.positionChange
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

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
    val thresholdPx = with(LocalDensity.current) { 80.dp.toPx() }
    var iconsVisible by remember { mutableStateOf(true) }

    // ═══ 缩放模型:z 以「整幅入屏」为 1 倍,zCover 为「铺满裁切」,范围 [1, 6] ═══
    // z = -1 表示未定(按铺满显示,桌面默认观感)
    var z by remember { mutableFloatStateOf(-1f) }
    var zoomOffset by remember { mutableStateOf(Offset.Zero) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var imgDims by remember { mutableStateOf(IntSize.Zero) }
    // 多指手势进行中:抑制单指滑动(退出/换图),避免双指张合被误判
    var multiTouch by remember { mutableStateOf(false) }
    val animScope = rememberCoroutineScope()
    var snapJob by remember { mutableStateOf<Job?>(null) }
    val config = LocalConfiguration.current

    val dimsOk = imgDims.width > 0 && canvasSize.width > 0
    val contain = if (dimsOk) {
        min(
            canvasSize.width / imgDims.width.toFloat(),
            canvasSize.height / imgDims.height.toFloat()
        )
    } else 1f
    val cover = if (dimsOk) {
        max(
            canvasSize.width / imgDims.width.toFloat(),
            canvasSize.height / imgDims.height.toFloat()
        )
    } else 1f
    val zCover = (cover / contain).coerceIn(1f, 6f)
    // 渲染终钳制:每帧按当前尺寸推导,不信任何状态历史
    val zr = (if (z < 0f) zCover else z).coerceIn(1f, 6f)
    val layerScale = contain * zr
    val renderMaxX = if (dimsOk) {
        ((imgDims.width * layerScale - canvasSize.width) / 2f).coerceAtLeast(0f)
    } else 0f
    val renderMaxY = if (dimsOk) {
        ((imgDims.height * layerScale - canvasSize.height) / 2f).coerceAtLeast(0f)
    } else 0f
    val renderOffset = Offset(
        zoomOffset.x.coerceIn(-renderMaxX, renderMaxX),
        zoomOffset.y.coerceIn(-renderMaxY, renderMaxY)
    )
    // 放大超过铺满 1.2 倍才需要原图(HD);整幅/铺满用基础图即可
    val hdWanted = zr > zCover * 1.2f

    // 换画或折叠形态变化时复位为铺满
    LaunchedEffect(wallpaper?.id, config) {
        z = -1f
        zoomOffset = Offset.Zero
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
            layerScale = layerScale,
            layerOffset = renderOffset,
            hd = hdWanted,
            onBitmap = { imgDims = it },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    // 双指变换:捏合缩放 + 双指拖移;单指事件不消费,留给退出/点按手势
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var twoFinger = false
                        var startZ = 1f
                        fun nowCover(): Float {
                            if (imgDims.width <= 0 || canvasSize.width <= 0) return 1f
                            val c = max(
                                canvasSize.width / imgDims.width.toFloat(),
                                canvasSize.height / imgDims.height.toFloat()
                            )
                            val t = min(
                                canvasSize.width / imgDims.width.toFloat(),
                                canvasSize.height / imgDims.height.toFloat()
                            )
                            return (c / t).coerceIn(1f, 6f)
                        }
                        do {
                            val event = awaitPointerEvent()
                            if (event.changes.count { it.pressed } >= 2) {
                                if (!twoFinger) {
                                    snapJob?.cancel()
                                    twoFinger = true
                                    multiTouch = true
                                    startZ = if (z < 0f) nowCover() else z
                                }
                                val cur = if (z < 0f) nowCover() else z
                                z = (cur * event.calculateZoom()).coerceIn(1f, 6f)
                                // 平移钳制:画不脱离视口
                                if (imgDims.width > 0 && canvasSize.width > 0) {
                                    val ct = min(
                                        canvasSize.width / imgDims.width.toFloat(),
                                        canvasSize.height / imgDims.height.toFloat()
                                    )
                                    val ls = ct * z.coerceIn(1f, 6f)
                                    val mX = ((imgDims.width * ls - canvasSize.width) / 2f).coerceAtLeast(0f)
                                    val mY = ((imgDims.height * ls - canvasSize.height) / 2f).coerceAtLeast(0f)
                                    val pan = event.calculatePan()
                                    zoomOffset = Offset(
                                        (zoomOffset.x + pan.x).coerceIn(-mX, mX),
                                        (zoomOffset.y + pan.y).coerceIn(-mY, mY)
                                    )
                                }
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        multiTouch = false
                        // 松手吸附:仅在铺满以下的「档位区」生效——净缩小→整幅(z=1),净放大→铺满(z=zCover);
                        // 超过铺满的放大位置自由停留,不回弹
                        val zc = nowCover()
                        if (twoFinger && z < zc - 0.02f) {
                            val target = if (z < startZ) 1f else zc
                            if (target <= 1.001f) zoomOffset = Offset.Zero
                            val from = z
                            snapJob = animScope.launch {
                                androidx.compose.animation.core.animate(
                                    initialValue = from,
                                    targetValue = target,
                                    animationSpec = androidx.compose.animation.core.tween(250)
                                ) { v, _ -> z = v }
                            }
                        }
                    }
                }
                // 统一单指手势:放大态=平移(顶边后继续横向拉=翻页);常态=上滑退出/横滑换图
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val first = awaitFirstDown(requireUnconsumed = false)
                        if (multiTouch) return@awaitEachGesture
                        var totalX = 0f
                        var totalY = 0f
                        var panned = false
                        var overX = 0f
                        loop@ while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.count { it.pressed } >= 2) break@loop // 转多指,交出
                            val ch = event.changes.firstOrNull { it.id == first.id } ?: break@loop
                            if (!ch.pressed) break@loop // 抬起,结算
                            if (imgDims.width <= 0 || canvasSize.width <= 0) break@loop
                            val cw = canvasSize.width.toFloat()
                            val chh = canvasSize.height.toFloat()
                            val iw = imgDims.width.toFloat()
                            val ih = imgDims.height.toFloat()
                            val ct = min(cw / iw, chh / ih)
                            val cv = max(cw / iw, chh / ih)
                            val zc = (cv / ct).coerceIn(1f, 6f)
                            val zEff = (if (z < 0f) zc else z).coerceIn(1f, 6f)
                            val zoomed = zEff > zc + 0.02f
                            val dx = ch.positionChange().x
                            val dy = ch.positionChange().y
                            if (zoomed) {
                                panned = true
                                val ls = ct * zEff
                                val mX = ((iw * ls - cw) / 2f).coerceAtLeast(0f)
                                val mY = ((ih * ls - chh) / 2f).coerceAtLeast(0f)
                                val proposedX = zoomOffset.x + dx
                                // 顶到边界后继续拉的溢出量累积,松手判定翻页
                                if (proposedX > mX) overX += proposedX - mX
                                if (proposedX < -mX) overX += proposedX + mX
                                zoomOffset = Offset(
                                    proposedX.coerceIn(-mX, mX),
                                    (zoomOffset.y + dy).coerceIn(-mY, mY)
                                )
                                ch.consume()
                            } else {
                                totalX += dx
                                totalY += dy
                                if (kotlin.math.abs(totalX) > 8f || kotlin.math.abs(totalY) > 8f) {
                                    ch.consume()
                                }
                            }
                        }
                        // 松手结算
                        if (imgDims.width > 0 && canvasSize.width > 0) {
                            val cw = canvasSize.width.toFloat()
                            val chh = canvasSize.height.toFloat()
                            val iw = imgDims.width.toFloat()
                            val ih = imgDims.height.toFloat()
                            val ct = min(cw / iw, chh / ih)
                            val cv = max(cw / iw, chh / ih)
                            val zc = (cv / ct).coerceIn(1f, 6f)
                            val zEff = (if (z < 0f) zc else z).coerceIn(1f, 6f)
                            if (panned) {
                                // 顶边后继续横向拉:方向与常规换图一致(左拉=前一幅,右拉=下一幅)
                                if (overX <= -thresholdPx) app.rotationController.browse(-1)
                                else if (overX >= thresholdPx) app.rotationController.browse(+1)
                            } else if (zEff <= zc + 0.02f) {
                                if (-totalY >= thresholdPx && -totalY >= kotlin.math.abs(totalX)) {
                                    showExitDialog = true
                                } else if (totalX <= -thresholdPx) {
                                    app.rotationController.browse(-1) // 左滑=前一幅
                                } else if (totalX >= thresholdPx) {
                                    app.rotationController.browse(+1) // 右滑=下一幅
                                }
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        // 单击壁纸:切换 dock 图标显示/隐藏(纯净模式)
                        onTap = { iconsVisible = !iconsVisible },
                        // 双击:复位为铺满
                        onDoubleTap = {
                            z = -1f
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
            text = "id=${wallpaper?.id ?: "-"} total=${app.rotationController.catalogSize} z=${"%.3f".format(zr)} zcover=${"%.3f".format(zCover)} off=${renderOffset.x.toInt()},${renderOffset.y.toInt()} img=${imgDims.width}x${imgDims.height} canvas=${canvasSize.width}x${canvasSize.height}",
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

/**
 * 壁纸层:ContentScale.None(1:1 像素)绘制,缩放/平移全部由 graphicsLayer 承担。
 * layerScale = contain * z——z=1 即整幅入屏(四边留黑),z=zCover 即铺满。
 */
@Composable
private fun WallpaperLayer(
    wallpaper: Wallpaper?,
    layerScale: Float,
    layerOffset: Offset,
    hd: Boolean,
    onBitmap: (IntSize) -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    Crossfade(targetState = wallpaper, animationSpec = tween(900), label = "wallpaper") { wp ->
        val target = with(LocalDensity.current) {
            maxOf(config.screenWidthDp, config.screenHeightDp).dp.toPx().toInt()
        }
        val bitmap by produceState<ImageBitmap?>(null, wp?.id, target, hd) {
            value = wp?.let {
                withContext(Dispatchers.IO) {
                    var bmp = if (hd) AssetDecoder.decode(context, it, 8192, hd = true) else null
                    if (bmp == null) bmp = AssetDecoder.decode(context, it, target)
                    bmp?.asImageBitmap()
                }?.also {
                    android.util.Log.d("ZDBG", "dims: ${it.width}x${it.height} hd=$hd")
                    onBitmap(IntSize(it.width, it.height))
                }
            }
        }
        val bmp = bitmap
        if (bmp != null) {
            // 自绘:显式 dstRect,缩放/平移全由本层数学决定,不依赖 painter 行为
            androidx.compose.foundation.Canvas(
                modifier = modifier.graphicsLayer {
                    scaleX = layerScale
                    scaleY = layerScale
                    translationX = layerOffset.x
                    translationY = layerOffset.y
                }
            ) {
                drawImage(
                    image = bmp,
                    srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                    srcSize = androidx.compose.ui.unit.IntSize(bmp.width, bmp.height),
                    dstOffset = androidx.compose.ui.unit.IntOffset(
                        ((size.width - bmp.width) / 2f).toInt(),
                        ((size.height - bmp.height) / 2f).toInt()
                    ),
                    dstSize = androidx.compose.ui.unit.IntSize(bmp.width, bmp.height)
                )
            }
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
        text = { Text("将打开系统默认桌面选择页,选择 OriginOS 桌面即可退出卧游。") },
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

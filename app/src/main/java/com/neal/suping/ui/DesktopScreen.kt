package com.neal.suping.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.neal.suping.SupingApp
import com.neal.suping.engine.AssetDecoder
import com.neal.suping.engine.DockSlots
import com.neal.suping.engine.Wallpaper
import kotlinx.coroutines.Dispatchers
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
    val thresholdPx = with(LocalDensity.current) { 80.dp.toPx() }
    var iconsVisible by remember { mutableStateOf(true) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink)
    ) {
        // 手势挂壁纸层,且 dock 条吸收竖向拖动:dock 区域上滑不触发退出
        WallpaperLayer(
            wallpaper = wallpaper,
            modifier = Modifier
                .fillMaxSize()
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
                    detectTapGestures(
                        // 单击壁纸:切换 dock 图标显示/隐藏(纯净模式)
                        onTap = { iconsVisible = !iconsVisible },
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
private fun WallpaperLayer(wallpaper: Wallpaper?, modifier: Modifier) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    Crossfade(targetState = wallpaper, animationSpec = tween(900), label = "wallpaper") { wp ->
        val target = with(LocalDensity.current) {
            maxOf(config.screenWidthDp, config.screenHeightDp).dp.toPx().toInt()
        }
        val bitmap by produceState<ImageBitmap?>(null, wp?.id, target) {
            value = wp?.let {
                withContext(Dispatchers.IO) {
                    AssetDecoder.decode(context, it, target)?.asImageBitmap()
                }
            }
        }
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = wp?.title,
                contentScale = ContentScale.Crop,
                modifier = modifier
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

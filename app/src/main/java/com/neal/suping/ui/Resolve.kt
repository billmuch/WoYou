package com.neal.suping.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.provider.MediaStore
import android.telecom.TelecomManager
import android.widget.Toast

data class AppEntry(val pkg: String, val label: String)

fun iconFor(context: Context, pkg: String): Drawable? = try {
    context.packageManager.getApplicationIcon(pkg)
} catch (e: PackageManager.NameNotFoundException) {
    null
}

fun queryLaunchable(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .asSequence()
        .mapNotNull { ri -> ri.activityInfo?.packageName?.let { pkg -> pkg to ri } }
        .distinctBy { it.first }
        .filter { it.first != context.packageName }
        .map { (pkg, ri) ->
            AppEntry(
                pkg = pkg,
                // 标签取自查询结果自带的 ResolveInfo,免去逐包 getApplicationInfo 的 N+1 与弃用 API
                label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
            )
        }
        .filter { it.label.isNotBlank() }
        .sortedBy { it.label }
        .toList()
}

/** 纯逻辑:按拨号/相机解析结果与候选包名生成默认 5 槽(缺失置空)。JVM 可测。 */
fun defaultSlotsFor(
    has: (String) -> Boolean,
    dialerPkg: String?,
    cameraPkg: String?
): List<String> {
    val dialer = dialerPkg?.takeIf { has(it) }
        ?: listOf("com.android.dialer", "com.android.contacts").firstOrNull { has(it) }
    val camera = cameraPkg?.takeIf { has(it) }
        ?: listOf("com.android.camera2", "com.vivo.camera", "com.android.camera").firstOrNull { has(it) }
    val wechat = "com.tencent.mm".takeIf { has(it) }
    val settings = "com.android.settings".takeIf { has(it) }
    return listOf(dialer ?: "", camera ?: "", wechat ?: "", settings ?: "", "")
}

/** 首启默认槽:电话、相机、微信、设置 + 1 空槽。缺失的置空。 */
fun defaultSlots(context: Context): List<String> {
    val pm = context.packageManager
    fun has(pkg: String) = try {
        pm.getLaunchIntentForPackage(pkg) != null
    } catch (e: Exception) {
        false
    }
    val dialerPkg = try {
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
    } catch (e: Exception) {
        null
    }
    val cameraPkg = try {
        Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).resolveActivity(pm)?.packageName
    } catch (e: Exception) {
        null
    }
    return defaultSlotsFor(::has, dialerPkg, cameraPkg)
}

fun launchAppOrToast(context: Context, pkg: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(pkg)
    if (intent == null) {
        Toast.makeText(context, "应用已卸载,长按图标可替换", Toast.LENGTH_SHORT).show()
        return
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        // ActivityNotFoundException 之外,vivo 应用锁等场景可能抛 SecurityException,统一降级提示
        Toast.makeText(context, "无法启动该应用", Toast.LENGTH_SHORT).show()
    }
}

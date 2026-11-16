package com.neal.suping.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory

object AssetDecoder {
    /**
     * 解码壁纸。[hd]=true 读 wallpapers_hd/ 原图,否则读 wallpapers/ 基础图;
     * 长边不超过 [targetMaxDim](inSampleSize 降采样)。失败返回 null。
     */
    fun decode(context: Context, wallpaper: Wallpaper, targetMaxDim: Int, hd: Boolean = false): Bitmap? {
        if (targetMaxDim <= 0) return null
        val path = (if (hd) "wallpapers_hd/" else "wallpapers/") + wallpaper.file
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetMaxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.assets.open(path).use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (e: Exception) {
            null
        }
    }
}

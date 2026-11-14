package com.neal.suping.engine

/** 屏幕宽高比 → 优先画幅集合。0.75 为折叠外屏与展开内屏的分界。 */
object OrientationPolicy {
    fun preferredFor(widthPx: Int, heightPx: Int): Set<Wallpaper.Orientation> {
        val aspect = widthPx.toFloat() / heightPx.toFloat()
        return if (aspect < 0.75f) {
            setOf(Wallpaper.Orientation.V, Wallpaper.Orientation.S)
        } else {
            setOf(Wallpaper.Orientation.S, Wallpaper.Orientation.H)
        }
    }
}

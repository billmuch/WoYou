package com.neal.suping.engine

import kotlin.random.Random

/** 洗牌队列选图:一轮不重图;按屏幕形态优先匹配画幅,耗尽回退队首。 */
class WallpaperSelector(
    private val catalog: List<Wallpaper>,
    private val queue: MutableList<String> = mutableListOf(),
    private val random: Random = Random.Default
) {
    init {
        if (queue.isEmpty()) refill()
    }

    val remaining: List<String> get() = queue.toList()

    fun next(preferred: Set<Wallpaper.Orientation>): Wallpaper {
        if (queue.isEmpty()) refill()
        val idx = queue.indexOfFirst { id ->
            catalog.firstOrNull { it.id == id }?.orientation in preferred
        }
        val takeAt = if (idx >= 0) idx else 0
        val id = queue.removeAt(takeAt)
        return catalog.first { it.id == id }
    }

    private fun refill() {
        queue.clear()
        queue.addAll(catalog.map { it.id }.shuffled(random))
    }
}

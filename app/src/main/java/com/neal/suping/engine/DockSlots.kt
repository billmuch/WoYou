package com.neal.suping.engine

/** dock 槽位的序列化/反序列化。恒定 5 槽,空槽为空串。 */
object DockSlots {
    const val SIZE = 5

    // 不变量:包名与画作 id 均不含逗号,故逗号拼接无损
    fun serialize(slots: List<String>): String = slots.joinToString(",")

    fun parse(raw: String?): List<String> {
        val list = raw?.split(",")?.map { it.trim() }.orEmpty()
        return List(SIZE) { i -> list.getOrNull(i).orEmpty() }
    }
}

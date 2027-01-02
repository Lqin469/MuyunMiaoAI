package com.muyun.miao.core.ai

/**
 * v0.6.3（Bug B31）：插话打断轮次尚未入账的 token 快照。
 * 存在内存 map 并同步落盘（MiaoStore.steer_carry）；进程被杀后重启可恢复并兜底入账，避免 token 丢失。
 */
data class SteerCarry(
    val inputTokens: Int,
    val outputTokens: Int,
    val cachedTokens: Int = 0,
    val model: String = "",
)

/** 编解码（纯函数，可单测）。格式：`convId:in:out:cached:model|...`，model 中的分隔符会被清洗。 */
object SteerCarryCodec {
    fun encode(map: Map<Long, SteerCarry>): String =
        map.entries.joinToString("|") { (id, c) ->
            val model = c.model.replace('|', ' ').replace(':', ' ').take(64)
            "$id:${c.inputTokens}:${c.outputTokens}:${c.cachedTokens}:$model"
        }

    fun decode(raw: String): Map<Long, SteerCarry> {
        if (raw.isBlank()) return emptyMap()
        val out = LinkedHashMap<Long, SteerCarry>()
        raw.split('|').forEach { part ->
            val f = part.split(':')
            if (f.size >= 4) {
                val id = f[0].toLongOrNull() ?: return@forEach
                out[id] = SteerCarry(
                    inputTokens = f[1].toIntOrNull() ?: 0,
                    outputTokens = f[2].toIntOrNull() ?: 0,
                    cachedTokens = f[3].toIntOrNull() ?: 0,
                    model = f.getOrNull(4).orEmpty(),
                )
            }
        }
        return out
    }
}

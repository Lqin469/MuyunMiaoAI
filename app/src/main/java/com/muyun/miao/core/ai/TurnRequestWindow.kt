package com.muyun.miao.core.ai

import com.muyun.miao.core.model.ChatMessage

/**
 * v0.5.6（Bug B7）：请求消息窗口增量构建（纯逻辑，可单测）。
 *
 * 主循环每步工具调用都要把「历史消息 + 本轮尾部（工具/助手消息）」送给模型。
 * 旧实现每步都从会话全量 `filter { ... }` 扫描数万条历史消息（大会话 O(n)）；
 * 现改为：轮次开始时快照历史前缀（引用数组，不再重扫/过滤），每步只过滤本轮尾部并拼接。
 */
object TurnRequestWindow {

    /**
     * @param history 本轮开始前的历史消息快照（不含本轮 AI 占位消息）
     * @param current 当前会话完整消息列表（仅追加/原地替换本轮尾部）
     * @param excludedIds 需排除的消息 id（当前占位助手消息 + 本轮跳过的重复说明）
     */
    fun build(
        history: List<ChatMessage>,
        current: List<ChatMessage>,
        excludedIds: Set<Long>,
    ): List<ChatMessage> {
        // O(1) 边界校验：历史被裁剪或首尾不一致即视为会话已重写，回退全量过滤（避免引入旧快照）
        val rewritten = current.size < history.size ||
            (history.isNotEmpty() && current.isNotEmpty() &&
                (current.first().id != history.first().id || current[history.size - 1].id != history.last().id))
        if (rewritten) {
            return if (excludedIds.isEmpty()) current else current.filter { it.id !in excludedIds }
        }
        val tail = if (current.size > history.size) current.subList(history.size, current.size) else emptyList()
        if (tail.isEmpty()) return history
        val out = ArrayList<ChatMessage>(history.size + tail.size)
        out.addAll(history)
        for (m in tail) if (m.id !in excludedIds) out.add(m)
        return out
    }
}

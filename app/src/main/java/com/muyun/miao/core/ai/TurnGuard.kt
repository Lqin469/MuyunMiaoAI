package com.muyun.miao.core.ai

/**
 * v0.6.7：轮次归属守卫（纯函数，可单测）。
 *
 * 背景：v0.6.0 起每个对话轮次有代际号 [activeTurnGen]，但旧轮次的兜底收口（finally / invokeOnCompletion /
 * 外层异常处理）仍会清理整会话的 streaming、把该会话所有 pending 助手写成「本轮执行已中断」，并暂停 AutoRun。
 * 当用户插话、排队续发或自动续跑使新轮次已在同一会话启动时，旧轮次的迟到收口会误杀新轮次（表现为
 * 「一发消息 0.1~0.2 秒内立刻中断」）。
 *
 * 规则：
 * - 旧代际（current 非空且 != gen）视为过期：只允许关掉旧 turnId 的执行态，不得碰会话级状态；
 * - current 为空（旧轮次已自行清理）或等于 gen：仍归自己清理。
 */
object TurnGuard {
    /** 传入的旧代际是否已过期（会话当前已由更新的轮次接管）。 */
    fun isStale(currentGen: Long?, gen: Long?): Boolean =
        gen != null && currentGen != null && currentGen != gen

    /** 该代际是否仍有权清理会话级状态（streaming / pending / AutoRun）。 */
    fun canCleanupConversationState(currentGen: Long?, gen: Long?): Boolean = !isStale(currentGen, gen)
}

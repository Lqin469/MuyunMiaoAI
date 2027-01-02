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
/** v0.6.8：同一会话收到新消息时的走向：直接新开轮次 / 排队 / 立即插话打断。 */
enum class SteerDecision { SEND_NEW, QUEUE, STEER }

object TurnGuard {
    /** 传入的旧代际是否已过期（会话当前已由更新的轮次接管）。 */
    fun isStale(currentGen: Long?, gen: Long?): Boolean =
        gen != null && currentGen != null && currentGen != gen

    /** 该代际是否仍有权清理会话级状态（streaming / pending / AutoRun）。 */
    fun canCleanupConversationState(currentGen: Long?, gen: Long?): Boolean = !isStale(currentGen, gen)

    /**
     * v0.6.8：同一会话收到新消息时的走向判定（纯函数，锁住 B58 竞态边界）。
     * - 内部 steer 续发 / 会话未在执行且不在插话等待 → 直接新开轮次；
     * - 标记 streaming 但既无活动任务也不在插话等待 → 幽灵 streaming，清理后直接新开轮次（自愈）；
     * - 正在执行（或插话等待期间有新消息）：用户要求排队或已有插话在等待（aborting）→ 排队，避免并发启动两个同会话轮次；
     * - 其余 → 立即插话打断当前生成。
     */
    fun decideIncoming(
        streaming: Boolean,
        hasActiveJob: Boolean,
        aborting: Boolean,
        steerRequest: Boolean = false,
        queueRequested: Boolean = false,
    ): SteerDecision = when {
        steerRequest -> SteerDecision.SEND_NEW
        !streaming && !aborting -> SteerDecision.SEND_NEW
        !hasActiveJob && !aborting -> SteerDecision.SEND_NEW
        queueRequested || aborting -> SteerDecision.QUEUE
        else -> SteerDecision.STEER
    }

    /**
     * v0.6.8：插话续发闸门 —— 等待旧任务 join 结束后，只有 abort 标记仍属于本会话（remove 返回 true）才允许启动新轮次；
     * 返回 false 表示等待期间被停止/删除/清理，必须放弃续发（不会「点了停止又自己跑起来」或给已删会话发消息）。
     */
    fun shouldContinueSteer(steerMarkStillOwned: Boolean): Boolean = steerMarkStillOwned
}

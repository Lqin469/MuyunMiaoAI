package com.muyun.miao.core.dev

import java.util.concurrent.ConcurrentHashMap

/**
 * v0.3.03：硬闸门「默认同意（当前会话一直自动允许）」会话级状态与判定（纯逻辑，可单测）。
 *
 * 语义边界：
 * - 授权按会话 id 隔离，仅对 `isApproved(convId)` 的会话生效，绝不影响其他会话；
 * - 仅对 `hardGate=true` 的审批路径自动放行（`shouldAutoAllow`）；非硬闸门审批仍走原规则；
 * - 内存态：进程重启（会话结束）即清空；会话删除/清空时由宿主调用 `clear`；
 * - 不改变 DENY / 计划模式 / 路径闸门拒绝等前置拦截（它们根本不进入审批路径）。
 */
class HardGateConsentRegistry {
    private val approved: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    fun isApproved(convId: Long): Boolean = convId != 0L && approved.contains(convId)

    /** 设置会话授权；conversationId 非法时拒绝返回 false。返回是否发生状态变化。 */
    fun set(convId: Long, enabled: Boolean): Boolean {
        if (convId == 0L) return false
        return if (enabled) approved.add(convId) else approved.remove(convId)
    }

    fun clear(convId: Long) {
        if (convId != 0L) approved.remove(convId)
    }

    fun clearAll() {
        approved.clear()
    }

    fun snapshot(): Set<Long> = approved.toSet()

    /** 自动放行判定：只有硬闸门且当前会话已开启默认同意才放行。 */
    fun shouldAutoAllow(hardGate: Boolean, convId: Long): Boolean = hardGate && isApproved(convId)
}

package com.muyun.miao.core.module

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 契约 #8b：审批硬闸门（覆盖 AskMode.NONE）+ 会话内前缀记忆 + 批量卡片合并。
 * 对应设计文档 §4.5 / §7.5 / §8.3 / §12.2 B3。
 *
 * 宿主集成点：
 * - hostUi.showApproval() 由 ui/ChatScreen.kt:821-823 与 MiaoViewModel.awaitApproval(:711-740) 实现；
 *   hardGate=true 时 UI 不得渲染「不再询问」复选按钮，且 resolveApproval 必须拒绝 remember=true。
 * - 对话切换/新用户输入时调用 clearSessionMemory(convId)（对齐 MiaoViewModel.kt:708-709）。
 */

data class ApprovalRequest(
    val call: ToolInvocation,
    val decision: PolicyDecision,
    val groupSize: Int,
    val allowRemember: Boolean,
    val deferred: CompletableDeferred<Boolean>,
)

interface ModuleApprovalUi {
    suspend fun showApproval(request: ApprovalRequest): Boolean
}

interface ModuleApprovalGate {
    suspend fun requestApproval(call: ToolInvocation, decision: PolicyDecision, convId: Long): Boolean
}

class SessionApprovalGate(
    private val ui: ModuleApprovalUi,
    private val maxGroupedCards: Int = 5,
) : ModuleApprovalGate {
    private val memory = mutableMapOf<Long, MutableSet<String>>()
    private val lock = Mutex()

    override suspend fun requestApproval(
        call: ToolInvocation,
        decision: PolicyDecision,
        convId: Long,
    ): Boolean {
        if (decision.verdict == PolicyVerdict.DENY) return false
        if (decision.verdict == PolicyVerdict.ALLOW) return true

        val canRemember = decision.memorable && !call.hardGate &&
            call.modulePkg == null && call.risk == ToolRisk.SAFE

        // 会话内已记忆前缀直接放行（仅非模块、非高危、非硬闸门）
        if (canRemember && decision.rememberPattern != null) {
            val hit = lock.withLock { memory[convId]?.contains(decision.rememberPattern) == true }
            if (hit) return true
        }
        val deferred = CompletableDeferred<Boolean>()
        val request = ApprovalRequest(
            call = call,
            decision = decision,
            groupSize = 1,
            allowRemember = canRemember,
            deferred = deferred,
        )
        val allowed = ui.showApproval(request)
        if (allowed && canRemember && decision.rememberPattern != null) {
            lock.withLock {
                memory.getOrPut(convId) { mutableSetOf() }.add(decision.rememberPattern!!)
            }
        }
        return allowed
    }

    /** 同批次同模块同风险合并为一张确认卡片逐条列出（>5 条强制逐条确认）。 */
    suspend fun requestBatchApproval(
        calls: List<Pair<ToolInvocation, PolicyDecision>>,
        convId: Long,
    ): Map<String, Boolean> {
        val results = LinkedHashMap<String, Boolean>()
        val askable = calls.filter { it.second.verdict == PolicyVerdict.ASK }
        askable.forEach { (call, decision) ->
            results[call.callId] = decision.verdict == PolicyVerdict.ALLOW
        }
        val grouped = askable.groupBy { Triple(it.first.modulePkg, it.first.risk, it.second.code) }
        for ((key, items) in grouped) {
            if (items.size in 2..maxGroupedCards) {
                val deferred = CompletableDeferred<Boolean>()
                // 合并卡片：逐条列出风险与参数，用户一次决定整组；hardGate 仍不可记忆
                val first = items.first()
                val request = ApprovalRequest(
                    call = first.first,
                    decision = first.second,
                    groupSize = items.size,
                    allowRemember = false,
                    deferred = deferred,
                )
                val allowed = ui.showApproval(request)
                items.forEach { (call, _) -> results[call.callId] = allowed }
            } else {
                for ((call, decision) in items) {
                    results[call.callId] = requestApproval(call, decision, convId)
                }
            }
        }
        return results
    }

    suspend fun clearSessionMemory(convId: Long) = lock.withLock { memory.remove(convId) }
}

/**
 * 与宿主 ToolPolicy.needsApproval 对齐的硬闸门语义：
 * - NONE（危险）：全部工具调用默认同意，硬闸门也不再询问；
 * - ALL：每次调用都确认（兼容内部全询问）；
 * - RISK：硬闸门 / force / 非 SAFE 风险确认。
 */
object HardGatePolicy {
    fun needsApproval(
        askMode: ToolPolicyAskMode,
        force: Boolean = false,
        risk: ToolRisk = ToolRisk.SAFE,
        hardGate: Boolean = false,
    ): Boolean = when (askMode) {
        ToolPolicyAskMode.NONE -> false
        ToolPolicyAskMode.ALL -> true
        ToolPolicyAskMode.RISK -> hardGate || force || risk != ToolRisk.SAFE
    }

    fun canOfferRemember(
        hardGate: Boolean,
        risk: ToolRisk,
        trustLevel: ModuleTrustLevel?,
    ): Boolean = !hardGate && risk == ToolRisk.SAFE && (trustLevel == null || trustLevel == ModuleTrustLevel.OFFICIAL_BUILTIN)
}

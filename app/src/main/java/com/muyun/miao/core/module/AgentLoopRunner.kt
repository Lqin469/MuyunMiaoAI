package com.muyun.miao.core.ai

import com.muyun.miao.core.module.ModuleManifestParser
import org.json.JSONObject

/**
 * 契约 #13a：纯逻辑 Agent 循环状态机（打转指纹、三重预算、取消副作用清单）。
 * 对应设计文档 §4.1 / §11.4 / §12.1 A4 / §13.1 #3 / §15.2 #13。
 *
 * 宿主集成点：
 * - MiaoViewModel.kt:3755 循环体与 :4025 顺序 for 替换为 AgentLoopRunner + ToolBatchScheduler；
 *   UI 仅订阅 LoopEvent，pendingSends/steerAbortConvIds/queuedSends/chatJobs 仍由 ViewModel 持有。
 * - AgentLoopPolicy.kt:19 增加 canExecuteToolCall(devRounds, turnBudget) 重载，保留旧双参兼容 21 个单测。
 */

object LoopBudgets {
    const val MAX_TOOL_STEPS = 60
    const val MAX_TURN_WALL_MS = 900_000L
    const val MAX_MODULE_CALLS_PER_TURN = 20
    const val MAX_MODULE_CALLS_PER_SESSION = 100
    const val MAX_MODULE_RESULT_CHARS_PER_TURN = 32_000
    const val MAX_SINGLE_MODULE_RESULT_CHARS = 16_000
    const val SPIN_WARN_THRESHOLD = 3
    const val SPIN_STOP_THRESHOLD = 5
    const val MODULE_SET_REWRITE_BUDGET = 2
}

enum class LoopStatus { RUNNING, AWAITING_APPROVAL, CORRECTION_INJECTED, TERMINATED, CANCELLED }

enum class LoopStopReason {
    NONE, STEP_BUDGET, WALL_BUDGET, MODULE_CALL_BUDGET, MODULE_RESULT_BUDGET,
    SPIN_DETECTED, DELIVERY_ACCEPTED, USER_CANCELLED, APPROVAL_REJECTED,
}

data class LoopState(
    val status: LoopStatus = LoopStatus.RUNNING,
    val stopReason: LoopStopReason = LoopStopReason.NONE,
    val step: Int = 0,
    val wallMs: Long = 0L,
    val moduleCalls: Int = 0,
    val moduleResultChars: Int = 0,
    val moduleSetRewrites: Int = 0,
    val lastFingerprint: String = "",
    val sameFingerprintStreak: Int = 0,
    val auditHashes: Set<String> = emptySet(),
    val sideEffects: List<String> = emptyList(),
    val correctionPrompt: String = "",
)

sealed class LoopAction {
    data class BatchStarted(val callCount: Int, val elapsedMs: Long) : LoopAction()
    data class ToolSucceeded(val tool: String, val args: JSONObject, val isModule: Boolean, val resultChars: Int) : LoopAction()
    data class ToolFailed(val tool: String, val args: JSONObject, val code: String) : LoopAction()
    data class SideEffectRecorded(val description: String) : LoopAction()
    data object ApprovalRequired : LoopAction()
    data object ApprovalRejected : LoopAction()
    data object CorrectionAcknowledged : LoopAction()
    data object DeliveryAccepted : LoopAction()
    data object UserCancelled : LoopAction()
    data object ModuleSetChanged : LoopAction()
    data class Tick(val elapsedMs: Long) : LoopAction()
}

object AgentLoopRunner {
    fun fingerprint(tool: String, args: JSONObject): String {
        val canonical = ModuleManifestParser.canonicalJson(JSONObject(args.toString()))
        return "$tool|$canonical"
    }

    /** 纯函数状态转移：覆盖预算、打转、审批、取消、副作用与终止，可直接穷举单测。 */
    fun reduce(state: LoopState, action: LoopAction): LoopState {
        if (state.status == LoopStatus.TERMINATED || state.status == LoopStatus.CANCELLED) return state
        return when (action) {
            is LoopAction.BatchStarted -> {
                val nextStep = state.step + action.callCount
                val nextWall = state.wallMs + action.elapsedMs.coerceAtLeast(0L)
                when {
                    nextStep > LoopBudgets.MAX_TOOL_STEPS -> terminate(state.copy(step = nextStep, wallMs = nextWall), LoopStopReason.STEP_BUDGET)
                    nextWall > LoopBudgets.MAX_TURN_WALL_MS -> terminate(state.copy(step = nextStep, wallMs = nextWall), LoopStopReason.WALL_BUDGET)
                    else -> state.copy(step = nextStep, wallMs = nextWall)
                }
            }
            is LoopAction.ToolSucceeded -> {
                val fp = fingerprint(action.tool, action.args)
                val streak = if (fp == state.lastFingerprint) state.sameFingerprintStreak + 1 else 1
                val moduleInc = if (action.isModule) 1 else 0
                val nextModuleCalls = state.moduleCalls + moduleInc
                val nextChars = state.moduleResultChars + (if (action.isModule) action.resultChars else 0)
                when {
                    nextModuleCalls > LoopBudgets.MAX_MODULE_CALLS_PER_TURN ->
                        terminate(state.copy(moduleCalls = nextModuleCalls), LoopStopReason.MODULE_CALL_BUDGET)
                    nextChars > LoopBudgets.MAX_MODULE_RESULT_CHARS_PER_TURN ->
                        terminate(state.copy(moduleResultChars = nextChars), LoopStopReason.MODULE_RESULT_BUDGET)
                    streak >= LoopBudgets.SPIN_STOP_THRESHOLD ->
                        terminate(state.copy(lastFingerprint = fp, sameFingerprintStreak = streak), LoopStopReason.SPIN_DETECTED)
                    streak >= LoopBudgets.SPIN_WARN_THRESHOLD ->
                        state.copy(
                            status = LoopStatus.CORRECTION_INJECTED,
                            lastFingerprint = fp,
                            sameFingerprintStreak = streak,
                            moduleCalls = nextModuleCalls,
                            moduleResultChars = nextChars,
                            correctionPrompt = "检测到连续 $streak 次相同工具与参数调用，请勿原地重复；换用不同参数或给出结论。",
                        )
                    else -> state.copy(
                        lastFingerprint = fp,
                        sameFingerprintStreak = streak,
                        moduleCalls = nextModuleCalls,
                        moduleResultChars = nextChars,
                    )
                }
            }
            is LoopAction.ToolFailed -> {
                val fp = fingerprint(action.tool, action.args)
                val streak = if (fp == state.lastFingerprint) state.sameFingerprintStreak + 1 else 1
                if (streak >= LoopBudgets.SPIN_STOP_THRESHOLD) {
                    terminate(state.copy(lastFingerprint = fp, sameFingerprintStreak = streak), LoopStopReason.SPIN_DETECTED)
                } else if (streak >= LoopBudgets.SPIN_WARN_THRESHOLD) {
                    state.copy(
                        status = LoopStatus.CORRECTION_INJECTED,
                        lastFingerprint = fp,
                        sameFingerprintStreak = streak,
                        correctionPrompt = "工具 ${action.tool} 已连续失败 $streak 次（${action.code}），请改用不同方案或说明阻塞。",
                    )
                } else {
                    state.copy(lastFingerprint = fp, sameFingerprintStreak = streak)
                }
            }
            is LoopAction.SideEffectRecorded -> state.copy(
                sideEffects = state.sideEffects + action.description,
                auditHashes = state.auditHashes + ModulePackageVerifierHash.of(action.description),
            )
            LoopAction.ApprovalRequired -> state.copy(status = LoopStatus.AWAITING_APPROVAL)
            LoopAction.ApprovalRejected -> terminate(state, LoopStopReason.APPROVAL_REJECTED)
            LoopAction.CorrectionAcknowledged -> state.copy(
                status = LoopStatus.RUNNING,
                correctionPrompt = "",
                sameFingerprintStreak = 0,
            )
            LoopAction.DeliveryAccepted -> terminate(state, LoopStopReason.DELIVERY_ACCEPTED)
            LoopAction.UserCancelled -> state.copy(status = LoopStatus.CANCELLED, stopReason = LoopStopReason.USER_CANCELLED)
            LoopAction.ModuleSetChanged -> state.copy(moduleSetRewrites = state.moduleSetRewrites + 1)
            is LoopAction.Tick -> {
                val nextWall = state.wallMs + action.elapsedMs.coerceAtLeast(0L)
                if (nextWall > LoopBudgets.MAX_TURN_WALL_MS) {
                    terminate(state.copy(wallMs = nextWall), LoopStopReason.WALL_BUDGET)
                } else state.copy(wallMs = nextWall)
            }
        }
    }

    private fun terminate(state: LoopState, reason: LoopStopReason): LoopState =
        state.copy(status = LoopStatus.TERMINATED, stopReason = reason)
}

/** 副作用去重指纹（用于取消后「已执行副作用清单」）。 */
object ModulePackageVerifierHash {
    fun of(text: String): String {
        val d = java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return d.joinToString("") { "%02x".format(it) }
    }
}

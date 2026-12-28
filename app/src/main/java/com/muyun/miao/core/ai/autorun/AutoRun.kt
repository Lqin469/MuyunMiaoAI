package com.muyun.miao.core.ai.autorun

import org.json.JSONArray
import org.json.JSONObject

/**
 * v0.3.00（15 全自动持续执行）：Run（一次用户需求）与 Segment（执行段）两层模型。
 * 段内配额（60 步 / 900s / 20 次模块调用）到顶只触发 CHECKPOINTING + 自动续接，不结束任务；
 * 只有任务级硬预算到顶才弹窗请求扩展；模型自称完成必须过 CompletionGate 三层校验。
 */
enum class RunStatus {
    PLANNING, EXECUTING, CHECKPOINTING, VERIFYING, WAITING_USER, SUSPENDED_BUDGET,
    PAUSED_BY_USER, PAUSED_RECOVERABLE, BLOCKED, COMPLETED, COMPLETED_PARTIAL, CANCELLED, FAILED;

    val terminal: Boolean get() = this == COMPLETED || this == COMPLETED_PARTIAL || this == CANCELLED || this == FAILED
    val resumable: Boolean get() = this == PAUSED_BY_USER || this == PAUSED_RECOVERABLE || this == WAITING_USER || this == SUSPENDED_BUDGET || this == BLOCKED
}

enum class VerifyKind { FILE_EXISTS, COMMAND_EXIT, CONTENT_MATCH, JUDGE_RUBRIC, USER_ACCEPT }

data class AcceptanceCheck(
    val id: String,
    val description: String,
    val verifyBy: VerifyKind,
    val target: String = "",
    val expected: String = "",
)

data class RunSpec(
    val requirement: String,
    val deliverables: List<String> = emptyList(),
    val acceptance: List<AcceptanceCheck> = emptyList(),
    val constraints: List<String> = emptyList(),
    val assumptions: List<String> = emptyList(),
    val openQuestions: List<String> = emptyList(),
)

data class AcceptanceItemState(val id: String, val passed: Boolean = false, val detail: String = "")

data class SideEffect(val callId: String, val tool: String, val summary: String, val hash: String = "")

data class DecisionRecord(val question: String, val chosen: String, val automatic: Boolean = false, val ts: Long = 0L)

data class RunCheckpoint(
    val runId: String,
    val segmentIndex: Int,
    val createdAt: Long,
    val acceptedIds: List<String> = emptyList(),
    val completedSteps: List<String> = emptyList(),
    val pendingSteps: List<String> = emptyList(),
    val sideEffects: List<SideEffect> = emptyList(),
    val decisions: List<DecisionRecord> = emptyList(),
    val openGaps: List<String> = emptyList(),
    val artifactHashes: Map<String, String> = emptyMap(),
    val nextActionHint: String = "",
    val lastError: String? = null,
)

data class BudgetUsage(
    val steps: Int = 0,
    val wallMs: Long = 0L,
    val moduleCalls: Int = 0,
    val tokens: Long = 0L,
    val segments: Int = 0,
)

data class RunState(
    val runId: String,
    val conversationId: Long,
    val specVersion: Int = 1,
    val spec: RunSpec,
    val status: RunStatus = RunStatus.PLANNING,
    val segmentIndex: Int = 0,
    val completionFailCount: Int = 0,
    val restartCount: Int = 0,
    val budgetUsed: BudgetUsage = BudgetUsage(),
    val checklist: List<AcceptanceItemState> = emptyList(),
    val lastCheckpoint: RunCheckpoint? = null,
    val pendingDecisionId: String? = null,
    val decisionLog: List<DecisionRecord> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val finishedAt: Long? = null,
    val lastError: String? = null,
)

object AutoRunConfig {
    const val MAX_TOOL_STEPS_PER_SEGMENT = 60
    const val SEGMENT_WALL_MS = 900_000L
    const val MAX_MODULE_CALLS_PER_SEGMENT = 20
    /**
     * v0.3.07（D19 已裁决：与 Aiqyll / dsh-Go 持续执行同款）：
     * 不设任务级硬预算 —— 0 表示不限段数 / 不限墙钟；持续执行直到验收通过、用户停止或打转/验收阻断。
     * 段内软配额（60 步 / 900s / 20 次模块调用）到顶仅落检查点并自动续接下一段，不结束任务。
     * 0 之外的正数仅供单测或未来可选配置使用（有限上限时才会走 SUSPENDED_BUDGET 弹窗）。
     */
    const val MAX_SEGMENTS_PER_RUN = 0
    const val MAX_TASK_WALL_MS = 0L
    const val COMPLETION_FAIL_MAX = 3
    const val NO_PROGRESS_SEGMENTS = 2
    const val CHECKPOINT_EVERY_STEPS = 5
    const val AUTO_RECOVERY_MAX = 2
}

sealed interface RunEvent {
    data object PLAN_READY : RunEvent
    data object PLAN_NEEDS_USER : RunEvent
    data object SEGMENT_BUDGET_REACHED : RunEvent
    data object CHECKPOINT_SAVED : RunEvent
    data object TASK_BUDGET_HARD : RunEvent
    data object DECISION_REQUIRED : RunEvent
    data object DECISION_ANSWERED : RunEvent
    data object MODEL_DONE : RunEvent
    data object VERIFY_OK : RunEvent
    data class VERIFY_GAPS(val gaps: List<String>) : RunEvent
    data object USER_STOP : RunEvent
    data object USER_CONTINUE : RunEvent
    data object USER_CANCEL : RunEvent
    data object PROCESS_DEATH : RunEvent
    data object RECOVERED : RunEvent
    data object BUDGET_EXTEND : RunEvent
    data object ACCEPT_PARTIAL : RunEvent
}

data class RunTransition(val status: RunStatus, val note: String = "")

/** 纯函数 Run 状态机：覆盖 §5.2 关键迁移；非法迁移保持原状态并返回 changed=false。 */
object AutoRunStateMachine {
    fun reduce(state: RunState, event: RunEvent): Pair<RunState, RunTransition> {
        val s = state.status
        fun move(next: RunStatus, note: String = "", mutate: (RunState) -> RunState = { it }): Pair<RunState, RunTransition> {
            val updated = mutate(state).copy(status = next, updatedAt = state.updatedAt + 1, finishedAt = if (next.terminal) state.updatedAt + 1 else null)
            return updated to RunTransition(next, note)
        }
        return when (event) {
            RunEvent.PLAN_READY -> when (s) {
                RunStatus.PLANNING, RunStatus.WAITING_USER -> move(RunStatus.EXECUTING, "plan ready")
                else -> state to RunTransition(s, "ignored")
            }
            RunEvent.PLAN_NEEDS_USER -> if (s == RunStatus.PLANNING) move(RunStatus.WAITING_USER) else state to RunTransition(s, "ignored")
            RunEvent.SEGMENT_BUDGET_REACHED -> if (s == RunStatus.EXECUTING) move(RunStatus.CHECKPOINTING, "segment budget") else state to RunTransition(s, "ignored")
            RunEvent.CHECKPOINT_SAVED -> if (s == RunStatus.CHECKPOINTING) move(RunStatus.EXECUTING, "auto continue", { st -> st.copy(segmentIndex = st.segmentIndex + 1, budgetUsed = st.budgetUsed.copy(segments = st.budgetUsed.segments + 1)) }) else state to RunTransition(s, "ignored")
            RunEvent.TASK_BUDGET_HARD -> if (s == RunStatus.CHECKPOINTING || s == RunStatus.EXECUTING) move(RunStatus.SUSPENDED_BUDGET, "task budget hard") else state to RunTransition(s, "ignored")
            RunEvent.DECISION_REQUIRED -> if (s in setOf(RunStatus.PLANNING, RunStatus.EXECUTING, RunStatus.CHECKPOINTING, RunStatus.VERIFYING)) move(RunStatus.WAITING_USER) else state to RunTransition(s, "ignored")
            RunEvent.DECISION_ANSWERED -> if (s == RunStatus.WAITING_USER) move(RunStatus.EXECUTING) else state to RunTransition(s, "ignored")
            RunEvent.MODEL_DONE -> if (s == RunStatus.EXECUTING) move(RunStatus.VERIFYING) else state to RunTransition(s, "ignored")
            RunEvent.VERIFY_OK -> if (s == RunStatus.VERIFYING) move(RunStatus.COMPLETED, "verified") else state to RunTransition(s, "ignored")
            is RunEvent.VERIFY_GAPS -> if (s == RunStatus.VERIFYING) {
                val fails = state.completionFailCount + 1
                if (fails >= AutoRunConfig.COMPLETION_FAIL_MAX) {
                    move(RunStatus.BLOCKED, "completion failed ${fails}x", { it.copy(completionFailCount = fails) })
                } else {
                    move(RunStatus.EXECUTING, "gaps fed back", {
                        val cp = it.lastCheckpoint ?: RunCheckpoint(
                            runId = it.runId, segmentIndex = it.segmentIndex, createdAt = it.updatedAt + 1,
                            acceptedIds = it.checklist.filter { c -> c.passed }.map { c -> c.id },
                        )
                        it.copy(
                            completionFailCount = fails, segmentIndex = it.segmentIndex + 1,
                            lastCheckpoint = cp.copy(openGaps = event.gaps),
                        )
                    })
                }
            } else state to RunTransition(s, "ignored")
            RunEvent.USER_STOP -> if (!s.terminal) move(RunStatus.PAUSED_BY_USER) else state to RunTransition(s, "ignored")
            RunEvent.USER_CONTINUE -> if (s == RunStatus.PAUSED_BY_USER || s == RunStatus.PAUSED_RECOVERABLE || s == RunStatus.WAITING_USER || s == RunStatus.SUSPENDED_BUDGET || s == RunStatus.BLOCKED) {
                move(RunStatus.EXECUTING, "resumed", { it.copy(segmentIndex = it.segmentIndex + 1) })
            } else state to RunTransition(s, "ignored")
            RunEvent.USER_CANCEL -> if (!s.terminal) move(RunStatus.CANCELLED) else state to RunTransition(s, "ignored")
            RunEvent.PROCESS_DEATH -> if (s == RunStatus.EXECUTING || s == RunStatus.CHECKPOINTING) move(RunStatus.PAUSED_RECOVERABLE) else state to RunTransition(s, "ignored")
            RunEvent.RECOVERED -> if (s == RunStatus.PAUSED_RECOVERABLE) {
                val restarts = state.restartCount + 1
                if (restarts > AutoRunConfig.AUTO_RECOVERY_MAX) move(RunStatus.WAITING_USER, "restart limit", { it.copy(restartCount = restarts) })
                else move(RunStatus.EXECUTING, "recovered", { it.copy(restartCount = restarts, segmentIndex = it.segmentIndex + 1) })
            } else state to RunTransition(s, "ignored")
            RunEvent.BUDGET_EXTEND -> if (s == RunStatus.SUSPENDED_BUDGET) move(RunStatus.EXECUTING, "budget extended", { it.copy(segmentIndex = it.segmentIndex + 1) }) else state to RunTransition(s, "ignored")
            RunEvent.ACCEPT_PARTIAL -> if (s in setOf(RunStatus.SUSPENDED_BUDGET, RunStatus.BLOCKED, RunStatus.WAITING_USER)) move(RunStatus.COMPLETED_PARTIAL) else state to RunTransition(s, "ignored")
        }
    }
}

sealed interface CompletionVerdict {
    data object Complete : CompletionVerdict
    data class Incomplete(val gaps: List<String>) : CompletionVerdict
    data class Blocked(val reason: String) : CompletionVerdict
}

/** 三层校验：交付校验（由调用方传入确定性结果）+ 验收单全 PASS + 一致性（无未决缺口）。 */
object CompletionGate {
    fun evaluate(
        state: RunState,
        deliveryOk: Boolean = true,
        deliveryGaps: List<String> = emptyList(),
    ): CompletionVerdict {
        if (!deliveryOk) {
            return CompletionVerdict.Incomplete(deliveryGaps.ifEmpty { listOf("交付物校验未通过") })
        }
        val passed = state.checklist.filter { it.passed }.map { it.id }.toSet()
        val open = state.spec.acceptance.filter { it.id !in passed }
        if (open.isNotEmpty()) {
            return CompletionVerdict.Incomplete(open.map { "${it.id}: ${it.description}" })
        }
        val pending = state.spec.acceptance.firstOrNull { it.verifyBy == VerifyKind.USER_ACCEPT }
        if (pending != null && state.checklist.none { it.id == pending.id && it.passed }) {
            return CompletionVerdict.Incomplete(listOf("${pending.id}: 等待用户确认"))
        }
        return if (state.checklist.size < state.spec.acceptance.size) {
            CompletionVerdict.Incomplete(state.spec.acceptance.filter { c -> state.checklist.none { it.id == c.id } }.map { "${it.id}: 尚未验证" })
        } else CompletionVerdict.Complete
    }
}

object ContinuationPromptBuilder {
    fun build(spec: RunSpec, checkpoint: RunCheckpoint?, segmentIndex: Int): String = buildString {
        append("【自动续接 · 第 ").append(segmentIndex + 1).append(" 段】\n")
        append("用户原始需求（逐字）：").append(spec.requirement).append('\n')
        val accepted = checkpoint?.acceptedIds.orEmpty()
        val pending = spec.acceptance.filter { it.id !in accepted }
        append("验收单状态：已通过 ").append(accepted.joinToString(",").ifBlank { "无" })
        append("；未完成 ").append(pending.joinToString(",") { it.id }.ifBlank { "无" }).append('\n')
        append("上一段检查点：已完成 ").append(checkpoint?.completedSteps.orEmpty().joinToString("；").ifBlank { "无" })
        append("；剩余 ").append(checkpoint?.pendingSteps.orEmpty().joinToString("；").ifBlank { "无" })
        append("；下一步建议 ").append(checkpoint?.nextActionHint.orEmpty().ifBlank { "继续完成未通过验收项" }).append('\n')
        append("已发生副作用（勿重复执行）：").append(checkpoint?.sideEffects.orEmpty().joinToString("；") { it.tool + ":" + it.summary }.ifBlank { "无" }).append('\n')
        append("已知决策/假定：").append((checkpoint?.decisions.orEmpty().map { it.chosen } + spec.assumptions).joinToString("；").ifBlank { "无" }).append('\n')
        append("最近错误/缺口：").append(checkpoint?.openGaps.orEmpty().joinToString("；").ifBlank { "无" }).append('\n')
        append("规则：除硬闸门或「必须用户决定」的问题外，不要向用户提问；按验收单继续执行。若达到段预算会再次自动续接，无需向用户说明。")
    }
}

/** `auto_runs_v1` 轻量持久化 JSON（最多保留 N 个未终态 + M 个终态摘要）。 */
object AutoRunsCodec {
    fun encode(runs: List<RunState>, keepActive: Int = 3, keepDone: Int = 10): String {
        val active = runs.filter { !it.status.terminal }.takeLast(keepActive)
        val done = runs.filter { it.status.terminal }.takeLast(keepDone)
        val arr = JSONArray()
        for (r in (active + done).distinctBy { it.runId }) {
            arr.put(JSONObject()
                .put("runId", r.runId).put("conversationId", r.conversationId)
                .put("specVersion", r.specVersion).put("requirement", r.spec.requirement)
                .put("deliverables", JSONArray(r.spec.deliverables))
                .put("acceptance", JSONArray().apply {
                    r.spec.acceptance.forEach { c ->
                        put(JSONObject().put("id", c.id).put("description", c.description)
                            .put("verifyBy", c.verifyBy.name).put("target", c.target).put("expected", c.expected))
                    }
                })
                .put("status", r.status.name).put("segmentIndex", r.segmentIndex)
                .put("completionFailCount", r.completionFailCount).put("restartCount", r.restartCount)
                .put("budgetUsed", JSONObject().put("steps", r.budgetUsed.steps).put("wallMs", r.budgetUsed.wallMs)
                    .put("moduleCalls", r.budgetUsed.moduleCalls).put("tokens", r.budgetUsed.tokens).put("segments", r.budgetUsed.segments))
                .put("checklist", JSONArray().apply {
                    r.checklist.forEach { c -> put(JSONObject().put("id", c.id).put("passed", c.passed).put("detail", c.detail)) }
                })
                .put("createdAt", r.createdAt).put("updatedAt", r.updatedAt)
                .put("finishedAt", r.finishedAt ?: JSONObject.NULL)
                .put("lastError", r.lastError ?: JSONObject.NULL)
                .put("decisionLog", JSONArray().apply {
                    r.decisionLog.forEach { d ->
                        put(JSONObject().put("question", d.question).put("chosen", d.chosen)
                            .put("automatic", d.automatic).put("ts", d.ts))
                    }
                })
                .put("pendingDecisionId", r.pendingDecisionId ?: JSONObject.NULL)
                .put("lastCheckpoint", r.lastCheckpoint?.let { cp ->
                    JSONObject()
                        .put("runId", cp.runId).put("segmentIndex", cp.segmentIndex).put("createdAt", cp.createdAt)
                        .put("acceptedIds", JSONArray(cp.acceptedIds))
                        .put("completedSteps", JSONArray(cp.completedSteps))
                        .put("pendingSteps", JSONArray(cp.pendingSteps))
                        .put("openGaps", JSONArray(cp.openGaps))
                        .put("nextActionHint", cp.nextActionHint)
                        .put("lastError", cp.lastError ?: JSONObject.NULL)
                        .put("sideEffects", JSONArray().apply {
                            cp.sideEffects.forEach { s ->
                                put(JSONObject().put("callId", s.callId).put("tool", s.tool)
                                    .put("summary", s.summary).put("hash", s.hash))
                            }
                        })
                        .put("decisions", JSONArray().apply {
                            cp.decisions.forEach { d ->
                                put(JSONObject().put("question", d.question).put("chosen", d.chosen)
                                    .put("automatic", d.automatic).put("ts", d.ts))
                            }
                        })
                        .put("artifactHashes", JSONObject(cp.artifactHashes as Map<*, *>))
                } ?: JSONObject.NULL))
        }
        return arr.toString()
    }

    fun decode(raw: String): List<RunState> {
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val checks = mutableListOf<AcceptanceCheck>()
            o.optJSONArray("acceptance")?.let { a ->
                for (j in 0 until a.length()) {
                    val c = a.optJSONObject(j) ?: continue
                    checks += AcceptanceCheck(
                        id = c.optString("id"), description = c.optString("description"),
                        verifyBy = runCatching { VerifyKind.valueOf(c.optString("verifyBy")) }.getOrDefault(VerifyKind.FILE_EXISTS),
                        target = c.optString("target"), expected = c.optString("expected"),
                    )
                }
            }
            val items = mutableListOf<AcceptanceItemState>()
            o.optJSONArray("checklist")?.let { a ->
                for (j in 0 until a.length()) {
                    val c = a.optJSONObject(j) ?: continue
                    items += AcceptanceItemState(c.optString("id"), c.optBoolean("passed"), c.optString("detail"))
                }
            }
            val b = o.optJSONObject("budgetUsed")
            RunState(
                runId = o.optString("runId"), conversationId = o.optLong("conversationId"),
                specVersion = o.optInt("specVersion", 1),
                spec = RunSpec(
                    requirement = o.optString("requirement"),
                    deliverables = o.optJSONArray("deliverables")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(),
                    acceptance = checks,
                ),
                status = runCatching { RunStatus.valueOf(o.optString("status")) }.getOrDefault(RunStatus.PAUSED_RECOVERABLE),
                segmentIndex = o.optInt("segmentIndex"),
                completionFailCount = o.optInt("completionFailCount"),
                restartCount = o.optInt("restartCount"),
                budgetUsed = BudgetUsage(
                    steps = b?.optInt("steps") ?: 0, wallMs = b?.optLong("wallMs") ?: 0L,
                    moduleCalls = b?.optInt("moduleCalls") ?: 0, tokens = b?.optLong("tokens") ?: 0L,
                    segments = b?.optInt("segments") ?: 0,
                ),
                checklist = items,
                createdAt = o.optLong("createdAt"), updatedAt = o.optLong("updatedAt"),
                finishedAt = if (o.has("finishedAt") && !o.isNull("finishedAt")) o.optLong("finishedAt") else null,
                lastError = if (o.has("lastError") && !o.isNull("lastError")) o.optString("lastError") else null,
                decisionLog = o.optJSONArray("decisionLog")?.let { a ->
                    (0 until a.length()).mapNotNull { j ->
                        val d = a.optJSONObject(j) ?: return@mapNotNull null
                        DecisionRecord(d.optString("question"), d.optString("chosen"), d.optBoolean("automatic"), d.optLong("ts"))
                    }
                }.orEmpty(),
                pendingDecisionId = if (o.has("pendingDecisionId") && !o.isNull("pendingDecisionId")) o.optString("pendingDecisionId") else null,
                lastCheckpoint = o.optJSONObject("lastCheckpoint")?.let { c ->
                    fun strList(key: String): List<String> = c.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
                    RunCheckpoint(
                        runId = c.optString("runId", o.optString("runId")),
                        segmentIndex = c.optInt("segmentIndex"),
                        createdAt = c.optLong("createdAt"),
                        acceptedIds = strList("acceptedIds"),
                        completedSteps = strList("completedSteps"),
                        pendingSteps = strList("pendingSteps"),
                        sideEffects = c.optJSONArray("sideEffects")?.let { a ->
                            (0 until a.length()).mapNotNull { j ->
                                val s = a.optJSONObject(j) ?: return@mapNotNull null
                                SideEffect(s.optString("callId"), s.optString("tool"), s.optString("summary"), s.optString("hash"))
                            }
                        }.orEmpty(),
                        decisions = c.optJSONArray("decisions")?.let { a ->
                            (0 until a.length()).mapNotNull { j ->
                                val d = a.optJSONObject(j) ?: return@mapNotNull null
                                DecisionRecord(d.optString("question"), d.optString("chosen"), d.optBoolean("automatic"), d.optLong("ts"))
                            }
                        }.orEmpty(),
                        openGaps = strList("openGaps"),
                        artifactHashes = c.optJSONObject("artifactHashes")?.let { h ->
                            h.keys().asSequence().associateWith { k -> h.optString(k) }
                        }.orEmpty(),
                        nextActionHint = c.optString("nextActionHint"),
                        lastError = if (c.has("lastError") && !c.isNull("lastError")) c.optString("lastError") else null,
                    )
                },
            )
        }
    }
}

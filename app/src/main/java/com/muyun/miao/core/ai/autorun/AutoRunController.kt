package com.muyun.miao.core.ai.autorun

/**
 * v0.3.01（15 全自动持续执行 §7）：Run/Segment 控制器 —— 把纯状态机、检查点与验收门接到宿主循环。
 * 本文件保持无 Android 依赖（仅 kotlin/JVM），便于单测；持久化由 MiaoStore 负责。
 */
sealed interface AutoRunOutcome {
    /** 验收通过 / 用户接受部分交付：Run 已进入终态。 */
    data class Done(val run: RunState) : AutoRunOutcome
    /** 自动续接：附带给模型的续接/缺口回喂提示（内部注入，不产生用户消息）。 */
    data class Continue(val run: RunState, val prompt: String, val segmentAdvanced: Boolean = false) : AutoRunOutcome
    /** 任务级硬预算到顶：需要弹窗让用户选择追加 / 部分交付 / 放弃。 */
    data class BudgetHard(val run: RunState) : AutoRunOutcome
    /** 同一缺口连续失败达上限 / 真实阻塞：需要用户拍板。 */
    data class Blocked(val run: RunState, val gaps: List<String>) : AutoRunOutcome
    /** 用户暂停，不自动续接。 */
    data class Paused(val run: RunState) : AutoRunOutcome
}

object AutoRunController {
    private var seq = 0

    /** 用户输入一次需求 → 创建 Run（PLANNING → PLAN_READY 直接进入 EXECUTING，规划在当前实现中为轻量验收单）。 */
    fun start(
        convId: Long,
        requirement: String,
        now: Long,
        deliverables: List<String> = emptyList(),
        acceptance: List<AcceptanceCheck> = emptyList(),
        constraints: List<String> = emptyList(),
        assumptions: List<String> = emptyList(),
    ): RunState {
        seq += 1
        val spec = RunSpec(
            requirement = requirement,
            deliverables = deliverables,
            acceptance = acceptance,
            constraints = constraints,
            assumptions = assumptions,
        )
        val base = RunState(
            runId = "run-$now-$seq",
            conversationId = convId,
            spec = spec,
            status = RunStatus.PLANNING,
            checklist = acceptance.map { AcceptanceItemState(it.id, false, "") },
            createdAt = now,
            updatedAt = now,
        )
        return AutoRunStateMachine.reduce(base, RunEvent.PLAN_READY).first
    }

    /** 记录一个已执行的副作用（幂等去重依据：工具 + 规范化摘要哈希）。 */
    fun recordSideEffect(run: RunState, sideEffect: SideEffect): RunState {
        val hash = sideEffect.hash.ifBlank { SideEffectHash.of(sideEffect.tool + "|" + sideEffect.summary) }
        if (run.lastCheckpoint?.sideEffects?.any { it.hash == hash } == true) return run
        val cp = run.lastCheckpoint ?: RunCheckpoint(run.runId, run.segmentIndex, run.updatedAt + 1)
        return run.copy(
            lastCheckpoint = cp.copy(sideEffects = (cp.sideEffects + sideEffect.copy(hash = hash)).takeLast(200)),
            updatedAt = run.updatedAt + 1,
        )
    }

    fun recordDecision(run: RunState, question: String, chosen: String, automatic: Boolean, now: Long): RunState {
        val record = DecisionRecord(question.take(120), chosen.take(160), automatic, now)
        val cp = run.lastCheckpoint ?: RunCheckpoint(run.runId, run.segmentIndex, now)
        return run.copy(
            decisionLog = (run.decisionLog + record).takeLast(80),
            lastCheckpoint = cp.copy(decisions = (cp.decisions + record).takeLast(80)),
            updatedAt = now,
        )
    }

    /** 验收项状态更新（供 CompletionGate 使用）。 */
    fun markAcceptance(run: RunState, id: String, passed: Boolean, detail: String = ""): RunState {
        val exists = run.checklist.any { it.id == id }
        val checklist = if (exists) {
            run.checklist.map { if (it.id == id) it.copy(passed = passed, detail = detail) else it }
        } else {
            run.checklist + AcceptanceItemState(id, passed, detail)
        }
        return run.copy(checklist = checklist, updatedAt = run.updatedAt + 1)
    }

    /**
     * 段内配额到顶（步数/墙钟/模块调用/上下文压缩）：不结束 Run —— 落检查点并自动开下一段。
     * v0.3.07（D19）：默认与 Aiqyll / dsh-Go 同款，不设任务级硬预算（maxSegments / maxTaskWallMs <= 0 表示不限），
     * 因此默认永远不会进入 SUSPENDED_BUDGET；仅显式传入有限上限时才触发预算挂起（保留给单测/可选配置）。
     */
    fun onSegmentReached(
        run: RunState,
        now: Long,
        completedSteps: List<String> = emptyList(),
        pendingSteps: List<String> = emptyList(),
        openGaps: List<String> = emptyList(),
        artifactHashes: Map<String, String> = emptyMap(),
        nextActionHint: String = "",
        lastError: String? = null,
        segmentUsage: BudgetUsage? = null,
        maxSegments: Int = AutoRunConfig.MAX_SEGMENTS_PER_RUN,
        maxTaskWallMs: Long = AutoRunConfig.MAX_TASK_WALL_MS,
    ): Pair<RunState, AutoRunOutcome> {
        var next = run
        if (segmentUsage != null) {
            next = next.copy(
                budgetUsed = next.budgetUsed.copy(
                    steps = next.budgetUsed.steps + segmentUsage.steps,
                    wallMs = next.budgetUsed.wallMs + segmentUsage.wallMs,
                    moduleCalls = next.budgetUsed.moduleCalls + segmentUsage.moduleCalls,
                    tokens = next.budgetUsed.tokens + segmentUsage.tokens,
                ),
                updatedAt = now,
            )
        }
        next = AutoRunStateMachine.reduce(next, RunEvent.SEGMENT_BUDGET_REACHED).first
        if (next.status != RunStatus.CHECKPOINTING) return next to AutoRunOutcome.Paused(next)

        // 任务级硬预算仅当显式配置了有限上限（>0）才检查；默认 0=不限（Aiqyll / dsh-Go 同款持续执行）
        val wouldExceedSegments = maxSegments > 0 && next.segmentIndex + 1 >= maxSegments
        val wallExceeded = maxTaskWallMs > 0L && next.budgetUsed.wallMs >= maxTaskWallMs
        if (wouldExceedSegments || wallExceeded) {
            val suspended = AutoRunStateMachine.reduce(next, RunEvent.TASK_BUDGET_HARD).first
            return suspended to AutoRunOutcome.BudgetHard(suspended)
        }

        val accepted = next.checklist.filter { it.passed }.map { it.id }
        val prevCp = next.lastCheckpoint
        val checkpoint = RunCheckpoint(
            runId = next.runId,
            segmentIndex = next.segmentIndex,
            createdAt = now,
            acceptedIds = accepted,
            completedSteps = (prevCp?.completedSteps.orEmpty() + completedSteps).distinct().takeLast(40),
            pendingSteps = pendingSteps.ifEmpty { prevCp?.pendingSteps.orEmpty() }.takeLast(40),
            sideEffects = prevCp?.sideEffects.orEmpty().takeLast(200),
            decisions = next.decisionLog,
            openGaps = openGaps,
            artifactHashes = artifactHashes,
            nextActionHint = nextActionHint,
            lastError = lastError,
        )
        next = next.copy(lastCheckpoint = checkpoint)
        next = AutoRunStateMachine.reduce(next, RunEvent.CHECKPOINT_SAVED).first
        val prompt = ContinuationPromptBuilder.build(next.spec, checkpoint, next.segmentIndex)
        return next to AutoRunOutcome.Continue(next, prompt, segmentAdvanced = true)
    }

    /**
     * 模型不再发起工具调用（给出最终答复）时运行 CompletionGate：
     * Complete → COMPLETED；Incomplete → 缺口回喂自动续接；第 3 次 / Blocked → 阻断待用户决策。
     */
    fun onModelDone(
        run: RunState,
        now: Long,
        deliveryOk: Boolean,
        deliveryGaps: List<String> = emptyList(),
    ): Pair<RunState, AutoRunOutcome> {
        var next = run
        if (next.status == RunStatus.EXECUTING) {
            next = AutoRunStateMachine.reduce(next, RunEvent.MODEL_DONE).first
        }
        if (next.status != RunStatus.VERIFYING) {
            return next to AutoRunOutcome.Paused(next)
        }
        val verdict = CompletionGate.evaluate(next, deliveryOk = deliveryOk, deliveryGaps = deliveryGaps)
        return when (verdict) {
            CompletionVerdict.Complete -> {
                val done = AutoRunStateMachine.reduce(next, RunEvent.VERIFY_OK).first
                done to AutoRunOutcome.Done(done)
            }
            is CompletionVerdict.Incomplete -> {
                val failNo = next.completionFailCount + 1
                val (moved, _) = AutoRunStateMachine.reduce(next, RunEvent.VERIFY_GAPS(verdict.gaps))
                val withGaps = moved.copy(
                    completionFailCount = failNo,
                    updatedAt = now,
                    lastError = verdict.gaps.firstOrNull(),
                    lastCheckpoint = (moved.lastCheckpoint ?: RunCheckpoint(next.runId, next.segmentIndex, now))
                        .copy(openGaps = verdict.gaps),
                )
                if (withGaps.status == RunStatus.BLOCKED) {
                    withGaps to AutoRunOutcome.Blocked(withGaps, verdict.gaps)
                } else {
                    withGaps to AutoRunOutcome.Continue(withGaps, gapFeedback(verdict.gaps, failNo), segmentAdvanced = false)
                }
            }
            is CompletionVerdict.Blocked -> {
                val blocked = next.copy(status = RunStatus.BLOCKED, updatedAt = now, lastError = verdict.reason)
                blocked to AutoRunOutcome.Blocked(blocked, listOf(verdict.reason))
            }
        }
    }

    /** 缺口回喂文案（不弹窗、不打断用户；保持简短）。 */
    fun gapFeedback(gaps: List<String>, failNo: Int): String = buildString {
        append("【验收未通过 · 第 ").append(failNo).append(" 次】未完成项：\n")
        gaps.forEach { append("· ").append(it).append('\n') }
        append("请继续补齐以上未完成项，不要重复已通过的步骤；必须实际调用工具推进，完成后给出最终交付说明。")
    }

    fun onUserStop(run: RunState, now: Long): RunState =
        AutoRunStateMachine.reduce(run.copy(updatedAt = now), RunEvent.USER_STOP).first

    /** 用户点「继续 / 接受部分交付 / 追加预算」后的恢复。 */
    fun onUserContinue(run: RunState, now: Long): RunState {
        val base = run.copy(updatedAt = now)
        return if (base.status == RunStatus.SUSPENDED_BUDGET) {
            AutoRunStateMachine.reduce(base, RunEvent.BUDGET_EXTEND).first
        } else {
            // 阻断后由用户明确恢复：重置完成失败计数，允许新一轮 3 次验收尝试；
            // v0.5.7：同时重置重启次数——用户手动继续后重新给 2 次自动恢复额度，避免多次后台回收后每次都直接卡在 WAITING_USER
            val fresh = base.copy(
                completionFailCount = if (base.status == RunStatus.BLOCKED) 0 else base.completionFailCount,
                restartCount = 0,
            )
            AutoRunStateMachine.reduce(fresh, RunEvent.USER_CONTINUE).first
        }
    }

    fun onAcceptPartial(run: RunState, now: Long): RunState =
        AutoRunStateMachine.reduce(run.copy(updatedAt = now), RunEvent.ACCEPT_PARTIAL).first

    fun onCancel(run: RunState, now: Long): RunState =
        AutoRunStateMachine.reduce(run.copy(updatedAt = now), RunEvent.USER_CANCEL).first

    /** 启动恢复：执行中/检查点/等待状态 → 可恢复暂停（WAITING_USER 保留待答）。 */
    fun onProcessDeath(run: RunState, now: Long): RunState {
        if (run.status == RunStatus.EXECUTING || run.status == RunStatus.CHECKPOINTING || run.status == RunStatus.VERIFYING) {
            return AutoRunStateMachine.reduce(run.copy(updatedAt = now), RunEvent.PROCESS_DEATH).first
        }
        return run
    }

    /** 恢复继续：返回 Run 与是否可自动续接（重启次数 ≤ 2 时自动；超过转 WAITING_USER）。 */
    fun onRecovered(run: RunState, now: Long): Pair<RunState, Boolean> {
        val (next, _) = AutoRunStateMachine.reduce(run.copy(updatedAt = now), RunEvent.RECOVERED)
        return next to (next.status == RunStatus.EXECUTING)
    }

    /** 为可恢复 Run 生成恢复提示（进入新段）。 */
    fun resumePrompt(run: RunState): String? {
        val cp = run.lastCheckpoint
        val idx = run.segmentIndex.coerceAtLeast(0)
        return ContinuationPromptBuilder.build(run.spec, cp, idx)
    }
}

object SideEffectHash {
    fun of(text: String): String {
        val d = java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return d.joinToString("") { "%02x".format(it) }.take(32)
    }
}

package com.muyun.miao.core.ai

import com.muyun.miao.core.ai.autorun.AutoRunConfig
import com.muyun.miao.core.ai.autorun.AutoRunStateMachine
import com.muyun.miao.core.ai.autorun.AutoRunsCodec
import com.muyun.miao.core.ai.autorun.AcceptanceCheck
import com.muyun.miao.core.ai.autorun.AcceptanceItemState
import com.muyun.miao.core.ai.autorun.CompletionGate
import com.muyun.miao.core.ai.autorun.CompletionVerdict
import com.muyun.miao.core.ai.autorun.ContinuationPromptBuilder
import com.muyun.miao.core.ai.autorun.RunCheckpoint
import com.muyun.miao.core.ai.autorun.RunEvent
import com.muyun.miao.core.ai.autorun.RunSpec
import com.muyun.miao.core.ai.autorun.RunState
import com.muyun.miao.core.ai.autorun.RunStatus
import com.muyun.miao.core.ai.autorun.VerifyKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoRunTest {
    private fun spec() = RunSpec(
        requirement = "开发并交付一个可安装 APK",
        deliverables = listOf("app-debug.apk"),
        acceptance = listOf(
            AcceptanceCheck("a1", "APK 文件存在", VerifyKind.FILE_EXISTS, "app-debug.apk"),
            AcceptanceCheck("a2", "单测通过", VerifyKind.COMMAND_EXIT, "test"),
        ),
    )

    @Test fun state_machine_segment_checkpoint_auto_continues_not_terminates() {
        var st = RunState("r1", 1L, spec = spec())
        st = AutoRunStateMachine.reduce(st, RunEvent.PLAN_READY).first
        assertEquals(RunStatus.EXECUTING, st.status)
        st = AutoRunStateMachine.reduce(st, RunEvent.SEGMENT_BUDGET_REACHED).first
        assertEquals(RunStatus.CHECKPOINTING, st.status)
        assertFalse(st.status.terminal)
        st = AutoRunStateMachine.reduce(st, RunEvent.CHECKPOINT_SAVED).first
        assertEquals(RunStatus.EXECUTING, st.status)
        assertEquals(1, st.segmentIndex)
        assertEquals(1, st.budgetUsed.segments)
        st = AutoRunStateMachine.reduce(st, RunEvent.MODEL_DONE).first
        assertEquals(RunStatus.VERIFYING, st.status)
        st = AutoRunStateMachine.reduce(st, RunEvent.VERIFY_OK).first
        assertEquals(RunStatus.COMPLETED, st.status)
        assertTrue(st.status.terminal)
    }

    @Test fun gaps_feed_back_and_three_failures_block() {
        var st = RunState("r2", 1L, spec = spec(), status = RunStatus.VERIFYING)
        val (s1, _) = AutoRunStateMachine.reduce(st, RunEvent.VERIFY_GAPS(listOf("a1")))
        assertEquals(RunStatus.EXECUTING, s1.status)
        assertEquals(1, s1.completionFailCount)
        assertEquals(listOf("a1"), s1.lastCheckpoint?.openGaps)
        st = s1.copy(status = RunStatus.VERIFYING)
        val s2 = AutoRunStateMachine.reduce(st, RunEvent.VERIFY_GAPS(listOf("a1"))).first
        assertEquals(RunStatus.EXECUTING, s2.status)
        assertEquals(2, s2.completionFailCount)
        st = s2.copy(status = RunStatus.VERIFYING)
        val s3 = AutoRunStateMachine.reduce(st, RunEvent.VERIFY_GAPS(listOf("a1"))).first
        assertEquals(RunStatus.BLOCKED, s3.status)
        assertEquals(AutoRunConfig.COMPLETION_FAIL_MAX, s3.completionFailCount)
    }

    @Test fun stop_continue_cancel_and_recovery() {
        var st = RunState("r3", 1L, spec = spec(), status = RunStatus.EXECUTING)
        st = AutoRunStateMachine.reduce(st, RunEvent.USER_STOP).first
        assertEquals(RunStatus.PAUSED_BY_USER, st.status)
        // 暂停态忽略模型完成
        assertEquals(RunStatus.PAUSED_BY_USER, AutoRunStateMachine.reduce(st, RunEvent.MODEL_DONE).first.status)
        st = AutoRunStateMachine.reduce(st, RunEvent.USER_CONTINUE).first
        assertEquals(RunStatus.EXECUTING, st.status)
        assertEquals(1, st.segmentIndex)
        st = AutoRunStateMachine.reduce(st, RunEvent.PROCESS_DEATH).first
        assertEquals(RunStatus.PAUSED_RECOVERABLE, st.status)
        st = AutoRunStateMachine.reduce(st, RunEvent.RECOVERED).first
        assertEquals(RunStatus.EXECUTING, st.status)
        assertEquals(1, st.restartCount)
        st = AutoRunStateMachine.reduce(st, RunEvent.USER_CANCEL).first
        assertEquals(RunStatus.CANCELLED, st.status)
        // 终态不再迁移
        assertEquals(RunStatus.CANCELLED, AutoRunStateMachine.reduce(st, RunEvent.USER_CONTINUE).first.status)
    }

    @Test fun hard_budget_popup_paths() {
        var st = RunState("r4", 1L, spec = spec(), status = RunStatus.CHECKPOINTING)
        st = AutoRunStateMachine.reduce(st, RunEvent.TASK_BUDGET_HARD).first
        assertEquals(RunStatus.SUSPENDED_BUDGET, st.status)
        val extended = AutoRunStateMachine.reduce(st, RunEvent.BUDGET_EXTEND).first
        assertEquals(RunStatus.EXECUTING, extended.status)
        val partial = AutoRunStateMachine.reduce(st, RunEvent.ACCEPT_PARTIAL).first
        assertEquals(RunStatus.COMPLETED_PARTIAL, partial.status)
        // 等待用户问答
        var w = RunState("r5", 1L, spec = spec(), status = RunStatus.PLANNING)
        w = AutoRunStateMachine.reduce(w, RunEvent.PLAN_NEEDS_USER).first
        assertEquals(RunStatus.WAITING_USER, w.status)
        w = AutoRunStateMachine.reduce(w, RunEvent.DECISION_ANSWERED).first
        assertEquals(RunStatus.EXECUTING, w.status)
        // 非法迁移保持原状态
        assertEquals(RunStatus.EXECUTING, AutoRunStateMachine.reduce(w, RunEvent.PLAN_READY).first.status)
    }

    @Test fun completion_gate_requires_delivery_and_all_checks() {
        val st = RunState("r6", 1L, spec = spec(), status = RunStatus.VERIFYING)
        val incompleteDelivery = CompletionGate.evaluate(st, deliveryOk = false, deliveryGaps = listOf("缺 APK"))
        assertEquals(CompletionVerdict.Incomplete(listOf("缺 APK")), incompleteDelivery)
        val none = CompletionGate.evaluate(st, deliveryOk = true)
        assertTrue(none is CompletionVerdict.Incomplete && none.gaps.size == 2)
        val partial = st.copy(checklist = listOf(AcceptanceItemState("a1", true)))
        val p = CompletionGate.evaluate(partial, deliveryOk = true)
        assertTrue(p is CompletionVerdict.Incomplete && p.gaps.any { it.contains("a2") } && p.gaps.none { it.contains("a1") })
        val all = st.copy(checklist = listOf(AcceptanceItemState("a1", true), AcceptanceItemState("a2", true)))
        assertEquals(CompletionVerdict.Complete, CompletionGate.evaluate(all, deliveryOk = true))
    }

    @Test fun continuation_prompt_is_compact_and_contains_requirement_and_gaps() {
        val st = RunState("r7", 1L, spec = spec())
        val cp = RunCheckpoint(
            runId = "r7", segmentIndex = 0, createdAt = 1L,
            acceptedIds = listOf("a1"), completedSteps = listOf("已写入源码"),
            pendingSteps = listOf("补单测"), openGaps = listOf("a2: 单测未运行"),
            nextActionHint = "运行单测",
        )
        val prompt = ContinuationPromptBuilder.build(st.spec, cp, 1)
        assertTrue(prompt.contains("【自动续接 · 第 2 段】"))
        assertTrue(prompt.contains(st.spec.requirement))
        assertTrue(prompt.contains("a2"))
        assertTrue(prompt.contains("运行单测"))
        assertTrue(prompt.toByteArray().size < 4096)
        assertFalse(prompt.contains("请你确认是否继续"))
    }

    @Test fun codec_roundtrip_preserves_runs_and_limits_history() {
        val runs = (0 until 15).map { i ->
            RunState("r$i", i.toLong(), spec = spec(), status = if (i % 2 == 0) RunStatus.COMPLETED else RunStatus.EXECUTING)
        }
        val raw = AutoRunsCodec.encode(runs, keepActive = 3, keepDone = 10)
        val decoded = AutoRunsCodec.decode(raw)
        assertTrue(decoded.size <= 13)
        assertEquals("r0", decoded.first { it.runId == "r0" }.runId)
        assertEquals("开发并交付一个可安装 APK", decoded.first { it.runId == "r0" }.spec.requirement)
        assertEquals(2, decoded.first { it.runId == "r0" }.spec.acceptance.size)
        assertTrue(decoded.any { it.status == RunStatus.COMPLETED })
    }
}

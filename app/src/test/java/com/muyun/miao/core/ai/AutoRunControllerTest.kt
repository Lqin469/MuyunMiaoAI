package com.muyun.miao.core.ai

import com.muyun.miao.core.ai.autorun.AcceptanceCheck
import com.muyun.miao.core.ai.autorun.AcceptanceItemState
import com.muyun.miao.core.ai.autorun.AutoRunController
import com.muyun.miao.core.ai.autorun.AutoRunOutcome
import com.muyun.miao.core.ai.autorun.AutoRunsCodec
import com.muyun.miao.core.ai.autorun.BudgetUsage
import com.muyun.miao.core.ai.autorun.RunState
import com.muyun.miao.core.ai.autorun.RunStatus
import com.muyun.miao.core.ai.autorun.SideEffect
import com.muyun.miao.core.ai.autorun.VerifyKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoRunControllerTest {
    private fun started() = AutoRunController.start(
        convId = 7L, requirement = "实现并交付可安装 APK", now = 1000L,
        deliverables = listOf("app-debug.apk"),
        acceptance = listOf(AcceptanceCheck("a1", "APK 存在", VerifyKind.FILE_EXISTS, "app-debug.apk")),
    )

    @Test fun start_enters_executing_with_checklist() {
        val r = started()
        assertEquals(RunStatus.EXECUTING, r.status)
        assertEquals("实现并交付可安装 APK", r.spec.requirement)
        assertEquals(1, r.checklist.size)
        assertFalse(r.checklist[0].passed)
    }

    @Test fun model_done_incomplete_feeds_back_then_blocks_after_three() {
        var run = started()
        val (r1, o1) = AutoRunController.onModelDone(run, 2000L, deliveryOk = false, deliveryGaps = listOf("缺 APK"))
        assertTrue(o1 is AutoRunOutcome.Continue)
        assertEquals(RunStatus.EXECUTING, r1.status)
        assertEquals(1, r1.completionFailCount)
        assertEquals(listOf("缺 APK"), r1.lastCheckpoint?.openGaps)
        assertTrue((o1 as AutoRunOutcome.Continue).prompt.contains("验收未通过"))
        assertTrue(o1.prompt.contains("缺 APK"))
        run = r1
        val (r2, o2) = AutoRunController.onModelDone(run, 3000L, deliveryOk = false, deliveryGaps = listOf("缺 APK"))
        assertTrue(o2 is AutoRunOutcome.Continue)
        assertEquals(2, r2.completionFailCount)
        val (r3, o3) = AutoRunController.onModelDone(r2, 4000L, deliveryOk = false, deliveryGaps = listOf("缺 APK"))
        assertTrue(o3 is AutoRunOutcome.Blocked)
        assertEquals(RunStatus.BLOCKED, r3.status)
        assertEquals(3, r3.completionFailCount)
        // 接受部分交付
        val partial = AutoRunController.onAcceptPartial(r3, 5000L)
        assertEquals(RunStatus.COMPLETED_PARTIAL, partial.status)
    }

    @Test fun model_done_ok_finishes_only_when_delivery_and_checklist_pass() {
        var run = started()
        // 验收项未通过 → 即使交付校验通过仍 Incomplete
        val (r1, o1) = AutoRunController.onModelDone(run, 2000L, deliveryOk = true, deliveryGaps = emptyList())
        assertTrue(o1 is AutoRunOutcome.Continue)
        run = AutoRunController.markAcceptance(r1, "a1", passed = true, detail = "found")
        val (r2, o2) = AutoRunController.onModelDone(run, 3000L, deliveryOk = true, deliveryGaps = emptyList())
        assertTrue(o2 is AutoRunOutcome.Done)
        assertEquals(RunStatus.COMPLETED, r2.status)
        assertTrue(r2.status.terminal)
    }

    @Test fun segment_budget_creates_checkpoint_and_auto_continues() {
        var run = started()
        run = AutoRunController.recordSideEffect(run, SideEffect("call-1", "write_file", "write_file main.kt", ""))
        val (r1, o1) = AutoRunController.onSegmentReached(
            run, 2000L,
            completedSteps = listOf("写入源码"),
            pendingSteps = listOf("补齐单测"),
            openGaps = listOf("a1: 尚未验证"),
            artifactHashes = mapOf("main.kt" to "abc"),
            nextActionHint = "运行单测",
            segmentUsage = BudgetUsage(steps = 60, wallMs = 1000L, moduleCalls = 20),
        )
        assertTrue(o1 is AutoRunOutcome.Continue)
        assertEquals(RunStatus.EXECUTING, r1.status)
        assertEquals(1, r1.segmentIndex)
        assertEquals(60, r1.budgetUsed.steps)
        val cp = r1.lastCheckpoint
        assertNotNull(cp)
        assertEquals(listOf("写入源码"), cp!!.completedSteps)
        assertEquals(listOf("补齐单测"), cp.pendingSteps)
        assertEquals(listOf("a1: 尚未验证"), cp.openGaps)
        assertEquals("abc", cp.artifactHashes["main.kt"])
        val prompt = (o1 as AutoRunOutcome.Continue).prompt
        assertTrue(prompt.contains("【自动续接 · 第 2 段】"))
        assertTrue(prompt.contains("实现并交付可安装 APK"))
        assertTrue(prompt.contains("运行单测"))
        assertFalse(prompt.contains("请你确认是否继续"))
    }

    @Test fun hard_task_budget_suspends_and_extend_continues() {
        var run = started()
        // 段数上限设为 2：第一次段界后 segmentIndex=1；第二次段界将超限 → SUSPENDED_BUDGET
        val (r1, o1) = AutoRunController.onSegmentReached(run, 2000L, maxSegments = 2)
        assertTrue(o1 is AutoRunOutcome.Continue)
        val (r2, o2) = AutoRunController.onSegmentReached(r1, 3000L, maxSegments = 2)
        assertTrue(o2 is AutoRunOutcome.BudgetHard)
        assertEquals(RunStatus.SUSPENDED_BUDGET, r2.status)
        val extended = AutoRunController.onUserContinue(r2, 4000L)
        assertEquals(RunStatus.EXECUTING, extended.status)
        assertEquals(2, extended.segmentIndex)
        // 显式传入有限墙钟上限时，超限同样触发（默认 0=不限不触发，见 default_config 测试）
        val (r3, o3) = AutoRunController.onSegmentReached(
            started(), 5000L,
            segmentUsage = BudgetUsage(wallMs = 4 * 60 * 60 * 1000L),
            maxTaskWallMs = 4 * 60 * 60 * 1000L,
        )
        assertTrue(o3 is AutoRunOutcome.BudgetHard)
        assertEquals(RunStatus.SUSPENDED_BUDGET, r3.status)
    }

    @Test fun stop_continue_cancel_death_recovery() {
        val run = started()
        val paused = AutoRunController.onUserStop(run, 2000L)
        assertEquals(RunStatus.PAUSED_BY_USER, paused.status)
        val resumed = AutoRunController.onUserContinue(paused, 3000L)
        assertEquals(RunStatus.EXECUTING, resumed.status)
        assertEquals(1, resumed.segmentIndex)
        val cancelled = AutoRunController.onCancel(resumed, 4000L)
        assertEquals(RunStatus.CANCELLED, cancelled.status)
        // 进程死亡恢复：重启次数超过 2 次转 WAITING_USER
        val dead = AutoRunController.onProcessDeath(run, 5000L)
        assertEquals(RunStatus.PAUSED_RECOVERABLE, dead.status)
        val (rec1, auto1) = AutoRunController.onRecovered(dead, 6000L)
        assertTrue(auto1)
        assertEquals(1, rec1.restartCount)
        val (rec2, auto2) = AutoRunController.onRecovered(rec1.copy(status = RunStatus.PAUSED_RECOVERABLE), 7000L)
        assertTrue(auto2)
        assertEquals(2, rec2.restartCount)
        val (rec3, auto3) = AutoRunController.onRecovered(rec2.copy(status = RunStatus.PAUSED_RECOVERABLE), 8000L)
        assertFalse(auto3)
        assertEquals(RunStatus.WAITING_USER, rec3.status)
    }

    @Test fun side_effects_dedupe_and_codec_roundtrip_with_checkpoint() {
        var run = started()
        run = AutoRunController.recordSideEffect(run, SideEffect("c1", "write_file", "write_file a.txt", ""))
        run = AutoRunController.recordSideEffect(run, SideEffect("c2", "write_file", "write_file a.txt", ""))
        assertEquals(1, run.lastCheckpoint?.sideEffects?.size)
        run = AutoRunController.recordDecision(run, "使用 Kotlin", "Kotlin", true, 1500L)
        val (r1, _) = AutoRunController.onSegmentReached(
            run, 2000L,
            completedSteps = listOf("完成校验"), pendingSteps = listOf("打包"),
            openGaps = listOf("a1"), artifactHashes = mapOf("a" to "h1"),
            nextActionHint = "打包 APK",
        )
        val raw = AutoRunsCodec.encode(listOf(r1))
        val decoded = AutoRunsCodec.decode(raw)
        assertEquals(1, decoded.size)
        val d = decoded[0]
        assertEquals(RunStatus.EXECUTING, d.status)
        assertEquals(1, d.segmentIndex)
        assertEquals(listOf("完成校验"), d.lastCheckpoint?.completedSteps)
        assertEquals(listOf("a1"), d.lastCheckpoint?.openGaps)
        assertEquals("h1", d.lastCheckpoint?.artifactHashes?.get("a"))
        assertEquals(1, d.lastCheckpoint?.sideEffects?.size)
        assertEquals("Kotlin", d.decisionLog.firstOrNull { it.question == "使用 Kotlin" }?.chosen)
        assertEquals(1, d.checklist.size)
    }
    @Test fun default_config_matches_aiqyll_dshgo_no_task_level_hard_budget() {
        // D19 已裁决：不设任务级硬预算（段数/墙钟都不限），持续执行到验收完成或用户停止
        assertEquals(0, com.muyun.miao.core.ai.autorun.AutoRunConfig.MAX_SEGMENTS_PER_RUN)
        assertEquals(0L, com.muyun.miao.core.ai.autorun.AutoRunConfig.MAX_TASK_WALL_MS)
        var run = started()
        val hugeWall = 48L * 60 * 60 * 1000L
        var continues = 0
        repeat(30) { i ->
            val (next, outcome) = AutoRunController.onSegmentReached(
                run = run,
                now = 2000L + i * 1000L,
                segmentUsage = BudgetUsage(steps = 60, wallMs = hugeWall / 30, moduleCalls = 20),
            )
            assertTrue("段 ${i + 1} 应继续而不是弹预算", outcome is AutoRunOutcome.Continue)
            assertEquals(RunStatus.EXECUTING, next.status)
            assertEquals(i + 1, next.segmentIndex)
            run = next
            continues++
        }
        assertEquals(30, continues)
        // 打转/完成门仍兜底：模型完成且验收未通过时仍会回喂续接，不会无限空转
        val (afterDone, doneOutcome) = AutoRunController.onModelDone(run, 99999L, deliveryOk = false, deliveryGaps = listOf("未交付"))
        assertTrue(doneOutcome is AutoRunOutcome.Continue)
        assertEquals(RunStatus.EXECUTING, afterDone.status)
    }


    @Test fun user_continue_after_restart_limit_resets_auto_recovery_budget() {
        // v0.5.7：多次后台回收后 Run 进入 WAITING_USER；用户手动「继续」应清零 restartCount，重新获得自动恢复额度
        val run = started()
        val dead = AutoRunController.onProcessDeath(run, 1000L)
        var r = dead
        repeat(3) { i ->
            val (next, _) = AutoRunController.onRecovered(r.copy(status = RunStatus.PAUSED_RECOVERABLE), 2000L + i)
            r = next
        }
        assertEquals(RunStatus.WAITING_USER, r.status)
        assertEquals(3, r.restartCount)
        val resumed = AutoRunController.onUserContinue(r, 9000L)
        assertEquals(RunStatus.EXECUTING, resumed.status)
        assertEquals(0, resumed.restartCount)
        // 重置后再遇到两次进程死亡仍可自动恢复（第三次才转 WAITING_USER）
        val (a1, auto1) = AutoRunController.onRecovered(AutoRunController.onProcessDeath(resumed, 10000L), 11000L)
        assertTrue(auto1)
        assertEquals(1, a1.restartCount)
        val (a2, auto2) = AutoRunController.onRecovered(a1.copy(status = RunStatus.PAUSED_RECOVERABLE), 12000L)
        assertTrue(auto2)
        assertEquals(2, a2.restartCount)
        val (a3, auto3) = AutoRunController.onRecovered(a2.copy(status = RunStatus.PAUSED_RECOVERABLE), 13000L)
        assertTrue(!auto3)
        assertEquals(RunStatus.WAITING_USER, a3.status)
    }
}
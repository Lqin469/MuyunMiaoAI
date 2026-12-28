package com.muyun.miao.core.ai

import com.muyun.miao.core.ai.exec.ExecutionEvent
import com.muyun.miao.core.ai.exec.ExecutionProjection
import com.muyun.miao.core.ai.exec.ExecutionUiReducer
import com.muyun.miao.core.ai.exec.ExecutionUiState
import com.muyun.miao.core.ai.exec.LivePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExecutionProjectionTest {
    @Test fun no_turn_projects_null() {
        assertNull(ExecutionProjection.project(ExecutionUiState(), 1000L))
    }

    @Test fun running_turn_phase_steps_and_active_tool() {
        var st = ExecutionUiState()
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnStarted("t1", 1000L))
        var p = ExecutionProjection.project(st, 1500L)!!
        assertEquals(LivePhase.THINKING, p.phase)
        assertEquals("正在分析需求并规划步骤", p.statusText)
        assertEquals(0, p.doneSteps)
        assertEquals(ExecutionProjection.BASE_STEPS, p.totalSteps)
        assertEquals("running", p.kind)
        assertEquals(500L, p.elapsedMs)
        assertTrue(p.running)

        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolStarted("t1", "c1", "write_file", label = "内置沙盒", argsPreview = "a.txt", at = 1600L))
        p = ExecutionProjection.project(st, 2000L)!!
        assertEquals(LivePhase.WORKING, p.phase)
        assertEquals("正在执行工具", p.statusText)
        assertEquals("内置沙盒", p.activeTool)
        assertEquals("a.txt", p.activeDetail)
        assertEquals(1, p.startedSteps)
        assertEquals(0, p.doneSteps)
        assertEquals(1000L, p.elapsedMs)

        st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolFinished("c1", true, "ok", at = 2100L, changedFile = com.muyun.miao.core.ai.exec.FileChangeStat("a.txt", 3, 1)))
        p = ExecutionProjection.project(st, 2500L)!!
        assertEquals(LivePhase.THINKING, p.phase)
        assertEquals("正在整理结果", p.statusText)
        assertEquals(1, p.doneSteps)
        assertEquals(1, p.changedFiles)
        assertNull(p.activeTool)
    }

    @Test fun terminal_status_maps_to_phase_and_kind() {
        fun terminal(failed: Boolean, cancelled: Boolean): ExecutionUiState {
            var st = ExecutionUiReducer.reduce(ExecutionUiState(), ExecutionEvent.TurnStarted("t", 100L))
            st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolStarted("t", "c", "read_file", at = 110L))
            st = ExecutionUiReducer.reduce(st, ExecutionEvent.ToolFinished("c", false, "boom", at = 120L))
            return ExecutionUiReducer.reduce(st, ExecutionEvent.TurnFinished("t", 900L, failed = failed, cancelled = cancelled))
        }
        var p = ExecutionProjection.project(terminal(false, false), 5000L)!!
        assertEquals(LivePhase.DONE, p.phase)
        assertEquals("done", p.kind)
        assertEquals("已完成", p.statusText)
        assertEquals(800L, p.elapsedMs)
        assertEquals(1, p.failedSteps)

        p = ExecutionProjection.project(terminal(true, false), 5000L)!!
        assertEquals(LivePhase.FAILED, p.phase)
        assertEquals("failed", p.kind)
        assertEquals("执行失败", p.statusText)

        p = ExecutionProjection.project(terminal(true, true), 5000L)!!
        assertEquals(LivePhase.CANCELLED, p.phase)
        assertEquals("cancelled", p.kind)
        assertEquals("已取消", p.statusText)
    }

    @Test fun prefers_latest_running_turn_over_finished_ones() {
        var st = ExecutionUiReducer.reduce(ExecutionUiState(), ExecutionEvent.TurnStarted("t1", 100L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnStarted("t2", 200L))
        val p = ExecutionProjection.project(st, 300L)!!
        assertNotNull(p)
        assertEquals("t2", p.turnId)
        assertEquals(LivePhase.THINKING, p.phase)
        st = ExecutionUiReducer.reduce(ExecutionUiState(), ExecutionEvent.TurnStarted("t1", 100L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnFinished("t1", 200L))
        st = ExecutionUiReducer.reduce(st, ExecutionEvent.TurnStarted("t2", 300L))
        assertEquals("t2", ExecutionProjection.project(st, 400L)!!.turnId)
    }
}

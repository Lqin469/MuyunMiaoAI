package com.muyun.miao.core.dev

import com.muyun.miao.core.module.HardGatePolicy
import com.muyun.miao.core.module.ToolPolicyAskMode
import com.muyun.miao.core.module.ToolRisk
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AskModePolicyTest {
    private val args = JSONObject()

    @Test fun three_modes_labels_and_keys_with_legacy_all_mapping() {
        assertEquals(listOf("默认", "计划", "危险"), ToolPolicy.AskMode.entries.map { it.label })
        assertEquals(ToolPolicy.AskMode.RISK, ToolPolicy.askModeOf("risk"))
        assertEquals(ToolPolicy.AskMode.PLAN, ToolPolicy.askModeOf("plan"))
        // 兼容旧版本持久化的 "all"（原「询问」）→ 计划
        assertEquals(ToolPolicy.AskMode.PLAN, ToolPolicy.askModeOf("all"))
        assertEquals(ToolPolicy.AskMode.NONE, ToolPolicy.askModeOf("none"))
        assertEquals(ToolPolicy.AskMode.RISK, ToolPolicy.askModeOf("unknown"))
        assertEquals("plan", ToolPolicy.AskMode.PLAN.key)
    }

    @Test fun default_mode_asks_risk_hardgate_and_external_but_allows_safe_reads() {
        val m = ToolPolicy.AskMode.RISK
        assertFalse(ToolPolicy.needsApproval("read_file", args, m, force = false, hardGate = false))
        assertTrue(ToolPolicy.needsApproval("delete_file", args, m, force = false, hardGate = false))
        assertTrue(ToolPolicy.needsApproval("run", args, m, force = false, hardGate = true))
        assertTrue(ToolPolicy.needsApproval("mcp:search", args, m, force = true, hardGate = false))
        // 硬闸门安全类动作仍弹窗
        assertTrue(ToolPolicy.needsApproval("read_file", args, m, force = false, hardGate = true))
    }

    @Test fun plan_mode_keeps_approval_popups_same_as_default() {
        val plan = ToolPolicy.AskMode.PLAN
        assertFalse(ToolPolicy.needsApproval("read_file", args, plan, force = false, hardGate = false))
        assertTrue(ToolPolicy.needsApproval("delete_file", args, plan, force = false, hardGate = false))
        assertTrue(ToolPolicy.needsApproval("run", args, plan, force = false, hardGate = true))
        assertTrue(ToolPolicy.needsApproval("mcp:search", args, plan, force = true, hardGate = false))
    }

    @Test fun danger_mode_auto_approves_every_tool_call_without_asking() {
        val n = ToolPolicy.AskMode.NONE
        assertFalse(ToolPolicy.needsApproval("read_file", args, n, force = false, hardGate = false))
        assertFalse(ToolPolicy.needsApproval("delete_file", args, n, force = false, hardGate = false))
        assertFalse(ToolPolicy.needsApproval("run", args, n, force = false, hardGate = true))
        assertFalse(ToolPolicy.needsApproval("mod__official_reverse__dex_strings", args, n, force = true, hardGate = true))
        assertFalse(ToolPolicy.needsApproval("mcp:search", args, n, force = true, hardGate = false))
    }

    @Test fun module_hard_gate_policy_aligns_with_host_modes() {
        assertTrue(HardGatePolicy.needsApproval(ToolPolicyAskMode.RISK, hardGate = true))
        assertTrue(HardGatePolicy.needsApproval(ToolPolicyAskMode.ALL, force = false, risk = ToolRisk.SAFE, hardGate = false))
        assertFalse(HardGatePolicy.needsApproval(ToolPolicyAskMode.NONE, force = true, risk = ToolRisk.HIGH, hardGate = true))
    }
}

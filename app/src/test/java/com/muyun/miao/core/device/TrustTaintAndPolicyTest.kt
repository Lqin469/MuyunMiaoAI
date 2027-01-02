package com.muyun.miao.core.device

import com.muyun.miao.core.ai.SteerCarry
import com.muyun.miao.core.ai.SteerCarryCodec
import com.muyun.miao.core.device.link.ContentTrust
import com.muyun.miao.core.device.link.ExecutionGate
import com.muyun.miao.core.device.link.ExecutionPolicyCodes
import com.muyun.miao.core.device.link.ExecutionRequest
import com.muyun.miao.core.device.link.GateDecision
import com.muyun.miao.core.device.link.TrustTaintTracker
import com.muyun.miao.core.module.CommandPolicyEngine
import com.muyun.miao.core.module.PolicyCodes
import com.muyun.miao.core.module.PolicyContext
import com.muyun.miao.core.module.PolicyVerdict
import com.muyun.miao.core.module.ToolInvocation
import com.muyun.miao.core.module.ToolPolicyAskMode
import com.muyun.miao.core.module.ToolRisk
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v0.6.3 回归：
 * - B10 动态 trust 污点：网页内容 / 外部附件 / 来源不明脚本 → 执行闸门 UNTRUSTED_EXEC_ASK；新一轮用户输入不残留污点；
 * - B11 命令白名单裁决：rm/bash/sh/java 移出白名单走 ASK；$VAR 计入替换；相对通配 rm 判灾难删除；
 * - B31 插话未入账 token 编解码（持久化恢复用）。
 */
class TrustTaintAndPolicyTest {

    private val gate = ExecutionGate()

    private fun isUntrustedAsk(trust: ContentTrust, tool: String = "env_call", cmd: String? = "ls -la"): Boolean {
        val d = gate.evaluate(ExecutionRequest(tool = tool, commandText = cmd, trust = trust))
        return d is GateDecision.Ask && d.code == ExecutionPolicyCodes.UNTRUSTED_EXEC_ASK
    }

    @Test fun web_content_taints_subsequent_execution_as_untrusted_ask() {
        val tracker = TrustTaintTracker()
        tracker.beginTurn(1L)

        // 用户直接输入（无外部来源）：`ls -la` 放行
        val cleanTrust = TrustTaintTracker.deriveExecTrust(tracker.current(1L), "ls -la", tracker.writtenFiles(1L))
        assertEquals(ContentTrust.AI_GENERATED, cleanTrust)
        assertTrue(gate.evaluate(ExecutionRequest("env_call", "ls -la", trust = cleanTrust)) is GateDecision.Allow)
        assertFalse("用户直接输入不应触发 UNTRUSTED_EXEC_ASK", isUntrustedAsk(cleanTrust))

        // 本轮 browse 读网页 → 污点：UNTRUSTED_WEB → 后续执行必须确认
        tracker.noteToolResult(1L, "browse")
        assertEquals(ContentTrust.UNTRUSTED_WEB, tracker.current(1L))
        val webTrust = TrustTaintTracker.deriveExecTrust(tracker.current(1L), "ls -la", tracker.writtenFiles(1L))
        assertEquals(ContentTrust.UNTRUSTED_WEB, webTrust)
        assertTrue("网页内容触发的 env_call 必须 UNTRUSTED_EXEC_ASK", isUntrustedAsk(webTrust))

        // 新一轮用户消息清空污点（本轮无外部来源则恢复可信）
        tracker.beginTurn(1L)
        assertNull(tracker.current(1L))
        assertEquals(
            ContentTrust.AI_GENERATED,
            TrustTaintTracker.deriveExecTrust(tracker.current(1L), "ls -la", tracker.writtenFiles(1L)),
        )
    }

    @Test fun external_attachment_and_unknown_script_require_confirmation_but_ai_written_script_does_not() {
        val tracker = TrustTaintTracker()
        tracker.beginTurn(2L)

        // 外部附件（附件目录）被读取 → UNTRUSTED_FILE
        tracker.noteToolResult(2L, "read_file", "projects/demo/附件/tool.sh")
        assertEquals(ContentTrust.UNTRUSTED_FILE, tracker.current(2L))
        val attachTrust = TrustTaintTracker.deriveExecTrust(
            tracker.current(2L), "./tool.sh", tracker.writtenFiles(2L),
        )
        assertEquals(ContentTrust.UNTRUSTED_FILE, attachTrust)
        assertTrue("外部附件触发的脚本执行必须确认", isUntrustedAsk(attachTrust, tool = "run", cmd = "./tool.sh"))

        // 新一轮：来源不明的脚本（未写入过的脚本文件）一律按 UNTRUSTED_FILE
        tracker.beginTurn(3L)
        val unknown = TrustTaintTracker.deriveExecTrust(
            tracker.current(3L), "bash scripts/evil.sh", tracker.writtenFiles(3L),
        )
        assertEquals(ContentTrust.UNTRUSTED_FILE, unknown)
        assertTrue(isUntrustedAsk(unknown, cmd = "bash scripts/evil.sh"))

        // AI 本轮自己写入的脚本：来源明确 → 不因脚本来源判不可信
        tracker.noteToolResult(3L, "write_file", "/root/workspace/projects/demo/scripts/run.sh")
        val own = TrustTaintTracker.deriveExecTrust(
            tracker.current(3L), "bash scripts/run.sh", tracker.writtenFiles(3L),
        )
        assertEquals(ContentTrust.AI_GENERATED, own)
        assertFalse(isUntrustedAsk(own, cmd = "bash scripts/run.sh"))

        // 普通命令（无脚本引用、无污点）不受影响
        assertEquals(ContentTrust.AI_GENERATED, TrustTaintTracker.deriveExecTrust(null, "python -c print(1)"))
        assertFalse(isUntrustedAsk(ContentTrust.AI_GENERATED, cmd = "python -c print(1)"))
    }

    @Test fun workspace_files_are_not_treated_as_external_attachments() {
        val tracker = TrustTaintTracker()
        // v0.6.5 修复：工作区路径（宿主 Mychangwu / 容器 workspace）读取不应污染 trust
        tracker.noteToolResult(4L, "read_file", "/storage/emulated/0/Mychangwu/projects/demo/README.md")
        tracker.noteToolResult(4L, "read_file", "/root/workspace/projects/demo/src/Main.kt")
        assertNull("工作区文件不应被标记为外部附件污点", tracker.current(4L))
        assertEquals(
            ContentTrust.AI_GENERATED,
            TrustTaintTracker.deriveExecTrust(tracker.current(4L), "ls -la", tracker.writtenFiles(4L)),
        )
        // 真正的下载/附件/外置存储目录仍按外部不可信处理
        assertTrue(tracker.isExternalAttachmentPath("/storage/emulated/0/Download/evil.sh"))
        assertTrue(tracker.isExternalAttachmentPath("/storage/emulated/0/Documents/report.pdf"))
        assertTrue(tracker.isExternalAttachmentPath("/sdcard/附件/合同.docx"))
        assertTrue(tracker.isExternalAttachmentPath("content://com.android.providers.downloads/doc/1"))
        assertFalse(tracker.isExternalAttachmentPath("/storage/emulated/0/Mychangwu/projects/demo/run.sh"))
    }

    @Test fun b11_rm_bash_java_move_out_of_whitelist_and_var_substitution_and_relative_wildcard_guard() {
        val policy = CommandPolicyEngine()
        fun ctx() = PolicyContext(ToolPolicyAskMode.RISK, false, File("/tmp/ws"), emptySet(), 0, emptySet())
        fun call(cmd: String) = ToolInvocation(
            "c1", 1L, "env_call", JSONObject(), ToolRisk.SAFE, emptySet(), emptyList(), null, false, false, cmd,
        )

        // 白名单保留项不受影响
        assertEquals(PolicyVerdict.ALLOW, policy.evaluate(call("ls -la"), ctx()).verdict)
        assertEquals(PolicyVerdict.ALLOW, policy.evaluate(call("git status"), ctx()).verdict)

        // B11：rm / bash / sh / java 移出白名单 → ASK
        listOf("rm a.txt", "bash x.sh", "sh run.sh", "java -jar app.jar").forEach { cmd ->
            val d = policy.evaluate(call(cmd), ctx())
            assertEquals("$cmd 必须走 ASK", PolicyVerdict.ASK, d.verdict)
            assertEquals(PolicyCodes.COMMAND_NOT_WHITELISTED, d.code)
        }

        // $VAR 展开计入替换 → 破坏性命令变不可记忆 ASK
        val varRm = policy.evaluate(call("rm \$TARGET"), ctx())
        assertEquals(PolicyVerdict.ASK, varRm.verdict)
        assertEquals(PolicyCodes.UNSAFE_COMMAND_SUBSTITUTION, varRm.code)
        assertFalse(varRm.memorable)

        // 相对通配 rm 判灾难删除（拒绝）
        listOf("rm *.kt", "rm -rf ./*", "rm *.log").forEach { cmd ->
            val d = policy.evaluate(call(cmd), ctx())
            assertEquals("$cmd 必须 DENY DANGEROUS_RM", PolicyCodes.DANGEROUS_RM, d.code)
            assertEquals(PolicyVerdict.DENY, d.verdict)
        }
        // 子目录通配 rm 不在白名单但仍走 ASK（非灾难删除，可确认）
        val subWildcard = policy.evaluate(call("rm -rf app/build/*"), ctx())
        assertEquals(PolicyVerdict.ASK, subWildcard.verdict)
    }

    @Test fun b31_steer_carry_codec_roundtrip_and_cleaning() {
        val map = mapOf(
            100L to SteerCarry(inputTokens = 1200, outputTokens = 340, cachedTokens = 420, model = "deepseek-chat"),
            200L to SteerCarry(inputTokens = 50, outputTokens = 0, cachedTokens = 0, model = "gpt:mini|x"),
        )
        val encoded = SteerCarryCodec.encode(map)
        val decoded = SteerCarryCodec.decode(encoded)
        assertEquals(2, decoded.size)
        assertEquals(SteerCarry(1200, 340, 420, "deepseek-chat"), decoded[100L])
        assertEquals(50, decoded[200L]?.inputTokens)
        assertEquals("gpt mini x", decoded[200L]?.model)
        // 空串/脏数据不影响恢复
        assertTrue(SteerCarryCodec.decode("").isEmpty())
        assertTrue(SteerCarryCodec.decode("bad-data").isEmpty())
    }
}

package com.muyun.miao.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.5：工具/对话失败自检诊断（类别/原因/建议/依据），便于 AI 自愈与用户复制反馈。 */
class ToolFailureDiagnosisTest {

    @Test fun detects_missing_path_and_extracts_evidence() {
        val d = ToolFailureDiagnosis.diagnose(
            "run",
            "ls: /root/workspace/projects: No such file or directory\nls: /root/workspace/projects/demo: No such file or directory",
        )!!
        assertEquals("路径不存在", d.category)
        assertTrue(d.reason.contains("不存在"))
        assertTrue(d.suggestion.contains("list_files"))
        assertTrue(d.evidence.contains("/root/workspace/projects"))
        assertTrue(d.block().contains("【AI 自检 · 失败原因】"))
        assertTrue(d.block().contains("类别：路径不存在"))
    }

    @Test fun classifies_common_failure_modes() {
        assertEquals("CPU 架构不匹配", ToolFailureDiagnosis.diagnose("env_call", "/bin/sh: ./aapt2: Exec format error")!!.category)
        assertEquals("权限不足", ToolFailureDiagnosis.diagnose("read_file", "open failed: EACCES (Permission denied)")!!.category)
        assertEquals("缺少命令或依赖", ToolFailureDiagnosis.diagnose("env_call", "sh: 1: gradle: not found")!!.category)
        assertEquals("网络/连接失败", ToolFailureDiagnosis.diagnose("mcp_register", "java.net.ConnectException: Failed to connect to /127.0.0.1:8788")!!.category)
        assertEquals("网络/连接失败", ToolFailureDiagnosis.diagnose("chat", "请求失败：Read timed out")!!.category)
        assertEquals("API 鉴权失败", ToolFailureDiagnosis.diagnose("chat", "HTTP 401 Unauthorized: invalid api key")!!.category)
        assertEquals("余额/额度不足", ToolFailureDiagnosis.diagnose("chat", "402 Insufficient Balance")!!.category)
        assertEquals("请求被限流", ToolFailureDiagnosis.diagnose("chat", "429 Too Many Requests")!!.category)
        assertEquals("请求参数/模型不被接受", ToolFailureDiagnosis.diagnose("chat", "400 The reasoning_content in the thinking mode must be passed back to the API")!!.category)
        assertEquals("编译/构建失败", ToolFailureDiagnosis.diagnose("run", "FAILURE: Build failed with an exception.\n> Task :app:compileDebugKotlin FAILED")!!.category)
        assertEquals("内存不足", ToolFailureDiagnosis.diagnose("env_call", "java.lang.OutOfMemoryError: Java heap space")!!.category)
        assertEquals("执行超时或已取消", ToolFailureDiagnosis.diagnose("run", "命令执行超时（120s）已终止")!!.category)
    }

    @Test fun reuses_existing_block_instead_of_double_appending() {
        val raw = "ls: /root/workspace/projects: No such file or directory"
        val auto = ToolFailureDiagnosis.diagnose("run", raw)!!
        val withBlock = raw + "\n\n" + auto.block()
        val parsed = ToolFailureDiagnosis.diagnose("run", withBlock)!!
        assertEquals(auto.category, parsed.category)
        assertEquals(auto.reason, parsed.reason)
        assertEquals(auto.suggestion, parsed.suggestion)
        val fb = ToolFailureDiagnosis.feedbackText("run", withBlock)
        assertTrue(fb.startsWith("【反馈信息 · 沐云杪AI】"))
        assertTrue(fb.contains("工具：run"))
        assertTrue(fb.contains(auto.category))
        // 同一段文本里自检块只出现一次（不重复注入上下文）
        val count = Regex("【AI 自检 · 失败原因】").findAll(fb).count()
        assertEquals(1, count)
    }

    @Test fun blank_output_has_no_diagnosis_and_unknown_falls_back() {
        assertEquals(null, ToolFailureDiagnosis.diagnose("run", "   "))
        val d = ToolFailureDiagnosis.diagnose("run", "something odd happened")!!
        assertEquals("未归类失败", d.category)
        assertNotNull(d.suggestion)
        assertTrue(d.reason.contains("something odd happened"))
    }
}

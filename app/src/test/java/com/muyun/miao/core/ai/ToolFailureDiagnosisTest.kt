package com.muyun.miao.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.6.0：工具失败自检诊断 —— 四类错误归因、严格六字段、软件/环境归属区分与重试终止策略。 */
class ToolFailureDiagnosisTest {

    private fun assertStrictBlock(d: FailureDiagnosis) {
        val lines = d.block().lines()
        assertEquals("【AI 自检 · 失败原因】", lines.firstOrNull())
        val labels = listOf(
            "错误分类：", "根因定位：", "关键上下文：",
            "建议修复动作：", "状态决策：", "UI 状态同步：",
        )
        labels.forEachIndexed { i, p ->
            val line = lines.getOrNull(i + 1).orEmpty()
            assertTrue("第 ${i + 2} 行应以「$p」开头，实际为「$line」", line.startsWith(p))
        }
        assertEquals(7, lines.size)
        assertTrue("错误分类必须是四类之一：${d.errorClass}", d.errorClass in ToolFailureDiagnosis.ALL_CLASSES)
        assertTrue(d.origin == ToolFailureDiagnosis.ORIGIN_SOFTWARE || d.origin == ToolFailureDiagnosis.ORIGIN_EXTERNAL)
        assertTrue(d.decision in setOf(
            ToolFailureDiagnosis.DECISION_CONTINUE,
            ToolFailureDiagnosis.DECISION_STOP,
            ToolFailureDiagnosis.DECISION_WAIT_RETRY,
        ))
        assertTrue(d.uiState in setOf(
            ToolFailureDiagnosis.UI_RUNNING,
            ToolFailureDiagnosis.UI_FAILED,
            ToolFailureDiagnosis.UI_INTERRUPTED,
        ))
        assertFalse("禁止输出未归类失败", d.block().contains("未归类失败"))
        assertFalse("错误分类名必须写在「错误分类：」同行", d.block().contains("错误分类：\n"))
    }

    @Test fun section_not_found_sample_is_classified_with_boundary_guard() {
        val raw = """
            Traceback (most recent call last):
              File "elf_probe.py", line 42, in parse_sections
                sec = sections[name]
            ValueError: subsection not found
            filesize 0xa42899d
        """.trimIndent()
        val d = ToolFailureDiagnosis.diagnose("run", raw)!!
        assertEquals(ToolFailureDiagnosis.CLASS_SECTION, d.errorClass)
        assertEquals(ToolFailureDiagnosis.ORIGIN_EXTERNAL, d.origin)
        assertTrue("关键上下文需带 filesize：${d.keyContext}", d.keyContext.contains("filesize=0xa42899d"))
        assertTrue("关键上下文需带行号：${d.keyContext}", d.keyContext.contains("行号="))
        assertTrue("建议需要求校验文件大小/节表偏移越界：${d.suggestion}", d.suggestion.contains("偏移") && d.suggestion.contains("越界"))
        assertTrue("必须禁止固定偏移硬解析：${d.suggestion}", d.suggestion.contains("禁止固定偏移"))
        assertTrue("建议需包含安全探测/边界检查：${d.suggestion}", d.suggestion.contains("安全探测") || d.suggestion.contains("边界检查"))
        assertEquals(ToolFailureDiagnosis.DECISION_CONTINUE, d.decision)
        assertEquals(ToolFailureDiagnosis.UI_RUNNING, d.uiState)
        assertStrictBlock(d)

        // 第 2 次相同失败：必须禁止原样重试
        val second = ToolFailureDiagnosis.diagnose("run", raw, attempt = 2)!!
        assertTrue("第 2 次需禁止原样重试：${second.suggestion}", second.suggestion.contains("禁止原样重试"))
        assertStrictBlock(second)

        // 达到终止条件：终止并返回错误 / UI 已失败
        val terminal = ToolFailureDiagnosis.diagnose("run", raw, attempt = 2, forceTerminal = true, finalized = true)!!
        assertEquals(ToolFailureDiagnosis.DECISION_STOP, terminal.decision)
        assertEquals(ToolFailureDiagnosis.UI_FAILED, terminal.uiState)
        assertStrictBlock(terminal)

        // 已追加自检块的报错再次诊断：复用原块结果（不重复追加、决策不丢）
        val withBlock = raw + "\n\n" + terminal.block()
        val parsed = ToolFailureDiagnosis.diagnose("run", withBlock)!!
        assertEquals(ToolFailureDiagnosis.CLASS_SECTION, parsed.errorClass)
        assertEquals(terminal.decision, parsed.decision)
        assertEquals(terminal.uiState, parsed.uiState)
        assertEquals(terminal.reason, parsed.reason)
        assertEquals(1, Regex("【AI 自检 · 失败原因】").findAll(withBlock).count())
    }

    @Test fun key_error_sample_is_classified_with_dyn_context_and_get_guard() {
        val raw = """
            Traceback (most recent call last):
              File "dyn_scan.py", line 17, in table_lookup
                entry = dynamic_table[5]
            KeyError: 5
            dyn 0x9bef158 0x230
        """.trimIndent()
        val d = ToolFailureDiagnosis.diagnose("run", raw)!!
        assertEquals(ToolFailureDiagnosis.CLASS_DICT, d.errorClass)
        assertEquals(ToolFailureDiagnosis.ORIGIN_EXTERNAL, d.origin)
        assertTrue("关键上下文需带 dyn 地址：${d.keyContext}", d.keyContext.contains("dyn=0x9bef158"))
        assertTrue("关键上下文需带 dyn 大小：${d.keyContext}", d.keyContext.contains("size=0x230"))
        assertTrue("关键上下文需带缺失索引/键：${d.keyContext}", d.keyContext.contains("索引/键=5"))
        assertTrue("建议需用 .get()/默认分支：${d.suggestion}", d.suggestion.contains(".get()"))
        assertTrue("建议需判断索引表长范围：${d.suggestion}", d.suggestion.contains("表长") || d.suggestion.contains("越界"))
        assertTrue("建议需打印缺失键与可用键：${d.suggestion}", d.suggestion.contains("可用键"))
        assertStrictBlock(d)
        // 字符串键同样命中
        val s = ToolFailureDiagnosis.diagnose("run", "KeyError: 'sections'")!!
        assertEquals(ToolFailureDiagnosis.CLASS_DICT, s.errorClass)
        assertStrictBlock(s)
    }

    @Test fun runtime_exception_and_unknown_never_report_unclassified() {
        val py = ToolFailureDiagnosis.diagnose(
            "run",
            "Traceback (most recent call last):\n  File \"a.py\", line 3, in <module>\nNameError: name 'x' is not defined",
        )!!
        assertEquals(ToolFailureDiagnosis.CLASS_RUNTIME, py.errorClass)
        assertTrue(py.reason.contains("NameError"))
        assertNotEquals("未归类失败", py.category)
        assertStrictBlock(py)

        val odd = ToolFailureDiagnosis.diagnose("run", "something odd happened")!!
        assertEquals(ToolFailureDiagnosis.CLASS_RUNTIME, odd.errorClass)
        assertNotEquals("未归类失败", odd.category)
        assertTrue(odd.reason.contains("something odd happened"))
        assertStrictBlock(odd)

        assertEquals(null, ToolFailureDiagnosis.diagnose("run", "   "))
    }

    @Test fun state_desync_is_software_origin_and_marks_interrupted() {
        val d = ToolFailureDiagnosis.diagnoseStateDesync("app", "会话 #8 显示运行中但 12s 无新输出")
        assertEquals(ToolFailureDiagnosis.CLASS_DESYNC, d.errorClass)
        assertEquals(ToolFailureDiagnosis.ORIGIN_SOFTWARE, d.origin)
        assertEquals(ToolFailureDiagnosis.DECISION_WAIT_RETRY, d.decision)
        assertEquals(ToolFailureDiagnosis.UI_INTERRUPTED, d.uiState)
        assertTrue(d.suggestion.contains("TurnFinished"))
        assertFalse(d.suggestion.contains("空转工具调用").not())
        assertStrictBlock(d)

        val fromText = ToolFailureDiagnosis.diagnose("app", "【状态同步】UI 状态不同步：界面显示运行中但已中断")!!
        assertEquals(ToolFailureDiagnosis.CLASS_DESYNC, fromText.errorClass)
        assertStrictBlock(fromText)
    }

    @Test fun final_summary_contains_required_fields() {
        val d = ToolFailureDiagnosis.diagnose("run", "ValueError: subsection not found\nfilesize 0xa42899d", forceTerminal = true)!!
        val summary = ToolFailureDiagnosis.finalSummary("已终止（工具连续失败）", 3, d)
        assertTrue(summary.contains("当前状态：已终止（工具连续失败）"))
        assertTrue(summary.contains("失败次数：3"))
        assertTrue(summary.contains("最后一次根因：${ToolFailureDiagnosis.CLASS_SECTION}"))
        assertTrue(summary.contains("下一步可执行建议："))
        assertTrue(summary.contains("节表") || summary.contains("偏移") || summary.contains("安全探测"))
        // 诊断缺失时也必须有完整四字段（禁止空/未归类）
        val fallback = ToolFailureDiagnosis.finalSummary("已终止", 3, null)
        listOf("当前状态：", "失败次数：", "最后一次根因：", "下一步可执行建议：").forEach {
            assertTrue("缺少字段 $it", fallback.contains(it))
        }
        assertTrue(fallback.contains(ToolFailureDiagnosis.CLASS_DESYNC))
    }

    @Test fun retry_gate_blocks_original_retry_after_two_identical_failures() {
        val sigA = ToolFailureDiagnosis.toolSignature("run", "python probe.py --a")
        val sigB = ToolFailureDiagnosis.toolSignature("run", "python probe_fixed.py --a")
        assertNotEquals(sigA, sigB)
        assertEquals(sigA, ToolFailureDiagnosis.toolSignature(" run ", "python probe.py --a"))
        // 2 次以后（第 3 次起）禁止原样重试
        assertFalse(ToolFailureDiagnosis.shouldBlockOriginalRetry(1))
        assertTrue(ToolFailureDiagnosis.shouldBlockOriginalRetry(2))
        assertTrue(ToolFailureDiagnosis.shouldTerminateToolLoop(0, blockedOriginalRetry = true))
        // 修正后仍失败（连续第 3 次）→ 终止；未达上限且非原样重试 → 允许继续修正
        assertFalse(ToolFailureDiagnosis.shouldTerminateToolLoop(2, blockedOriginalRetry = false))
        assertTrue(ToolFailureDiagnosis.shouldTerminateToolLoop(3, blockedOriginalRetry = false))
        assertFalse(ToolFailureDiagnosis.shouldTerminateToolLoop(1, blockedOriginalRetry = false))
    }

    @Test fun detects_missing_path_and_extracts_evidence() {
        val d = ToolFailureDiagnosis.diagnose(
            "run",
            "ls: /root/workspace/projects: No such file or directory\nls: /root/workspace/projects/demo: No such file or directory",
        )!!
        assertEquals("路径不存在", d.category)
        assertEquals(ToolFailureDiagnosis.CLASS_RUNTIME, d.errorClass)
        assertEquals(ToolFailureDiagnosis.ORIGIN_EXTERNAL, d.origin)
        assertTrue(d.reason.contains("不存在"))
        assertTrue(d.suggestion.contains("list_files"))
        assertTrue(d.evidence.contains("/root/workspace/projects"))
        assertStrictBlock(d)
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
        // 既有分类也必须映射到四类之一（禁止未归类）
        listOf(
            "/bin/sh: ./aapt2: Exec format error",
            "open failed: EACCES (Permission denied)",
            "HTTP 401 Unauthorized: invalid api key",
            "FAILURE: Build failed with an exception.",
        ).forEach { raw ->
            val d = ToolFailureDiagnosis.diagnose("run", raw)!!
            assertEquals(ToolFailureDiagnosis.CLASS_RUNTIME, d.errorClass)
            assertStrictBlock(d)
        }
    }

    @Test fun reuses_existing_block_instead_of_double_appending() {
        val raw = "ls: /root/workspace/projects: No such file or directory"
        val auto = ToolFailureDiagnosis.diagnose("run", raw)!!
        val withBlock = raw + "\n\n" + auto.block()
        val parsed = ToolFailureDiagnosis.diagnose("run", withBlock)!!
        assertNotNull(parsed)
        assertEquals(auto.errorClass, parsed.errorClass)
        assertEquals(auto.reason, parsed.reason)
        assertEquals(auto.suggestion, parsed.suggestion)
        assertEquals(auto.decision, parsed.decision)
        assertEquals(auto.uiState, parsed.uiState)
        val fb = ToolFailureDiagnosis.feedbackText("run", withBlock)
        assertTrue(fb.startsWith("【反馈信息 · 沐云杪AI】"))
        assertTrue(fb.contains("工具：run"))
        assertTrue(fb.contains(auto.errorClass))
        assertTrue(fb.contains("错误分类：${auto.errorClass}"))
        // 同一段文本里自检块只出现一次（不重复注入上下文）
        val count = Regex("【AI 自检 · 失败原因】").findAll(fb).count()
        assertEquals(1, count)
        // 反馈文本兜底诊断也必须给出四类之一
        val fbOdd = ToolFailureDiagnosis.feedbackText("run", "totally unknown failure")
        assertTrue(fbOdd.contains("错误分类：TOOL_RUNTIME_EXCEPTION"))
        assertFalse(fbOdd.contains("未归类失败"))
    }

    @Test fun mcp_connection_failures_are_attributed_with_actionable_guidance() {
        // 日志样本 1：明文 HTTP 被系统网络策略拦截
        val rawClear = "「lan-mcp」已注册但连接失败：CLEARTEXT communication to 192.168.1.11 not permitted by network security policy\n" +
            "连接失败排查：1) 确认 MCP 服务已启动并监听本机端口"
        val d1 = ToolFailureDiagnosis.diagnose("mcp_register", rawClear)!!
        assertEquals("MCP 连接失败（明文 HTTP 被系统拦截）", d1.category)
        assertEquals(ToolFailureDiagnosis.CLASS_RUNTIME, d1.errorClass)
        assertEquals(ToolFailureDiagnosis.ORIGIN_EXTERNAL, d1.origin)
        assertTrue(d1.reason.contains("明文"))
        assertTrue(d1.suggestion.contains("测试连接"))
        assertTrue("关键上下文应指向 MCP 连接失败行而不是首行说明", d1.keyContext.contains("CLEARTEXT"))
        assertFalse("不得再把根因写成已注册到应用的说明行", d1.reason.contains("已注册到应用"))
        assertStrictBlock(d1)

        // 日志样本 2：https 访问纯 HTTP 服务导致 TLS 协议错配
        val rawTls = "「lan-mcp-https」已注册但连接失败：Unable to parse TLS packet header\n连接失败排查：1) ..."
        val d2 = ToolFailureDiagnosis.diagnose("mcp_register", rawTls)!!
        assertEquals("MCP 连接失败（TLS 与协议不匹配）", d2.category)
        assertTrue(d2.suggestion.contains("http://"))
        assertTrue(d2.keyContext.contains("TLS"))

        // 日志样本 3：HTTP 401 需要令牌（不能被误判成 AI API Key 鉴权失败）
        val raw401 = "「local-8765」已注册但连接失败：HTTP 401：服务器需要鉴权，请在「设置 → MCP 服务」填写访问令牌（Token），或在请求头配置 Authorization: Bearer <token>"
        val d3 = ToolFailureDiagnosis.diagnose("mcp_register", raw401)!!
        assertEquals("MCP 鉴权失败（HTTP 401）", d3.category)
        assertTrue(d3.suggestion.contains("Token") || d3.suggestion.contains("令牌"))
        assertStrictBlock(d3)
    }

    @Test fun device_shell_disabled_and_deliver_validation_get_clear_guidance() {
        val d1 = ToolFailureDiagnosis.diagnose("device_shell", "[DEVICE_SHELL_DISABLED] device_shell 独立开关未开启（设置 → 设备连接）")!!
        assertEquals("设备控制权限未开启", d1.category)
        assertTrue(d1.suggestion.contains("device_shell"))
        val d2 = ToolFailureDiagnosis.diagnose(
            "deliver",
            "交付校验未通过：用户要文档成品：交付清单必须包含完整文档文件（.md/.txt/.docx 等）。请先产出并校验成品，再重新调用 deliver。",
        )!!
        assertEquals("交付校验未通过", d2.category)
        assertTrue(d2.suggestion.contains("成品"))
        assertStrictBlock(d1)
        assertStrictBlock(d2)
    }
}

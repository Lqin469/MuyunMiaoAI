package com.muyun.miao.core.dev

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** 工具解析与路径防护单元测试（v0.1.60，审计问题 13）。 */
class DevSandboxTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun parseCalls_parsesSingleDevCallBlock() {
        val text = "先看看文件。\n<<<DEV_CALL>>>\n{\"tool\":\"read_file\",\"path\":\"a.txt\"}\n<<<END_DEV_CALL>>>"
        val calls = DevSandbox.parseCalls(text)
        assertEquals(1, calls.size)
        assertEquals("read_file", calls[0].tool)
        assertEquals("a.txt", calls[0].args.optString("path"))
    }

    @Test
    fun parseCalls_handlesMalformedMarkerVariants() {
        // 斜杠闭合、大小写、多余尖括号均应兼容
        val text = "<<<DEV_CALL>>>\n{\"tool\":\"list_files\"}\n<<</END_DEV_CALL>>>"
        val calls = DevSandbox.parseCalls(text)
        assertEquals(1, calls.size)
        assertEquals("list_files", calls[0].tool)
    }

    @Test
    fun parseCalls_returnsEmptyForPlainText() {
        assertTrue(DevSandbox.parseCalls("普通回复，没有调用工具").isEmpty())
    }

    @Test
    fun resolveExisting_blocksPathTraversal() {
        val root = tmp.newFolder("root")
        File(root, "a.txt").writeText("hello")
        assertNotNull(DevSandbox.resolveExisting(root, "a.txt", ""))
        assertNull(DevSandbox.resolveExisting(root, "../outside.txt", ""))
        assertNull(DevSandbox.resolveExisting(root, "..\\outside.txt", ""))
        assertNull(DevSandbox.resolveExisting(root, "/etc/passwd", ""))
    }

    @Test
    fun joinPrelude_separatesIfBlockFromCommandWithNewline() {
        // v0.1.78 回归：android prelude 以 fi 结尾，直接拼命令会变成 `fi echo ...` → sh 语法错误
        val prelude = "if [ ! -f /tmp/x ]; then :; fi "
        val joined = DevEnvironment.joinPrelude(prelude, "echo ready")
        assertEquals("if [ ! -f /tmp/x ]; then :; fi\necho ready", joined)
        assertEquals("echo ready", DevEnvironment.joinPrelude("", "echo ready"))
    }

    @Test
    fun timeoutAdvice_givesActionableNextSteps() {
        // v0.1.79 回归（体检测试报告 B2）：超时提示必须带省时写法与 timeout_sec，避免模型原样重试慢命令
        val reverse = DevEnvironment.timeoutAdvice("reverse", 1200)
        assertTrue(reverse.contains("1200s"))
        assertTrue(reverse.contains("/tmp"))
        assertTrue(reverse.contains("timeout_sec"))
        assertTrue(DevEnvironment.timeoutAdvice("android", 1800).contains("timeout_sec"))
    }
}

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
}

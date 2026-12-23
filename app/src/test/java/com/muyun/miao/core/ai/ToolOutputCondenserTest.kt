package com.muyun.miao.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.1.93：工具输出确定性压缩（头尾 2000 字、保留错误/路径、折叠重复 INFO）。 */
class ToolOutputCondenserTest {
    @Test
    fun shortOutputIsUnchangedExceptTrim() {
        val raw = "已写入 应用/Demo/index.html\n大小：12 KB"
        assertEquals(raw, ToolOutputCondenser.condense(raw, "write_file"))
    }

    @Test
    fun longBuildLogKeepsErrorsPathsAndCapsLength() {
        val sb = StringBuilder()
        repeat(300) { sb.append("> Task :app:compileDebugJavaWithJavac UP-TO-DATE\n") }
        sb.append("e: file:///project/app/src/main/java/Main.java:12:5 error: cannot find symbol\n")
        sb.append("FAILURE: Build failed with an exception.\n")
        sb.append("BUILD FAILED in 12s\n")
        repeat(300) { sb.append("INFO normal progress line $it\n") }
        val out = ToolOutputCondenser.condense(sb.toString(), "env_call")
        assertTrue(out.length <= ToolOutputCondenser.MAX_CHARS + 120)
        assertTrue(out.contains("cannot find symbol"))
        assertTrue(out.contains("BUILD FAILED"))
        assertTrue(out.contains("Main.java"))
        assertTrue(out.contains("省略") || out.contains("折叠"))
    }

    @Test
    fun longNonLogOutputUsesHeadAndTail() {
        val head = "HEAD_MARKER\n" + "a".repeat(5000)
        val tail = "b".repeat(5000) + "\nTAIL_MARKER"
        val out = ToolOutputCondenser.condense(head + tail, "write_file")
        assertTrue(out.length <= ToolOutputCondenser.MAX_CHARS + 120)
        assertTrue(out.contains("HEAD_MARKER"))
        assertTrue(out.contains("TAIL_MARKER"))
        assertTrue(out.contains("工具输出已压缩"))
    }

    @Test
    fun failFastDigestExtractsKeyLinesOnly() {
        val raw = "normal\nERROR first problem\nanother info\nat com.example.Main.main(Main.kt:10)\nFATAL boom"
        val digest = ToolOutputCondenser.failFastDigest(raw, 6)
        assertTrue(digest.contains("ERROR first problem"))
        assertTrue(digest.contains("FATAL boom"))
        assertFalse(digest.contains("another info"))
    }
}

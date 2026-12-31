package com.muyun.miao.core.ai

import com.muyun.miao.core.util.ToolOutputCondenser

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

    @Test
    fun projectCompactsFileWriteSuccess() {
        val raw = "已写入 应用/Demo/index.html（2.1 KB）\n校验通过\n" + "回显正文".repeat(300)
        val out = ToolOutputCondenser.project("write_file", raw, ok = true)
        assertTrue(out.contains("已写入"))
        assertTrue(out.length <= 380)
        assertFalse(out.contains("回显正文".repeat(20)))
    }

    @Test
    fun projectKeepsSearchHeadAndElidesRest() {
        val lines = (1..120).joinToString("\n") { "src/File$it.kt:$it: 命中内容" }
        val out = ToolOutputCondenser.project("search_files", lines, ok = true)
        assertTrue(out.contains("src/File1.kt"))
        assertTrue(out.contains("已省略") || out.contains("截断"))
        assertTrue(out.length < lines.length / 3)
    }

    @Test
    fun projectFailureKeepsErrorLinesWithinTighterCap() {
        val raw = "INFO start\n" + "normal log line\n".repeat(200) + "ERROR build failed: cannot resolve symbol\n"
        val out = ToolOutputCondenser.project("env_call", raw, ok = false)
        assertTrue(out.contains("ERROR build failed"))
        assertTrue(out.length <= 1500)
    }
}

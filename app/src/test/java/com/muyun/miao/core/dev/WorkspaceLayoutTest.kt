package com.muyun.miao.core.dev

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.1：按 qyguifan / muyun-handoff 规范整理 Mychangwu 目录结构与项目骨架。 */
class WorkspaceLayoutTest {

    private fun tempDir(name: String): File {
        val d = File(System.getProperty("java.io.tmpdir") ?: "/tmp", "muyun_layout_$name")
        d.deleteRecursively(); d.mkdirs(); return d
    }

    @Test fun ensureWorkspaceLayout_creates_standard_dirs_and_doc_idempotently() {
        val root = tempDir("ws")
        DevWorkspace.ensureWorkspaceLayout(root)
        assertTrue(File(root, "projects").isDirectory)
        assertTrue(File(root, "附件").isDirectory)
        assertTrue(File(root, "工具索引").isDirectory)
        val doc = File(root, "目录说明.md")
        assertTrue(doc.isFile)
        val text = doc.readText()
        assertTrue(text.contains("projects/"))
        assertTrue(text.contains("开发文档/"))
        assertTrue(text.contains(".handoff/"))
        // 幂等：已存在的说明与文件不被覆盖
        doc.writeText("custom")
        DevWorkspace.ensureWorkspaceLayout(root)
        assertEquals("custom", doc.readText())
    }

    @Test fun ensureProjectSkeleton_creates_standard_structure_and_keeps_user_edits() {
        val root = tempDir("proj")
        val dir = File(root, "projects/demo")
        DevWorkspace.ensureProjectSkeleton(dir, "示例应用")
        val expected = listOf(
            "AGENTS.md",
            "开发文档/开发日志.md", "开发文档/功能日志.md", "开发文档/开发过程恢复.md",
            "测试调试", "参考",
            ".handoff/AGENT.md", ".handoff/STATE.md", ".handoff/STATE.json",
            ".handoff/FEATURES.md", ".handoff/MAP.md", ".handoff/CONVENTIONS.md",
        )
        expected.forEach { assertTrue("缺少 $it", File(dir, it).exists()) }
        assertTrue(File(dir, ".handoff/STATE.json").readText().contains("示例应用"))
        // 已有文件不被覆盖
        File(dir, "AGENTS.md").writeText("user edit")
        DevWorkspace.ensureProjectSkeleton(dir, "示例应用")
        assertEquals("user edit", File(dir, "AGENTS.md").readText())
    }
}

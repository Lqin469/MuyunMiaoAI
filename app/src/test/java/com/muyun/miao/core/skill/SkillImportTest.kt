package com.muyun.miao.core.skill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** v0.3.14：AI 直接安装 Skills（本地 zip / md / 目录 / 文本）解析单测。 */
class SkillImportTest {
    private fun tempDir(): File = File(System.getProperty("java.io.tmpdir"), "miao_skill_test_${System.nanoTime()}").apply { mkdirs() }

    @Test fun fromPath_zipWithSkillMd_installsPlugin() {
        val dir = tempDir()
        val zip = File(dir, "pojia-skill-v2.0.zip")
        ZipOutputStream(zip.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("pojia/SKILL.md"))
            z.write("---\nname: 破甲\ndescription: 穿透分析\n---\n按步骤分析目标并输出结论。".toByteArray())
            z.closeEntry()
        }
        val res = SkillImport.fromPath(zip).getOrThrow()
        assertEquals(1, res.size)
        assertEquals("pojia-skill-v2.0", res.first().name)
        assertTrue(res.first().instructions.contains("按步骤分析"))
        dir.deleteRecursively()
    }

    @Test fun fromPath_markdownFile_parsesFrontmatter() {
        val dir = tempDir()
        val md = File(dir, "muxiaoyun.md")
        md.writeText("---\nname: 沐小云\ndescription: 助手\n---\n先给结论再给步骤。")
        val res = SkillImport.fromPath(md).getOrThrow()
        assertEquals(1, res.size)
        assertEquals("沐小云", res.first().name)
        assertTrue(res.first().instructions.contains("先给结论"))
        dir.deleteRecursively()
    }

    @Test fun fromText_installsInlineContent() {
        val res = SkillImport.fromText("# 规则\n所有回答使用中文。", "内联技能").getOrThrow()
        assertEquals(1, res.size)
        assertEquals("内联技能", res.first().name)
        assertTrue(res.first().instructions.contains("所有回答使用中文"))
    }

    @Test fun fromPath_directoryWithSkillMd_installsPlugin() {
        val dir = tempDir()
        val pkg = File(dir, "my-skill").apply { mkdirs() }
        File(pkg, "SKILL.md").writeText("---\nname: 目录技能\n---\n目录内说明正文。")
        val res = SkillImport.fromPath(pkg).getOrThrow()
        assertEquals(1, res.size)
        assertTrue(res.first().instructions.contains("目录内说明正文"))
        dir.deleteRecursively()
    }
}

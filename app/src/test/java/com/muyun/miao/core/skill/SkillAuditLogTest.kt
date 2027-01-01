package com.muyun.miao.core.skill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v0.4.4：技能调用审计（TSV 写入/读取/截断/新条目在前）。 */
class SkillAuditLogTest {
    private fun tempFile() = File(System.getProperty("java.io.tmpdir"), "miao_skill_audit_${System.nanoTime()}.tsv")

    @Test fun appendAndReadRecentReturnsNewestFirst() {
        val file = tempFile()
        val log = SkillAuditLog(file)
        log.append(SkillAuditEntry(1000L, true, 1L, "Grill Me."))
        log.append(SkillAuditEntry(2000L, false, 2L, "破甲"))
        val recent = log.readRecent(5)
        assertEquals(listOf("破甲", "Grill Me."), recent.map { it.skillName })
        assertEquals(false, recent.first().ok)
        assertEquals(2L, recent.first().convId)
        file.delete()
    }

    @Test fun tabsAndNewlinesAreSanitizedAndBlankSkillRejected() {
        val entry = SkillAuditLog.decode(SkillAuditLog.encode(SkillAuditEntry(5L, true, 9L, "a\tb\nc")))
        assertEquals("a b c", entry?.skillName)
        assertNull(SkillAuditLog.decode("5\t1\t9\t "))
        assertNull(SkillAuditLog.decode("bad line"))
    }

    @Test fun keepsOnlyRecentLinesUpToLimit() {
        val file = tempFile()
        val log = SkillAuditLog(file)
        repeat(SkillAuditLog.MAX_LINES + 10) { i ->
            log.append(SkillAuditEntry(i.toLong(), true, 1L, "skill-$i"))
        }
        val lines = file.readLines()
        assertEquals(SkillAuditLog.MAX_LINES, lines.size)
        val recent = log.readRecent(1)
        assertTrue(recent.single().skillName == "skill-${SkillAuditLog.MAX_LINES + 9}")
        file.delete()
    }
}

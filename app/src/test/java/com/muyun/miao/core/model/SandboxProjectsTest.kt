package com.muyun.miao.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.1.96：沙盒项目名称/slug/排序/继承纯逻辑测试。 */
class SandboxProjectsTest {

    @Test
    fun validateName_rejectsBlankAndDuplicateIgnoringCase() {
        assertEquals("项目名称不能为空", SandboxProjects.validateName("   ", emptyList()))
        val existing = listOf(SandboxProject("My App", "my-app", "projects/my-app/", 100L))
        assertTrue(SandboxProjects.validateName("my app", existing)!!.contains("同名项目"))
        assertNull(SandboxProjects.validateName("Other", existing))
    }

    @Test
    fun slugBase_isAsciiSafeAndStableForNonAsciiNames() {
        assertEquals("my-app", SandboxProjects.slugBase("  My App  "))
        assertEquals("a-b-2", SandboxProjects.slugBase("a__b--2"))
        val cn1 = SandboxProjects.slugBase("待办清单")
        val cn2 = SandboxProjects.slugBase("待办清单")
        assertTrue(cn1.startsWith("project-"))
        assertEquals(cn1, cn2)
        assertFalse(cn1.contains('/'))
        // 不同中文名称得到不同 slug 基名
        assertFalse(cn1 == SandboxProjects.slugBase("记账应用"))
    }

    @Test
    fun uniqueSlug_onlyAppendsNumberOnSlugConflict() {
        assertEquals("my-app", SandboxProjects.uniqueSlug("My App", emptyList()))
        assertEquals("other-name", SandboxProjects.uniqueSlug("Other Name", emptyList(), listOf("other")))
        // 名称不同但 slug 冲突：只对 slug 追加序号
        assertEquals("my-app-2", SandboxProjects.uniqueSlug("my-app", listOf("my-app")))
        assertEquals("my-app-3", SandboxProjects.uniqueSlug("My App", listOf("my-app", "my-app-2")))
        // 磁盘已有目录也视为 slug 冲突，避免覆盖已有目录
        assertEquals("my-app-2", SandboxProjects.uniqueSlug("My App", emptyList(), listOf("my-app")))
    }

    @Test
    fun sortedForPicker_recentUsedFirst_thenCreatedAtDesc() {
        val list = listOf(
            SandboxProject("A", "a", "projects/a/", createdAt = 100L, lastUsedAt = null),
            SandboxProject("B", "b", "projects/b/", createdAt = 300L, lastUsedAt = null),
            SandboxProject("C", "c", "projects/c/", createdAt = 200L, lastUsedAt = 50L),
            SandboxProject("D", "d", "projects/d/", createdAt = 400L, lastUsedAt = 80L),
        )
        val sorted = SandboxProjects.sortedForPicker(list)
        // 有 lastUsedAt 的置顶且最近使用优先；其余按 createdAt 倒序
        assertEquals(listOf("d", "c", "b", "a"), sorted.map { it.slug })
    }

    @Test
    fun newConversation_startsWithoutAnyBinding() {
        // v0.2.00：新对话默认不带任何绑定——上个会话的沙盒/本地绑定都不继承
        val created = SandboxProjects.newConversation(id = 99L, now = 1234L)
        assertEquals(99L, created.id)
        assertEquals("新对话", created.title)
        assertEquals("", created.projectType)
        assertEquals("", created.projectName)
        assertEquals("", created.projectDir)
        assertNull(created.projectSlug)
        assertEquals("", created.boundDir)
        assertEquals("", created.boundDirName)
        assertFalse(created.projectAuto)
        assertEquals(1234L, created.updatedAt)
        assertTrue(created.messages.isEmpty())
    }

    @Test
    fun dirOf_isFixedProjectsSlugForm() {
        assertEquals("projects/demo/", SandboxProjects.dirOf("demo"))
        assertNotNull(SandboxProjects.dirOf("demo"))
    }
}

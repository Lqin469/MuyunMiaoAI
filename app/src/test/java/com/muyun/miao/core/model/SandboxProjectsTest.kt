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
    fun newConversationInheriting_onlyCopiesSandboxScope() {
        val sandboxConv = Conversation(
            id = 1L,
            title = "开发项目",
            messages = emptyList(),
            projectType = SandboxProjects.TYPE_SANDBOX,
            projectName = "演示",
            projectSlug = "demo",
            projectDir = "projects/demo/",
            boundDir = "projects/demo/",
            boundDirName = "演示",
        )
        val created = SandboxProjects.newConversationInheriting(sandboxConv, id = 99L, now = 1234L)
        assertEquals(99L, created.id)
        assertEquals("新对话", created.title)
        assertEquals(SandboxProjects.TYPE_SANDBOX, created.projectType)
        assertEquals("demo", created.projectSlug)
        assertEquals("projects/demo/", created.projectDir)
        assertEquals("演示", created.projectName)
        assertEquals("projects/demo/", created.boundDir)
        assertEquals("演示", created.boundDirName)
        assertFalse(created.projectAuto)

        // 本地绑定 / 未绑定不继承
        val localConv = sandboxConv.copy(projectType = SandboxProjects.TYPE_LOCAL, projectSlug = null, projectDir = "content://tree/x")
        val localNew = SandboxProjects.newConversationInheriting(localConv, id = 100L, now = 1234L)
        assertEquals("", localNew.projectType)
        assertNull(localNew.projectSlug)
        assertEquals("", localNew.projectDir)

        val plainNew = SandboxProjects.newConversationInheriting(null, id = 101L, now = 1234L)
        assertEquals("", plainNew.projectType)
        assertEquals("", plainNew.projectDir)
    }

    @Test
    fun dirOf_isFixedProjectsSlugForm() {
        assertEquals("projects/demo/", SandboxProjects.dirOf("demo"))
        assertNotNull(SandboxProjects.dirOf("demo"))
    }
}

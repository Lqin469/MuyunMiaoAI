package com.muyun.miao.core.dev

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** v0.1.96：当前工作目录（projectDir + projectType）路径解析测试。 */
class ProjectWorkspaceTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun sandboxBase_acceptsOnlyProjectsSlugForm() {
        val root = tmp.newFolder("root")
        val scope = ProjectScope(ProjectScope.TYPE_SANDBOX, "projects/demo/", "demo", "演示")
        val base = ProjectWorkspace.sandboxBase(root, scope)
        assertEquals(File(root, "projects/demo").canonicalFile, base)

        assertNull(ProjectWorkspace.sandboxBase(root, scope.copy(dir = "projects/a/b/")))
        assertNull(ProjectWorkspace.sandboxBase(root, scope.copy(dir = "应用/demo/")))
        assertNull(ProjectWorkspace.sandboxBase(root, scope.copy(dir = "projects/../outside/")))
        assertNull(ProjectWorkspace.sandboxBase(root, scope.copy(type = ProjectScope.TYPE_LOCAL)))
        assertNull(ProjectWorkspace.sandboxBase(root, scope.copy(dir = "")))
    }

    @Test
    fun resolve_relativeAndBlankPathsLandUnderBase() {
        val root = tmp.newFolder("root")
        val base = File(root, "projects/demo").apply { mkdirs() }
        val blank = ProjectWorkspace.resolve(base, "  ", allowBlank = true)
        assertTrue(blank is ScopedPathResult.Ok)
        assertEquals(base.canonicalFile, (blank as ScopedPathResult.Ok).file)

        val rel = ProjectWorkspace.resolve(base, "src/Main.kt")
        assertTrue(rel is ScopedPathResult.Ok)
        assertEquals(File(base, "src/Main.kt").canonicalFile, (rel as ScopedPathResult.Ok).file)

        val invalid = ProjectWorkspace.resolve(base, "", allowBlank = false)
        assertTrue(invalid is ScopedPathResult.Invalid)
    }

    @Test
    fun resolve_absoluteInsideAllowed_outsideReturnsOutsideWorkspace() {
        val root = tmp.newFolder("root")
        val base = File(root, "projects/demo").apply { mkdirs() }
        val insideAbs = File(base, "notes/a.txt").absolutePath
        val inside = ProjectWorkspace.resolve(base, insideAbs)
        assertTrue(inside is ScopedPathResult.Ok)
        assertEquals(File(insideAbs).canonicalFile, (inside as ScopedPathResult.Ok).file)

        val outsideAbs = File(tmp.root, "other.txt").absolutePath
        val outside = ProjectWorkspace.resolve(base, outsideAbs)
        assertTrue(outside is ScopedPathResult.Outside)
        // 相对路径向上越界同样判为项目根外
        assertTrue(ProjectWorkspace.resolve(base, "../../outside.txt") is ScopedPathResult.Outside)
        assertTrue(ProjectWorkspace.resolve(base, "/etc/passwd") is ScopedPathResult.Outside)
        assertTrue(ProjectWorkspace.resolve(base, "content://provider/tree/x") is ScopedPathResult.Outside)
    }

    @Test
    fun resolve_allowOutside_onlyWhenApproved() {
        val root = tmp.newFolder("root")
        val base = File(root, "projects/demo").apply { mkdirs() }
        val outsideAbs = File(tmp.root, "approved.txt").absolutePath

        // 默认（未批准）：根外路径仍返回 outside_workspace
        assertTrue(ProjectWorkspace.resolve(base, outsideAbs) is ScopedPathResult.Outside)

        // 用户确认后 allowOutside=true：仅放行可映射为文件的根外路径
        val approved = ProjectWorkspace.resolve(base, outsideAbs, allowOutside = true)
        assertTrue(approved is ScopedPathResult.Ok)
        assertEquals(File(outsideAbs).canonicalFile, (approved as ScopedPathResult.Ok).file)
        val traversal = ProjectWorkspace.resolve(base, "../../approved.txt", allowOutside = true)
        assertTrue(traversal is ScopedPathResult.Ok)
        // content:// 无法映射为 File，即使批准也仍按根外处理
        assertTrue(ProjectWorkspace.resolve(base, "content://provider/tree/x", allowOutside = true) is ScopedPathResult.Outside)
    }

    @Test
    fun displayRel_andOutsideMessage_areConsistent() {
        val root = tmp.newFolder("root")
        val base = File(root, "projects/demo").apply { mkdirs() }
        val file = File(base, "src/a.kt").apply { parentFile!!.mkdirs(); writeText("x") }
        assertEquals("src/a.kt", ProjectWorkspace.displayRel(base, file))
        val msg = ProjectWorkspace.outsideMessage("/tmp/x", base)
        assertTrue(msg.contains(ProjectWorkspace.OUTSIDE_WORKSPACE))
        assertTrue(msg.contains("等待用户确认"))
    }

    @Test
    fun localBase_acceptsAbsolutePathOnly() {
        val root = tmp.newFolder("local")
        val scope = ProjectScope(ProjectScope.TYPE_LOCAL, root.absolutePath, null, "本地项目")
        assertEquals(root.canonicalFile, ProjectWorkspace.localBase(scope))
        assertNull(ProjectWorkspace.localBase(scope.copy(dir = "content://tree/primary%3ADownload")))
        assertFalse(ProjectScope.of("local", " ", null, "x")?.isActive ?: false)
        val parsed = ProjectScope.of(ProjectScope.TYPE_LOCAL, root.absolutePath, null, "本地项目")
        assertTrue(parsed != null && parsed.isActive)
        assertNull(ProjectScope.of("", "anything", null, "x"))
    }
}

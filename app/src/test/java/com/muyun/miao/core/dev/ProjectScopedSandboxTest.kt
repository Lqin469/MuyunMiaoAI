package com.muyun.miao.core.dev

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** v0.1.96：绑定项目后 DevSandbox 工具层按当前工作目录解析（sandbox / local / outside_workspace）。 */
class ProjectScopedSandboxTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun sandboxScope(slug: String = "demo") =
        ProjectScope(ProjectScope.TYPE_SANDBOX, "projects/$slug/", slug, "演示项目")

    @Test
    fun sandbox_writeAndRead_relativePathLandsInProjectBase() {
        val root = tmp.newFolder("ws")
        val base = File(root, "projects/demo").apply { mkdirs() }
        val scope = sandboxScope()

        val write = DevSandbox.execute(
            root,
            DevCall("write_file", JSONObject().put("path", "index.html").put("content", "<h1>hello</h1>")),
            scope = scope,
        )
        assertTrue(write.output, write.ok)
        val target = File(base, "index.html")
        assertTrue(target.isFile)
        assertEquals("<h1>hello</h1>", target.readText())
        assertEquals("index.html", write.detail)
        assertTrue(write.files.contains("projects/demo/index.html"))
        // 不应落到旧的分类目录
        assertFalse(File(root, "应用/demo/index.html").exists())

        val read = DevSandbox.execute(root, DevCall("read_file", JSONObject().put("path", "index.html")), scope = scope)
        assertTrue(read.ok)
        assertTrue(read.output.contains("<h1>hello</h1>"))
    }

    @Test
    fun sandbox_outsideAbsolutePath_returnsOutsideWorkspaceAndDoesNotWrite() {
        val root = tmp.newFolder("ws")
        File(root, "projects/demo").mkdirs()
        val scope = sandboxScope()
        val outsideFile = File(tmp.root, "outside_should_not_exist.txt")

        val write = DevSandbox.execute(
            root,
            DevCall("write_file", JSONObject().put("path", outsideFile.absolutePath).put("content", "hack")),
            scope = scope,
        )
        assertFalse(write.ok)
        assertTrue(write.output.contains(ProjectWorkspace.OUTSIDE_WORKSPACE))
        assertTrue(write.output.contains("等待用户确认"))
        assertFalse(outsideFile.exists())

        val traversal = DevSandbox.execute(
            root,
            DevCall("read_file", JSONObject().put("path", "../../outside.txt")),
            scope = scope,
        )
        assertFalse(traversal.ok)
        assertTrue(traversal.output.contains(ProjectWorkspace.OUTSIDE_WORKSPACE))

        val delete = DevSandbox.execute(
            root,
            DevCall("delete_file", JSONObject().put("path", "../../outside.txt")),
            scope = scope,
        )
        assertFalse(delete.ok)
        assertTrue(delete.output.contains(ProjectWorkspace.OUTSIDE_WORKSPACE))
    }

    @Test
    fun sandbox_allowOutside_onlyAfterApproval() {
        val root = tmp.newFolder("ws")
        File(root, "projects/demo").mkdirs()
        val scope = sandboxScope()
        val outsideFile = File(tmp.root, "approved_outside.txt")

        // 未批准：仍拒绝且不写入
        val denied = DevSandbox.execute(
            root,
            DevCall("write_file", JSONObject().put("path", outsideFile.absolutePath).put("content", "no")),
            scope = scope,
        )
        assertFalse(denied.ok)
        assertTrue(denied.output.contains(ProjectWorkspace.OUTSIDE_WORKSPACE))
        assertFalse(outsideFile.exists())

        // 用户确认后 allowOutside=true：仅本次调用放行根外写入
        val approved = DevSandbox.execute(
            root,
            DevCall("write_file", JSONObject().put("path", outsideFile.absolutePath).put("content", "yes")),
            scope = scope,
            allowOutside = true,
        )
        assertTrue(approved.output, approved.ok)
        assertEquals("yes", outsideFile.readText())

        // 下一次未携带 allowOutside 的读取仍按 outside_workspace 拒绝
        val readDenied = DevSandbox.execute(
            root,
            DevCall("read_file", JSONObject().put("path", outsideFile.absolutePath)),
            scope = scope,
        )
        assertFalse(readDenied.ok)
        assertTrue(readDenied.output.contains(ProjectWorkspace.OUTSIDE_WORKSPACE))

        val readAllowed = DevSandbox.execute(
            root,
            DevCall("read_file", JSONObject().put("path", outsideFile.absolutePath)),
            scope = scope,
            allowOutside = true,
        )
        assertTrue(readAllowed.ok)
        assertTrue(readAllowed.output.contains("yes"))
    }

    @Test
    fun sandbox_absoluteInsideBase_isAllowed() {
        val root = tmp.newFolder("ws")
        val base = File(root, "projects/demo").apply { mkdirs() }
        val scope = sandboxScope()
        val inside = File(base, "a/b.txt")
        val res = DevSandbox.execute(
            root,
            DevCall("write_file", JSONObject().put("path", inside.absolutePath).put("content", "ok")),
            scope = scope,
        )
        assertTrue(res.output, res.ok)
        assertTrue(inside.isFile)
        assertEquals("ok", inside.readText())
    }

    @Test
    fun sandbox_dirListSearchEditAndDelete_useWorkdirPaths() {
        val root = tmp.newFolder("ws")
        val base = File(root, "projects/demo").apply { mkdirs() }
        File(base, "index.html").writeText("hello needle")
        val scope = sandboxScope()

        val list = DevSandbox.execute(root, DevCall("list_files", JSONObject()), scope = scope)
        assertTrue(list.ok)
        assertTrue(list.output.contains("index.html"))

        val search = DevSandbox.execute(root, DevCall("search_files", JSONObject().put("query", "needle")), scope = scope)
        assertTrue(search.ok)
        assertTrue(search.output.contains("index.html:1"))
        assertTrue(search.output.contains("共命中 1 处"))

        val mkdir = DevSandbox.execute(root, DevCall("make_dir", JSONObject().put("path", "src/main")), scope = scope)
        assertTrue(mkdir.ok)
        assertTrue(File(base, "src/main").isDirectory)

        val edit = DevSandbox.execute(
            root,
            DevCall("edit_file", JSONObject().put("path", "index.html").put("old_string", "hello").put("new_string", "hi")),
            scope = scope,
        )
        assertTrue(edit.output, edit.ok)
        assertEquals("hi needle", File(base, "index.html").readText())

        // 不能删除当前工作目录根
        val delRoot = DevSandbox.execute(root, DevCall("delete_file", JSONObject().put("path", ".")), scope = scope)
        assertFalse(delRoot.ok)
        assertTrue(base.isDirectory)

        val delFile = DevSandbox.execute(root, DevCall("delete_file", JSONObject().put("path", "index.html")), scope = scope)
        assertTrue(delFile.output, delFile.ok)
        assertFalse(File(base, "index.html").exists())
    }

    @Test
    fun sandbox_run_basicCommands_resolveFromProjectBase() {
        val root = tmp.newFolder("ws")
        val base = File(root, "projects/demo").apply { mkdirs() }
        val scope = sandboxScope()

        val pwd = DevSandbox.execute(root, DevCall("run", JSONObject().put("command", "pwd")), scope = scope)
        assertTrue(pwd.ok)
        assertEquals(base.canonicalPath, pwd.output.trim())

        val mkdir = DevSandbox.execute(root, DevCall("run", JSONObject().put("command", "mkdir sub")), scope = scope)
        assertTrue(mkdir.ok)
        assertTrue(File(base, "sub").isDirectory)

        val echo = DevSandbox.execute(root, DevCall("run", JSONObject().put("command", "echo hello > note.txt")), scope = scope)
        assertTrue(echo.ok)
        assertEquals("hello", File(base, "note.txt").readText().trim())
        assertTrue(echo.files.contains("projects/demo/note.txt"))

        val cat = DevSandbox.execute(root, DevCall("run", JSONObject().put("command", "cat note.txt")), scope = scope)
        assertTrue(cat.ok)
        assertTrue(cat.output.contains("hello"))

        val outside = DevSandbox.execute(root, DevCall("run", JSONObject().put("command", "ls /etc")), scope = scope)
        assertFalse(outside.ok)
        assertTrue(outside.output.contains(ProjectWorkspace.OUTSIDE_WORKSPACE))
    }

    @Test
    fun local_relativePathLandsInLocalBase_andOutsideBlocked() {
        val root = tmp.newFolder("ws")
        val localDir = tmp.newFolder("localProject")
        val scope = ProjectScope(ProjectScope.TYPE_LOCAL, localDir.absolutePath, null, "本地项目")

        val write = DevSandbox.execute(
            root,
            DevCall("write_file", JSONObject().put("path", "docs/readme.md").put("content", "# hi")),
            scope = scope,
        )
        assertTrue(write.output, write.ok)
        val file = File(localDir, "docs/readme.md")
        assertTrue(file.isFile)
        assertEquals("# hi", file.readText())

        val read = DevSandbox.execute(root, DevCall("read_file", JSONObject().put("path", "docs/readme.md")), scope = scope)
        assertTrue(read.ok)
        assertTrue(read.output.contains("# hi"))

        val outside = DevSandbox.execute(
            root,
            DevCall("write_file", JSONObject().put("path", File(tmp.root, "out_local.txt").absolutePath).put("content", "x")),
            scope = scope,
        )
        assertFalse(outside.ok)
        assertTrue(outside.output.contains(ProjectWorkspace.OUTSIDE_WORKSPACE))
        assertFalse(File(tmp.root, "out_local.txt").exists())
    }

    @Test
    fun invalidScope_returnsExplicitErrorInsteadOfFallingBack() {
        val root = tmp.newFolder("ws")
        val scope = ProjectScope(ProjectScope.TYPE_SANDBOX, "projects/../escape/", "x", "bad")
        val res = DevSandbox.execute(root, DevCall("write_file", JSONObject().put("path", "a.txt").put("content", "x")), scope = scope)
        assertFalse(res.ok)
        assertTrue(res.output.contains("当前工作目录不可用"))
        assertFalse(File(root, "应用").exists())
    }

    @Test
    fun local_apkBuild_isRejectedWithClearMessage() {
        val root = tmp.newFolder("ws")
        val localDir = tmp.newFolder("localBuild")
        val scope = ProjectScope(ProjectScope.TYPE_LOCAL, localDir.absolutePath, null, "本地项目")
        val res = DevSandbox.execute(root, DevCall("apk_build", JSONObject()), scope = scope)
        assertFalse(res.ok)
        assertTrue(res.output.contains("暂不支持本地目录项目"))
    }

    @Test
    fun noScope_keepsLegacyCategoryBehavior() {
        val root = tmp.newFolder("ws")
        val res = DevSandbox.execute(
            root,
            DevCall("write_file", JSONObject().put("path", "index.html").put("project", "demo").put("content", "<p>x</p>")),
        )
        assertTrue(res.ok)
        assertTrue(File(root, "应用/demo/index.html").isFile)
        assertTrue(res.files.contains("应用/demo/index.html"))
    }
}

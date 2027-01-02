package com.muyun.miao.core.dev

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.1：容器执行前的工作区/项目目录预检与自动映射。 */
class WorkspacePreflightTest {

    private fun tempDir(name: String): File {
        val d = File(System.getProperty("java.io.tmpdir") ?: "/tmp", "muyun_pre_$name")
        d.deleteRecursively(); d.mkdirs(); return d
    }

    @Test fun project_exists_in_workspace_no_bind_no_error() {
        val ws = tempDir("ws1")
        File(ws, "projects/p1/src").mkdirs()
        val out = WorkspacePreflight.prepare(ws, "ls /root/workspace/projects/p1/src && wc -l /root/workspace/projects/p1/src/*.java")
        assertTrue(out.ok)
        assertTrue(out.binds.isEmpty())
        assertTrue(out.note.isEmpty())
    }

    @Test fun missing_projects_auto_maps_from_candidate_root() {
        val ws = tempDir("ws2") // 没有 projects
        val cand = tempDir("cand2")
        File(cand, "projects/p1/src").mkdirs()
        val out = WorkspacePreflight.prepare(ws, "cd /root/workspace/projects/p1 && ls src", listOf(cand))
        assertTrue("out=$out", out.ok)
        assertEquals(1, out.binds.size)
        val (host, guest) = out.binds.single()
        assertEquals(File(cand, "projects").absolutePath, host)
        assertEquals("/root/workspace/projects", guest)
        assertTrue(out.note.contains("已自动映射项目目录"))
        // 工作区里创建了挂载点目录
        assertTrue(File(ws, "projects").isDirectory)
    }

    @Test fun missing_slug_maps_single_project_when_projects_dir_exists() {
        val ws = tempDir("ws3")
        File(ws, "projects/other").mkdirs()
        val cand = tempDir("cand3")
        File(cand, "projects/p1").mkdirs()
        val out = WorkspacePreflight.prepare(ws, "ls /root/workspace/projects/p1", listOf(cand))
        assertTrue(out.ok)
        assertEquals(File(cand, "projects/p1").absolutePath to "/root/workspace/projects/p1", out.binds.single())
        assertTrue(File(ws, "projects/p1").isDirectory)
    }

    @Test fun missing_project_everywhere_returns_structured_error() {
        val ws = tempDir("ws4")
        File(ws, "projects/other").mkdirs()
        val cand = tempDir("cand4")
        val out = WorkspacePreflight.prepare(ws, "ls /root/workspace/projects/project-b75a1f8c63/src", listOf(cand))
        assertFalse(out.ok)
        assertTrue(out.error.contains("[PATH_NOT_FOUND]"))
        assertTrue(out.error.contains("/root/workspace/projects/project-b75a1f8c63"))
        assertTrue(out.error.contains("已探测"))
        assertTrue(out.error.contains("可用项目") && out.error.contains("other"))
        assertTrue(out.error.contains("不要对不存在目录执行"))
        assertEquals(listOf("project-b75a1f8c63"), out.missing)
    }

    @Test fun glob_or_plain_projects_reference_creates_placeholder_without_error() {
        val ws = tempDir("ws5")
        val out = WorkspacePreflight.prepare(ws, "ls -la /root/workspace/projects", emptyList())
        assertTrue(out.ok)
        assertTrue(File(ws, "projects").isDirectory)
    }

    @Test fun rewrites_host_paths_and_backslash_before_checks() {
        val ws = tempDir("ws6")
        File(ws, "projects/p1").mkdirs()
        val hostCmd = "ls /storage/emulated/0/Mychangwu/projects/p1 && cd \\storage\\emulated\\0\\Mychangwu\\projects\\p1"
        val out = WorkspacePreflight.prepare(ws, hostCmd)
        assertTrue(out.ok)
        assertTrue(out.command.contains("/root/workspace/projects/p1"))
        assertFalse(out.command.contains("/storage/emulated/0"))
        assertFalse(out.command.contains("\\storage"))
    }

    @Test fun unrelated_command_is_passed_through_even_without_projects() {
        val ws = tempDir("ws7")
        val out = WorkspacePreflight.prepare(ws, "echo hello && ls /root/workspace")
        assertTrue(out.ok)
        assertEquals("echo hello && ls /root/workspace", out.command)
        assertFalse(File(ws, "projects").exists())
    }

    @Test fun referenced_rel_paths_extraction() {
        val rels = WorkspacePreflight.referencedRelPaths("cd \"/root/workspace/projects/p1\" && cat /root/workspace/a.txt; echo x$")
        assertEquals(listOf("projects/p1", "a.txt"), rels)
        assertTrue(WorkspacePreflight.referencedRelPaths("ls /tmp/root/workspace/x").isEmpty())
    }
}

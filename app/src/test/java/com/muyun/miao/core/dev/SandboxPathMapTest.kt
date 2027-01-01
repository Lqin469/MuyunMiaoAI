package com.muyun.miao.core.dev

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.0：把模型照抄的宿主工作区路径改写为容器内 /root/workspace（修复工具调用 No such file or directory）。 */
class SandboxPathMapTest {

    @Test fun rewrites_host_workspace_paths_to_container_root() {
        val cmd = "ls -la /storage/emulated/0/Mychangwu/projects/p1/src && wc -l /sdcard/Mychangwu/projects/p1/a.java"
        val out = SandboxPathMap.rewriteCommand(cmd, null)
        assertEquals(
            "ls -la /root/workspace/projects/p1/src && wc -l /root/workspace/projects/p1/a.java",
            out,
        )
        assertFalse(out.contains("/storage/emulated/0"))
    }

    @Test fun rewrites_quoted_and_bare_forms() {
        val cmd = "cd \"sdcard/Mychangwu/projects/p1\" && cat '/storage/emulated/0/Mychangwu/README.md'"
        val out = SandboxPathMap.rewriteCommand(cmd, null)
        assertTrue(out.contains("\"sdcard/Mychangwu") .not())
        assertTrue(out.contains("/root/workspace/projects/p1"))
        assertTrue(out.contains("'/root/workspace/README.md'"))
    }

    @Test fun does_not_touch_similar_names_or_container_paths() {
        val cmd = "ls /root/workspace/projects /data/local/Mychangwu2/x /storage/emulated/0/Mychangwu2/a"
        val out = SandboxPathMap.rewriteCommand(cmd, null)
        assertEquals(cmd, out)
    }

    @Test fun rewrites_fallback_workspace_root() {
        // 回退根（应用专属外部目录）用临时目录模拟，路径按当前平台绝对路径生成
        val fb = File(System.getProperty("java.io.tmpdir") ?: "/tmp", "MychangwuFallbackTest")
        val fbPosix = fb.absolutePath.replace('\\', '/')
        val cmd = "ls $fbPosix/projects/p1"
        val out = SandboxPathMap.rewriteCommand(cmd, fb)
        assertEquals("ls /root/workspace/projects/p1", out)
    }
}

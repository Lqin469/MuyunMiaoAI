package com.muyun.miao.core.ai

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.9：执行闸门的新二进制检测（脚本引用提取 + 首次出现 SHA-256 去重）。 */
class ExecutableTrustTest {

    @Test fun extracts_script_tokens_from_command() {
        val refs = ExecutableTrust.referencedExecutables("bash ./scripts/re.sh --out /tmp/a.apk && sh run.bash")
        assertEquals(listOf("./scripts/re.sh", "run.bash"), refs)
        assertEquals(emptyList<String>(), ExecutableTrust.referencedExecutables("echo hello"))
    }

    @Test fun first_new_executable_hashes_once_per_session() {
        val root = File.createTempFile("wstest", "dir").apply { delete(); mkdirs() }
        val script = File(root, "build.sh").apply { writeText("#!/bin/sh\necho hi") }
        val seen = HashSet<String>()
        val sha = ExecutableTrust.firstNewExecutable("bash build.sh", listOf(root), seen)
        assertNotNull(sha)
        assertEquals(64, sha!!.length)
        // 同一脚本第二次不再要求确认
        assertNull(ExecutableTrust.firstNewExecutable("bash build.sh", listOf(root), seen))
        script.delete()
    }

    @Test fun container_workspace_paths_map_to_host_root() {
        // v0.5.2（B27）：模型照抄容器路径 /root/workspace/x.sh 时需映射回宿主工作区根，否则闸门漏报
        val root = File.createTempFile("wstest2", "dir").apply { delete(); mkdirs() }
        val script = File(root, "deploy.sh").apply { writeText("#!/bin/sh\necho deploy") }
        val withMapping = ExecutableTrust.firstNewExecutable(
            "sh /root/workspace/deploy.sh", listOf(root), HashSet(), containerWorkspaceHost = root,
        )
        assertNotNull("容器路径应能探测到脚本", withMapping)
        val withoutMapping = ExecutableTrust.firstNewExecutable(
            "sh /root/workspace/deploy.sh", listOf(root), HashSet(),
        )
        assertNull("不映射时宿主不存在该路径（旧行为，漏报）", withoutMapping)
        script.delete()
    }

    @Test fun hash_cache_invalidates_when_file_changes() {
        // v0.5.2（B29）：文件内容变化（mtime/size 变）后缓存不得返回旧哈希
        ExecutableTrust.clearCacheForTest()
        val root = File.createTempFile("wstest3", "dir").apply { delete(); mkdirs() }
        val script = File(root, "run.py").apply { writeText("print(1)") }
        val sha1 = ExecutableTrust.firstNewExecutable("python run.py", listOf(root), HashSet())
        assertNotNull(sha1)
        // 内容变化
        script.writeText("print(2)")
        script.setLastModified(System.currentTimeMillis() + 5_000L)
        val sha2 = ExecutableTrust.firstNewExecutable("python run.py", listOf(root), HashSet())
        assertNotNull(sha2)
        assertTrue("内容变化后哈希必须更新", sha1 != sha2)
        // 相同内容再次调用走缓存（结果一致）
        assertEquals(sha2, ExecutableTrust.cachedSha256(script))
        script.delete()
    }
}

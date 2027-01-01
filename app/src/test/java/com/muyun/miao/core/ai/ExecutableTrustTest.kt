package com.muyun.miao.core.ai

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
}

package com.muyun.miao.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.0：路径规范化 / 项目映射 / 私有 APK 复制命令。 */
class UserPathTest {
    @Test fun normalizesBackslashesQuotesAndDuplicateSlashes() {
        assertEquals("/storage/emulated/0/Mychangwu/应用/app.apk", UserPath.normalize(" \"/storage/emulated/0//Mychangwu\\\\应用\\\\app.apk\" "))
        assertEquals("附件/a.zip", UserPath.normalize("file://附件\\/a.zip"))
        assertEquals("Mychangwu/其他/x.apk", UserPath.normalize("Mychangwu/其他/x.apk/"))
    }

    @Test fun detectsAbsoluteAndProjectCandidates() {
        assertTrue(UserPath.isAbsoluteLike("/storage/emulated/0/Mychangwu/a.apk"))
        assertTrue(UserPath.isAbsoluteLike("sdcard/Mychangwu/a.apk"))
        assertFalse(UserPath.isAbsoluteLike("附件/a.zip"))
        assertTrue(UserPath.projectCandidates("project-abc/app.apk").contains("projects/project-abc/app.apk"))
        assertTrue(UserPath.projectCandidates("projects/project-abc/app.apk").contains("project-abc/app.apk"))
    }

    @Test fun copyCommandUsesRequiredTemplate() {
        assertEquals(
            "device_shell command=\"mkdir -p /storage/emulated/0/Mychangwu/其他 && cp /data/app/com.x/base.apk /storage/emulated/0/Mychangwu/其他/\"",
            UserPath.copyToWorkspaceCommand("/data/app/com.x/base.apk"),
        )
        assertEquals("base.apk", UserPath.fileName("/data/app/com.x/base.apk"))
    }
}

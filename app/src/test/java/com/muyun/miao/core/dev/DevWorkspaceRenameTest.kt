package com.muyun.miao.core.dev

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** v0.1.90：自动项目名更新时仅迁移空项目目录，已有文件则保持稳定。 */
class DevWorkspaceRenameTest {

    private fun tempRoot(): File = Files.createTempDirectory("muyun-rename-").toFile()

    @Test
    fun renamesEmptyProjectDirectories() {
        val root = tempRoot()
        File(root, "代码/旧项目名").mkdirs()
        File(root, "应用/旧项目名").mkdirs()
        assertTrue(DevWorkspace.renameProjectIfEmpty(root, "旧项目名", "新项目名"))
        assertFalse(File(root, "代码/旧项目名").exists())
        assertFalse(File(root, "应用/旧项目名").exists())
        assertTrue(File(root, "代码/新项目名").isDirectory)
        assertTrue(File(root, "应用/新项目名").isDirectory)
        root.deleteRecursively()
    }

    @Test
    fun refusesWhenProjectAlreadyHasFiles() {
        val root = tempRoot()
        val dir = File(root, "应用/已有产物").apply { mkdirs() }
        File(dir, "app-debug.apk").writeText("apk")
        assertFalse(DevWorkspace.renameProjectIfEmpty(root, "已有产物", "新名字"))
        assertTrue(File(dir, "app-debug.apk").isFile)
        assertFalse(File(root, "应用/新名字").exists())
        root.deleteRecursively()
    }

    @Test
    fun targetExistenceBlocksRename() {
        val root = tempRoot()
        File(root, "代码/旧名").mkdirs()
        File(root, "代码/新名").mkdirs()
        assertFalse(DevWorkspace.renameProjectIfEmpty(root, "旧名", "新名"))
        assertTrue(File(root, "代码/旧名").isDirectory)
        root.deleteRecursively()
    }
}

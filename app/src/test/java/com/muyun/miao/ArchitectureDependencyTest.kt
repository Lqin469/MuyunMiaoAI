package com.muyun.miao

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v0.3.13：架构分层依赖守卫测试。
 * 与 scripts/check_architecture.py 保持同一套规则，防止后续改动重新引入反向依赖。
 * v0.6.1：srcRoot 查找改为显式非空遍历，消除可空类型警告。
 */
class ArchitectureDependencyTest {
    private val srcRoot: File by lazy {
        val start = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var cur: File? = start
        var project: File? = null
        while (cur != null) {
            val dir: File = cur
            if (File(dir, "settings.gradle.kts").exists()) {
                project = dir
                break
            }
            cur = dir.parentFile
        }
        File(project ?: start, "app/src/main/java/com/muyun/miao")
    }

    private val allowFileImports = mapOf(
        "core/device/MiaoBackgroundServices.kt" to setOf("com.muyun.miao.MainActivity"),
        "core/device/MiaoLiveActivity.kt" to setOf("com.muyun.miao.MainActivity"),
        "core/device/antburnin/AntiBurnInService.kt" to setOf("com.muyun.miao.MainActivity"),
        "core/device/overlay/AgentOverlayService.kt" to setOf("com.muyun.miao.MainActivity"),
        "core/data/BackupManager.kt" to setOf("com.muyun.miao.core.dev.DevWorkspace"),
    )

    private data class Ref(val rel: String, val pkg: String, val targetPkg: String, val fq: String)

    private fun refs(): List<Ref> {
        assertTrue("源码目录不存在：$srcRoot", srcRoot.isDirectory)
        val out = ArrayList<Ref>()
        srcRoot.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.forEach { file ->
            val rel = file.relativeTo(srcRoot).invariantSeparatorsPath
            val parentDir = file.parentFile ?: srcRoot
            val pkg = parentDir.relativeTo(srcRoot).invariantSeparatorsPath.replace('/', '.').ifBlank { "<root>" }
            file.readLines().forEach { line ->
                val m = Regex("^import\\s+(com\\.muyun\\.miao\\.[A-Za-z0-9_.]+)").find(line.trim()) ?: return@forEach
                val fq = m.groupValues[1]
                val parts = fq.split('.')
                val pkgParts = ArrayList<String>()
                for (part in parts.drop(3)) {
                    if (part.firstOrNull()?.isUpperCase() == true) break
                    pkgParts.add(part)
                }
                val target = if (pkgParts.isEmpty()) "<root>" else pkgParts.joinToString(".")
                if (target != pkg) out.add(Ref(rel, pkg, target, fq))
            }
        }
        return out
    }

    private fun allowed(ref: Ref): Boolean =
        ref.fq == "com.muyun.miao.BuildConfig" ||
            allowFileImports[ref.rel]?.contains(ref.fq) == true

    @Test
    fun coreModelAndUtilHaveNoProjectDependencies() {
        val bad = refs().filter {
            !allowed(it) && (it.pkg == "core.model" || it.pkg == "core.util") && it.targetPkg != it.pkg
        }
        assertTrue("基础层 core.model/core.util 出现项目依赖：$bad", bad.isEmpty())
    }

    @Test
    fun coreDataAndDevAndModuleDoNotDependOnAi() {
        val bad = refs().filter {
            !allowed(it) && it.pkg in setOf("core.data", "core.dev", "core.module") && it.targetPkg == "core.ai"
        }
        assertTrue("数据/工具/模块层反向依赖 core.ai：$bad", bad.isEmpty())
    }

    @Test
    fun corePackagesDoNotDependOnPresentationOrAppState() {
        val bad = refs().filter { r ->
            if (allowed(r) || !r.pkg.startsWith("core") || r.pkg.startsWith("core.ui")) return@filter false
            val overlayAllowed = r.pkg.startsWith("core.device.overlay") &&
                (r.targetPkg == "core.ui" || r.targetPkg.startsWith("core.ui."))
            if (overlayAllowed) return@filter false
            val uiDep = r.targetPkg == "ui" || r.targetPkg.startsWith("ui.") || r.targetPkg.startsWith("core.ui")
            val appDep = r.targetPkg == "<root>" &&
                (r.fq == "com.muyun.miao.MiaoViewModel" || r.fq == "com.muyun.miao.MiaoUiState")
            uiDep || appDep
        }
        assertTrue("core 层依赖展示层或应用状态：$bad", bad.isEmpty())
    }

    @Test
    fun uiSubPackagesRespectBoundaries() {
        val bad = refs().filter { r ->
            !allowed(r) && (
                (r.pkg == "ui" && r.targetPkg == "ui.settings") ||
                    (r.pkg in setOf("ui.settings", "ui.manual", "ui.nav") && r.targetPkg == "ui")
                )
        }
        assertTrue("UI 子包出现反向/跨层依赖：$bad", bad.isEmpty())
    }
}

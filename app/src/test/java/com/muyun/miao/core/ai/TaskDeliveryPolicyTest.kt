package com.muyun.miao.core.ai

import com.muyun.miao.core.dev.DevToolResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.1.81：任务交付/完成判定策略单测（防 AI 任务未完成就结束并展示交付文件）。 */
class TaskDeliveryPolicyTest {
    @Test
    fun appRequestWithoutApkKeyword_stillRequiresApk() {
        // 用户只说「开发一个 APP/应用」，也必须产出可安装 APK，不能写个 HTML 就算完成
        assertTrue(TaskDeliveryPolicy.requiresApkProduct("帮我开发一个记事本APP"))
        assertTrue(TaskDeliveryPolicy.requiresApkProduct("做一个待办应用并交付"))
        assertTrue(TaskDeliveryPolicy.requiresApkProduct("开发一个安卓软件"))
        assertTrue(TaskDeliveryPolicy.requiresApkProduct("开发一个应用并编译成APK"))
    }

    @Test
    fun webOrScriptRequest_isNotApk() {
        assertFalse(TaskDeliveryPolicy.requiresApkProduct("做一个网页计算器"))
        assertFalse(TaskDeliveryPolicy.requiresApkProduct("写一个 Python 脚本处理 CSV"))
        assertFalse(TaskDeliveryPolicy.requiresApkProduct("开发一个微信小程序"))
        assertFalse(TaskDeliveryPolicy.requiresApkProduct("分析这个 APK 的签名信息"))
        assertTrue(TaskDeliveryPolicy.requiresWebProduct("做一个网页计算器"))
        assertFalse(TaskDeliveryPolicy.requiresApkProduct("做一个网页计算器"))
    }

    @Test
    fun deliveryIssues_blocksHtmlOnlyWhenAppRequested() {
        val issues = TaskDeliveryPolicy.deliveryIssues(
            userText = "帮我开发一个记事本APP",
            files = setOf("应用/记事本/index.html"),
            warnings = emptyMap(),
            apkBuilt = false,
            devTurn = true,
        )
        assertTrue(issues.isNotEmpty())
        assertTrue(issues.any { it.contains("APK") })
    }

    @Test
    fun deliveryIssues_passesAfterApkBuiltOrApkFileDelivered() {
        val built = TaskDeliveryPolicy.deliveryIssues(
            userText = "帮我开发一个记事本APP",
            files = setOf("应用/记事本/index.html"),
            warnings = emptyMap(),
            apkBuilt = true,
            devTurn = true,
        )
        assertTrue(built.isEmpty())

        val fileDelivered = TaskDeliveryPolicy.deliveryIssues(
            userText = "开发一个安卓应用并编译成APK",
            files = setOf("应用/Demo/app-debug.apk"),
            warnings = emptyMap(),
            apkBuilt = false,
            devTurn = true,
        )
        assertTrue(fileDelivered.isEmpty())
    }

    @Test
    fun deliveryIssues_keepsWarningAndLastToolFailure() {
        val issues = TaskDeliveryPolicy.deliveryIssues(
            userText = "做一个登录页网页",
            files = setOf("应用/登录页/index.html"),
            warnings = mapOf("应用/登录页/index.html" to listOf("HTML 文档结构不完整")),
            apkBuilt = false,
            devTurn = true,
            lastToolError = "写入文件：磁盘空间不足",
        )
        assertTrue(issues.any { it.contains("未写完") })
        assertTrue(issues.any { it.contains("最后一次工具调用失败") })
    }

    @Test
    fun webRequestWithoutHtml_blocked() {
        val issues = TaskDeliveryPolicy.deliveryIssues(
            userText = "帮我做一个产品官网页面",
            files = emptySet(),
            warnings = emptyMap(),
            apkBuilt = false,
            devTurn = true,
        )
        assertTrue(issues.any { it.contains("HTML") })
    }

    @Test
    fun noDevTurn_neverBlocks() {
        val issues = TaskDeliveryPolicy.deliveryIssues(
            userText = "帮我开发一个安卓应用并编译成APK",
            files = emptySet(),
            warnings = emptyMap(),
            apkBuilt = false,
            devTurn = false,
            lastToolError = "x",
        )
        assertTrue(issues.isEmpty())
    }

    @Test
    fun isApkProductOutput_detectsApkBuildResult() {
        val res = DevToolResult(
            ok = true,
            tool = "apk_build",
            title = "编译 APK",
            detail = "应用/Demo/app-debug.apk",
            output = "APK_BUILD_SUCCESS",
            files = listOf("应用/Demo/app-debug.apk"),
        )
        assertTrue(TaskDeliveryPolicy.isApkProductOutput("apk_build", res))
        assertTrue(TaskDeliveryPolicy.isApkProductOutput("run", res.copy(files = emptyList(), output = "BUILD SUCCESSFUL")))
        assertFalse(TaskDeliveryPolicy.isApkProductOutput("write_file", res.copy(files = emptyList(), output = "ok")))
    }

    @Test
    fun deliveryDisplayFiles_showsOnlyApkForAppRequest() {
        // v0.1.82：用户要开发 APP 时交付卡片只能展示可安装 APK，不能把源码/说明当成果
        val files = linkedSetOf(
            "应用/记事本/index.html",
            "代码/记事本/src/com/muyun/webapp/MainActivity.java",
            "代码/记事本/AndroidManifest.xml",
            "应用/记事本/app-debug.apk",
        )
        val shown = TaskDeliveryPolicy.deliveryDisplayFiles("帮我开发一个记事本APP", files, apkBuilt = true, devTurn = true)
        assertEquals(listOf("应用/记事本/app-debug.apk"), shown)

        // 应用请求但未产出 APK：不展示任何文件（同时交付校验会拦截为未完成）
        val noApk = TaskDeliveryPolicy.deliveryDisplayFiles(
            "帮我开发一个记事本APP",
            setOf("应用/记事本/index.html", "代码/记事本/MainActivity.java"),
            apkBuilt = false,
            devTurn = true,
        )
        assertTrue(noApk.isEmpty())
    }

    @Test
    fun deliveryDisplayFiles_showsHtmlForWebRequestAndAllForGeneric() {
        val web = linkedSetOf(
            "应用/官网/style.css",
            "应用/官网/about.html",
            "应用/官网/index.html",
            "文档/说明.md",
        )
        assertEquals(
            listOf("应用/官网/index.html", "应用/官网/about.html"),
            TaskDeliveryPolicy.deliveryDisplayFiles("帮我开发一个官网网页", web, apkBuilt = false, devTurn = true),
        )
        // 非 APP/网页类任务保持交付全部文件
        val generic = linkedSetOf("文档/报告.md", "图片/图表.png")
        assertEquals(
            generic.toList(),
            TaskDeliveryPolicy.deliveryDisplayFiles("帮我整理一份资料", generic, apkBuilt = false, devTurn = true),
        )
    }
}
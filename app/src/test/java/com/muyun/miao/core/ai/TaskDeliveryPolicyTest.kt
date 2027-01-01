package com.muyun.miao.core.ai

import com.muyun.miao.core.model.DevToolResult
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
    fun promptOrToolDevelopmentRequest_isNotMisclassifiedAsApk() {
        // v0.1.92（修复截图自动续跑 12 次）：项目名/需求里的「软件开发」「提示词」不是安卓 APP 请求
        assertFalse(TaskDeliveryPolicy.requiresApkProduct("帮我开发一个提示词软件开发优化工具"))
        assertFalse(TaskDeliveryPolicy.requiresApkProduct("优化提示词在软件开发中的应用"))
        assertFalse(TaskDeliveryPolicy.requiresApkProduct("做一个提示词优化工具并交付"))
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
    fun nonProductTurnWithoutDevTools_neverBlocks() {
        // 非成品类普通对话（且没有调用过工具）不拦截
        val issues = TaskDeliveryPolicy.deliveryIssues(
            userText = "你好，介绍一下你自己",
            files = emptySet(),
            warnings = emptyMap(),
            apkBuilt = false,
            devTurn = false,
            lastToolError = "x",
        )
        assertTrue(issues.isEmpty())
    }

    @Test
    fun productRequestWithoutAnyToolUse_stillBlocked() {
        // v0.1.85：明确要求成品（APP/网页/文档）时，即使模型只回一段计划、完全没调用工具（devTurn=false）也要拦截并继续驱动
        val issues = TaskDeliveryPolicy.deliveryIssues(
            userText = "帮我开发一个安卓应用并编译成APK",
            files = emptySet(),
            warnings = emptyMap(),
            apkBuilt = false,
            devTurn = false,
        )
        assertTrue(issues.isNotEmpty())
        assertTrue(issues.any { it.contains("APK") })
    }

    @Test
    fun documentRequest_requiresDocFileAndDisplaysOnlyDocs() {
        // v0.1.85：文档/报告/md 请求必须真实产出文档文件，交付卡片只展示文档成品
        assertTrue(TaskDeliveryPolicy.requiresDocumentProduct("全面自检排查并输出自检报告 md 文档"))
        assertTrue(TaskDeliveryPolicy.requiresDocumentProduct("帮我写一份关于人工智能的报告，交付 md 文档"))
        assertTrue(TaskDeliveryPolicy.requiresDocumentProduct("整理一份开发文档并交付"))
        assertTrue(TaskDeliveryPolicy.requiresDocumentProduct("把分析结果整理成文档"))
        assertTrue(TaskDeliveryPolicy.requiresDocumentProduct("写一篇周报保存为 md"))
        // 延续排查指令 / 故障描述不误判为文档交付请求
        assertFalse(TaskDeliveryPolicy.requiresDocumentProduct("再次全面自检排查，说出所以问题"))
        assertFalse(TaskDeliveryPolicy.requiresDocumentProduct("修复 md 文档无法交付的问题"))
        assertFalse(TaskDeliveryPolicy.requiresDocumentProduct("帮我做一个产品官网页面"))

        val noDoc = TaskDeliveryPolicy.deliveryIssues(
            userText = "全面自检排查并输出自检报告 md 文档",
            files = setOf("代码/自检/probe.sh"),
            warnings = emptyMap(),
            apkBuilt = false,
            devTurn = true,
        )
        assertTrue(noDoc.any { it.contains("文档") })
        val withDoc = TaskDeliveryPolicy.deliveryIssues(
            userText = "全面自检排查并输出自检报告 md 文档",
            files = setOf("文档/自检/自检报告_第六轮.md", "代码/自检/probe.sh"),
            warnings = emptyMap(),
            apkBuilt = false,
            devTurn = true,
        )
        assertTrue(withDoc.isEmpty())
        assertEquals(
            listOf("文档/自检/自检报告_第六轮.md", "文档/自检/附件.txt"),
            TaskDeliveryPolicy.deliveryDisplayFiles(
                "全面自检排查并输出自检报告 md 文档",
                linkedSetOf("代码/自检/probe.sh", "文档/自检/附件.txt", "文档/自检/自检报告_第六轮.md"),
                apkBuilt = false,
                devTurn = true,
            ),
        )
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
    fun isApkProductOutput_detectsChineseBuildSuccess() {
        // v0.4.8：中文构建成功文案同样认定产出 APK
        val res = DevToolResult(
            ok = true,
            tool = "env_call",
            title = "构建",
            detail = "",
            output = "任务完成：构建成功 project-b75a1fc63/app-debug.apk (40.5 KB)",
            files = emptyList(),
        )
        assertTrue(TaskDeliveryPolicy.isApkProductOutput("env_call", res))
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
    fun deliveryDisplayFiles_prefersApkOverDiagnosticScriptsOnContinuationTurn() {
        // v0.1.89：续修轮次用户消息不含「开发 APP」，交付集合里有 APK 与 mkmanifest.py 时只展示 APK
        val files = linkedSetOf(
            "代码/项目_1227/tools/mkmanifest.py",
            "应用/项目_1227/app-debug.apk",
        )
        assertEquals(
            listOf("应用/项目_1227/app-debug.apk"),
            TaskDeliveryPolicy.deliveryDisplayFiles("继续修复这个项目的问题", files, apkBuilt = false, devTurn = true),
        )
        // 明确要网页/文档时仍按对应形态展示，不被 APK 抢占
        val mixed = linkedSetOf("应用/项目_1227/app-debug.apk", "文档/报告.md")
        assertEquals(
            listOf("文档/报告.md"),
            TaskDeliveryPolicy.deliveryDisplayFiles("帮我写一份项目报告 md 文档", mixed, apkBuilt = false, devTurn = true),
        )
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

    @Test
    fun documentRequest_ignoresWarningsOnUnrelatedScratchFiles() {
        // v0.1.85：要文档时，探针脚本等中间文件的完整性告警不应拦截 md 文档交付
        val issues = TaskDeliveryPolicy.deliveryIssues(
            userText = "全面自检排查并输出自检报告 md 文档",
            files = setOf("文档/自检/自检报告_第六轮.md", "代码/自检/Probe.kt"),
            warnings = mapOf(
                "代码/自检/Probe.kt" to listOf("含省略/待补全占位"),
                "文档/自检/自检报告_第六轮.md" to emptyList(),
            ),
            apkBuilt = false,
            devTurn = true,
        )
        assertTrue(issues.isEmpty())
        val docWarn = TaskDeliveryPolicy.deliveryIssues(
            userText = "全面自检排查并输出自检报告 md 文档",
            files = setOf("文档/自检/自检报告_第六轮.md"),
            warnings = mapOf("文档/自检/自检报告_第六轮.md" to listOf("HTML 文档结构不完整")),
            apkBuilt = false,
            devTurn = true,
        )
        assertTrue(docWarn.any { it.contains("未写完") })
    }
}
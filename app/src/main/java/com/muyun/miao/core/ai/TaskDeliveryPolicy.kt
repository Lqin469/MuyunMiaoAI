package com.muyun.miao.core.ai

import com.muyun.miao.core.dev.DevToolResult

/**
 * v0.1.81：从 MiaoViewModel 抽出的任务交付/完成判定策略（选择性重构，纯函数便于单测）。
 *
 * 目标：修复「AI 任务未完成就会话结束并交付文件」——用户要求开发应用/APP/网页成品时，
 * 只写了一点 HTML/源码、没构建出 APK 或没交付完整成品，不能通过交付校验，更不能再被当成
 * 「任务已交付」直接结束；应由工具循环持续驱动补齐，最终仍不完整时明确标记未完成。
 */
object TaskDeliveryPolicy {
    private val PRODUCT_REQUEST_REGEXES = listOf(
        Regex("(开发|做|写|创建|制作|生成|实现|构建|搭建|设计|重构|完成)[一个一款一套个份]?[^\\s，。,;；]{0,14}(应用|app|android|安卓|apk|网页|网站|页面|小游戏|游戏|计算器|待办|工具|脚本|程序|项目|软件|组件|界面|首页|登录页|接口|后端|前端)"),
        Regex("(打包|出包|编译|构建|生成|产出)[^\\n，。,;；]{0,16}(apk|安装包)"),
        Regex("(开发|制作|实现|生成|完成|交付)[^\\n，。,;；]{0,12}(成品|完整版|可运行|可安装|完整)"),
    )

    private val WEB_NOUNS = listOf("网页", "网站", "页面", "html", "前端", "h5")
    private val WEB_VERBS = listOf("开发", "做", "写", "创建", "制作", "生成", "实现", "构建", "搭建", "设计", "美化", "重写", "改")
    private val ANALYSIS_ONLY = listOf("逆向", "反编译", "分析这个", "分析一下", "解析", "查看", "签名校验", "dex")

    /** 用户请求是否要求交付真正的成品（网页/应用/脚本/APK 等），纯分析/环境配置/消息操作不算。 */
    fun requiresProductDelivery(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        val low = t.lowercase()
        val analyzeOnly = listOf("逆向", "反编译", "分析这个", "分析一下", "解析", "签名校验", "dex", "查看信息").any { low.contains(it) } &&
            !listOf("开发", "打包", "构建", "编译", "制作", "成品", "出包").any { low.contains(it) }
        if (analyzeOnly) return false
        if (PRODUCT_REQUEST_REGEXES.any { it.containsMatchIn(low) }) return true
        if (low.contains("成品") || low.contains("完整代码") || low.contains("完整源码") || low.contains("可安装")) return true
        return false
    }

    /** 用户请求是否要求安卓应用 / APK 成品（必须真实构建出 APK 才能算完成）。 */
    fun requiresApkProduct(text: String): Boolean {
        val t = text.trim()
        if (t.isBlank()) return false
        val low = t.lowercase()
        val actionVerbs = listOf("开发", "做", "写", "实现", "构建", "制作", "打包", "编译", "生成", "搭", "出包", "完成", "交付")
        val analyzeOnly = ANALYSIS_ONLY.any { low.contains(it) } && actionVerbs.none { low.contains(it) }
        if (analyzeOnly) return false
        // 明确网页类需求优先按网页成品校验，避免「把网页做成应用壳」被误判为必须原生 APK
        if (requiresWebProduct(t) && !low.contains("apk") && !low.contains("安卓") && !low.contains("android") && !low.contains("安装包")) {
            return false
        }
        if (Regex("(打包|出包|编译|构建|生成|产出|输出|制作)[^\\n，。,;；]{0,16}(apk|安装包)").containsMatchIn(low)) return true
        if (low.contains("apk") && (actionVerbs + listOf("成品", "完整", "能安装", "可安装")).any { low.contains(it) }) return true
        if (low.contains("安装包") && actionVerbs.any { low.contains(it) }) return true
        if (low.contains("安卓") || low.contains("android")) return actionVerbs.any { low.contains(it) }
        // v0.1.81：只写「开发一个 APP / 应用 / 软件」而未出现 APK 字样，同样要求交付可安装 APK；
        // 排除明确非安卓的脚本/网页/小程序/命令行需求，避免误伤。
        val appNoun = Regex("(开发|制作|做|写|实现|构建|生成|搭建)[^\\n，。,;；]{0,20}(app|应用|软件|程序|安装包)").containsMatchIn(low)
        if (appNoun) {
            val nonAndroid = listOf(
                "python", "脚本", "命令行", "cli", "小程序", "控制台", "网页", "网站", "前端",
                "node", "js ", "java后端", "服务端", "接口", "算法题", "shell",
            ).any { low.contains(it) }
            if (!nonAndroid) return true
        }
        return false
    }

    /** 用户请求是否要求网页 / 页面成品（必须交付完整 HTML，不能只有计划或半截代码）。 */
    fun requiresWebProduct(text: String): Boolean {
        val t = text.lowercase()
        if (WEB_NOUNS.none { t.contains(it) }) return false
        return WEB_VERBS.any { t.contains(it) }
    }

    /** 工具输出是否已真实产出 APK 成品（构建成功或交付 .apk）。 */
    fun isApkProductOutput(toolName: String, result: DevToolResult): Boolean {
        if (result.files.any { it.endsWith(".apk", ignoreCase = true) }) return true
        if (toolName !in setOf("run", "env_call", "device_shell", "subagent")) return false
        val out = result.output
        if (out.contains("BUILD SUCCESSFUL", ignoreCase = true)) return true
        if (Regex("outputs/apk/[^\\s\"']+\\.apk").containsMatchIn(out)) return true
        if (out.contains("app-debug.apk") || out.contains("app-release.apk")) return true
        return false
    }

    /**
     * 交付校验（v0.1.57，v0.1.81 抽出并强化）：
     * 返回尚未达成成品的问题列表；为空才允许把任务标成「已完成」并展示交付文件。
     * - 写入/编辑文件的完整性警告（省略占位/括号未闭合/HTML 结构不完整）必须清零；
     * - 安卓应用/APP/APK 请求必须真实构建并交付 APK（只写 HTML/源码不算）；
     * - 网页请求必须交付 .html；
     * - 明确要求开发成品却没有任何成品文件也必须继续。
     */
    fun deliveryIssues(
        userText: String,
        files: Set<String>,
        warnings: Map<String, List<String>>,
        apkBuilt: Boolean,
        devTurn: Boolean,
        lastToolError: String? = null,
    ): List<String> {
        if (!devTurn) return emptyList()
        val issues = ArrayList<String>()
        warnings.forEach { (key, ws) ->
            if (ws.isNotEmpty()) issues += "交付文件 $key 未写完：${ws.joinToString("；")}"
        }
        val apkRequired = requiresApkProduct(userText)
        if (apkRequired) {
            val apkFile = files.any { it.endsWith(".apk", ignoreCase = true) }
            if (!apkFile && !apkBuilt) {
                issues += "用户要求安卓应用/APP/APK 成品，但本轮尚未构建出可安装的 .apk" +
                    "（只写 HTML/源码不算交付；请写完整源码后调用 apk_build 编译出 APK 并确认成功，或经 env_call 构建 app-debug.apk 后交付）"
            }
        }
        if (!apkRequired && requiresWebProduct(userText)) {
            val webFile = files.any { it.endsWith(".html", true) || it.endsWith(".htm", true) }
            if (!webFile) issues += "用户要求网页/页面成品，但本轮没有交付任何完整 HTML 文件（需要 write_file 写入完整 .html 并用 preview/run 校验）"
        }
        if (requiresProductDelivery(userText) && files.isEmpty() && !apkBuilt) {
            issues += "用户要求开发并交付成品，但本轮没有写入/交付任何成品文件"
        }
        if (!lastToolError.isNullOrBlank() && requiresProductDelivery(userText)) {
            issues += "最后一次工具调用失败（$lastToolError），尚未确认成品已修复/产出，不能直接判定任务完成"
        }
        return issues
    }

    /**
     * v0.1.82：交付文件展示必须严格按用户要求的成果形态呈现——
     * - 用户要开发应用/APP/APK：只展示可安装的 .apk（不把 Java/XML/HTML 源码片段当成交付成果）；
     * - 用户要网页：只展示 .html/.htm 入口页面（index.html 优先），不混入源码/说明文件；
     * - 其他开发任务：保留本轮写入的全部交付文件。
     * 若要求的成品形态尚未产生（如应用请求没有 apk）返回空列表，由调用方校验拦截为未完成。
     */
    fun deliveryDisplayFiles(
        userText: String,
        files: Set<String>,
        apkBuilt: Boolean,
        devTurn: Boolean,
    ): List<String> {
        if (!devTurn) return files.toList()
        if (requiresApkProduct(userText)) {
            val apks = files.filter { it.endsWith(".apk", ignoreCase = true) }
            return apks.sortedWith(
                compareBy<String> { !it.substringAfterLast('/').startsWith("app-") }
                    .thenBy { it },
            )
        }
        if (requiresWebProduct(userText)) {
            val pages = files.filter { it.endsWith(".html", ignoreCase = true) || it.endsWith(".htm", ignoreCase = true) }
            return pages.sortedWith(
                compareBy<String> { !it.substringAfterLast('/').equals("index.html", ignoreCase = true) }
                    .thenBy { it },
            )
        }
        return files.toList()
    }
}

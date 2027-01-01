package com.muyun.miao.core.ai

import com.muyun.miao.core.model.DevToolResult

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

    /** v0.1.85：文档类成品扩展名（md / 文本文档 / Word / PDF / 表格 / 演示文稿等）。 */
    private val DOC_EXTS = setOf(
        "md", "markdown", "txt", "rst", "adoc", "doc", "docx", "pdf",
        "xls", "xlsx", "ppt", "pptx", "csv", "tsv", "odt", "ods", "odp",
    )
    private val DOC_NOUNS = listOf("文档", "报告", "手册", "说明书", "白皮书", "表格", "演示文稿", "word", "excel", "ppt")
    private val DOC_CREATE_VERBS = listOf(
        "写", "编写", "撰写", "生成", "整理", "输出", "导出", "保存", "制作", "落盘", "产出", "做成", "整理成", "写成",
    )
    private val DOC_NEG_DELIVER = listOf("无法交付", "不能交付", "未交付", "没交付", "不可交付")

    /** 路径是否为文档类成品文件。 */
    fun isDocFile(path: String): Boolean = path.substringAfterLast('.', "").lowercase() in DOC_EXTS

    /**
     * v0.1.85：用户是否要求交付文档类成品（md / 文档 / 报告 / Word / PDF 等）。
     * 修复「交付文件无法交付 md 等文档文件」：
     * - 文档请求同样纳入交付校验（必须真实写出 .md/.txt/.docx/.pdf 等文档文件，不能只在回复正文贴一段就结束）；
     * - 交付卡片按成果形态只展示文档成品；
     * - 扩展开关词覆盖「写/生成/整理/输出/导出/保存」。避免误伤「修复 md 文档无法交付的问题」这类故障描述。
     */
    fun requiresDocumentProduct(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        val low = t.lowercase()
        if (requiresApkProduct(t) || requiresWebProduct(t)) return false
        val explicitFormat = Regex("(^|[^a-z])(md|markdown|docx?|pdf|xlsx?|pptx?|csv|txt|rst)([^a-z]|$)").containsMatchIn(low)
        val docNoun = DOC_NOUNS.any { low.contains(it) }
        val createVerb = DOC_CREATE_VERBS.any { low.contains(it) }
        val negDeliver = DOC_NEG_DELIVER.any { low.contains(it) }
        // 仅「交付 / 发我」这类明确交付动作；「给我看看文档」之类的浏览请求不算文档交付
        val deliverAsk = !negDeliver && listOf("交付", "发我", "发给我").any { low.contains(it) } && (explicitFormat || docNoun)
        return (createVerb && (docNoun || explicitFormat)) || deliverAsk
    }

    /** 用户请求是否要求交付真正的成品（网页/应用/脚本/APK/文档等），纯分析/环境配置/消息操作不算。 */
    fun requiresProductDelivery(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        val low = t.lowercase()
        val analyzeOnly = listOf("逆向", "反编译", "分析这个", "分析一下", "解析", "签名校验", "dex", "查看信息").any { low.contains(it) } &&
            !listOf("开发", "打包", "构建", "编译", "制作", "成品", "出包").any { low.contains(it) }
        if (analyzeOnly) return false
        if (PRODUCT_REQUEST_REGEXES.any { it.containsMatchIn(low) }) return true
        if (low.contains("成品") || low.contains("完整代码") || low.contains("完整源码") || low.contains("可安装")) return true
        if (requiresDocumentProduct(t)) return true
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
        // v0.1.81：只写「开发一个 APP / 应用」而未出现 APK 字样，同样要求交付可安装 APK；
        // v0.1.92（修复截图误判）：去掉过宽的「软件/程序」与「应用」动词用法（应用于/应用到/应用场景），
        // 避免「开发一个提示词软件开发优化工具」这类普通工具/网页需求被误判为必须构建 APK，导致自动续跑 12 次耗尽 Token。
        val appNoun = Regex("(开发|制作|做|写|实现|构建|生成|搭建)[^\\n，。,;；]{0,14}(app|(?<![的中在到于])应用(?!到|于|场景|在|开发)|安卓|android|安装包)").containsMatchIn(low)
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
        // v0.4.8：兼容中英文构建成功文案（旧实现只认大写 BUILD SUCCESSFUL，Gradle/脚本输出中文时漏识别）
        if (out.contains("BUILD SUCCESSFUL", ignoreCase = true)) return true
        if (out.contains("构建成功") || out.contains("打包成功") || out.contains("apk 已生成", ignoreCase = true)) return true
        if (Regex("outputs/apk/[^\\s\"']+\\.apk", RegexOption.IGNORE_CASE).containsMatchIn(out)) return true
        if (out.contains("app-debug.apk", ignoreCase = true) || out.contains("app-release.apk", ignoreCase = true)) return true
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
        val apkRequired = requiresApkProduct(userText)
        val webRequired = !apkRequired && requiresWebProduct(userText)
        val docRequired = !apkRequired && !webRequired && requiresDocumentProduct(userText)
        val productAsked = apkRequired || webRequired || docRequired || requiresProductDelivery(userText)
        // v0.1.85：明确要求成品（APP/网页/文档）时，即使本轮还没调用任何工具也要做交付校验——
        // 模型只输出一段计划/说明就结束本轮会被拦下并继续驱动，而不是空手结束。
        if (!devTurn && !productAsked) return emptyList()
        val issues = ArrayList<String>()
        if (devTurn) {
            // v0.1.85：按用户要求的成果形态只看相关文件的完整性告警——要文档时，自检探针脚本等中间文件的
            // 告警不应拦截文档成品交付（否则一份 md 报告会被无关的临时脚本告警拖成「本轮任务未完成」）
            val relevantWarnings = when {
                docRequired -> warnings.filterKeys { isDocFile(it) }
                webRequired -> warnings.filterKeys { it.endsWith(".html", true) || it.endsWith(".htm", true) }
                else -> warnings
            }
            relevantWarnings.forEach { (key, ws) ->
                if (ws.isNotEmpty()) issues += "交付文件 $key 未写完：${ws.joinToString("；")}"
            }
        }
        if (apkRequired) {
            val apkFile = files.any { it.endsWith(".apk", ignoreCase = true) }
            if (!apkFile && !apkBuilt) {
                issues += "用户要求安卓应用/APP/APK 成品，但本轮尚未构建出可安装的 .apk" +
                    "（只写 HTML/源码不算交付；请写完整源码后调用 apk_build 编译出 APK 并确认成功，或经 env_call 构建 app-debug.apk 后交付）"
            }
        }
        if (webRequired) {
            val webFile = files.any { it.endsWith(".html", true) || it.endsWith(".htm", true) }
            if (!webFile) issues += "用户要求网页/页面成品，但本轮没有交付任何完整 HTML 文件（需要 write_file 写入完整 .html 并用 preview/run 校验）"
        }
        if (docRequired) {
            val docFile = files.any { isDocFile(it) }
            if (!docFile) {
                issues += "用户要求交付文档成品（md/文档/报告等），但本轮还没有交付任何 .md/.txt/.docx/.pdf 等文档文件" +
                    "（请用 write_file 把完整文档写入项目目录后再总结，不要只在回复正文里贴一段文字）"
            }
        }
        if (!apkRequired && !webRequired && !docRequired && requiresProductDelivery(userText) && files.isEmpty() && !apkBuilt) {
            issues += "用户要求开发并交付成品，但本轮没有写入/交付任何成品文件"
        }
        if (devTurn && !lastToolError.isNullOrBlank() && requiresProductDelivery(userText)) {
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
        if (requiresDocumentProduct(userText)) {
            // v0.1.85：文档/报告类请求只展示文档成品（md 优先，其次 doc/docx、pdf、txt），不混入脚本/源码等中间文件
            val docs = files.filter { isDocFile(it) }
            return docs.sortedWith(compareBy<String> { docPriority(it) }.thenBy { it })
        }
        // v0.1.89：续修/自检类轮次（用户消息不含「开发 APP」字样）只要交付集合里有 APK，就只展示 APK，
        // 过滤掉 mkmanifest.py 等诊断/辅助脚本，避免「APK 已生成却只交付 py」。
        val apks = files.filter { it.endsWith(".apk", ignoreCase = true) }
        if (apks.isNotEmpty()) {
            return apks.sortedWith(
                compareBy<String> { !it.substringAfterLast('/').startsWith("app-") }.thenBy { it },
            )
        }
        return files.toList()
    }

    private fun docPriority(path: String): Int = when (path.substringAfterLast('.', "").lowercase()) {
        "md", "markdown" -> 0
        "doc", "docx" -> 1
        "pdf" -> 2
        "txt", "rst", "adoc" -> 3
        else -> 4
    }
}

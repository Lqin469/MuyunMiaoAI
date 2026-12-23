package com.muyun.miao.core.ai

/**
 * v0.1.90：会话标题 / 项目名自动生成器。
 *
 * 目标：把口语化的需求压缩成简洁、可读、保留关键功能词的标题，并让项目目录名与会话标题保持一致。
 * 例：
 * - 「开发可以搜索桌面上应用的APP」→「搜索桌面应用APP开发」
 * - 「帮我用 Python 写一个计算器」→「Python 计算器开发」
 * - 「做一个能搜索桌面上应用的APP」→「搜索桌面应用APP开发」
 * - 「修复apk安装失败」→「APK安装失败修复」
 *
 * 纯本地确定性规则（无网络、无额外模型调用），同一输入永远得到同一标题，便于单测与缓存。
 */
object ConversationTitler {
    const val MAX_TITLE_LENGTH = 20

    /** 开头客套 / 请求语气词（可叠加，循环剥离）。 */
    private val POLITE_PREFIX = Regex(
        "^(?:请帮我|请你|请|麻烦你|麻烦|帮我|帮忙|给我|你|能不能|可不可以|可以帮我|可以|能否|我想|我需要|我要|我想要|想要|希望|想)\\s*",
    )

    /** 动作词按长度优先排序，避免「修改」被「改」抢先匹配。 */
    private val ACTIONS = listOf(
        "开发", "制作", "创建", "生成", "实现", "设计", "搭建", "编写", "修改", "修复",
        "优化", "完善", "升级", "重构", "写", "做", "改",
    )

    private val ACTION_SUFFIX = mapOf(
        "开发" to "开发", "制作" to "开发", "创建" to "开发", "生成" to "开发", "实现" to "开发",
        "设计" to "开发", "搭建" to "开发", "编写" to "开发", "写" to "开发", "做" to "开发",
        "修复" to "修复", "修改" to "修改", "改" to "修改", "优化" to "优化", "完善" to "完善",
        "升级" to "升级", "重构" to "重构",
    )

    private val SUFFIXES = listOf("开发", "修复", "修改", "优化", "完善", "升级", "重构")

    private val MEASURE = "(?:一个|一款|一套|一种|一份|个|款|套|份|项|下这个|下这款|下)"

    /** 纯寒暄 / 无信息量输入：不生成标题，等后续真正的需求再生成。 */
    private val TRIVIAL_INPUTS = setOf(
        "你好", "您好", "哈喽", "嗨", "hi", "hello", "hey", "在吗", "在不在", "在么",
        "早", "早上好", "上午好", "中午好", "下午好", "晚上好", "晚安",
        "嗯", "嗯嗯", "哦", "哦哦", "啊", "哈", "哈哈", "好的", "好", "行", "可以", "ok", "okay",
        "继续", "开始", "测试", "test", "谢谢", "感谢", "多谢", "是的", "对", "没问题", "收到",
        "帮我", "请", "喂", "who are you",
    )

    /** 过于宽泛、需要后续内容细化的泛化标题核心词。 */
    private val GENERIC_CORES = setOf(
        "app", "apk", "ai", "应用", "安卓应用", "安卓", "软件", "程序", "项目", "网页", "页面",
        "网站", "web", "小工具", "工具", "脚本", "插件", "游戏", "小游戏", "组件", "接口",
        "功能", "系统", "平台", "demo", "示例", "作品", "android", "东西",
    )

    private val ACRONYM_CANON = mapOf(
        "app" to "APP", "apk" to "APK", "ai" to "AI", "ui" to "UI", "ux" to "UX", "api" to "API",
        "html" to "HTML", "css" to "CSS", "js" to "JS", "json" to "JSON", "sql" to "SQL",
        "url" to "URL", "sdk" to "SDK", "mcp" to "MCP", "rag" to "RAG", "tts" to "TTS",
        "ocr" to "OCR", "pdf" to "PDF", "csv" to "CSV", "exe" to "EXE", "webview" to "WebView",
        "github" to "GitHub", "mysql" to "MySQL", "redis" to "Redis", "python" to "Python",
        "kotlin" to "Kotlin", "java" to "Java", "android" to "Android", "linux" to "Linux",
    )

    /** 去掉用户消息末尾附带的引用 / 附件上下文，只保留用户真正打的字。 */
    fun stripContext(raw: String): String {
        var s = raw.trim()
        val markers = listOf(
            "\n\n[引用", "\n\n[消息引用：", "\n\n[文件附件：", "\n\n[图片附件：", "\n\n[手机文件夹：",
        )
        val cut = markers.map { s.indexOf(it) }.filter { it >= 0 }.minOrNull()
        if (cut != null && cut > 0) s = s.substring(0, cut)
        return s.trim()
    }

    /** 输入是否只是寒暄 / 续聊语气，没有足够信息生成标题。 */
    fun isTrivial(raw: String): Boolean {
        val base = stripContext(raw)
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('。', '.', '！', '!', '？', '?', '~', '～', ',', '，')
            .lowercase()
        if (base.isEmpty()) return true
        if (base in TRIVIAL_INPUTS) return true
        return base.length <= 1
    }

    /** 当前会话标题是否只是占位符（尚无自动标题 / 被重置）。 */
    fun isPlaceholder(title: String): Boolean {
        val t = title.trim()
        return t.isEmpty() || t == "新对话" || t == "历史对话" || t == "优化提示词" || t == "未命名"
    }

    /**
     * 根据一条用户输入生成简洁标题；寒暄或无有效内容时返回空串。
     */
    fun generate(raw: String): String {
        var work = stripContext(raw).replace(Regex("\\s+"), " ").trim()
        if (work.isEmpty()) return ""
        // 只取第一个分句，避免把补充说明整段堆进标题
        work = work.split(Regex("[，。！？,.!?；;\\n]"), limit = 2).firstOrNull()?.trim().orEmpty().ifBlank { work }
        // 剥离开头客套（「请帮我开发…」「可以帮我做一个…」等，可叠加）
        repeat(3) {
            val next = work.replace(POLITE_PREFIX, "").trim()
            if (next != work) work = next
        }
        if (work.isEmpty() || isTrivial(work)) return ""

        // 定位动作词：取最靠前的动作；同一位置优先长词（如「修改」优先于「改」）
        var action: String? = null
        var actionIdx = Int.MAX_VALUE
        for (a in ACTIONS) {
            val idx = work.indexOf(a)
            if (idx < 0) continue
            if (idx < actionIdx || (idx == actionIdx && a.length > (action?.length ?: 0))) {
                action = a
                actionIdx = idx
            }
        }
        var core: String
        if (action != null) {
            val removeRegex = Regex(Regex.escape(action) + "\\s*" + MEASURE + "?\\s*")
            core = removeRegex.replaceFirst(work, " ").trim()
        } else {
            core = work
        }
        core = cleanupCore(core)

        val suffix = action?.let { ACTION_SUFFIX[it] }.orEmpty()
        if (core.isBlank()) {
            // 只有动作没有对象（如「帮我开发」）：不生成无意义标题
            return ""
        }
        return fit(core, suffix)
    }

    /**
     * 结合历史用户输入与当前标题决定是否更新标题；无需更新时返回 null。
     * 规则：
     * 1. 当前标题为占位符 → 取最近一条实质需求的标题；
     * 2. 当前标题是泛化标题（如「APP开发」）→ 用后续更具体的内容细化（如变成「搜索桌面应用APP开发」）；
     * 3. 用户在会话中途提出很长且关键词完全不重叠的新任务 → 更新为新任务标题；
     * 4. 后续短追问 / 续修指令保持原标题，避免标题来回跳动；
     * 5. [allowTopicSwitch]=false 时（会话已绑定开发项目）不做「新话题替换」，保持标题与项目名一致。
     */
    fun updatedTitle(currentTitle: String, userTexts: List<String>, allowTopicSwitch: Boolean = true): String? {
        val cleaned = userTexts.map { stripContext(it) }.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) return null
        val substantive = cleaned.map { it to generate(it) }.filter { it.second.isNotBlank() }
        if (substantive.isEmpty()) return null
        val latestRaw = cleaned.last()
        val latestTitle = generate(latestRaw)

        if (isPlaceholder(currentTitle)) {
            // 优先最新一条实质需求（此前可能只是「你好」「继续」）
            return substantive.last().second
        }
        if (latestTitle.isBlank()) return null
        val current = currentTitle.trim()
        if (latestTitle == current) return null

        if (isGenericTitle(current)) {
            val refined = refineGeneric(current, latestTitle)
            if (refined != current && refined.isNotBlank()) return refined
            if (latestTitle.length > current.length) return latestTitle
            return null
        }

        if (!allowTopicSwitch) return null
        val latestHasAction = containsAction(latestRaw)
        if (latestHasAction && latestRaw.length >= 12 && keywordOverlap(stripActionSuffix(current), stripActionSuffix(latestTitle)) == 0) {
            return latestTitle
        }
        return null
    }

    /** 当前标题是否是泛化短标题（核心词属于常见宽泛词）。 */
    fun isGenericTitle(title: String): Boolean {
        val t = title.trim()
        if (t.isEmpty()) return true
        var core = t
        for (s in SUFFIXES) {
            if (core.endsWith(s)) {
                core = core.removeSuffix(s).trim()
                break
            }
        }
        val c = core.lowercase()
        if (c.isEmpty() || c in GENERIC_CORES) return true
        return Regex("^(?:项目|应用|方案|功能|任务)_?\\d{2,}$").matches(c)
    }

    /** 泛化标题细化：保留原泛化对象词（如 APP）并按需补动作后缀。 */
    private fun refineGeneric(currentTitle: String, latestTitle: String): String {
        val suffix = SUFFIXES.firstOrNull { currentTitle.endsWith(it) }.orEmpty()
        val obj = if (suffix.isNotEmpty()) currentTitle.removeSuffix(suffix).trim() else currentTitle.trim()
        val latestSuffix = SUFFIXES.firstOrNull { latestTitle.endsWith(it) }.orEmpty()
        var base = if (latestSuffix.isNotEmpty()) latestTitle.removeSuffix(latestSuffix).trim() else latestTitle.trim()
        val wantSuffix = latestSuffix.ifBlank { suffix }
        if (obj.isNotEmpty() && !base.contains(obj, ignoreCase = true)) {
            val merged = if (wantSuffix.isNotEmpty()) base + obj + wantSuffix else base + obj
            if (merged.length <= MAX_TITLE_LENGTH) return merged
        }
        val withSuffix = if (wantSuffix.isNotEmpty() && !base.endsWith(wantSuffix)) base + wantSuffix else base
        return withSuffix.take(MAX_TITLE_LENGTH)
    }

    private fun containsAction(text: String): Boolean = ACTIONS.any { text.contains(it) }

    /** 去掉标题末尾的动作后缀，仅比较业务关键词（避免「开发」「修复」等后缀造成假重叠）。 */
    private fun stripActionSuffix(title: String): String {
        val t = title.trim()
        for (s in SUFFIXES) {
            if (t.endsWith(s) && t.length > s.length) return t.removeSuffix(s).trim()
        }
        return t
    }

    private fun cleanupCore(input: String): String {
        var s = input
        // 括号内是补充说明（如「App（带深色模式）」）：标题里省略，保持简洁
        s = s.replace(Regex("[（(][^）)]*[）)]"), " ")
        // 去掉开头的能愿 / 用途词（可能叠加，如「可以支持…」保留「支持」这个功能词）
        repeat(3) {
            val next = s.replace(Regex("^(?:可以|能够|能|可|用来做|用来|用于做|用于|支持用来)\\s*"), "").trim()
            if (next != s) s = next
        }
        // 去掉口语量词 / 指示词
        s = s.replace(Regex("(?:一个|一款|一套|一种|这份|这款|这个|那个|那款|一份)"), " ")
        // 去掉结构助词「的」，让「搜索桌面上应用的APP」→「搜索桌面应用APP」
        s = s.replace("的", "")
        // 方位词后缀归一：「桌面上」→「桌面」、「手机里」→「手机」等
        s = s.replace(
            Regex("(桌面|手机|电脑|屏幕|系统|列表|文件|应用|网页|数据库|设备|本机|页面|窗口|控制台|任务栏|文件夹|相册|短信|通讯录|设置)(?:上|里|中|内|下)"),
            "$1",
        )
        // 去掉开头的「用 / 使用 / 基于」等连接词，保留技术词（「用 Python 写…」→「Python …」）
        repeat(2) {
            val next = s.replace(Regex("^(?:用|使用|基于|采用|借助|通过)\\s*"), "").trim()
            if (next != s) s = next
        }
        // 去掉句尾语气词
        s = s.replace(Regex("[吧呢啊哦呀嘛啦]+$"), "")
        // 标点、引号、斜杠统一转空格
        s = s.replace(Regex("[\\s,，。.!！?？;；:：、\"'“”‘’《》<>\\[\\]【】{}|\\\\/]+"), " ").trim()
        s = s.replace(Regex("\\s+"), " ").trim()
        // 英文缩写规范化（待办事项App→待办事项APP、python→Python），支持中英文紧贴混排
        if (s.isNotEmpty()) {
            s = Regex("[A-Za-z][A-Za-z0-9_+#.]*").replace(s) { m ->
                ACRONYM_CANON[m.value.lowercase()] ?: m.value
            }
        }
        return s.trim()
    }

    private fun fit(core: String, suffix: String): String {
        val budget = (MAX_TITLE_LENGTH - suffix.length).coerceAtLeast(2)
        var c = core.trim()
        if (c.length > budget) {
            val cut = c.take(budget)
            val sp = cut.lastIndexOf(' ')
            c = if (sp >= budget - 8 && sp > 0) cut.substring(0, sp).trim() else cut.trim()
        }
        val title = (c + suffix).trim()
        return title.take(MAX_TITLE_LENGTH).trim()
    }

    /** 关键词集合：中文按二元组、英文/数字按 token（用于判断两个标题是否在聊同一件事）。 */
    private fun keyUnits(text: String): Set<String> {
        val out = HashSet<String>()
        Regex("[A-Za-z][A-Za-z0-9_+#.]*").findAll(text).forEach {
            val t = it.value.lowercase()
            if (t.length >= 2) out += t
        }
        Regex("[\\u4e00-\\u9fff]+").findAll(text).forEach { m ->
            val s = m.value
            if (s.length == 1) {
                out += s
            } else {
                for (i in 0..s.length - 2) out += s.substring(i, i + 2)
            }
        }
        return out
    }

    private fun keywordOverlap(a: String, b: String): Int {
        val ua = keyUnits(a)
        val ub = keyUnits(b)
        return ua.count { it in ub }
    }
}

package com.muyun.miao.core.ai

/**
 * v0.1.93：确定性工具输出压缩器（从根因上降低每轮重发的工具输出 Token）。
 *
 * 规则（不依赖模型、可单测、兼容 Prompt Cache——同一工具输出结果稳定）：
 * 1. 编译/构建/目录/安装类日志只保留 ERROR/FATAL/FAILED/Exception、文件路径与关键标识符；
 * 2. 重复 INFO/普通进度行折叠为省略计数，不再把整段 Gradle / 安装输出塞回上下文；
 * 3. 压缩后的总长度硬限制为 head 2000 + tail 2000（中间明确标记省略）；
 * 4. 保留 BUILD SUCCESSFUL、APK_BUILD_ERROR、BUILD FAILED 等交付判定关键标记；
 * 5. JSON 字段全部使用 UTF-8 原文（org.json 不转义中文，等价于 ensure_ascii=False）。
 */
object ToolOutputCondenser {
    const val MAX_CHARS = 4000
    const val HEAD_CHARS = 2000
    const val TAIL_CHARS = 2000

    private val ANSI = Regex("\u001B\\[[;\\d]*[ -/]*[@-~]")
    private val KEEP = Regex(
        "(?i)(\\bERROR\\b|\\bFATAL\\b|\\bFAILED\\b|\\bFAILURE\\b|\\bException\\b|Caused by:|" +
            "APK_BUILD_ERROR|BUILD FAILED|BUILD SUCCESSFUL|APK_BUILD_SUCCESS|" +
            "^e: |^w: .*\\.(kt|java):|\\b(error|warning|failed|failure|cannot|unable|denied|not found|no such)\\b|" +
            "([\\w./-]+\\.(kt|java|xml|gradle|gradle\\.kts|sh|js|ts|html|css|json|md|py|apk|dex))|" +
            ":[0-9]+:[0-9]+|^\\s*at\\s+|^\\s*> Task .* FAILED)",
    )
    private val NOISE = Regex(
        "(?i)^(\\s*> Task .*(UP-TO-DATE|NO-SOURCE|SKIPPED|FROM-CACHE).*|" +
            "\\s*(Download|Downloading|Unzipping|Extracting|Processing|Resolving|Installing|Compiling|Building|Executing|Progress).*|" +
            "\\s*\\[\\s*=*\\s*\\]\\s*$|\\s*\\d{1,3}%\\s*$|\\s*$)",
    )
    private val INFO = Regex("(?i)^\\s*(INFO|DEBUG|VERBOSE|D/|I/|W/|V/|> Task )")
    private val PATH_LIKE = Regex("(?i)[\\w./-]+\\.(kt|java|xml|gradle|kts|sh|js|ts|html|css|json|md|py|apk|dex)")

    /** 对任意工具输出执行确定性压缩；短输出原样返回（仅清理 CRLF / ANSI）。 */
    fun condense(raw: String, tool: String = "", maxChars: Int = MAX_CHARS): String {
        if (raw.isBlank()) return raw
        val normalized = raw.replace("\r\n", "\n").replace('\r', '\n').replace(ANSI, "").trim()
        if (normalized.length <= maxChars) return normalized
        val lines = normalized.lines()
        val looksLikeLog = lines.size >= 18 || normalized.contains("BUILD ") ||
            normalized.contains("APK_BUILD_ERROR") || normalized.contains("> Task ") ||
            tool in setOf("env_call", "env_install", "run", "apk_build", "device_shell")

        val reduced = if (looksLikeLog) filterLog(lines) else lines
        val joined = reduced.joinToString("\n").trim()
        if (joined.length <= maxChars) return joined

        // 硬上限：保留 head 2000 + tail 2000（错误与产物路径通常位于尾部，关键错误位于头部）
        val headLen = (maxChars * HEAD_CHARS / MAX_CHARS).coerceAtMost(maxChars)
        val tailLen = (maxChars - headLen - 64).coerceAtLeast(0)
        val omitted = (joined.length - headLen - tailLen).coerceAtLeast(0)
        return buildString {
            append(joined.take(headLen).trimEnd())
            append("\n…（工具输出已压缩，中间省略约 ")
            append(omitted)
            append(" 字符；完整错误日志见「报错日志详情」）…\n")
            if (tailLen > 0) append(joined.takeLast(tailLen).trimStart())
        }.trim()
    }

    /**
     * 日志过滤：保留错误/致命/失败/异常/文件路径/关键标识符；重复与普通 INFO 行折叠为计数。
     * 若没有任何关键行，则退化为头尾各保留一半，避免返回空内容。
     */
    private fun filterLog(lines: List<String>): List<String> {
        val out = ArrayList<String>()
        val repeatedKeys = LinkedHashMap<String, Int>()
        var omitted = 0
        var lastKept = ""
        var duplicateKept = 0
        fun flushDuplicate() {
            if (duplicateKept > 0) {
                out.add("…（上一行重复 $duplicateKept 次，已折叠）")
                duplicateKept = 0
            }
        }
        for (raw in lines) {
            val line = raw.trimEnd()
            val t = line.trim()
            if (t.isEmpty()) continue
            when {
                KEEP.containsMatchIn(t) && !NOISE.matches(t) -> {
                    flushDuplicate()
                    if (t == lastKept) {
                        duplicateKept++
                    } else {
                        lastKept = t
                        out.add(line.take(500))
                    }
                }
                NOISE.matches(t) || INFO.matches(t) -> {
                    // 同类日志按去数字后的模板聚合计数
                    val key = t.replace(Regex("\\d+"), "#").take(120)
                    repeatedKeys[key] = (repeatedKeys[key] ?: 0) + 1
                    omitted++
                }
                PATH_LIKE.containsMatchIn(t) -> {
                    flushDuplicate()
                    out.add(line.take(500))
                    lastKept = t
                }
                else -> {
                    // 非日志的普通行仅在较短且数量少时保留；否则计入省略
                    if (out.size < 24 && t.length <= 180 && !t.contains("...")) {
                        flushDuplicate()
                        out.add(line.take(500))
                        lastKept = t
                    } else {
                        omitted++
                    }
                }
            }
        }
        flushDuplicate()
        // 若过滤后只剩少量内容，补上首尾关键原始行，保证不丢最后报错/结论
        if (out.isEmpty()) {
            val head = lines.take(12).map { it.take(300) }
            val tail = lines.takeLast(12).map { it.take(300) }
            return (head + "…（已省略 ${(lines.size - head.size - tail.size).coerceAtLeast(0)} 行普通日志）…" + tail)
        }
        if (omitted > 0) out.add("…（已省略 $omitted 行普通/重复日志）")
        val folded = repeatedKeys.filterValues { it >= 2 }.entries.take(4).map { "${it.value}× ${it.key}" }
        if (folded.isNotEmpty()) out.add("重复日志摘要：" + folded.joinToString("；"))
        return out
    }

    /** 失败/构建类输出快速摘要（用于错误提示头部，不替代完整日志）。 */
    fun failFastDigest(raw: String, maxLines: Int = 8): String {
        val lines = raw.replace("\r\n", "\n").split('\n')
        val keys = lines.map { it.trim() }.filter { it.isNotEmpty() && (KEEP.containsMatchIn(it) || PATH_LIKE.containsMatchIn(it)) }
            .distinct().take(maxLines)
        return if (keys.isEmpty()) raw.trim().lines().take(maxLines).joinToString("\n")
        else keys.joinToString("\n")
    }
}

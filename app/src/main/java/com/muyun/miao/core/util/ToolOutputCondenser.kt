package com.muyun.miao.core.util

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
    const val MAX_CHARS = 2400
    const val HEAD_CHARS = 1000
    const val TAIL_CHARS = 1400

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

    /**
     * v0.1.94（参考 Aiqyll ModelProjection / dsh-Go compact history）：
     * 按工具类型做结果投影——只在模型上下文里保留必要的确认信息/路径/错误，不把完整内容与日志回灌给模型。
     * UI 与持久化仍使用原始输出，本投影只作用于发回模型的工具消息。
     */
    fun project(tool: String, raw: String, ok: Boolean, maxChars: Int = MAX_CHARS): String {
        val cleaned = raw.replace("\r\n", "\n").replace('\r', '\n').replace(ANSI, "").trim()
        if (cleaned.isEmpty()) return cleaned
        val t = tool.trim().lowercase()
        if (!ok) {
            // 失败信息优先保留错误行，压缩上限 1400 字，避免反复重试时把整段失败日志带入后续每轮
            return condense(cleaned, t, minOf(maxChars, 1400))
        }
        return when (t) {
            "write_file", "create_file", "append_file", "edit_file", "make_dir", "delete_file", "preview" ->
                compactFileResult(cleaned)
            "list_files" -> compactHead(cleaned, maxLines = 36, limit = 1200)
            "search_files" -> compactHead(cleaned, maxLines = 32, limit = 1400)
            "read_file" -> condense(cleaned, t, maxChars = 4200)
            else -> condense(cleaned, t, maxChars)
        }
    }

    /** 写入/编辑类成功结果只保留确认行与告警，丢弃冗余正文回显。 */
    private fun compactFileResult(text: String): String {
        if (text.length <= 220 && !text.contains("\n")) return text
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val important = lines.filter { l ->
            l.contains("⚠") || l.contains("警告") || l.contains("校验") || l.contains("失败") ||
                l.startsWith("已写入") || l.startsWith("已编辑") || l.startsWith("已创建") ||
                l.startsWith("已追加") || l.startsWith("已准备") || l.startsWith("变更")
        }
        val picked = (important.ifEmpty { lines }.take(4)).joinToString("\n")
        return if (picked.length > 360) picked.take(360) + "…" else picked
    }

    /** 列表/搜索结果只保留前若干行与总数提示，避免长目录撑爆上下文。 */
    private fun compactHead(text: String, maxLines: Int, limit: Int): String {
        val lines = text.lines()
        if (lines.size <= maxLines && text.length <= limit) return text
        val head = lines.take(maxLines).joinToString("\n")
        val omittedLines = (lines.size - maxLines).coerceAtLeast(0)
        val sb = StringBuilder(head)
        if (omittedLines > 0) sb.append("\n…（其余 ").append(omittedLines).append(" 行已省略）")
        val out = sb.toString()
        return if (out.length > limit) out.take(limit).trimEnd() + "\n…（已按长度截断）" else out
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

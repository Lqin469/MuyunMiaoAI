package com.muyun.miao.core.dev

/**
 * 从 AI 回复正文里识别可直接使用的 HTML / SVG 围栏代码块：
 * 模型偶尔不按工具约定落盘、而是把整份网页贴在回复里，这里把这类块抽出来，
 * 由 [com.muyun.miao.MiaoViewModel] 直接写入 Mychangwu 成为可预览产物，
 * 并把原代码块替换成一行产物说明，避免聊天区出现大段源码。
 */
data class ReplyArtifact(
    val lang: String,
    val fileName: String,
    val content: String,
    /** 围栏块在原文中的起止下标（含首尾 ``` 行，不含末尾换行）。 */
    val start: Int,
    val end: Int,
)

object ReplyArtifacts {
    private val TITLE_TAG = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val H1_TAG = Regex("<h1[^>]*>(.*?)</h1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val TAGS = Regex("<[^>]+>")
    private val INVALID_NAME = Regex("[\\\\/:*?\"<>|\\s]+")

    fun extract(text: String, stamp: String): List<ReplyArtifact> {
        if (text.isBlank() || !text.contains("```")) return emptyList()
        // 直接在原文上扫描（不替换 \r\n），保证返回的 start/end 可安全用于原文替换
        val src = text
        val out = mutableListOf<ReplyArtifact>()
        val usedNames = mutableSetOf<String>()
        var pos = 0
        var inCode = false
        var lang = ""
        var fenceStart = -1
        val buf = StringBuilder()
        while (pos < src.length) {
            val nl = src.indexOf('\n', pos)
            val lineEnd = if (nl < 0) src.length else nl
            val line = src.substring(pos, lineEnd).trimEnd('\r')
            val trimmed = line.trim()
            if (!inCode) {
                if (trimmed.startsWith("```")) {
                    inCode = true
                    lang = trimmed.removePrefix("```").trim().substringBefore(' ').lowercase()
                    fenceStart = pos
                    buf.setLength(0)
                }
            } else if (trimmed == "```") {
                val body = buf.toString().trimEnd('\n')
                val art = buildArtifact(lang, body, fenceStart, lineEnd, stamp, usedNames)
                if (art != null) out += art
                inCode = false
                fenceStart = -1
                buf.setLength(0)
            } else {
                buf.append(line).append('\n')
            }
            pos = if (nl < 0) src.length else nl + 1
        }
        return out
    }

    private fun buildArtifact(
        lang: String,
        body: String,
        start: Int,
        end: Int,
        stamp: String,
        usedNames: MutableSet<String>,
    ): ReplyArtifact? {
        val content = body.trim()
        val isHtml = (lang == "html" || lang == "htm" || lang == "xhtml") && content.startsWith("<") &&
            (content.contains("</html>", ignoreCase = true) ||
                (content.contains("<body", ignoreCase = true) && content.contains("</body>", ignoreCase = true)))
        val isSvg = lang == "svg" && content.startsWith("<svg", ignoreCase = true) &&
            content.contains("</svg>", ignoreCase = true)
        if (!isHtml && !isSvg) return null
        val base = when {
            isHtml -> cleanName(TITLE_TAG.find(content)?.groupValues?.getOrNull(1)?.let(::stripTags))
                .ifBlank { cleanName(H1_TAG.find(content)?.groupValues?.getOrNull(1)?.let(::stripTags)) }
                .ifBlank { "网页_$stamp" }
            else -> cleanName(TITLE_TAG.find(content)?.groupValues?.getOrNull(1)?.let(::stripTags))
                .ifBlank { "图形_$stamp" }
        }
        val ext = if (isHtml) "html" else "svg"
        var name = "$base.$ext"
        var n = 2
        while (!usedNames.add(name)) {
            name = "${base}_${n}.$ext"
            n++
        }
        return ReplyArtifact(
            lang = if (isHtml) "html" else "svg",
            fileName = name,
            content = content,
            start = start,
            end = end,
        )
    }

    private fun stripTags(raw: String): String = raw.replace(TAGS, " ")

    private fun cleanName(raw: String?): String =
        raw.orEmpty()
            .replace(INVALID_NAME, "_")
            .trim('_', '.')
            .take(28)
}

package com.muyun.miao.core.util

/**
 * v0.1.91：助手回复与用户称呼清洗。
 *
 * 历史版本的用户记忆默认把称呼填成「朋友」，导致系统提示注入「称呼：朋友」，模型回复常以「朋友你好…」开头；
 * 这里统一：
 * 1. [sanitizeNickname] 清理旧默认称呼「朋友」（保留用户自定义称呼）；
 * 2. [stripLeadingFriendPrefix] 去掉回复开头的「朋友」称呼前缀（流式输出只隐藏不完整前缀，最终落盘与旧消息加载也会清洗）。
 */
object ReplyTextSanitizer {
    /** 历史版本写入的默认称呼；不再是默认值，遇到时按未设置称呼处理。 */
    const val LEGACY_DEFAULT_NICKNAME = "朋友"

    /** 仅匹配句首「朋友」称呼前缀：后接标点/空白，或常见问候/自称开头；不会误伤「朋友圈」「朋友的」等。 */
    private val LEADING_FRIEND = Regex(
        "^\\s*朋友(?=[，,、：:！!。.\\s]|你好|您好|我是|呀|啊|哈喽|嗨|在吗|欢迎|今天|咱们|我们)",
    )

    private val LEADING_SEPARATORS = charArrayOf(
        ' ', '\t', '\n', '\r', '\u3000', '，', ',', '、', '：', ':', '；', ';', '—', '-',
    )

    /** 清洗称呼：旧默认「朋友」视为未设置，其它称呼保留（去首尾空白）。 */
    fun sanitizeNickname(raw: String): String {
        val clean = raw.trim()
        return if (clean == LEGACY_DEFAULT_NICKNAME) "" else clean
    }

    /**
     * 去掉回复开头多余的「朋友」称呼前缀。
     * @param streaming 流式生成中：内容还只有「朋」/「朋友」时先隐藏，避免界面闪一下前缀。
     */
    fun stripLeadingFriendPrefix(raw: String, streaming: Boolean = false): String {
        if (raw.isEmpty()) return raw
        val text = raw.trimStart()
        if (text.isEmpty()) return raw
        if (streaming && (text == "朋" || text == LEGACY_DEFAULT_NICKNAME)) return ""
        val match = LEADING_FRIEND.find(text) ?: return raw
        // 只裁掉「朋友」两字（正则 lookahead 不消耗后续字符），再去掉紧跟的标点/空白
        var rest = text.substring(match.range.last + 1)
        rest = rest.trimStart(*LEADING_SEPARATORS)
        return rest
    }

    /** 清理整段回复（最终落盘 / 旧消息加载）；空回复不处理。 */
    fun sanitizeAssistantReply(raw: String): String {
        if (raw.isBlank()) return raw
        val cleaned = stripLeadingFriendPrefix(raw, streaming = false)
        return cleaned.ifBlank { raw }
    }
}

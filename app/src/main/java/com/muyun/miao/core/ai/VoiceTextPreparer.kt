package com.muyun.miao.core.ai

/**
 * v0.1.91：把 Markdown 回复整理成适合语音播报的纯文本（离线、纯函数，便于单测）。
 * - 跳过代码块（避免把整段源码念出来）；
 * - Markdown 链接只保留文字、去掉 URL；
 * - 去掉标题/列表/引用标记与强调符号；
 * - 限制长度，避免一次朗读过长。
 */
object VoiceTextPreparer {
    const val MAX_SPEECH_CHARS = 2400

    fun prepare(raw: String): String {
        if (raw.isBlank()) return ""
        var s = raw
        // 围栏代码块整体替换为提示，避免朗读代码
        s = Regex("(?s)```.*?```").replace(s, " 代码块已省略。 ")
        // 图片/链接只保留可读文字
        s = Regex("!\\[([^\\]]*)]\\([^)]*\\)").replace(s, "$1")
        s = Regex("\\[([^\\]]+)]\\([^)]*\\)").replace(s, "$1")
        // 裸链接替换为「链接」
        s = Regex("https?://\\S+").replace(s, " 链接 ")
        // 行首 Markdown 标记
        s = s.replace(Regex("(?m)^\\s{0,3}#{1,6}\\s*"), "")
        s = s.replace(Regex("(?m)^\\s{0,3}(?:[-*+]|\\d+[.)])\\s+"), "")
        s = s.replace(Regex("(?m)^\\s*>\\s?"), "")
        // 强调/行内代码/表格分隔符
        s = s.replace(Regex("[*_`~|]+"), "")
        s = s.replace(Regex("\\n{2,}"), "\n")
        s = s.replace('\n', ' ')
        s = s.replace(Regex("\\s+"), " ").trim(' ', '。', '.', '，', ',', '；', ';')
        if (s.isBlank()) return ""
        if (s.length > MAX_SPEECH_CHARS) {
            s = s.take(MAX_SPEECH_CHARS).trimEnd() + "。内容较长，已截断。"
        }
        return s
    }
}

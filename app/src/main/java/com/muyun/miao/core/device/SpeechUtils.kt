package com.muyun.miao.core.device

/** v0.1.95：本地语音识别纯逻辑工具（可单测，不依赖 Android 运行时）。 */
object SpeechUtils {
    private const val PUNCT = "，。！？、；：“”‘’（）《》,.!?;:\"'()[]{}"

    private fun isCjkLike(c: Char): Boolean {
        val code = c.code
        return code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF || c in PUNCT || c in "　"
    }

    /**
     * 规范化 Vosk 中文模型输出：中文模型通常按词/字用空格分隔（如「今天 天气 怎么样」），
     * 展示与写入输入框前去掉中文字符之间的空格，保留英文单词之间的空格，并清理标点旁空格。
     */
    fun normalizeVoskText(raw: String): String {
        val spaced = raw.trim().replace(Regex("\\s+"), " ")
        if (spaced.isEmpty()) return ""
        val out = StringBuilder(spaced.length)
        for (i in spaced.indices) {
            val c = spaced[i]
            if (c == ' ') {
                val prev = out.lastOrNull() ?: continue
                val next = spaced.getOrNull(i + 1) ?: continue
                if (isCjkLike(prev) && isCjkLike(next)) continue
                if (prev in PUNCT || next in PUNCT) continue
                out.append(' ')
            } else {
                out.append(c)
            }
        }
        return out.toString().trim()
    }
}

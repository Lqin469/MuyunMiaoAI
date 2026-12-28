package com.muyun.miao.core.ai.exec

/**
 * v0.3.00（13/EX-04）：写/改类工具的结构化差异摘要（纯函数、无 Android 依赖）。
 * 差异卡折叠阈值 20 行、输出上限 200 行，超出标注「已截断」。
 */
data class DiffLine(val type: Char, val text: String) // '+' 新增 '-' 删除 ' ' 未变

data class DiffSummary(
    val added: Int,
    val removed: Int,
    val lines: List<DiffLine>,
    val truncated: Boolean = false,
    val collapsedByDefault: Boolean = false,
    val identical: Boolean = false,
)

object DiffSummarizer {
    const val FOLD_THRESHOLD = 20
    const val MAX_OUTPUT_LINES = 200

    fun summarize(oldText: String?, newText: String, foldThreshold: Int = FOLD_THRESHOLD): DiffSummary {
        val before = (oldText ?: "").split('\n')
        val after = newText.split('\n')
        if (oldText != null && before == after) {
            return DiffSummary(0, 0, emptyList(), identical = true)
        }
        val ops = lcsDiff(before, after)
        var truncated = false
        val limited = if (ops.size > MAX_OUTPUT_LINES) {
            truncated = true
            ops.take(MAX_OUTPUT_LINES)
        } else ops
        val added = ops.count { it.type == '+' }
        val removed = ops.count { it.type == '-' }
        return DiffSummary(
            added = added,
            removed = removed,
            lines = limited,
            truncated = truncated,
            collapsedByDefault = ops.size > foldThreshold,
            identical = added == 0 && removed == 0,
        )
    }

    /** 经典 LCS 行级 diff（忽略纯换行末尾差异）。 */
    private fun lcsDiff(a: List<String>, b: List<String>): List<DiffLine> {
        val n = a.size
        val m = b.size
        // 大文本保护：超过 600 行退化为前缀/后缀 + 整段替换，避免 O(n*m) 内存
        if (n * m > 360_000) {
            var prefix = 0
            while (prefix < n && prefix < m && a[prefix] == b[prefix]) prefix++
            var suffix = 0
            while (suffix < n - prefix && suffix < m - prefix && a[n - 1 - suffix] == b[m - 1 - suffix]) suffix++
            val out = ArrayList<DiffLine>()
            for (i in 0 until prefix) out += DiffLine(' ', a[i])
            for (i in prefix until n - suffix) out += DiffLine('-', a[i])
            for (i in prefix until m - suffix) out += DiffLine('+', b[i])
            for (i in n - suffix until n) out += DiffLine(' ', a[i])
            return out
        }
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) dp[i + 1][j + 1] + 1
                else maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }
        val out = ArrayList<DiffLine>(n + m)
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> { out += DiffLine(' ', a[i]); i++; j++ }
                dp[i + 1][j] >= dp[i][j + 1] -> { out += DiffLine('-', a[i]); i++ }
                else -> { out += DiffLine('+', b[j]); j++ }
            }
        }
        while (i < n) out += DiffLine('-', a[i++])
        while (j < m) out += DiffLine('+', b[j++])
        return out
    }

    /** 渲染为可读文本（供复制/预览）。 */
    fun render(summary: DiffSummary): String = buildString {
        summary.lines.forEach { line ->
            append(line.type).append(' ').append(line.text).append('\n')
        }
        if (summary.truncated) append("...[差异已截断，仅显示前 $MAX_OUTPUT_LINES 行]")
    }
}

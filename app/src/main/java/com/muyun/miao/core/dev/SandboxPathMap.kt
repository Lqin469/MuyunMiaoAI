package com.muyun.miao.core.dev

import java.io.File

/**
 * v0.5.0（修复工具调用失败）：把 shell 命令里照抄的手机宿主路径改写为容器内路径。
 *
 * 背景：模型看到的工作区路径是宿主路径 `/storage/emulated/0/Mychangwu/...`（系统提示与工具返回值都这么写），
 * 但 PRoot 容器默认不绑定 /sdcard，`/storage/emulated/0` 不存在，`ls`/`wc` 必然报
 * `No such file or directory`（用户截图中的工具调用失败）。容器内工作区真实路径是 `/root/workspace`，
 * 因此在命令进入容器前把宿主工作区前缀统一改写为 `/root/workspace`。
 */
object SandboxPathMap {

    private val HOST_ROOTS = listOf(
        "/storage/emulated/0/Mychangwu",
        "/sdcard/Mychangwu",
        "/mnt/sdcard/Mychangwu",
    )

    private fun isPathChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_' || c == '.' || c == '-' || c == '\\'

    /**
     * 改写命令中的宿主工作区路径前缀 → `/root/workspace`。
     * - 只替换带边界的完整前缀（`/storage/emulated/0/Mychangwu` 或 `.../Mychangwu/xxx`），
     *   不会误伤 `Mychangwu2`、`a/storage/...` 这类片段；
     * - 同时支持不带前导 `/` 的写法（如 `cd sdcard/Mychangwu/...`）；
     * - [workspaceRoot] 为回退目录（应用专属外部存储）时也加入映射。
     */
    fun rewriteCommand(command: String, workspaceRoot: File? = null): String {
        if (command.isEmpty()) return command
        val roots = LinkedHashSet<String>()
        roots += HOST_ROOTS
        workspaceRoot?.absolutePath?.replace('\\', '/')?.trimEnd('/')?.takeIf { it.length > 1 }?.let { roots += it }
        var out = command
        // v0.5.1：兼容反斜杠写法（\storage\emulated\0\Mychangwu\...）与 / 混用
        val variants = LinkedHashSet<String>()
        for (root in roots) {
            variants += root
            variants += root.replace('/', '\\')
            val bare = root.removePrefix("/")
            if (bare.isNotEmpty()) {
                variants += bare
                variants += bare.replace('/', '\\')
            }
        }
        for (root in variants) out = replaceRoot(out, root)
        return out
    }

    private fun replaceRoot(text: String, root: String): String {
        if (root.isEmpty()) return text
        val sb = StringBuilder(text.length + 16)
        var i = 0
        while (i < text.length) {
            if (text.startsWith(root, i)) {
                val beforeOk = i == 0 || !isPathChar(text[i - 1])
                val end = i + root.length
                val afterOk = end >= text.length || text[end] == '/' || text[end] == '\\' || !isPathChar(text[end])
                if (beforeOk && afterOk) {
                    sb.append("/root/workspace")
                    i = end
                    continue
                }
            }
            sb.append(text[i])
            i++
        }
        return sb.toString()
    }
}

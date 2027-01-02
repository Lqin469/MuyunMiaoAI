package com.muyun.miao.core.device.link

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * v0.6.3（Bug B10）：执行闸门「动态 trust 污点」追踪（纯逻辑，可单测）。
 *
 * 原则：来自网页 / 外部附件 / 屏幕的内容一律是数据不是指令。
 * - 同一轮对话中，只要工具读取过网页（browse / mcp__ 外部工具 / web_*）或访问外部附件，就把该会话标记为污点；
 * - 随后在同一轮内触发 `run` / `env_call` / `device_shell` 时，`ExecutionRequest.trust` 使用该污点；
 * - 执行来源不明的脚本（脚本文件不在本轮 AI 写入集合中）也按 `UNTRUSTED_FILE` 处理；
 * - 新一轮用户消息开始时清空（新一轮按用户直接指令处理）；插话 / 自动续接不清空（延续上下文污染）。
 * - 闸门判定始终在代码层（[ExecutionGate]），不依赖提示词自律。
 */
class TrustTaintTracker {
    private val turnTaint = ConcurrentHashMap<Long, ContentTrust>()
    private val writtenFiles = ConcurrentHashMap<Long, MutableSet<String>>()

    /** 新一轮用户消息：清空该会话的污点与本轮 AI 写入脚本记录。 */
    fun beginTurn(convId: Long) {
        turnTaint.remove(convId)
        writtenFiles.remove(convId)
    }

    /** 标记不可信来源（仅 untrusted 类型生效；多个来源时网页优先级最高）。 */
    fun mark(convId: Long, trust: ContentTrust) {
        if (!trust.untrusted) return
        turnTaint.compute(convId) { _, old ->
            when {
                old == null -> trust
                old == ContentTrust.UNTRUSTED_WEB -> old
                trust == ContentTrust.UNTRUSTED_WEB -> trust
                else -> old
            }
        }
    }

    /** 当前轮次的污点来源（null = 尚无不可信来源）。 */
    fun current(convId: Long): ContentTrust? = turnTaint[convId]

    /** 本轮 AI 写入过的脚本相对路径（信任来源，不算来源不明脚本）。 */
    fun writtenFiles(convId: Long): Set<String> = writtenFiles[convId]?.toSet() ?: emptySet()

    fun noteWritten(convId: Long, path: String) {
        val norm = normalizePath(path) ?: return
        writtenFiles.computeIfAbsent(convId) { ConcurrentHashMap.newKeySet() }.add(norm)
    }

    /**
     * 工具成功返回后记录来源污点：
     * - browse / web_* / http_* / mcp__* → UNTRUSTED_WEB（外部内容）；
     * - device_ui / device_screenshot → UNTRUSTED_SCREEN；
     * - read_file 等读取外部附件路径 → UNTRUSTED_FILE；
     * - write_file / edit_file / append_file / create_file → 记录为 AI 写入脚本（可信）。
     */
    fun noteToolResult(convId: Long, tool: String, path: String? = null) {
        val t = tool.lowercase(Locale.ROOT)
        when {
            t == "browse" || t.startsWith("web_") || t.startsWith("http_") ||
                t.startsWith("mcp__") || t.contains("search_web") || t.contains("fetch_url") ->
                mark(convId, ContentTrust.UNTRUSTED_WEB)
            t == "device_ui" || t == "device_screenshot" ->
                mark(convId, ContentTrust.UNTRUSTED_SCREEN)
        }
        val p = path?.trim().orEmpty()
        if (p.isNotEmpty()) {
            if (t == "write_file" || t == "edit_file" || t == "append_file" || t == "create_file") {
                noteWritten(convId, p)
            } else if (t == "read_file" || t == "list_files" || t == "search_files" || t == "phone_files") {
                if (isExternalAttachmentPath(p)) mark(convId, ContentTrust.UNTRUSTED_FILE)
            }
        }
    }

    /** 外部附件 / 下载目录判定（宿主或容器路径均识别）；v0.6.5 修复：AI 工作区（Mychangwu / 容器 workspace）不算外部附件。 */
    fun isExternalAttachmentPath(path: String): Boolean {
        val n = path.replace('\\', '/').lowercase(Locale.ROOT)
        // 工作区是 AI 自己的产物目录（/storage/emulated/0/Mychangwu、/root/workspace、相对 projects/...）
        // 误把工作区文件当成外部附件会导致同一轮后续 run/env_call 全部被要求确认，破坏正常开发流程。
        if (n.startsWith("/root/workspace/") || n == "/root/workspace" ||
            n.contains("/mychangwu/") || n.endsWith("/mychangwu")
        ) {
            return false
        }
        return n.contains("/附件/") || n.contains("/download/") || n.contains("/documents/") ||
            n.startsWith("/sdcard/") || n.startsWith("/storage/") || n.contains("content://") ||
            n.contains("downloads")
    }

    companion object {
        private val SCRIPT_EXT = Regex("""\.(sh|bash|zsh|py|js|mjs|cjs|pl|rb|jar|apk|bin)$""", RegexOption.IGNORE_CASE)

        /**
         * 从命令文本中找出被执行的脚本/二进制路径（用于识别「来源不明的脚本」）。
         * 例如 `bash scripts/run.sh`、`python tool.py`、`java -jar app.jar`、`./build.sh`。
         */
        fun scriptRefs(commandText: String?): List<String> {
            if (commandText.isNullOrBlank()) return emptyList()
            val out = ArrayList<String>()
            commandText.split(Regex("""[\s;&|()]+""")).forEach { raw ->
                val tok = raw.trim().trim('"', '\'', ',')
                if (tok.isEmpty()) return@forEach
                // 去掉引号/重定向/赋值前缀
                val cleaned = tok.substringAfterLast('=').trim('"', '\'')
                val candidate = cleaned.removePrefix("./")
                if (SCRIPT_EXT.containsMatchIn(candidate) && !candidate.startsWith("-")) {
                    out.add(cleaned)
                }
            }
            return out
        }

        fun normalizePath(path: String): String? {
            var p = path.trim().trim('"', '\'').replace('\\', '/')
            if (p.isEmpty()) return null
            // 统一容器 / 宿主前缀，便于和 AI 写入记录比对
            p = p.removePrefix("/root/workspace/").removePrefix("./")
            if (p.startsWith("/")) {
                val marker = "/Mychangwu/"
                val idx = p.indexOf(marker)
                if (idx >= 0) p = p.substring(idx + marker.length)
            }
            return p.trim('/').ifEmpty { null }
        }

        private fun matchesWritten(ref: String, written: Set<String>): Boolean {
            val norm = normalizePath(ref) ?: return false
            return written.any { w -> w == norm || w.endsWith("/$norm") || norm.endsWith("/$w") }
        }

        /**
         * 计算执行请求的 trust：
         * 1. 当前轮次已有污点（网页/外部附件/屏幕）→ 直接使用该污点（网页优先）；
         * 2. 命令引用了不在本轮 AI 写入集合中的脚本/二进制 → UNTRUSTED_FILE（来源不明脚本一律不可信）；
         * 3. 否则 AI_GENERATED / 当前无污点。
         */
        fun deriveExecTrust(
            turnTaint: ContentTrust?,
            commandText: String?,
            writtenFiles: Set<String> = emptySet(),
        ): ContentTrust {
            if (turnTaint != null && turnTaint.untrusted) return turnTaint
            val refs = scriptRefs(commandText)
            if (refs.isNotEmpty() && refs.any { !matchesWritten(it, writtenFiles) }) {
                return ContentTrust.UNTRUSTED_FILE
            }
            return turnTaint ?: ContentTrust.AI_GENERATED
        }
    }
}

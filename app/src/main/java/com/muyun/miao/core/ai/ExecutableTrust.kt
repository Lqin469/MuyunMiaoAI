package com.muyun.miao.core.ai

import java.io.File
import java.security.MessageDigest

/**
 * v0.4.9（A6 执行闸门接线 · B10 补全）：从 shell 命令中提取被执行的脚本/可执行文件，
 * 计算 SHA-256 并识别「本会话首次出现的可执行文件」，供 `ExecutionGate` 的 NEW_BINARY_ASK 硬闸门使用。
 * 纯逻辑 + 文件哈希（测试可用临时文件构造）。
 */
object ExecutableTrust {
    private val EXEC_TOKEN = Regex("""[A-Za-z0-9_./\\-]+\.(?:sh|bash|py|js|jar|bin|elf)""", RegexOption.IGNORE_CASE)

    /** 模型在命令里照抄的容器内工作区前缀（宿主上不存在，需映射回真实工作区根再探测）。 */
    private const val CONTAINER_WS_PREFIX = "/root/workspace"

    /** 从命令行中提取被直接引用的脚本/可执行文件路径（去重，最多 6 个）。 */
    fun referencedExecutables(command: String): List<String> =
        EXEC_TOKEN.findAll(command)
            .map { it.value.trim('\'', '"').trimStart('(', ';', '&', '|') }
            .filter { it.isNotBlank() }
            .distinct()
            .take(6)
            .toList()

    /** v0.5.2（B29）：哈希缓存——同文件重复出现时避免每次全量 SHA-256；指纹（mtime+size）变化即重算。 */
    private data class CachedSha(val lastModified: Long, val length: Long, val sha: String)
    private val shaCache = java.util.concurrent.ConcurrentHashMap<String, CachedSha>()

    /** 计算文件 SHA-256（十六进制小写）；读取失败返回 null。 */
    fun sha256(file: File): String? = runCatching {
        if (!file.isFile) return null
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { ins ->
            val buf = ByteArray(8192)
            while (true) {
                val n = ins.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    /** v0.5.2（B29）：带指纹缓存的 SHA-256——文件未变（mtime+size 一致）直接复用上次结果。 */
    fun cachedSha256(file: File): String? {
        val path = runCatching { file.absolutePath }.getOrNull() ?: return sha256(file)
        val mtime = runCatching { file.lastModified() }.getOrDefault(0L)
        val len = runCatching { file.length() }.getOrDefault(-1L)
        val hit = shaCache[path]
        if (hit != null && hit.lastModified == mtime && hit.length == len) return hit.sha
        val fresh = sha256(file) ?: return null
        shaCache[path] = CachedSha(mtime, len, fresh)
        return fresh
    }

    /** 测试隔离用：清空哈希缓存。 */
    fun clearCacheForTest() = shaCache.clear()

    /**
     * 返回首个「本会话尚未见过」的被执行文件哈希（并记入 seen）；没有新文件返回 null。
     * 解析顺序：绝对路径直接检查（[containerWorkspaceHost] 非空时容器工作区前缀先映射回宿主根），
     * 否则依次相对 roots 解析；找不到文件跳过。
     */
    fun firstNewExecutable(
        command: String,
        roots: List<File>,
        seen: MutableSet<String>,
        /** 宿主侧工作区根（用于把 /root/workspace/... 容器前缀映射回真实路径）。 */
        containerWorkspaceHost: File? = null,
    ): String? {
        for (token in referencedExecutables(command)) {
            val mapped = containerWorkspaceHost != null &&
                (token.startsWith("$CONTAINER_WS_PREFIX/") || token == CONTAINER_WS_PREFIX)
            val hostPath = when {
                mapped && token == CONTAINER_WS_PREFIX -> containerWorkspaceHost.absolutePath
                mapped -> containerWorkspaceHost.absolutePath.trimEnd('/') + token.removePrefix(CONTAINER_WS_PREFIX)
                else -> token
            }
            val file = when {
                // 容器前缀已映射到宿主路径（Windows 盘符开头，不能再用 startsWith("/") 判定）
                mapped -> File(hostPath)
                hostPath.startsWith("/") -> File(hostPath)
                else -> roots.asSequence().map { File(it, token) }.firstOrNull { it.isFile } ?: continue
            }
            if (!file.isFile) continue
            val sha = cachedSha256(file) ?: continue
            if (seen.add(sha)) return sha
        }
        return null
    }
}

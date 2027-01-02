package com.muyun.miao.core.ai

import com.muyun.miao.core.model.McpServer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 从工作区 mcp.json / AI 配对参数解析出的 MCP 服务条目。 */
data class McpImportEntry(
    val name: String,
    val url: String,
    val headers: String = "",
    val scope: String = "global",
    val source: String = "",
    /** v0.6.6：访问令牌（可选；连接时作为 Authorization: Bearer 发送）。 */
    val token: String = "",
)

/**
 * v0.5.5（修复「让 AI 配对 MCP 后设置里的 MCP 没有显示」）：
 * - AI 配对 MCP 时往往只写了工作区的 mcp.json / 桥接脚本，没有写入应用设置（McpServer 列表为空）；
 * - 本对象负责解析常见 mcp.json 形态（mcpServers 对象 / 单服务 / 数组），扫描工作区（Mychangwu 根与 projects/<slug>），
 *   并合并进设置里的 MCP 服务列表（按 URL 去重、名称冲突自动加后缀、补充 headers）。
 * 纯逻辑，便于单测。
 */
object McpWorkspaceSync {

    /** 工作区里识别为 MCP 配置的文件名。 */
    val CONFIG_FILE_NAMES: List<String> = listOf("mcp.json", ".mcp.json", "mcp_servers.json", "mcp.config.json")

    private val SKIP_DIRS = setOf(".git", "build", "node_modules", ".gradle", "tmp", "cache", ".cache", "__pycache__")

    /** 归一化 URL 用于去重：去空白、去尾部斜杠、小写。 */
    fun normalizeUrl(url: String): String = url.trim().trimEnd('/').lowercase()

    /** 解析 MCP 配置文本；只接受 Streamable HTTP（http/https）地址，stdio（command）形态跳过。 */
    fun parseConfig(
        text: String,
        fallbackName: String = "MCP 服务",
        scope: String = "global",
        source: String = "",
    ): List<McpImportEntry> {
        val raw = text.trim()
        if (raw.isEmpty()) return emptyList()
        val out = ArrayList<McpImportEntry>()
        fun addEntry(key: String, o: JSONObject?) {
            if (o == null) return
            var url = o.optString("url").trim()
                .ifBlank { o.optString("endpoint").trim() }
                .ifBlank { o.optString("serverUrl").trim() }
                .ifBlank { o.optString("server_url").trim() }
            // 兼容 { "transport": { "type": "streamable-http", "url": "..." } } 写法
            if (url.isBlank()) {
                o.optJSONObject("transport")?.let { t ->
                    url = t.optString("url").trim().ifBlank { t.optString("endpoint").trim() }
                }
            }
            if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return
            val name = o.optString("name").trim()
                .ifBlank { key.trim() }
                .ifBlank { fallbackName.trim() }
                .ifBlank { "MCP 服务" }
                .take(32)
            val headers = formatHeaders(o.opt("headers"))
            val token = tokenOf(o)
            out += McpImportEntry(name = name, url = url, headers = headers, scope = scope, source = source, token = token)
        }

        val root = runCatching { JSONObject(raw) }.getOrNull()
        if (root != null) {
            val serversObj = root.optJSONObject("mcpServers") ?: root.optJSONObject("servers") ?: root.optJSONObject("mcp")
            if (serversObj != null) {
                serversObj.keys().forEach { k -> addEntry(k, serversObj.optJSONObject(k)) }
            }
            // 数组形态：{ "mcpServers": [ {name,url}, ... ] } / { "servers": [...] }
            listOf("mcpServers", "servers").forEach { key ->
                val arr = root.optJSONArray(key) ?: return@forEach
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    addEntry(o.optString("name"), o)
                }
            }
            if (root.has("url") || root.has("endpoint") || root.has("serverUrl")) {
                addEntry(root.optString("name"), root)
            }
            if (out.isEmpty()) {
                // 顶层是 { "xie": { "url": ... } } 这种以服务名为键的写法
                root.keys().forEach { k ->
                    val o = root.optJSONObject(k) ?: return@forEach
                    if (o.has("url") || o.has("endpoint") || o.has("serverUrl")) addEntry(k, o)
                }
            }
        } else {
            val arr = runCatching { JSONArray(raw) }.getOrNull()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    addEntry(o.optString("name"), o)
                }
            }
        }
        return out.distinctBy { normalizeUrl(it.url) + "|" + it.scope }
    }

    /** v0.6.6：从配置对象 / transport 中读取访问令牌（token / accessToken / bearerToken / apiKey 等写法）。 */
    private fun tokenOf(o: JSONObject): String {
        val keys = listOf("token", "accessToken", "access_token", "bearerToken", "bearer_token", "apiKey", "api_key")
        keys.forEach { k ->
            val v = o.optString(k).trim()
            if (v.isNotEmpty()) return v
        }
        val t = o.optJSONObject("transport") ?: return ""
        keys.forEach { k ->
            val v = t.optString(k).trim()
            if (v.isNotEmpty()) return v
        }
        return ""
    }

    private fun urlOf(o: JSONObject): String {
        var url = o.optString("url").trim()
            .ifBlank { o.optString("endpoint").trim() }
            .ifBlank { o.optString("serverUrl").trim() }
            .ifBlank { o.optString("server_url").trim() }
        if (url.isBlank()) {
            o.optJSONObject("transport")?.let { t ->
                url = t.optString("url").trim().ifBlank { t.optString("endpoint").trim() }
            }
        }
        return url
    }

    /** headers 支持 JSON 对象 / JSON 数组 [{name,value}] / 文本行 "Key: Value"。 */
    private fun formatHeaders(value: Any?): String = when (value) {
        is JSONObject -> {
            // 提升智能转型到局部 val：字符串模板 lambda 内编译器可能丢失 when 分支智能转型（编译警告）
            val obj: JSONObject = value
            obj.keys().asSequence()
                .map { k -> "$k: ${obj.opt(k).toString().trim()}" }
                .filter { it.substringAfter(':').isNotBlank() }
                .joinToString("\n")
        }
        is JSONArray -> (0 until value.length()).mapNotNull { i ->
            val o = value.optJSONObject(i) ?: return@mapNotNull null
            val k = o.optString("name").trim()
            val v = o.optString("value").trim()
            if (k.isBlank()) null else "$k: $v"
        }.joinToString("\n")
        is String -> value.trim()
        else -> ""
    }

    /**
     * 扫描工作区中的 MCP 配置（纯文件操作，可单测）：
     * - 根目录 mcp.json 等 → 全局服务；
     * - `projects/<slug>/` 下的 mcp.json 等 → 项目服务（scope=project），名称缺省用 slug。
     */
    fun scan(root: File): List<McpImportEntry> {
        val out = ArrayList<McpImportEntry>()
        for (f in configFiles(root)) {
            val slug = slugOf(root, f.parentFile ?: root)
            val scope = if (slug.isNotEmpty()) "project" else "global"
            val fallback = slug.ifBlank { "MCP 服务" }
            val entries = runCatching { parseConfig(f.readText(), fallback, scope, f.absolutePath) }
                .getOrDefault(emptyList())
            out += entries
        }
        return out.distinctBy { normalizeUrl(it.url) }
    }

    private fun slugOf(root: File, dir: File): String {
        val rel = runCatching { dir.canonicalFile.relativeTo(root.canonicalFile).path.replace('\\', '/') }.getOrDefault("")
        val m = Regex("""(?:^|/)projects/([^/]+)""").find(rel)
        return m?.groupValues?.getOrNull(1).orEmpty()
    }

    /** 工作区里所有 MCP 配置文件（与 scan 相同的目录范围/深度限制）。 */
    private fun configFiles(root: File): List<File> {
        if (!root.isDirectory) return emptyList()
        val out = ArrayList<File>()
        fun visit(dir: File, depth: Int) {
            val children = runCatching { dir.listFiles() }.getOrNull() ?: return
            for (f in children) {
                if (f.isFile && f.name.lowercase() in CONFIG_FILE_NAMES) out += f
            }
            if (depth >= 3) return
            for (d in children) {
                if (!d.isDirectory) continue
                if (d.name.lowercase() in SKIP_DIRS) continue
                // 根目录下只深入 projects 与一层项目/工具目录，避免扫描构建产物与海量资源
                if (depth == 0 && d.name != "projects" && d.name !in setOf("projects", "工具索引")) {
                    if (d.name in setOf("应用", "代码", "文档", "图片", "数据", "其他")) continue
                }
                visit(d, depth + 1)
            }
        }
        visit(root, 0)
        return out
    }

    /**
     * v0.6.0：判断条目是否与现有 MCP 重复 —— **同归一化 URL 或 同名（忽略大小写）** 均视为相同 MCP。
     * 用于手动添加、工作区导入与 AI 自动注册（mcp_register）所有入口，避免重复添加。
     */
    fun findDuplicate(existing: List<McpServer>, entry: McpImportEntry): McpServer? {
        val norm = normalizeUrl(entry.url)
        if (norm.isBlank()) return null
        val name = entry.name.trim()
        return existing.firstOrNull { srv ->
            srv.builtin.isBlank() && (
                normalizeUrl(srv.url) == norm ||
                    (name.isNotBlank() && srv.name.trim().equals(name, ignoreCase = true))
                )
        }
    }

    /**
     * 合并导入条目到现有 MCP 列表（可单测）：
     * - 同 URL（归一化后）或同名均视为已存在：不重复添加；仅当原条目 headers 为空而新条目有 headers 时补齐；
     * - 其余新服务自动加入列表（名称冲突保护仍保留，防止极端数据覆盖用户已有同名服务）。
     * @return Pair(合并后的完整列表, 本次新增的服务列表)
     */
    fun merge(
        existing: List<McpServer>,
        entries: List<McpImportEntry>,
        newId: () -> Long,
    ): Pair<List<McpServer>, List<McpServer>> {
        val list = existing.toMutableList()
        val added = ArrayList<McpServer>()
        for (e in entries) {
            val norm = normalizeUrl(e.url)
            if (norm.isBlank()) continue
            val dup = findDuplicate(list, e)
            if (dup != null) {
                val idx = list.indexOfFirst { it.id == dup.id }
                if (idx >= 0) {
                    val hit = list[idx]
                    if ((hit.headers.isBlank() && e.headers.isNotBlank()) || (hit.token.isBlank() && e.token.isNotBlank())) {
                        list[idx] = hit.copy(
                            headers = if (hit.headers.isBlank() && e.headers.isNotBlank()) e.headers.trim() else hit.headers,
                            token = if (hit.token.isBlank() && e.token.isNotBlank()) e.token.trim() else hit.token,
                            updatedAt = System.currentTimeMillis(),
                        )
                    }
                }
                continue
            }
            val baseName = e.name.trim().ifBlank { "MCP 服务" }.take(32)
            var name = baseName
            var suffix = 2
            while (list.any { it.name.equals(name, ignoreCase = true) }) {
                val tail = "-$suffix"
                name = (baseName.take(32 - tail.length) + tail)
                suffix++
            }
            val srv = McpServer(
                id = newId(),
                name = name,
                url = e.url.trim(),
                headers = e.headers.trim(),
                token = e.token.trim(),
                scope = if (e.scope == "project") "project" else "global",
                enabled = true,
                updatedAt = System.currentTimeMillis(),
            )
            list += srv
            added += srv
        }
        return list to added
    }

    // ---------------- v0.6.6：删除 MCP 时同步清理工作区 mcp.json（避免同步又复活「删不掉」） ----------------

    private fun matchesTarget(entryUrl: String, entryName: String, targetUrl: String, targetName: String): Boolean {
        if (targetUrl.isNotBlank() && entryUrl.isNotBlank() && normalizeUrl(entryUrl) == normalizeUrl(targetUrl)) return true
        if (targetName.isNotBlank() && entryName.isNotBlank() && entryName.trim().equals(targetName.trim(), ignoreCase = true)) return true
        return false
    }

    private val CONTAINER_KEYS = listOf("mcpServers", "servers", "mcp")

    /**
     * 从一段 mcp.json 文本中删除与 (url 或 name) 匹配的 MCP 条目；无匹配返回 null。
     * 支持 mcpServers/servers/mcp（对象或数组）、顶层数组、单服务对象、顶层 { 名称: { url } } 映射。
     */
    fun removeFromConfig(text: String, url: String, name: String = ""): String? {
        val raw = text.trim()
        if (raw.isEmpty()) return null
        val removed = IntArray(1)
        val root = runCatching { JSONObject(raw) }.getOrNull()
        if (root != null) {
            for (key in CONTAINER_KEYS) {
                val obj = root.optJSONObject(key)
                if (obj != null) {
                    val toRemove = obj.keys().asSequence().filter { k ->
                        val o = obj.optJSONObject(k) ?: return@filter false
                        matchesTarget(urlOf(o), o.optString("name").ifBlank { k }, url, name)
                    }.toList()
                    toRemove.forEach { obj.remove(it); removed[0]++ }
                    if (obj.length() == 0) root.remove(key)
                }
                val arr = root.optJSONArray(key)
                if (arr != null) {
                    val kept = JSONArray()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i)
                        if (o != null && matchesTarget(urlOf(o), o.optString("name"), url, name)) {
                            removed[0]++
                        } else {
                            kept.put(arr.get(i))
                        }
                    }
                    if (kept.length() == 0) root.remove(key) else root.put(key, kept)
                }
            }
            if (removed[0] == 0 && CONTAINER_KEYS.none { root.has(it) }) {
                // 单服务对象
                val rootUrl = urlOf(root)
                if (rootUrl.isNotBlank() && matchesTarget(rootUrl, root.optString("name"), url, name)) {
                    return "{}"
                }
                // 顶层映射 { "服务名": { "url": ... } }
                val keys = root.keys().asSequence().filter { k ->
                    val o = root.optJSONObject(k) ?: return@filter false
                    val u = urlOf(o)
                    u.isNotBlank() && matchesTarget(u, o.optString("name").ifBlank { k }, url, name)
                }.toList()
                keys.forEach { root.remove(it); removed[0]++ }
            }
            return if (removed[0] > 0) root.toString(2) else null
        }
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return null
        val kept = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            if (o != null && matchesTarget(urlOf(o), o.optString("name"), url, name)) {
                removed[0]++
            } else {
                kept.put(arr.get(i))
            }
        }
        return if (removed[0] > 0) kept.toString(2) else null
    }

    /**
     * 清理工作区所有 mcp.json 中与目标 MCP 匹配的条目（删除 MCP 时调用，防止下次同步重新导入）。
     * @return 被修改的文件数量
     */
    fun removeFromWorkspace(root: File, url: String, name: String = ""): Int {
        if (url.isBlank() && name.isBlank()) return 0
        var changed = 0
        for (f in configFiles(root)) {
            val before = runCatching { f.readText() }.getOrNull() ?: continue
            val after = runCatching { removeFromConfig(before, url, name) }.getOrNull() ?: continue
            val ok = runCatching { f.writeText(after) }.isSuccess
            if (ok) changed++
        }
        return changed
    }
}

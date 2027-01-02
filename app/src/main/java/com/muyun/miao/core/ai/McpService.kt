// SPDX-License-Identifier: GPL-3.0
// Source: 参考 Aiqyll / AiCode V2.22 的 MCP 客户端实现（GPL-3.0）
//    feature/agent/domain/mcp/{McpJsonRpc,StreamableHttpTransport,McpClient}.kt
// Modified by MuyunMiaoAI 2026-12-16: 精简为单模块无 kotlinx.serialization 版本，
//   使用 OkHttp + org.json 实现 Streamable HTTP 传输：initialize → notifications/initialized
//   → tools/list / tools/call；不移植 OAuth、stdio 与工具权限引擎。
package com.muyun.miao.core.ai

import com.muyun.miao.BuildConfig
import com.muyun.miao.core.model.McpServer
import com.muyun.miao.core.model.McpToolInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

data class McpCallOutcome(val text: String, val isError: Boolean)

/** MCP Streamable HTTP 客户端（JSON-RPC 2.0）：连接测试 / 拉取工具 / 调用工具。 */
object McpService {

    private const val PROTOCOL_VERSION = "2025-06-18"
    private val JSON_MEDIA = "application/json".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    /**
     * 复用的 MCP 会话缓存（按地址+请求头键）：initialize / notifications/initialized 只在首次握手执行，
     * 后续同一服务器的 tools/list 与 tools/call 直接复用 Mcp-Session-Id，逆向分析连续工具调用省去每次两次握手往返。
     * 服务器重启/会话失效时自动清掉旧会话并重建重试。
     */
    private val sessions = ConcurrentHashMap<String, McpHttpSession>()

    private fun keyOf(server: McpServer): String =
        server.url.trim() + "\n" + server.headers + "\n" + server.token

    fun invalidateAll() {
        sessions.clear()
    }

    private fun isSessionError(e: Exception): Boolean {
        val m = e.message.orEmpty().lowercase()
        return m.contains("session") || m.contains("404") || m.contains("initialize") || m.contains("未初始化") || m.contains("not initialized")
    }

    private suspend fun <T> withSession(
        server: McpServer,
        retryOnAny: Boolean,
        block: suspend (McpHttpSession) -> T,
    ): T {
        var last: Exception? = null
        val key = keyOf(server)
        for (attempt in 0..1) {
            val session = sessions.getOrPut(key) { McpHttpSession(server) }
            try {
                return session.mutex.withLock {
                    session.ensureInitialized()
                    block(session)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sessions.remove(key, session)
                last = e
                if (attempt == 1 || (!retryOnAny && !isSessionError(e))) throw e
            }
        }
        throw last ?: IOException("MCP 请求失败")
    }

    suspend fun listTools(server: McpServer): Result<List<McpToolInfo>> = withContext(Dispatchers.IO) {
        try {
            Result.success(withHttpsFallback(server) { srv ->
                withSession(srv, retryOnAny = true) { it.fetchTools() }
            })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IOException(friendly(e)))
        }
    }

    suspend fun callTool(
        server: McpServer,
        toolName: String,
        arguments: JSONObject,
    ): Result<McpCallOutcome> = withContext(Dispatchers.IO) {
        try {
            Result.success(
                withHttpsFallback(server) { srv ->
                    withSession(srv, retryOnAny = false) { it.callTool(toolName, arguments) }
                },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IOException(friendly(e)))
        }
    }

    /**
     * v0.6.6：用户常把纯 HTTP 的 MCP 填成 https://，OkHttp 会抛 "Unable to parse TLS packet header"。
     * 仅对局域网/回环/私网地址做一次自动降级（https → http）重试；公网地址不降级（避免明文传输）。
     */
    private suspend fun <T> withHttpsFallback(server: McpServer, block: suspend (McpServer) -> T): T {
        try {
            return block(server)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val alt = if (McpConnectionPolicy.isTlsMismatch(e)) McpConnectionPolicy.downgradeToHttp(server.url) else null
            if (alt == null) throw e
            try {
                return block(server.copy(url = alt))
            } catch (e2: CancellationException) {
                throw e2
            } catch (e2: Exception) {
                throw e
            }
        }
    }

    private fun friendly(e: Exception): String {
        val msg = e.message.orEmpty()
        val low = msg.lowercase()
        return when {
            e is java.net.UnknownHostException -> "无法解析服务器地址"
            e is java.net.SocketTimeoutException -> "连接超时"
            e is java.net.ConnectException -> "无法连接到服务器"
            low.contains("cleartext") ->
                "明文 HTTP 被系统网络策略拦截（v0.6.6 起已允许局域网明文 MCP；请确认安装的是最新版本，或改用 https）"
            McpConnectionPolicy.isTlsMismatch(e) ->
                "TLS 握手失败：该地址很可能是纯 HTTP 服务，请把 https:// 改为 http:// 后重试（$msg）"
            else -> msg.ifBlank { "MCP 请求失败" }
        }
    }

    private class McpHttpSession(private val server: McpServer) {
        val mutex = Mutex()
        private val ids = AtomicLong(0)
        private var sessionId: String? = null
        private var initialized = false
        /** v0.6.6：headers + 访问令牌（token → Authorization: Bearer）合并后的请求头。 */
        private val extraHeaders = McpConnectionPolicy.effectiveHeaders(server.headers, server.token)

        /** 首次握手（幂等）：已初始化直接复用 Mcp-Session-Id。 */
        suspend fun ensureInitialized() {
            if (initialized) return
            val params = JSONObject().apply {
                put("protocolVersion", PROTOCOL_VERSION)
                put("capabilities", JSONObject())
                put("clientInfo", JSONObject().put("name", "MuyunMiaoAI").put("version", BuildConfig.VERSION_NAME))
            }
            post("initialize", params)
            // 握手完成通知（无 id，服务端通常返回 202）
            post("notifications/initialized", null, notification = true)
            initialized = true
        }

        suspend fun fetchTools(): List<McpToolInfo> {
            val out = mutableListOf<McpToolInfo>()
            val seen = HashSet<String>()
            var cursor: String? = null
            var pages = 0
            // v0.1.60（安全审计问题 14）：循环读取 nextCursor 分页，避免工具超过一页时后续工具不可见
            do {
                val params = JSONObject()
                if (!cursor.isNullOrBlank()) params.put("cursor", cursor)
                val result = post("tools/list", params) ?: break
                val arr = result.optJSONArray("tools") ?: break
                for (i in 0 until arr.length()) {
                    val t = arr.optJSONObject(i) ?: continue
                    val name = t.optString("name")
                    if (name.isBlank() || !seen.add(name)) continue
                    out.add(
                        McpToolInfo(
                            name = name,
                            description = t.optString("description"),
                            inputSchema = t.optJSONObject("inputSchema")?.toString().orEmpty(),
                        ),
                    )
                }
                cursor = result.optString("nextCursor").takeIf { it.isNotBlank() }
                pages++
            } while (!cursor.isNullOrBlank() && pages < 20)
            return out
        }

        suspend fun callTool(toolName: String, arguments: JSONObject): McpCallOutcome {
            val params = JSONObject().apply {
                put("name", toolName)
                put("arguments", arguments)
            }
            val result = post("tools/call", params) ?: throw IOException("tools/call 无返回")
            val isError = result.optBoolean("isError", false)
            val text = flattenContent(result.optJSONArray("content"))
            return McpCallOutcome(text, isError)
        }

        private fun flattenContent(content: JSONArray?): String {
            if (content == null) return ""
            val sb = StringBuilder()
            for (i in 0 until content.length()) {
                val block = content.optJSONObject(i) ?: continue
                when (block.optString("type")) {
                    "text" -> sb.append(block.optString("text"))
                    "image" -> sb.append("[image content]")
                    "resource" -> sb.append("[resource content]")
                    else -> sb.append(block.optString("text"))
                }
                sb.append('\n')
            }
            return sb.toString().trimEnd()
        }

        private fun buildRequest(body: String): Request {
            val builder = Request.Builder()
                .url(server.url.trim())
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
            sessionId?.takeIf { it.isNotBlank() }?.let { builder.header("Mcp-Session-Id", it) }
            extraHeaders.forEach { (k, v) -> builder.header(k, v) }
            return builder.post(body.toRequestBody(JSON_MEDIA)).build()
        }

        private suspend fun post(method: String, params: JSONObject?, notification: Boolean = false): JSONObject? {
            val payload = JSONObject().apply {
                put("jsonrpc", "2.0")
                if (!notification) put("id", ids.incrementAndGet())
                put("method", method)
                if (params != null) put("params", params)
            }
            val reqCall = client.newCall(buildRequest(payload.toString()))
            // v0.1.60（安全审计问题 14）：协程取消（停止生成）时同步取消底层 HTTP 请求
            val handle = currentCoroutineContext()[Job]?.invokeOnCompletion { reqCall.cancel() }
            try {
                reqCall.execute().use { resp ->
                resp.header("Mcp-Session-Id")?.takeIf { it.isNotBlank() }?.let { sessionId = it }
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    if (resp.code == 401) throw IOException("HTTP 401：服务器需要鉴权，请在「设置 → MCP 服务」填写访问令牌（Token），或在请求头配置 Authorization: Bearer <token>")
                    val brief = rawBody.replace("\n", " ").take(160)
                    throw IOException("HTTP ${resp.code}${if (brief.isNotBlank()) "：$brief" else ""}")
                }
                if (notification) return null
                val contentType = resp.header("Content-Type").orEmpty()
                val responseText = if (contentType.contains("text/event-stream", ignoreCase = true)) {
                    extractSseJson(rawBody) ?: throw IOException("SSE 响应中未找到 $method 数据")
                } else {
                    rawBody.ifBlank { throw IOException("$method 响应为空") }
                }
                val obj = runCatching { JSONObject(responseText) }.getOrElse {
                    throw IOException("$method 响应解析失败")
                }
                obj.optJSONObject("error")?.let { err ->
                    throw IOException("$method 返回错误 [${err.optInt("code")}] ${err.optString("message")}")
                }
                return obj.optJSONObject("result") ?: JSONObject()
                }
            } finally {
                handle?.dispose()
            }
        }

        /** 从 SSE 文本中取第一条含 result/error 的 data 事件 JSON 文本。 */
        private fun extractSseJson(raw: String): String? {
            val data = StringBuilder()
            val blocks = mutableListOf<String>()
            raw.lineSequence().forEach { line ->
                when {
                    line.startsWith("data:") -> {
                        if (data.isNotEmpty()) data.append('\n')
                        data.append(line.removePrefix("data:").trim())
                    }
                    line.isBlank() && data.isNotEmpty() -> {
                        blocks.add(data.toString())
                        data.clear()
                    }
                }
            }
            if (data.isNotEmpty()) blocks.add(data.toString())
            return blocks.firstOrNull { block ->
                val obj = runCatching { JSONObject(block) }.getOrNull()
                obj != null && (obj.has("result") || obj.has("error"))
            } ?: blocks.firstOrNull()
        }
    }
}

/** v0.6.6：MCP 请求头 / 令牌与 https→http 降级策略（纯函数，便于单测）。 */
object McpConnectionPolicy {

    /** 解析 "Key: Value" 多行请求头。 */
    fun parseHeaders(text: String): List<Pair<String, String>> =
        text.lines().mapNotNull { line ->
            val idx = line.indexOf(':')
            if (idx <= 0) null else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
        }.filter { it.first.isNotBlank() }

    /**
     * 合并自定义请求头与访问令牌：headers 已显式包含 Authorization（忽略大小写）时以 headers 为准；
     * 否则 token 非空则追加 `Authorization: Bearer <token>`。
     */
    fun effectiveHeaders(headers: String, token: String): List<Pair<String, String>> {
        val list = parseHeaders(headers).toMutableList()
        val tk = token.trim()
        if (tk.isNotEmpty() && list.none { it.first.equals("Authorization", ignoreCase = true) }) {
            list += "Authorization" to "Bearer $tk"
        }
        return list
    }

    /** 是否像 TLS 协议错配（把纯 HTTP 服务当 https 访问时的握手错误）。 */
    fun isTlsMismatch(e: Throwable): Boolean = isTlsMismatchMessage(e.message)

    fun isTlsMismatchMessage(msg: String?): Boolean {
        val m = msg.orEmpty().lowercase()
        return m.contains("unable to parse tls packet header") ||
            m.contains("sslhandshake") || m.contains("handshake failed") ||
            m.contains("wrong version number") || m.contains("plaintext connection") ||
            m.contains("ssl") || m.contains("tls")
    }

    fun isPrivateHost(host: String): Boolean {
        val h = host.trim().lowercase().trim('[', ']')
        if (h.isEmpty()) return false
        if (h == "localhost" || h == "::1" || h == "10.0.2.2" || h.endsWith(".local")) return true
        if (h.startsWith("127.")) return true
        if (h.startsWith("10.") || h.startsWith("192.168.")) return true
        if (h.startsWith("172.")) {
            val second = h.split('.').getOrNull(1)?.toIntOrNull() ?: return false
            return second in 16..31
        }
        return false
    }

    /** 仅私网/回环/局域网地址允许把 https 降级为 http 重试；其它返回 null。 */
    fun downgradeToHttp(url: String): String? {
        val u = url.trim()
        if (!u.startsWith("https://", ignoreCase = true)) return null
        val rest = u.substring("https://".length)
        val hostPort = rest.substringBefore('/').substringBefore('?').substringBefore('#')
        val host = if (hostPort.startsWith("[")) hostPort.substringBefore(']') + "]" else hostPort.substringBefore(':')
        if (!isPrivateHost(host)) return null
        return "http://" + rest
    }
}

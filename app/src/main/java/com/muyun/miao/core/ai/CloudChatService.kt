// SPDX-License-Identifier: GPL-3.0
// Source: Aiqyll / AiCode V2.22 (https://github.com/jieapi/aicode, GPL-3.0)
//    参考 feature/agent/domain/provider 的流式交互与 feature/settings 的模型清单拉取
// Modified by MuyunMiaoAI 2026-12-15（全新重写工程）: 面向 MVP 精简实现（无重试阶梯/多 Key/工具调用），独立编写。
package com.muyun.miao.core.ai

import com.muyun.miao.core.model.AiConfig
import com.muyun.miao.core.model.Balance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.json.JSONArray
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 云端对话服务（全新实现，接口契约参考 Aiqyll 的多供应商设计）。
 *  - stream：按协议发起 SSE 请求并逐片发出 ChatChunk；
 *  - fetchModels：按协议拉取可用模型清单。
 */
object CloudChatService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    /** 鉴权/计费/限流类状态码：多 Key 模式下命中后自动切换下一个 Key 重发。 */
    private val KEY_SWITCH_CODES = setOf(401, 402, 403, 429)

    /** 按供应商的代理设置构建客户端（空则复用默认客户端）。 */
    private fun clientFor(config: AiConfig): OkHttpClient {
        val raw = config.proxy.trim()
        if (raw.isEmpty()) return client
        val cleaned = raw.substringAfter("://").trim().trimEnd('/')
        val host = cleaned.substringBefore(":").trim()
        val port = cleaned.substringAfter(":", "8080").substringBefore("/").toIntOrNull() ?: 8080
        if (host.isEmpty()) return client
        return runCatching {
            val proxy = java.net.Proxy(
                java.net.Proxy.Type.HTTP,
                java.net.InetSocketAddress(host, port),
            )
            client.newBuilder().proxy(proxy).build()
        }.getOrDefault(client)
    }

    /** 流式对话。取消收集协程会同时取消底层 HTTP 请求。 */
    fun stream(config: AiConfig, system: String, turns: List<ChatTurn>): Flow<ChatChunk> = flow {
        val codec = Codecs.forProvider(config.provider)
        val candidates = config.keyCandidates.ifEmpty { listOf(config.apiKey) }
        val http = clientFor(config)
        for ((index, key) in candidates.withIndex()) {
            val attemptConfig = config.copy(apiKey = key, fallbackKeys = emptyList())
            val call = try {
                http.newCall(codec.chatRequest(attemptConfig, system, turns))
            } catch (e: Exception) {
                emit(ChatChunk.Failure("请求构造失败：${e.message ?: "请检查 API 地址与模型"}"))
                return@flow
            }
            val handle = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
            var retryNext = false
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val raw = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                        // 多 Key 模式：鉴权/限流失败时静默切换下一个 Key 重发
                        if (resp.code in KEY_SWITCH_CODES && index < candidates.lastIndex) {
                            retryNext = true
                            return@use
                        }
                        emit(ChatChunk.Failure(describeHttpError(resp.code, raw)))
                        return@use
                    }
                    val source = resp.body?.source()
                    if (source == null) {
                        emit(ChatChunk.Failure("服务商返回空响应"))
                        return@use
                    }
                    var produced = false
                    var doneReason: String? = null
                    var sawDone = false
                    var failureMessage: String? = null
                    while (!source.exhausted()) {
                        currentCoroutineContext().ensureActive()
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val payload = line.removePrefix("data:").trim()
                        if (payload.isEmpty()) continue
                        if (codec.isEndFrame(payload)) {
                            sawDone = true
                            break
                        }
                        for (chunk in codec.decodeFrame(payload)) {
                            when (chunk) {
                                is ChatChunk.Delta -> {
                                    produced = true
                                    emit(chunk)
                                }
                                is ChatChunk.Reasoning -> emit(chunk)
                                is ChatChunk.Usage -> emit(chunk)
                                is ChatChunk.Done -> if (chunk.reason.isNotBlank()) doneReason = chunk.reason
                                is ChatChunk.Failure -> {
                                    failureMessage = chunk.message
                                    break
                                }
                            }
                        }
                        if (failureMessage != null) break
                    }
                    // v0.1.38：读到流结束/EOF 再统一结算结束帧，避免 finish_reason=length 提前中断丢失其后的 usage 与尾包
                    val fail = failureMessage
                    when {
                        fail != null -> emit(ChatChunk.Failure(fail))
                        doneReason != null -> emit(ChatChunk.Done(doneReason!!))
                        sawDone -> emit(ChatChunk.Done("stop"))
                        produced -> emit(ChatChunk.Done("stop"))
                        else -> emit(ChatChunk.Failure("服务商没有返回内容"))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emit(ChatChunk.Failure(describeIoError(e)))
                return@flow
            } finally {
                handle?.dispose()
            }
            if (retryNext) continue
            return@flow
        }
    }.flowOn(Dispatchers.IO)

    /** 拉取模型清单（按协议分派地址与解析规则）。 */
    suspend fun fetchModels(config: AiConfig): Result<List<String>> =
        fetchModelInfos(config).map { infos -> infos.map { it.id } }

    /** 拉取模型清单及其附带规格（上下文/输出/识图/思考等字段存在时解析）。 */
    suspend fun fetchModelInfos(config: AiConfig): Result<List<RemoteModelInfo>> = withContextIo {
        try {
            Result.success(doFetchModels(config))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IOException(e.message ?: "获取模型列表失败"))
        }
    }

    private suspend fun <T> withContextIo(block: suspend () -> T): T =
        kotlinx.coroutines.withContext(Dispatchers.IO) { block() }

    /**
     * 查询云端账户余额。不同服务商公开接口不同：
     *  - DeepSeek: GET /user/balance（balance_infos[0].total_balance）
     *  - Moonshot: GET /v1/users/me/balance（data.available_balance）
     *  - SiliconFlow: GET /v1/user/info（data.balance）
     *  - OpenRouter: GET /api/v1/credits（total_credits - total_usage）
     * 其余服务商暂无公开余额接口，返回失败由界面显示占位。
     */
    suspend fun fetchBalance(config: AiConfig): Result<Balance> = withContextIo {
        try {
            Result.success(doFetchBalance(config))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IOException(e.message ?: "余额查询失败"))
        }
    }

    private data class BalanceTarget(val url: String, val kind: String)

    private fun doFetchBalance(config: AiConfig): Balance {
        val rawBase = config.baseUrl.trim().trimEnd('/')
        val key = config.apiKey.trim()
        if (rawBase.isEmpty() || key.isEmpty()) throw IOException("请先保存 API 地址与 Key")
        val host = rawBase.lowercase(Locale.ROOT)
        val origin = when {
            rawBase.endsWith("/v1") -> rawBase.dropLast(3)
            else -> rawBase
        }
        val target = when {
            host.contains("deepseek") -> BalanceTarget("$origin/user/balance", "deepseek")
            host.contains("moonshot") -> BalanceTarget("$origin/v1/users/me/balance", "generic")
            host.contains("siliconflow") -> BalanceTarget("$origin/v1/user/info", "generic")
            host.contains("openrouter") -> BalanceTarget("$origin/api/v1/credits", "openrouter")
            else -> throw IOException("该服务商暂不支持余额查询")
        }
        val req = Request.Builder()
            .url(target.url)
            .header("Authorization", "Bearer $key")
            .header("Accept", "application/json")
            .get()
            .build()
        clientFor(config).newCall(req.newBuilder().withCustomHeaders(config).build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                if (resp.code == 404) throw IOException("该服务商不支持余额查询")
                throw IOException(describeHttpError(resp.code, body))
            }
            val root = runCatching { JSONObject(body) }.getOrNull()
                ?: throw IOException("余额接口返回无法解析")
            return when (target.kind) {
                "deepseek" -> {
                    val infos = root.optJSONArray("balance_infos")
                    val first = infos?.optJSONObject(0) ?: root
                    val amount = first.optString("total_balance").toDoubleOrNull()
                        ?: throw IOException("余额字段缺失")
                    Balance(amount, first.optString("currency", "CNY").ifBlank { "CNY" })
                }
                "openrouter" -> {
                    val data = root.optJSONObject("data") ?: root
                    val total = data.optDouble("total_credits", 0.0)
                    val used = data.optDouble("total_usage", 0.0)
                    Balance(total - used, "USD")
                }
                else -> {
                    val data = root.optJSONObject("data") ?: root
                    val amount = data.optString("available_balance").toDoubleOrNull()
                        ?: data.optString("balance").toDoubleOrNull()
                        ?: data.optString("chargeBalance").toDoubleOrNull()
                        ?: findBalance(root)
                        ?: throw IOException("余额字段缺失")
                    Balance(amount, data.optString("currency", "CNY").ifBlank { "CNY" })
                }
            }
        }
    }

    /** 在任意响应结构里按常见字段名递归找余额。 */
    private fun findBalance(node: JSONObject?): Double? {
        if (node == null) return null
        val keys = listOf("total_balance", "available_balance", "balance", "remaining", "totalBalance", "availableBalance")
        keys.forEach { k ->
            val v = node.optString(k)
            v.toDoubleOrNull()?.let { return it }
        }
        val it = node.keys()
        while (it.hasNext()) {
            val k = it.next()
            val v = node.opt(k)
            when (v) {
                is JSONObject -> findBalance(v)?.let { return it }
                is JSONArray -> {
                    for (i in 0 until v.length()) {
                        findBalance(v.optJSONObject(i))?.let { return it }
                    }
                }
            }
        }
        return null
    }

    private fun doFetchModels(config: AiConfig): List<RemoteModelInfo> {
        val base = config.baseUrl.trim().trimEnd('/')
        if (base.isEmpty()) throw IOException("请先填写 Base URL")
        if (config.apiKey.trim().isEmpty()) throw IOException("请先填写 API Key")
        val http = clientFor(config)
        val urls = when (config.provider) {
            CloudProvider.OPENAI, CloudProvider.ANTHROPIC -> buildList {
                if (base.endsWith("/v1")) add("$base/models") else add("$base/v1/models")
                if (!base.endsWith("/v1")) add("$base/models")
            }
            CloudProvider.GEMINI -> listOf("$base/models")
        }
        var lastError: Exception? = null
        for ((index, url) in urls.withIndex()) {
            val req: Request = Codecs.forProvider(config.provider).modelsRequest(url, config.apiKey)
                .newBuilder()
                .withCustomHeaders(config)
                .build()
            try {
                http.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val err = IOException(errorText(resp.code))
                        lastError = err
                        if (resp.code == 404 && index < urls.lastIndex) return@use
                        throw err
                    }
                    val infos = parseModelInfos(body, config.provider).sortedBy { it.id }
                    if (infos.isEmpty()) throw IOException("该服务商没有返回模型")
                    return infos
                }
            } catch (e: IOException) {
                lastError = e
                if (index < urls.lastIndex && e.message?.contains("404") == true) continue
                throw e
            }
        }
        throw lastError ?: IOException("获取模型列表失败")
    }

    private fun parseIntField(obj: JSONObject?, keys: List<String>): Int? {
        if (obj == null) return null
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val n = when (val v = obj.opt(key)) {
                is Number -> v.toInt()
                is String -> v.trim().toIntOrNull()
                else -> null
            }
            if (n != null && n > 0) return n
        }
        return null
    }

    /** 解析 /models 返回：兼容 data[]（OpenAI/Anthropic 兼容）与 models[]（Gemini）；附带字段存在时识别规格。 */
    private fun parseModelInfos(body: String, provider: CloudProvider): List<RemoteModelInfo> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("data") ?: root.optJSONArray("models") ?: return emptyList()
        val out = mutableListOf<RemoteModelInfo>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val rawId = when (provider) {
                CloudProvider.GEMINI -> item.optString("name").removePrefix("models/")
                else -> item.optString("id").ifBlank { item.optString("name") }
            }.trim()
            if (rawId.isBlank()) continue
            out.add(RemoteModelInfo(rawId, parseRemoteSpec(item, rawId, provider)))
        }
        return out.distinctBy { it.id }
    }

    private fun parseRemoteSpec(item: JSONObject, modelId: String, provider: CloudProvider): ModelSpec? = runCatching {
        val nested = listOfNotNull(
            item.optJSONObject("top_provider"),
            item.optJSONObject("limits"),
            item.optJSONObject("limit"),
            item.optJSONObject("meta"),
            item.optJSONObject("info"),
            item.optJSONObject("capabilities"),
            item.optJSONObject("architecture"),
        )
        fun pick(vararg keys: String): Int? {
            val list = keys.toList()
            return parseIntField(item, list) ?: nested.firstNotNullOfOrNull { parseIntField(it, list) }
        }
        val ctx = pick(
            "context_length", "max_context_length", "context_window", "max_input_tokens", "input_token_limit",
            "context_tokens", "contextTokens", "inputTokenLimit",
        )
        val out = pick(
            "max_output_tokens", "max_completion_tokens", "output_token_limit", "max_output_length",
            "maxOutputTokens", "outputTokenLimit",
        )
        val image = item.optBoolean("supports_image", false) || item.optBoolean("vision", false) ||
            item.optBoolean("supports_vision", false) ||
            item.optJSONObject("capabilities")?.optBoolean("vision", false) == true ||
            runCatching {
                val modalities = item.optJSONObject("architecture")?.optJSONArray("input_modalities")
                    ?: item.optJSONArray("input_modalities")
                modalities != null && (0 until modalities.length()).any { modalities.optString(it).equals("image", true) }
            }.getOrDefault(false)
        val params = item.optJSONArray("supported_parameters")
        val thinking = item.optBoolean("supports_reasoning", false) || item.optBoolean("reasoning", false) ||
            item.optBoolean("thinking", false) ||
            item.optJSONObject("capabilities")?.optBoolean("reasoning", false) == true ||
            (params != null && (0 until params.length()).any { params.optString(it).contains("reasoning", ignoreCase = true) })
        val context = ctx ?: if (out != null || image || thinking) ModelCatalog.FALLBACK_CONTEXT else return null
        val output = out ?: ModelCatalog.detect(modelId, provider).maxOutputTokens
        if (output <= 0 && ctx == null) return null
        ModelSpec(
            contextTokens = context,
            maxOutputTokens = output.coerceAtMost(context),
            supportsImage = image,
            supportsThinking = thinking,
            thinkingLevels = if (thinking) listOf("low", "medium", "high") else emptyList(),
            source = "接口识别",
        )
    }.getOrNull()

    private fun errorText(code: Int): String = when (code) {
        401, 403 -> "API Key 无效或无权限（HTTP $code）"
        404 -> "接口地址不存在（HTTP 404），请检查基础地址"
        429 -> "请求过于频繁，请稍后再试"
        in 500..599 -> "服务端错误，请稍后再试（HTTP $code）"
        else -> "请求失败（HTTP $code）"
    }

    private fun describeHttpError(code: Int, raw: String): String {
        val hint = when (code) {
            401, 403 -> "认证失败，请检查 API Key"
            404 -> "接口不存在，请检查 API 地址与所选协议是否匹配"
            429 -> "请求过于频繁，请稍后再试"
            in 500..599 -> "服务端错误，请稍后再试"
            else -> "请求失败（HTTP $code）"
        }
        val brief = raw.take(120).replace(Regex("\\s+"), " ").trim()
        return if (brief.isEmpty()) hint else "$hint · $brief"
    }

    private fun describeIoError(e: Exception): String = when (e) {
        is SocketTimeoutException -> "请求超时，请检查网络或稍后重试"
        is UnknownHostException -> "网络不可用或域名无法解析"
        is ConnectException -> "无法连接服务器"
        is IOException -> "网络异常：${e.message ?: "连接中断"}"
        else -> "请求异常：${e.message ?: "未知错误"}"
    }
}

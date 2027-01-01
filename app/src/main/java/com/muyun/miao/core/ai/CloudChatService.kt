// SPDX-License-Identifier: GPL-3.0
// Source: Aiqyll / AiCode V2.22 (https://github.com/jieapi/aicode, GPL-3.0)
//    参考 feature/agent/domain/provider 的流式交互与 feature/settings 的模型清单拉取
// Modified by MuyunMiaoAI 2026-12-15（全新重写工程）: 面向 MVP 精简实现（无重试阶梯/多 Key/工具调用），独立编写。
package com.muyun.miao.core.ai

import com.muyun.miao.core.model.CloudProvider

import com.muyun.miao.core.ai.exec.TransientStatus
import com.muyun.miao.core.model.AiConfig
import com.muyun.miao.core.model.Balance
import com.muyun.miao.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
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
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * 云端对话服务（全新实现，接口契约参考 Aiqyll 的多供应商设计）。
 *  - stream：按协议发起 SSE 请求并逐片发出 ChatChunk；
 *  - fetchModels：按协议拉取可用模型清单。
 */
object CloudChatService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        // v0.1.79（体检测试报告 B6）：长思考模型/高负载下首字可能超过 90 秒，放宽读超时与空闲判定，避免无谓重发整轮
        .readTimeout(600, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    /** v0.4.0：应用层流式空闲超时放宽到 600 秒（长思考/后台/锁屏/工具等待不误判；仍保留兜底防永久卡死）。 */
    private const val STREAM_IDLE_TIMEOUT_NANOS = 600_000_000_000L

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

    /**
     * v0.3.02（15 §3.5 / 13 EX-05）：流式对话外层包装 ——
     * - 多 Key 失败切换时上报 `TransientStatus.KeySwitched`（不暴露密钥，仅 Key #N）；
     * - 尚未产出任何正文/思考/工具调用即失败（429/5xx/超时/网络中断/空响应）时，按 0.5s→1s 退避重试最多 2 次，
     *   并上报 `TransientStatus.Retrying(attempt, max, reason)`；重试耗尽才把最后一次错误交给上层。
     * 取消收集协程会同时取消底层请求与退避等待。
     */
    fun stream(
        config: AiConfig,
        system: String,
        turns: List<ChatTurn>,
        tools: List<ToolDefinition> = emptyList(),
        onTransient: ((TransientStatus) -> Unit)? = null,
    ): Flow<ChatChunk> = flow {
        var preAttempts = 0
        var resumes = 0
        val emittedText = StringBuilder()
        var emittedAny = false

        while (true) {
            var retryReason: String? = null
            var roundText = StringBuilder()
            var lastRoundEmitted = 0
            var prefixResolved = emittedText.isEmpty()
            val prevEmitted = emittedText.toString()
            val resumeMode = prevEmitted.isNotEmpty()
            val callTurns = if (resumeMode) {
                turns + ChatTurn("assistant", prevEmitted) +
                    ChatTurn("user", "网络中断，请从中断处继续输出，不要重复已经输出的内容。")
            } else turns

            fun filterDelta(incoming: String): String {
                if (!resumeMode || incoming.isEmpty()) return incoming
                roundText.append(incoming)
                val buf = roundText.toString()
                if (!prefixResolved) {
                    if (prevEmitted.startsWith(buf)) {
                        // 仍在重复已输出前缀，暂不外发
                        return ""
                    }
                    prefixResolved = true
                    if (buf.startsWith(prevEmitted)) {
                        val out = buf.substring(prevEmitted.length)
                        lastRoundEmitted = buf.length
                        return out
                    }
                    // 模型直接从断点继续（不是从头重发）
                    lastRoundEmitted = buf.length
                    return buf
                }
                val out = buf.substring(lastRoundEmitted.coerceAtMost(buf.length))
                lastRoundEmitted = buf.length
                return out
            }

            streamOnce(
                config = config, system = system, turns = callTurns, tools = tools,
                onKeySwitch = { from, to -> onTransient?.invoke(TransientStatus.KeySwitched(from, to)) },
            ).collect { chunk ->
                when (chunk) {
                    is ChatChunk.Failure -> {
                        val retryable = StreamRecovery.isRetryable(chunk.message)
                        val canRetry = if (emittedAny) resumes < StreamRecovery.MAX_MID_STREAM_RESUMES
                        else preAttempts < StreamRecovery.MAX_PRE_CONTENT_RETRIES
                        if (retryable && canRetry) {
                            retryReason = chunk.message
                        } else {
                            emit(chunk)
                        }
                    }
                    is ChatChunk.Delta -> {
                        val text = filterDelta(chunk.text)
                        if (text.isNotEmpty()) {
                            emittedText.append(text)
                            emittedAny = true
                            emit(ChatChunk.Delta(text))
                        }
                    }
                    else -> {
                        if (chunk is ChatChunk.Reasoning || chunk is ChatChunk.ToolCall) emittedAny = true
                        emit(chunk)
                    }
                }
            }
            val reason = retryReason ?: break
            if (emittedAny) resumes += 1 else preAttempts += 1
            val attempt = preAttempts + resumes
            val maxAttempts = if (emittedAny) StreamRecovery.MAX_MID_STREAM_RESUMES else StreamRecovery.MAX_PRE_CONTENT_RETRIES
            val offline = runCatching { !com.muyun.miao.core.net.NetworkStatus.isOnline() }.getOrDefault(false)
            val reasonText = if (offline) "网络中断，重连中" else StreamRecovery.summarize(reason)
            onTransient?.invoke(TransientStatus.Retrying(attempt.coerceAtMost(maxAttempts), maxAttempts, reasonText))
            // v0.4.0：断网/切网时等待网络恢复，再指数退避 + 抖动重试/续传
            runCatching { com.muyun.miao.core.net.NetworkStatus.awaitOnline(20_000L) }
            // v0.4.1：退避等待期间监听「立即重试」信号，点击后不必等满退避时间
            val waitMs = StreamRecovery.backoffMs(attempt) + Random.nextLong(0L, 260L)
            runCatching {
                kotlinx.coroutines.withTimeoutOrNull(waitMs) {
                    StreamRetrySignal.events.first()
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun isRetryableFailure(message: String): Boolean {
        if (message.contains("不被服务商支持")) return false
        val keys = listOf(
            "请求过于频繁", "429", "服务端错误", "5xx", "请求超时", "超时", "网络不可用",
            "无法连接服务器", "网络异常", "流式传输中断", "返回空响应", "没有返回内容", "超过 180 秒",
        )
        return keys.any { message.contains(it) }
    }

    private fun summarizeRetryReason(message: String): String = when {
        message.contains("请求过于频繁") || message.contains("429") -> "429 请求过多"
        message.contains("服务端错误") || message.contains("5xx") -> "5xx 服务端错误"
        message.contains("超时") -> "请求超时"
        message.contains("流式传输中断") || message.contains("连接") -> "连接中断"
        message.contains("网络") -> "网络异常"
        message.contains("空响应") || message.contains("没有返回内容") -> "服务商返回空响应"
        else -> message.replace(Regex("\\s+"), " ").take(36)
    }

    /** 单次流式请求（多 Key 顺序切换在内层完成）；对外统一经 [stream] 包装重试与瞬时事件。 */
    private fun streamOnce(
        config: AiConfig,
        system: String,
        turns: List<ChatTurn>,
        tools: List<ToolDefinition> = emptyList(),
        onKeySwitch: ((String, String) -> Unit)? = null,
    ): Flow<ChatChunk> = flow {
        val codec = Codecs.forProvider(config.provider)
        val candidates = config.keyCandidates.ifEmpty { listOf(config.apiKey) }
        val http = clientFor(config)
        for ((index, key) in candidates.withIndex()) {
            val attemptConfig = config.copy(apiKey = key, fallbackKeys = emptyList())
            val call = try {
                http.newCall(codec.chatRequest(attemptConfig, system, turns, tools))
            } catch (e: Exception) {
                emit(ChatChunk.Failure("请求构造失败：${e.message ?: "请检查 API 地址与模型"}"))
                return@flow
            }
            val handle = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
            var retryNext = false
            var idleTimedOut = false
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val raw = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                        // 多 Key 模式：鉴权/限流失败时静默切换下一个 Key 重发
                        if (resp.code in KEY_SWITCH_CODES && index < candidates.lastIndex) {
                            onKeySwitch?.invoke("Key #${index + 1}", "Key #${index + 2}")
                            retryNext = true
                            return@use
                        }
                        emit(ChatChunk.Failure(describeHttpError(resp.code, raw, config.model)))
                        return@use
                    }
                    val source = resp.body?.source()
                    if (source == null) {
                        emit(ChatChunk.Failure("服务商返回空响应"))
                        return@use
                    }
                    var produced = false
                    var producedReasoning = false
                    var doneReason: String? = null
                    var sawDone = false
                    var failureMessage: String? = null
                    val streamState = StreamState()
                    val lastActivityAt = AtomicLong(System.nanoTime())
                    // v0.1.60（安全审计问题 8）：独立看门狗主动定时检查并取消连接；
                    // 即使服务端只发心跳/注释不阻塞读取，超过 90 秒无正文/思考增量也会准时中断（不再等到 120 秒读超时）
                    coroutineScope {
                        val watchdog = launch(Dispatchers.IO) {
                            while (isActive) {
                                delay(2_000L)
                                if (System.nanoTime() - lastActivityAt.get() > STREAM_IDLE_TIMEOUT_NANOS) {
                                    idleTimedOut = true
                                    runCatching { call.cancel() }
                                    break
                                }
                            }
                        }
                        try {
                            while (!source.exhausted()) {
                                currentCoroutineContext().ensureActive()
                                val line = source.readUtf8Line() ?: break
                                // 快速路径：有心跳但长时间没有正文/思考增量时直接中断
                                if (System.nanoTime() - lastActivityAt.get() > STREAM_IDLE_TIMEOUT_NANOS) {
                                    idleTimedOut = true
                                    break
                                }
                                if (!line.startsWith("data:")) continue
                                val payload = line.removePrefix("data:").trim()
                                if (payload.isEmpty()) continue
                                if (codec.isEndFrame(payload)) {
                                    sawDone = true
                                    // v0.2.03：流正常结束但缺少 finish 事件时，兜底把累积的原生工具调用发出去
                                    for (tail in codec.endChunks(streamState)) {
                                        if (tail is ChatChunk.ToolCall) {
                                            produced = true
                                            lastActivityAt.set(System.nanoTime())
                                            emit(tail)
                                        }
                                    }
                                    break
                                }
                                // 参考 Aiqyll / dsh-Go：单行 SSE 解析异常只跳过该行，不打断整条流
                                val frames = runCatching { codec.decodeFrame(payload, streamState) }.getOrDefault(emptyList())
                                for (chunk in frames) {
                                    when (chunk) {
                                        is ChatChunk.Delta -> {
                                            produced = true
                                            lastActivityAt.set(System.nanoTime())
                                            emit(chunk)
                                        }
                                        is ChatChunk.Reasoning -> {
                                            producedReasoning = true
                                            lastActivityAt.set(System.nanoTime())
                                            emit(chunk)
                                        }
                                        is ChatChunk.Usage -> emit(chunk)
                                        // v0.2.03：原生 function calling 工具调用分片
                                        is ChatChunk.ToolCall -> {
                                            produced = true
                                            lastActivityAt.set(System.nanoTime())
                                            emit(chunk)
                                        }
                                        // 保留异常结束原因（如 length），不被随后的 message_stop/stop 覆盖
                                        is ChatChunk.Done -> if (chunk.reason.isNotBlank() &&
                                            (chunk.reason != "stop" || doneReason == null)
                                        ) doneReason = chunk.reason
                                        is ChatChunk.Failure -> {
                                            failureMessage = chunk.message
                                            break
                                        }
                                    }
                                }
                                if (failureMessage != null) break
                            }
                        } finally {
                            watchdog.cancel()
                        }
                    }
                    if (idleTimedOut) {
                        emit(ChatChunk.Failure("服务商超过 600 秒未返回新内容（服务端可能长时间无响应或网络已断流），已中断本次生成，请重试"))
                        return@use
                    }
                    // 参考 Aiqyll / dsh-Go：流结束必须收到 [DONE] 或 finish_reason 才算完整；否则提示中断而非静默伪装完成
                    val fail = failureMessage
                    when {
                        fail != null -> emit(ChatChunk.Failure(fail))
                        !sawDone && doneReason == null ->
                            emit(ChatChunk.Failure("流式传输中断：未收到结束标记（疑似网络断开），请重试或点「重新对话」"))
                        doneReason != null -> emit(ChatChunk.Done(doneReason!!))
                        sawDone -> {
                            if (produced || producedReasoning) emit(ChatChunk.Done("stop"))
                            else emit(ChatChunk.Failure("服务商没有返回内容"))
                        }
                        else -> emit(ChatChunk.Failure("服务商没有返回内容"))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (idleTimedOut) {
                    emit(ChatChunk.Failure("服务商超过 600 秒未返回新内容（服务端可能长时间无响应或网络已断流），已中断本次生成，请重试"))
                } else {
                    emit(ChatChunk.Failure(describeIoError(e)))
                }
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
    suspend fun fetchModelInfos(config: AiConfig): Result<List<RemoteModelInfo>> =
        fetchModelInfosWithDebug(config).map { it.models }

    /** 拉取模型清单 + 调试信息（参考 Aiqyll FetchModelsResult）：多候选地址、重试、网络回退。 */
    suspend fun fetchModelInfosWithDebug(config: AiConfig): Result<ModelFetchOutcome> = withContextIo {
        try {
            Result.success(doFetchModelOutcome(config))
        } catch (e: ModelFetchException) {
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(ModelFetchException(e.message ?: "获取模型列表失败", ModelFetchDebug(errorDetail = e.message.orEmpty())))
        }
    }

    private suspend fun <T> withContextIo(block: suspend () -> T): T =
        kotlinx.coroutines.withContext(Dispatchers.IO) { block() }

    private fun redactHeaders(headers: Map<String, String>): Map<String, String> =
        headers.mapValues { (k, v) ->
            if (k.equals("Authorization", true) || k.equals("x-api-key", true) || k.equals("x-goog-api-key", true)) {
                if (v.length > 12) v.take(7) + "..." + v.takeLast(4) else "***"
            } else v
        }

    private suspend fun doFetchModelOutcome(config: AiConfig): ModelFetchOutcome {
        val startNs = System.nanoTime()
        val rawBase = config.baseUrl.trim()
        // fullUrl 保留用户完整地址，仅补协议；普通 Base URL 额外剥离误粘贴的 /chat/completions、/models 等后缀
        val base = if (config.fullUrl) ensureUrlScheme(rawBase) else normalizeBaseUrl(rawBase)
        if (base.isEmpty()) {
            throw ModelFetchException(
                "请先填写 Base URL（如 https://api.deepseek.com/v1）",
                ModelFetchDebug(errorDetail = "Base URL 为空"),
            )
        }
        if (config.apiKey.trim().isEmpty()) throw ModelFetchException("请先填写 API Key", ModelFetchDebug())
        val http = clientFor(config)
        // 参考 Aiqyll ModelApiService.fetchModels：完整 URL / 自定义请求头 / 多候选地址（404/405 自动切换下一路径）
        val urls = when (config.provider) {
            CloudProvider.OPENAI, CloudProvider.ANTHROPIC -> buildList {
                if (config.fullUrl) add(base)
                if (base.endsWith("/v1")) add("$base/models") else add("$base/v1/models")
                if (!base.endsWith("/v1")) add("$base/models")
            }.distinct()
            CloudProvider.GEMINI -> buildList {
                if (config.fullUrl) add(base)
                when {
                    base.endsWith("/models") -> add(base)
                    base.endsWith("/v1beta") || base.endsWith("/v1") -> add("$base/models")
                    else -> {
                        add("$base/v1beta/models")
                        add("$base/models")
                    }
                }
            }.distinct()
        }
        var lastDebug = ModelFetchDebug()
        var totalAttempts = 0
        for ((index, url) in urls.withIndex()) {
            // 同一地址对网络抖动/5xx/429 重试 1 次；4xx（除 404/405）直接报错避免无效重试
            val maxTry = 2
            for (tryNo in 1..maxTry) {
                totalAttempts++
                val req: Request = try {
                    Codecs.forProvider(config.provider).modelsRequest(url, config.apiKey)
                        .newBuilder()
                        .header("Accept", "application/json")
                        .header("User-Agent", "MuyunMiaoAI/${BuildConfig.VERSION_NAME}")
                        .withCustomHeaders(config)
                        .build()
                } catch (e: IllegalArgumentException) {
                    throw ModelFetchException(
                        "Base URL 格式不正确（$url）：请填写 https:// 开头的完整地址，如 https://api.deepseek.com/v1",
                        ModelFetchDebug(requestUrl = url, errorDetail = e.message.orEmpty(), attempts = totalAttempts),
                    )
                }
                val shownHeaders = redactHeaders(req.headers.toMultimap().mapValues { it.value.joinToString(", ") })
                var retrySame = false
                var nextUrl = false
                try {
                    val outcome = http.newCall(req).execute().use { resp ->
                        val body = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                        val latency = (System.nanoTime() - startNs) / 1_000_000
                        val debug = ModelFetchDebug(
                            latencyMs = latency,
                            requestUrl = url,
                            requestHeaders = shownHeaders,
                            responseCode = resp.code,
                            responsePreview = body.take(1200),
                            attempts = totalAttempts,
                            errorDetail = if (resp.isSuccessful) "" else body.take(600),
                        )
                        if (!resp.isSuccessful) {
                            val friendly = errorText(resp.code)
                            val brief = body.replace(Regex("\\s+"), " ").trim().take(160)
                            val message = if (brief.isBlank()) friendly else "$friendly · $brief"
                            lastDebug = debug
                            if (resp.code == 404 || resp.code == 405) {
                                if (index < urls.lastIndex) {
                                    nextUrl = true
                                    return@use null
                                }
                                throw ModelFetchException("$message（请求地址：$url）", debug)
                            }
                            if (resp.code == 429 || resp.code in 500..599) {
                                if (tryNo < maxTry) {
                                    retrySame = true
                                    return@use null
                                }
                                if (index < urls.lastIndex) {
                                    nextUrl = true
                                    return@use null
                                }
                            }
                            throw ModelFetchException("$message（请求地址：$url）", debug)
                        }
                        val infos = parseModelInfos(body, config.provider).sortedBy { it.id }
                        if (infos.isEmpty()) {
                            throw ModelFetchException(
                                "服务商返回${if (body.isBlank()) "空响应" else "无法解析的模型列表"}（请求地址：$url）",
                                debug.copy(errorDetail = "响应中没有 data[] / models[] 数组或缺少模型 id"),
                            )
                        }
                        ModelFetchOutcome(infos, debug)
                    }
                    if (outcome != null) return outcome
                    if (retrySame) {
                        kotlinx.coroutines.delay(450L * tryNo)
                        continue
                    }
                    if (nextUrl) break
                } catch (e: ModelFetchException) {
                    throw e
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    val latency = (System.nanoTime() - startNs) / 1_000_000
                    val debug = ModelFetchDebug(
                        latencyMs = latency,
                        requestUrl = url,
                        requestHeaders = shownHeaders,
                        responseCode = 0,
                        attempts = totalAttempts,
                        errorDetail = e.message.orEmpty(),
                    )
                    lastDebug = debug
                    if (tryNo < maxTry) {
                        kotlinx.coroutines.delay(450L * tryNo)
                        continue
                    }
                    if (index < urls.lastIndex) break
                    throw ModelFetchException(describeIoError(e) + "（请求地址：$url）", debug)
                }
            }
            // 当前候选地址失败但还有下一个候选：继续尝试下一个
            if (index < urls.lastIndex) continue
            val latency = (System.nanoTime() - startNs) / 1_000_000
            throw ModelFetchException(
                errorText(lastDebug.responseCode).let { if (lastDebug.responseCode == 0) "获取模型列表失败" else "$it（请求地址：${lastDebug.requestUrl}）" },
                lastDebug.copy(latencyMs = latency, attempts = totalAttempts),
            )
        }
        val latency = (System.nanoTime() - startNs) / 1_000_000
        throw ModelFetchException("获取模型列表失败", lastDebug.copy(latencyMs = latency, attempts = totalAttempts))
    }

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
                    // v0.3.12：多币种账户优先取 CNY 余额（旧实现直接取第一条，可能拿到 USD 导致余额显示不正确）
                    val list = infos?.let { arr -> (0 until arr.length()).mapNotNull { arr.optJSONObject(it) } }.orEmpty()
                    val first = list.firstOrNull { it.optString("currency").equals("CNY", ignoreCase = true) }
                        ?: list.firstOrNull()
                        ?: root
                    val amount = first.optString("total_balance").toDoubleOrNull()
                        ?: throw IOException("余额字段缺失")
                    val granted = first.optString("granted_balance").toDoubleOrNull()
                    val toppedUp = first.optString("topped_up_balance").toDoubleOrNull()
                    Balance(
                        amount = amount,
                        currency = first.optString("currency", "CNY").ifBlank { "CNY" },
                        granted = granted,
                        toppedUp = toppedUp,
                        available = first.optBoolean("is_available", true),
                    )
                }
                "openrouter" -> {
                    val data = root.optJSONObject("data") ?: root
                    val total = data.optDouble("total_credits", 0.0)
                    val used = data.optDouble("total_usage", 0.0)
                    Balance(total - used, "USD", totalSpent = used)
                }
                else -> {
                    val data = root.optJSONObject("data") ?: root
                    val amount = data.optString("available_balance").toDoubleOrNull()
                        ?: data.optString("balance").toDoubleOrNull()
                        ?: data.optString("chargeBalance").toDoubleOrNull()
                        ?: findBalance(root)
                        ?: throw IOException("余额字段缺失")
                    val officialSpent = listOf("total_usage", "total_spent", "used_balance", "usedBalance")
                        .firstOrNull { data.has(it) }
                        ?.let { data.optDouble(it) }
                        ?.takeIf { !it.isNaN() }
                    Balance(amount, data.optString("currency", "CNY").ifBlank { "CNY" }, totalSpent = officialSpent)
                }
            }
        }
    }

    /** 在任意响应结构里按常见字段名递归找余额（v0.1.60：限制递归深度，防止异常响应导致栈溢出）。 */
    private fun findBalance(node: JSONObject?, depth: Int = 0): Double? {
        if (node == null || depth > 6) return null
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
                is JSONObject -> findBalance(v, depth + 1)?.let { return it }
                is JSONArray -> {
                    for (i in 0 until v.length()) {
                        findBalance(v.optJSONObject(i), depth + 1)?.let { return it }
                    }
                }
            }
        }
        return null
    }

    /** 宽松解析数值字段：支持数字、数字字符串以及 384K / 1M 这类带单位写法。 */
    private fun parseTokenNumber(value: Any?): Int? = when (value) {
        is Number -> value.toLong().takeIf { it > 0 && it <= Int.MAX_VALUE }?.toInt()
        is String -> {
            val s = value.trim().uppercase().replace(",", "").replace(" ", "")
            val m = Regex("^(\\d+(?:\\.\\d+)?)([KM]?)$").find(s)
            if (m != null) {
                val num = m.groupValues[1].toDoubleOrNull()
                val mult = when (m.groupValues[2]) {
                    "K" -> 1024.0
                    "M" -> 1_048_576.0
                    else -> 1.0
                }
                num?.let { (it * mult).toLong().takeIf { v -> v > 0 && v <= Int.MAX_VALUE }?.toInt() }
            } else {
                s.toLongOrNull()?.takeIf { it > 0 && it <= Int.MAX_VALUE }?.toInt()
            }
        }
        else -> null
    }

    private fun parseIntField(obj: JSONObject?, keys: List<String>): Int? {
        if (obj == null) return null
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            parseTokenNumber(obj.opt(key))?.let { return it }
        }
        return null
    }

    /** 深度查找模型元数据字段（兼容厂商把 limits / max_output_tokens 放在多层嵌套里）。 */
    private fun findIntDeep(obj: JSONObject?, keys: List<String>, depth: Int = 0): Int? {
        if (obj == null || depth > 4) return null
        parseIntField(obj, keys)?.let { return it }
        val it = obj.keys()
        while (it.hasNext()) {
            val key = it.next()
            val value = obj.opt(key)
            if (value is JSONObject) {
                findIntDeep(value, keys, depth + 1)?.let { return it }
            }
        }
        return null
    }

    /** 解析 /models 返回：兼容 data[]（OpenAI/Anthropic 兼容）、models[]（Gemini）与根数组；附带字段存在时识别规格。 */
    private fun parseModelInfos(body: String, provider: CloudProvider): List<RemoteModelInfo> {
        val trimmed = body.trim()
        val arr = (if (trimmed.startsWith("[")) {
            runCatching { JSONArray(trimmed) }.getOrNull()
        } else {
            val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
            root.optJSONArray("data") ?: root.optJSONArray("models")
                ?: root.optJSONObject("data")?.optJSONArray("models")
                ?: root.optJSONArray("result")
        }) ?: return emptyList()
        val out = mutableListOf<RemoteModelInfo>()
        for (i in 0 until arr.length()) {
            val item = when (val raw = arr.opt(i)) {
                is JSONObject -> raw
                is String -> JSONObject().put("id", raw)
                else -> null
            } ?: continue
            val rawId = when (provider) {
                CloudProvider.GEMINI -> item.optString("name").removePrefix("models/")
                else -> item.optString("id").ifBlank { item.optString("name") }
            }
            val id = normalizeModelId(rawId)
            if (id.isBlank()) continue
            out.add(RemoteModelInfo(id, parseRemoteSpec(item, id, provider)))
        }
        return out.distinctBy { it.id }
    }

    private fun parseRemoteSpec(item: JSONObject, modelId: String, provider: CloudProvider): ModelSpec? = runCatching {
        val ctxKeys = listOf(
            "context_length", "max_context_length", "context_window", "max_input_tokens", "input_token_limit",
            "context_tokens", "contextTokens", "inputTokenLimit", "max_context_tokens", "contextSize",
        )
        val outKeys = listOf(
            "max_output_tokens", "max_completion_tokens", "output_token_limit", "max_output_length",
            "maxOutputTokens", "outputTokenLimit", "max_output", "output_tokens", "max_gen_tokens",
            "max_new_tokens", "generation_token_limit", "maxResponseTokens", "max_tokens",
        )
        // Aiqyll models.dev 风格：limit.context / limit.input / limit.output 独立三项
        val limitObj = item.optJSONObject("limit") ?: item.optJSONObject("limits")
        val ctx = parseIntField(limitObj, listOf("context", "context_length", "context_window"))
            ?: findIntDeep(item, ctxKeys)
        val inputT = parseIntField(limitObj, listOf("input", "input_tokens", "max_input_tokens"))
            ?: findIntDeep(item, listOf("max_input_tokens", "input_token_limit", "input_tokens"))
        val out = parseIntField(limitObj, listOf("output", "output_tokens", "max_output_tokens"))
            ?: findIntDeep(item, outKeys)
        val image = item.optBoolean("supports_image", false) || item.optBoolean("vision", false) ||
            item.optBoolean("supports_vision", false) ||
            item.optJSONObject("capabilities")?.optBoolean("vision", false) == true ||
            item.optBoolean("supports_vision_input", false) ||
            runCatching {
                val modalities = item.optJSONObject("architecture")?.optJSONArray("input_modalities")
                    ?: item.optJSONArray("input_modalities")
                modalities != null && (0 until modalities.length()).any { modalities.optString(it).equals("image", true) }
            }.getOrDefault(false)
        val params = item.optJSONArray("supported_parameters")
        val thinking = item.optBoolean("supports_reasoning", false) || item.optBoolean("reasoning", false) ||
            item.optBoolean("thinking", false) ||
            item.optJSONObject("capabilities")?.optBoolean("reasoning", false) == true ||
            item.optJSONObject("capabilities")?.optBoolean("thinking", false) == true ||
            (params != null && (0 until params.length()).any {
                val p = params.optString(it)
                p.contains("reasoning", ignoreCase = true) || p.contains("thinking", ignoreCase = true)
            })
        if (ctx == null && inputT == null && out == null && !image && !thinking) return null
        // 只返回接口真实给出的字段（缺失=0/null），由 ModelCatalog.mergeConfig 依次回退到模型元数据目录/内置识别，
        // 避免接口未返回上下文时把 auto 值固化进 remote 而覆盖后续 models.dev 元数据。
        val context = ctx ?: 0
        val output = if (context > 0 && out != null) out.coerceAtMost(context) else (out ?: 0)
        ModelSpec(
            contextTokens = context,
            maxOutputTokens = output,
            supportsImage = image,
            supportsThinking = thinking,
            thinkingLevels = if (thinking) listOf("low", "medium", "high") else emptyList(),
            source = "接口元数据",
            inputTokens = (inputT ?: 0).let { if (context > 0) it.coerceAtMost(context) else it },
        )
    }.getOrNull()

    private fun errorText(code: Int): String = when (code) {
        401, 403 -> "API Key 无效或无权限（HTTP $code）"
        404 -> "接口地址不存在（HTTP 404），请检查基础地址"
        429 -> "请求过于频繁，请稍后再试"
        in 500..599 -> "服务端错误，请稍后再试（HTTP $code）"
        else -> "请求失败（HTTP $code）"
    }

    private fun describeHttpError(code: Int, raw: String, model: String = ""): String {
        val apiMessage = runCatching {
            val obj = JSONObject(raw)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: obj.optString("detail").takeIf { it.isNotBlank() }
        }.getOrNull()
        // 模型名填错（如把显示名 "DeepSeek" 当模型 ID 传给 DeepSeek 官方接口）单独给出可操作的中文提示
        if (code == 400 && model.isNotBlank() && !apiMessage.isNullOrBlank() &&
            (apiMessage.contains("model", ignoreCase = true) || apiMessage.contains("模型"))
        ) {
            val supported = Regex(
                "model names? (?:are|is)\\s*[:：]?\\s*([A-Za-z0-9._/\\-]+(?:\\s*[,，]\\s*[A-Za-z0-9._/\\-]+)*)",
                RegexOption.IGNORE_CASE,
            ).find(apiMessage)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
            return buildString {
                append("模型「${model.trim()}」不被服务商支持")
                if (supported != null) append("（可用模型：$supported）")
                append("；请到「设置 → 模型与供应商」点「拉取模型」后重新选择模型")
            }
        }
        val hint = when (code) {
            400 -> "请求参数有误，请检查模型名与参数"
            401, 403 -> "认证失败，请检查 API Key"
            404 -> "接口不存在，请检查 API 地址与所选协议是否匹配"
            429 -> "请求过于频繁，请稍后再试"
            in 500..599 -> "服务端错误，请稍后再试"
            else -> "请求失败（HTTP $code）"
        }
        val brief = (apiMessage ?: raw.take(120)).replace(Regex("\\s+"), " ").trim()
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

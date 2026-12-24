// SPDX-License-Identifier: GPL-3.0
// Source: Aiqyll / AiCode V2.22 (https://github.com/jieapi/aicode, GPL-3.0)
//    参考 feature/agent/domain/provider/{OpenAIAdapter,AnthropicAdapter,GeminiAdapter}.kt
//    （请求路径、鉴权头、请求体字段与 SSE 事件结构）
// Modified by MuyunMiaoAI 2026-12-15（全新重写工程）: 不移植 Agent 工具循环 / 多 Key 轮换，
//    仅实现 MVP 所需的三协议「请求构造 + SSE 解析 + 模型清单解析」，独立编写。
package com.muyun.miao.core.ai

import com.muyun.miao.core.model.AiConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * 对话上下文里的一轮消息（role：user / assistant）。
 * images：随消息发送的图片，统一用 data URL（data:image/…;base64,…）；v0.1.61 图片多模态输入。
 */
data class ChatTurn(val role: String, val content: String, val images: List<String> = emptyList())

/** 把 data URL 拆成（MIME 类型，纯 base64 数据）；非标准写法回退 image/jpeg。 */
internal fun splitDataUrl(url: String): Pair<String, String> {
    val comma = url.indexOf(',')
    if (!url.startsWith("data:") || comma < 0) return "image/jpeg" to url
    val meta = url.substring(5, comma)
    val mime = meta.substringBefore(';').ifBlank { "image/jpeg" }
    return mime to url.substring(comma + 1)
}

/**
 * 单次流式请求的解码状态（v0.1.60，安全审计问题 5）：记录是否已收到过增量正文，避免结束事件重复整段输出。
 * v0.2.01：记录推理字段锁定与已累计推理文本，确保同一份思考不会因 reasoning/reasoning_content
 * 同时下发或整包重发而重复写入对话上下文（避免重复计费与上下文膨胀）。
 */
class StreamState(
    var sawTextDelta: Boolean = false,
    /** 本轮已锁定的推理字段/事件名：同一响应只采纳一种来源，杜绝 reasoning 与 reasoning_content 双写。 */
    var reasoningField: String? = null,
    private val reasoningSoFar: StringBuilder = StringBuilder(),
) {
    /** 去重接收一段推理文本：返回真正新增的片段（完全重复/已被前缀覆盖时返回空串）。 */
    fun acceptReasoning(text: String): String {
        if (text.isEmpty()) return ""
        val soFar = reasoningSoFar.toString()
        if (soFar.isEmpty()) {
            reasoningSoFar.append(text)
            return text
        }
        if (soFar == text || soFar.endsWith(text)) return ""
        if (text.startsWith(soFar)) {
            val delta = text.substring(soFar.length)
            reasoningSoFar.setLength(0)
            reasoningSoFar.append(text)
            return delta
        }
        reasoningSoFar.append(text)
        return text
    }
}

/** 流式对话回调分片。 */
sealed interface ChatChunk {
    data class Delta(val text: String) : ChatChunk
    data class Reasoning(val text: String) : ChatChunk
    data class Done(val reason: String) : ChatChunk
    data class Failure(val message: String) : ChatChunk
    /** 服务商返回的累计 token 用量（用于余额、费用估算、缓存命中率与思考 Token 占比监控）。 */
    data class Usage(
        val inputTokens: Int,
        val outputTokens: Int,
        val cachedTokens: Int = 0,
        /** 本次响应中计入输出成本的思考 Token（output_tokens_details.thinking_tokens 等字段）。 */
        val thinkingTokens: Int = 0,
    ) : ChatChunk
}

/** 协议编解码契约：三家各自实现请求构造、SSE 解析、模型清单解析。 */
internal interface ProtocolCodec {
    fun chatRequest(config: AiConfig, system: String, turns: List<ChatTurn>): Request
    fun modelsRequest(url: String, apiKey: String): Request
    fun isEndFrame(payload: String): Boolean = payload == "[DONE]"
    fun decodeFrame(payload: String, state: StreamState): List<ChatChunk>
    fun parseModelIds(body: String): List<String>
}

internal object Codecs {
    private val JSON_TYPE = "application/json".toMediaType()

    fun forProvider(provider: CloudProvider): ProtocolCodec = when (provider) {
        CloudProvider.OPENAI -> OpenAiCodec
        CloudProvider.ANTHROPIC -> AnthropicCodec
        CloudProvider.GEMINI -> GeminiCodec
    }

    // org.json 默认不转义非 ASCII（中文按 UTF-8 原文输出，等价 Python json ensure_ascii=False），
    // 避免 \uXXXX 转义导致中文 Token 膨胀。
    fun jsonBody(obj: JSONObject) = obj.toString().toRequestBody(JSON_TYPE)

    /** 把异常安全的 JSON 解析收拢到一处。 */
    fun parseObject(payload: String): JSONObject? =
        runCatching { JSONObject(payload) }.getOrNull()
}

/** 应用供应商自定义请求头：完全覆盖同名默认头，支持 {{API_KEY}} / {{SESSION_ID}} 占位符。 */
internal fun Request.Builder.withCustomHeaders(config: AiConfig): Request.Builder {
    if (config.customHeaders.isNotEmpty()) {
        config.customHeaders.forEach { (rawKey, rawValue) ->
            val key = rawKey.trim()
            if (key.isNotEmpty()) {
                val value = rawValue
                    .replace("{{API_KEY}}", config.apiKey.trim())
                    .replace("{{SESSION_ID}}", "muyun-miao")
                removeHeader(key)
                header(key, value)
            }
        }
    }
    return this
}

/**
 * 显式剔除历史轮次中的 thinking / reasoning 内容块（v0.2.01 成本控制）：
 * 历史思考链已完成使命，再作为下一轮输入会被重复计费并挤压上下文；
 * ChatTurn 本身不携带 reasoning 字段，这里兜底剥离模型误写进正文/中转拼接的思考标签块与空助手消息。
 */
private val THINK_BLOCK_REGEX = Regex(
    "<\\s*(think|thinking|reasoning)\\b[^>]*>[\\s\\S]*?<\\s*/\\s*\\1\\s*>",
    RegexOption.IGNORE_CASE,
)
private val OPEN_THINK_TAIL_REGEX = Regex(
    "^\\s*<\\s*(think|thinking|reasoning)\\b[^>]*>[\\s\\S]*$",
    RegexOption.IGNORE_CASE,
)

internal fun stripThinkingBlocks(text: String): String {
    if (text.isEmpty()) return text
    val lower = text.lowercase(Locale.ROOT)
    if (!lower.contains("<think") && !lower.contains("<reasoning")) return text
    val closed = THINK_BLOCK_REGEX.replace(text, "")
    val out = if (OPEN_THINK_TAIL_REGEX.matches(closed)) "" else closed
    return out.trim()
}

/** 请求前清洗历史：剔除思考块与空助手消息（连续同角色合并前调用）。 */
internal fun sanitizeTurnsForRequest(turns: List<ChatTurn>): List<ChatTurn> {
    if (turns.isEmpty()) return turns
    val out = ArrayList<ChatTurn>(turns.size)
    for (turn in turns) {
        if (turn.role == "assistant") {
            val cleaned = stripThinkingBlocks(turn.content)
            if (cleaned.isBlank()) continue
            out += ChatTurn("assistant", cleaned)
        } else {
            out += turn
        }
    }
    return out
}

/** 从正文里提取 think / thinking / reasoning 块（返回 推理文本 to 剩余正文；无块时返回 null）。 */
internal fun extractInlineThinking(text: String): Pair<String, String>? {
    if (text.isEmpty()) return null
    val lower = text.lowercase(Locale.ROOT)
    if (!lower.contains("<think") && !lower.contains("<reasoning")) return null
    val sb = StringBuilder()
    val rest = THINK_BLOCK_REGEX.replace(text) { m ->
        sb.append(m.value).append('\n')
        ""
    }
    var remain = rest
    val open = OPEN_THINK_TAIL_REGEX.find(remain)
    if (open != null) {
        sb.append(open.value)
        remain = remain.substring(0, open.range.first)
    }
    if (sb.isEmpty()) return null
    val thinking = sb.toString()
        .replace(Regex("</?\\s*(think|thinking|reasoning)\\b[^>]*>", RegexOption.IGNORE_CASE), "")
        .trim()
    return thinking to remain.trim()
}

/** 解析思考 Token：兼容 output_tokens_details.thinking_tokens / completion_tokens_details.reasoning_tokens 等字段。 */
internal fun parseThinkingTokens(usage: JSONObject?): Int {
    if (usage == null) return 0
    val details = listOfNotNull(usage.optJSONObject("output_tokens_details"), usage.optJSONObject("completion_tokens_details"))
    for (d in details) {
        d.optInt("thinking_tokens", 0).takeIf { it > 0 }?.let { return it }
        d.optInt("reasoning_tokens", 0).takeIf { it > 0 }?.let { return it }
    }
    return usage.optInt("thinking_tokens", 0).takeIf { it > 0 }
        ?: usage.optInt("reasoning_tokens", 0).takeIf { it > 0 }
        ?: 0
}

/** 上下文裁剪：按估算 token（约 1.6 字符/token）保留最近消息，避免超限。 */
internal fun trimTurns(turns: List<ChatTurn>, budgetChars: Int): List<ChatTurn> {
    if (budgetChars <= 0) return turns
    val kept = ArrayDeque<ChatTurn>()
    var used = 0
    for (turn in turns.asReversed()) {
        val cost = turn.content.length + 8
        if (kept.isNotEmpty() && used + cost > budgetChars) break
        kept.addFirst(turn)
        used += cost
    }
    return kept.toList()
}

/**
 * 按模型上下文窗口计算可用于历史消息的字符预算（参考 Aiqyll ModelContextPolicy）：
 * 总窗口 / 输入上限 / 输出上限三项独立：实际可用输入 = min(inputTokens 或 total, total) - 输出预留，
 * 再扣除系统提示；0 = 不裁剪。
 */
internal fun contextBudgetChars(config: AiConfig, system: String): Int {
    val ctx = config.contextTokens
    if (ctx <= 0) return 0
    val inputCap = config.inputTokens.takeIf { it > 0 }?.coerceAtMost(ctx) ?: ctx
    // 输出预留不超过窗口 1/4，避免 maxTokens 偏大把历史预算压没
    val outReserve = config.maxTokens.coerceAtLeast(0).coerceAtMost(ctx / 4)
    val availableTokens = (inputCap - outReserve).coerceAtLeast((ctx / 10).coerceAtLeast(1))
    val totalChars = (availableTokens * 1.6).toInt()
    val reserved = system.length + 256
    return (totalChars - reserved).coerceAtLeast(2048)
}

/** OpenAI 系思考强度归一：none/minimal 不发字段；xhigh/max 归一到 high（参考 Aiqyll OpenAIAdapter）。 */
private fun openAiEffort(raw: String): String? = when (raw.trim().lowercase()) {
    "", "none", "minimal" -> null
    "xhigh", "max" -> "high"
    "low", "medium", "high" -> raw.trim().lowercase()
    else -> null
}

/** Anthropic 思考预算：minimal/low=1024，medium=4096，high/xhigh/max=8192。 */
private fun anthropicBudget(raw: String): Int? = when (raw.trim().lowercase()) {
    "minimal", "low" -> 1024
    "medium" -> 4096
    "high", "xhigh", "max" -> 8192
    else -> null
}

// ---- OpenAI 兼容请求兼容规则（参考 Aiqyll OpenAIAdapter：角色 / 温度 / max_tokens 字段口径） ----

/** o 系列（o1/o3/o4…）与 gpt-5 系官方要求 system 角色改为 developer。 */
private fun openAiSystemRole(model: String): String {
    val m = model.trim().lowercase(Locale.ROOT)
    return if (Regex("^o\\d").containsMatchIn(m) || m.startsWith("gpt-5")) "developer" else "system"
}

/** 固定温度模型（o 系 / gpt-5 / kimi-k3 / deepseek-reasoner）不发送 temperature，避免 400。 */
private fun openAiOmitTemperature(model: String): Boolean {
    val m = model.trim().lowercase(Locale.ROOT)
    return Regex("^o\\d").containsMatchIn(m) ||
        m.startsWith("gpt-5") ||
        m.contains("kimi-k3") ||
        m.contains("deepseek-reasoner")
}

/** o 系 / gpt-5 系使用 max_completion_tokens，其余兼容接口使用 max_tokens。 */
private fun openAiMaxTokensField(model: String): String {
    val m = model.trim().lowercase(Locale.ROOT)
    return if (Regex("^o\\d").containsMatchIn(m) || m.startsWith("gpt-5")) "max_completion_tokens" else "max_tokens"
}

/** OpenAI 兼容协议的单条消息内容：无图片时为纯字符串；带图片时为 text + image_url 分段数组。 */
internal fun openAiTurnContent(turn: ChatTurn): Any {
    if (turn.images.isEmpty()) return turn.content
    val parts = JSONArray()
    if (turn.content.isNotBlank()) parts.put(JSONObject().put("type", "text").put("text", turn.content))
    turn.images.forEach { parts.put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", it))) }
    return parts
}

/** Anthropic 协议的单条消息内容：无图片时为纯字符串；带图片时为 text + image(base64) 分段数组。 */
internal fun anthropicTurnContent(turn: ChatTurn): Any {
    if (turn.images.isEmpty()) return turn.content
    val parts = JSONArray()
    if (turn.content.isNotBlank()) parts.put(JSONObject().put("type", "text").put("text", turn.content))
    turn.images.forEach {
        val (mime, data) = splitDataUrl(it)
        parts.put(
            JSONObject()
                .put("type", "image")
                .put("source", JSONObject().put("type", "base64").put("media_type", mime).put("data", data)),
        )
    }
    return parts
}

/** Gemini 协议单条消息的 parts：文本 + inlineData 图片。 */
internal fun geminiTurnParts(turn: ChatTurn): JSONArray {
    val parts = JSONArray()
    if (turn.content.isNotBlank()) parts.put(JSONObject().put("text", turn.content))
    turn.images.forEach {
        val (mime, data) = splitDataUrl(it)
        parts.put(JSONObject().put("inlineData", JSONObject().put("mimeType", mime).put("data", data)))
    }
    return parts
}

// ============================================================
// OpenAI 兼容协议：POST {base}/chat/completions
// ============================================================

/** 请求体中的模型 ID 统一清理（去空白/零宽字符/误输入尾部标点），避免 400 "you passed DeepSeek."。 */
private fun requestModelId(model: String): String = normalizeModelId(model)
private object OpenAiCodec : ProtocolCodec {

    override fun chatRequest(config: AiConfig, system: String, turns: List<ChatTurn>): Request {
        // 修复裸域名/缺协议（Expected URL scheme 'http' or 'https'）与误粘贴端点后缀导致的地址拼错
        val base = if (config.fullUrl) ensureUrlScheme(config.baseUrl) else normalizeBaseUrl(config.baseUrl)
        val budgetChars = contextBudgetChars(config, system)
        // Response API（新版，/responses）：input 为消息数组，system 走 instructions
        if (config.responseApi) {
            val url = if (config.fullUrl) base else "$base/responses"
            val input = JSONArray()
            // v0.2.01：显式清洗历史思考块，避免旧推理内容作为输入重复计费
            sanitizeTurnsForRequest(trimTurns(turns, budgetChars)).forEach { turn ->
                val isAssistant = turn.role == "assistant"
                // v0.1.61：带图片的消息用分段内容（文本 + input_image），纯文本保持原写法
                val content = if (turn.images.isEmpty()) {
                    JSONArray().put(
                        JSONObject()
                            .put("type", if (isAssistant) "output_text" else "input_text")
                            .put("text", turn.content),
                    )
                } else {
                    JSONArray().apply {
                        if (turn.content.isNotBlank()) put(JSONObject().put("type", "input_text").put("text", turn.content))
                        turn.images.forEach { put(JSONObject().put("type", "input_image").put("image_url", it)) }
                    }
                }
                input.put(
                    JSONObject()
                        .put("role", if (isAssistant) "assistant" else "user")
                        .put("content", content),
                )
            }
            val body = JSONObject()
                .put("model", requestModelId(config.model))
                .put("stream", true)
                .put("input", input)
            if (system.isNotBlank()) body.put("instructions", system)
            if (config.temperature >= 0f && !openAiOmitTemperature(config.model)) {
                body.put("temperature", config.temperature)
            }
            if (config.maxTokens > 0) body.put("max_output_tokens", config.maxTokens)
            if (config.cacheKey) body.put("prompt_cache_key", "muyun-miao")
            openAiEffort(config.reasoningEffort)?.let { effort ->
                body.put("reasoning", JSONObject().put("effort", effort).put("summary", "auto"))
            }
            return Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${config.apiKey.trim()}")
                .header("Accept", "text/event-stream")
                .post(Codecs.jsonBody(body))
                .withCustomHeaders(config)
                .build()
        }
        val messages = JSONArray()
        if (system.isNotBlank()) {
            messages.put(JSONObject().put("role", openAiSystemRole(config.model)).put("content", system))
        }
        sanitizeTurnsForRequest(trimTurns(turns, budgetChars)).forEach { turn ->
            messages.put(JSONObject().put("role", turn.role).put("content", openAiTurnContent(turn)))
        }
        val body = JSONObject()
            .put("model", requestModelId(config.model))
            .put("stream", true)
            .put("stream_options", JSONObject().put("include_usage", true))
            .put("messages", messages)
        if (config.temperature >= 0f && !openAiOmitTemperature(config.model)) {
            body.put("temperature", config.temperature)
        }
        if (config.maxTokens > 0) body.put(openAiMaxTokensField(config.model), config.maxTokens)
        if (config.cacheKey) body.put("prompt_cache_key", "muyun-miao")
        openAiEffort(config.reasoningEffort)?.let { body.put("reasoning_effort", it) }
        val url = if (config.fullUrl) base else "$base/chat/completions"
        return Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .header("Accept", "text/event-stream")
            .post(Codecs.jsonBody(body))
            .withCustomHeaders(config)
            .build()
    }

    override fun modelsRequest(url: String, apiKey: String): Request =
        Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .get()
            .build()

    override fun decodeFrame(payload: String, state: StreamState): List<ChatChunk> {
        val root = Codecs.parseObject(payload) ?: return emptyList()
        val eventType = root.optString("type")
        if (eventType.startsWith("response.")) {
            val out = mutableListOf<ChatChunk>()
            when (eventType) {
                "response.output_text.delta" -> {
                    // 改动点：记录已收到增量正文（v0.1.60）
                    (root.opt("delta") as? String)?.takeIf { it.isNotEmpty() }?.let {
                        state.sawTextDelta = true
                        out.add(ChatChunk.Delta(it))
                    }
                }
                "response.reasoning_summary_text.delta",
                "response.reasoning_text.delta",
                -> {
                    // v0.2.01：同一响应只锁定一种推理事件来源，避免 summary 与 reasoning_text 双写重复上下文
                    if (state.reasoningField == null) state.reasoningField = eventType
                    if (state.reasoningField == eventType) {
                        (root.opt("delta") as? String)?.takeIf { it.isNotEmpty() }
                            ?.let { raw -> state.acceptReasoning(raw).takeIf { it.isNotEmpty() }?.let { out.add(ChatChunk.Reasoning(it)) } }
                    }
                }
                "response.completed" -> {
                    val response = root.optJSONObject("response")
                    response?.optJSONObject("usage")?.let { usage ->
                        val input = usage.optInt("input_tokens", 0)
                        val output = usage.optInt("output_tokens", 0)
                        val cached = usage.optJSONObject("input_tokens_details")?.optInt("cached_tokens", 0) ?: 0
                        val thinking = parseThinkingTokens(usage)
                        if (input > 0 || output > 0) out.add(ChatChunk.Usage(input, output, cached, thinking))
                    }
                    // v0.1.28：部分中转只回 completed 整包、不逐片发 output_text.delta；从最终 output 兜底取正文
                    val fullText = runCatching {
                        val output = response?.optJSONArray("output") ?: return@runCatching ""
                        val sb = StringBuilder()
                        for (i in 0 until output.length()) {
                            val item = output.optJSONObject(i) ?: continue
                            val content = item.optJSONArray("content") ?: continue
                            for (j in 0 until content.length()) {
                                val part = content.optJSONObject(j) ?: continue
                                val type = part.optString("type")
                                if (type == "output_text" || type == "text") {
                                    (part.opt("text") as? String)?.let { sb.append(it) }
                                }
                            }
                        }
                        sb.toString()
                    }.getOrDefault("")
                    // v0.1.60（安全审计问题 5）：只有从未收到增量时才用整包兜底，避免官方 Responses API 正文重复一遍
                    if (fullText.isNotEmpty() && !state.sawTextDelta) out.add(ChatChunk.Delta(fullText))
                    out.add(ChatChunk.Done("stop"))
                }
                "response.failed" -> {
                    val msg = root.optJSONObject("response")
                        ?.optJSONObject("error")?.optString("message")
                        ?.takeIf { it.isNotBlank() } ?: "Responses API 返回错误"
                    out.add(ChatChunk.Failure(msg))
                }
                "error" -> {
                    val msg = root.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                        ?: "Responses API 错误"
                    out.add(ChatChunk.Failure(msg))
                }
            }
            return out
        }
        root.optJSONObject("error")?.let { err ->
            val msg = err.opt("message") as? String ?: "服务商返回错误"
            return listOf(ChatChunk.Failure(msg))
        }
        val out = mutableListOf<ChatChunk>()
        // 流式 usage：OpenAI 兼容接口在末尾附带 usage（include_usage 生效时）
        root.optJSONObject("usage")?.let { usage ->
            val input = usage.optInt("prompt_tokens", 0)
            val output = usage.optInt("completion_tokens", 0)
            // v0.1.93：命中缓存率 —— OpenAI/DeepSeek/兼容网关常见字段
            val cached = usage.optJSONObject("prompt_tokens_details")?.optInt("cached_tokens", 0)
                ?.takeIf { it > 0 }
                ?: usage.optInt("prompt_cache_hit_tokens", 0).takeIf { it > 0 }
                ?: usage.optInt("cached_tokens", 0).takeIf { it > 0 }
                ?: usage.optJSONObject("input_tokens_details")?.optInt("cached_tokens", 0)
                ?: 0
            val thinking = parseThinkingTokens(usage)
            if (input > 0 || output > 0) out.add(ChatChunk.Usage(input, output, cached, thinking))
        }
        val choice = root.optJSONArray("choices")?.optJSONObject(0) ?: return out
        fun textValue(raw: Any?): String = when (raw) {
            is String -> raw
            is JSONArray -> buildString {
                for (i in 0 until raw.length()) {
                    val part = raw.optJSONObject(i) ?: continue
                    val type = part.optString("type")
                    if (type.isBlank() || type == "text" || type == "output_text") {
                        (part.opt("text") as? String)?.let { append(it) }
                    }
                }
            }
            is JSONObject -> raw.opt("text") as? String ?: ""
            else -> ""
        }
        // 流式分片：优先取 delta；部分中转把完整消息放在 message（或 delta 为空对象而 message 有内容）
        val deltaObj = choice.optJSONObject("delta")
        val messageObj = choice.optJSONObject("message")
        fun hasPayload(o: JSONObject?): Boolean = o != null && (
            textValue(o.opt("content")).isNotEmpty() ||
                textValue(o.opt("reasoning_content")).isNotEmpty() ||
                textValue(o.opt("reasoning")).isNotEmpty() ||
                o.optJSONArray("reasoning_details") != null ||
                o.opt("text") is String
            )
        val delta = if (hasPayload(deltaObj)) deltaObj else (messageObj ?: deltaObj)
        // v0.2.01 去重：同一响应锁定单一推理字段，reasoning_content / reasoning / thinking 同时出现只取其一，
        // 且空字符串不再阻断后续字段；整包重发相同推理时由 StreamState.acceptReasoning 只保留新增片段。
        val reasoningKeys = listOf("reasoning_content", "reasoning", "thinking")
        val pickedKey = state.reasoningField
            ?: reasoningKeys.firstOrNull { key -> textValue(delta?.opt(key)).isNotEmpty() }
        if (pickedKey != null && state.reasoningField == null) state.reasoningField = pickedKey
        var reasoning = pickedKey?.let { key -> textValue(delta?.opt(key)).takeIf { it.isNotEmpty() } }
        // v0.1.38（参考 Aiqyll OpenAIAdapter）：部分兼容服务（mimo / OpenRouter 等）把思考放在 reasoning_details 数组
        if (reasoning == null && state.reasoningField == null) {
            val details = delta?.optJSONArray("reasoning_details")
            if (details != null) {
                val sb = StringBuilder()
                for (i in 0 until details.length()) {
                    val part = details.optJSONObject(i) ?: continue
                    (part.opt("text") as? String)?.let { sb.append(it) }
                }
                val text = sb.toString()
                if (text.isNotEmpty()) {
                    state.reasoningField = "reasoning_details"
                    reasoning = text
                }
            }
        }
        var content = (delta?.let { textValue(it.opt("content")).takeIf { t -> t.isNotEmpty() } }
            ?: (delta?.opt("text") as? String)?.takeIf { it.isNotEmpty() })
            ?: (choice.opt("text") as? String)?.takeIf { it.isNotEmpty() }
        // v0.2.01 去重：部分服务把  / <thinking> 块直接混进正文，同时另外下发 reasoning_content；
        // 这里把正文中的思考块剥离，仅在尚未收到独立推理字段时转成 reasoning，避免同一份思考同时写入正文与推理上下文。
        if (content != null) {
            val inline = extractInlineThinking(content)
            if (inline != null) {
                content = inline.second.takeIf { it.isNotEmpty() }
                if (reasoning == null && state.reasoningField == null && inline.first.isNotEmpty()) reasoning = inline.first
            }
        }
        if (reasoning != null) {
            state.acceptReasoning(reasoning).takeIf { it.isNotEmpty() }?.let { out.add(ChatChunk.Reasoning(it)) }
        }
        if (content != null) out.add(ChatChunk.Delta(content))
        // 参考 Aiqyll / dsh-Go：记录任意 finish_reason（含 stop），供上流判断「是否收到结束信号」，避免 EOF 误判完成
        val finish = choice.opt("finish_reason") as? String
        if (!finish.isNullOrBlank()) {
            val reason = when (finish.lowercase()) {
                "end_turn", "eos" -> "stop"
                else -> finish.lowercase()
            }
            out.add(ChatChunk.Done(reason))
        }
        return out
    }

    override fun parseModelIds(body: String): List<String> {
        val arr = JSONObject(body).optJSONArray("data")
            ?: throw IllegalStateException("接口没有返回模型列表（缺少 data 字段）")
        val ids = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val id = arr.optJSONObject(i)?.opt("id") as? String
            if (!id.isNullOrBlank()) ids.add(id)
        }
        return ids
    }
}

// ============================================================
// Anthropic Messages 协议：POST {base}/v1/messages
// ============================================================
private object AnthropicCodec : ProtocolCodec {

    private const val VERSION = "2023-06-01"

    override fun chatRequest(config: AiConfig, system: String, turns: List<ChatTurn>): Request {
        val base = if (config.fullUrl) ensureUrlScheme(config.baseUrl) else normalizeBaseUrl(config.baseUrl)
        val url = when {
            config.fullUrl -> base
            base.endsWith("/v1") -> "$base/messages"
            else -> "$base/v1/messages"
        }

        // Anthropic 要求 user/assistant 交替出现：把相邻同角色合并
        data class Merged(val role: String, val text: StringBuilder, val images: MutableList<String> = mutableListOf())
        val merged = mutableListOf<Merged>()
        // v0.1.60（安全审计问题 7）：裁剪后若首条为 assistant 需去掉，Anthropic 要求首条消息必须是 user
        sanitizeTurnsForRequest(trimTurns(turns, contextBudgetChars(config, system))).dropWhile { it.role == "assistant" }.forEach { turn ->
            val role = if (turn.role == "assistant") "assistant" else "user"
            val last = merged.lastOrNull()
            if (last != null && last.role == role) {
                last.text.append("\n\n").append(turn.content)
                // v0.1.61：合并相邻同角色消息时图片一并保留
                last.images.addAll(turn.images)
            } else {
                merged.add(Merged(role, StringBuilder(turn.content), turn.images.toMutableList()))
            }
        }
        val messages = JSONArray()
        merged.forEach { m ->
            messages.put(JSONObject().put("role", m.role).put("content", anthropicTurnContent(ChatTurn(m.role, m.text.toString(), m.images))))
        }
        // 思考强度：none=关闭；其余按预算开启（开启时 max_tokens 必须大于预算，温度固定 1）
        val effort = config.reasoningEffort.trim().lowercase()
        val thinkingEnabled = effort.isNotBlank() && effort != "none" && anthropicBudget(effort) != null
        // v0.2.01 成本控制：budget_tokens 受单次输出上限约束（不超过 maxTokens 的一半，最低 1024），
        // 防止高思考档位把可见回答预算挤没或单轮推理 Token 失控；max_tokens 始终大于 budget。
        val budget = anthropicBudget(effort)?.let { minOf(it, maxOf(1024, config.maxTokens.coerceAtLeast(1024) / 2)) }
        val maxTokens = if (thinkingEnabled && budget != null) {
            maxOf(config.maxTokens.coerceAtLeast(1), budget + 1024)
        } else {
            config.maxTokens.coerceAtLeast(1)
        }
        val body = JSONObject()
            .put("model", requestModelId(config.model))
            .put("max_tokens", maxTokens)
            .put("stream", true)
            .put("messages", messages)
        if (effort == "none") {
            body.put("thinking", JSONObject().put("type", "disabled"))
        } else if (thinkingEnabled && budget != null) {
            body.put("thinking", JSONObject().put("type", "enabled").put("budget_tokens", budget))
            body.put("temperature", 1f)
        } else if (config.temperature >= 0f) {
            body.put("temperature", config.temperature.coerceIn(0f, 1f))
        }
        if (system.isNotBlank()) {
            // v0.1.94：Prompt Caching —— 稳定系统提示打 ephemeral 断点，后续轮次命中缓存显著降低输入 Token 计费；
            // OpenAI/DeepSeek 系由服务端按相同前缀自动缓存（无需显式字段）。
            body.put(
                "system",
                JSONArray().put(
                    JSONObject()
                        .put("type", "text")
                        .put("text", system)
                        .put("cache_control", JSONObject().put("type", "ephemeral")),
                ),
            )
        }

        return Request.Builder()
            .url(url)
            .header("x-api-key", config.apiKey.trim())
            .header("anthropic-version", VERSION)
            .header("Accept", "text/event-stream")
            .post(Codecs.jsonBody(body))
            .withCustomHeaders(config)
            .build()
    }

    override fun modelsRequest(url: String, apiKey: String): Request =
        Request.Builder()
            .url(url)
            .header("x-api-key", apiKey.trim())
            .header("anthropic-version", VERSION)
            .get()
            .build()

    override fun decodeFrame(payload: String, state: StreamState): List<ChatChunk> {
        val root = Codecs.parseObject(payload) ?: return emptyList()
        return when (root.optString("type")) {
            "message_start" -> {
                val usage = root.optJSONObject("message")?.optJSONObject("usage")
                val input = usage?.optInt("input_tokens", 0) ?: 0
                val output = usage?.optInt("output_tokens", 0) ?: 0
                val cached = usage?.optInt("cache_read_input_tokens", 0) ?: 0
                val thinking = parseThinkingTokens(usage)
                if (input > 0 || output > 0) listOf(ChatChunk.Usage(input, output, cached, thinking)) else emptyList()
            }
            "message_delta" -> {
                val list = mutableListOf<ChatChunk>()
                val usage = root.optJSONObject("usage")
                val output = usage?.optInt("output_tokens", 0) ?: 0
                val thinking = parseThinkingTokens(usage)
                if (output > 0) list.add(ChatChunk.Usage(0, output, 0, thinking))
                val stopReason = root.optJSONObject("delta")?.optString("stop_reason").orEmpty()
                if (stopReason == "max_tokens" || stopReason == "length") list.add(ChatChunk.Done("length"))
                list
            }
            "content_block_delta" -> {
                val delta = root.optJSONObject("delta") ?: return emptyList()
                when (delta.optString("type")) {
                    "text_delta" -> (delta.opt("text") as? String)?.takeIf { it.isNotEmpty() }
                        ?.let { listOf(ChatChunk.Delta(it)) } ?: emptyList()
                    "thinking_delta" -> (delta.opt("thinking") as? String)?.takeIf { it.isNotEmpty() }
                        ?.let { listOf(ChatChunk.Reasoning(it)) } ?: emptyList()
                    else -> emptyList()
                }
            }
            "content_block_start" -> {
                val block = root.optJSONObject("content_block")
                val text = block?.opt("text") as? String
                if (!text.isNullOrEmpty()) listOf(ChatChunk.Delta(text)) else emptyList()
            }
            "message_stop" -> listOf(ChatChunk.Done("stop"))
            "error" -> {
                val msg = root.optJSONObject("error")?.opt("message") as? String ?: "Anthropic 返回错误"
                listOf(ChatChunk.Failure(msg))
            }
            else -> emptyList()
        }
    }

    override fun parseModelIds(body: String): List<String> {
        val arr = JSONObject(body).optJSONArray("data")
            ?: throw IllegalStateException("接口没有返回模型列表（缺少 data 字段）")
        val ids = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val id = arr.optJSONObject(i)?.opt("id") as? String
            if (!id.isNullOrBlank()) ids.add(id)
        }
        return ids
    }
}

// ============================================================
// Google Gemini 协议：POST {base}/models/{model}:streamGenerateContent?alt=sse
// ============================================================
private object GeminiCodec : ProtocolCodec {

    override fun chatRequest(config: AiConfig, system: String, turns: List<ChatTurn>): Request {
        val base = if (config.fullUrl) ensureUrlScheme(config.baseUrl) else normalizeBaseUrl(config.baseUrl)
        val model = normalizeModelId(config.model).removePrefix("models/")
        val url = if (config.fullUrl) base else "$base/models/$model:streamGenerateContent?alt=sse"
        val contents = JSONArray()
        sanitizeTurnsForRequest(trimTurns(turns, contextBudgetChars(config, system))).forEach { turn ->
            val role = if (turn.role == "assistant") "model" else "user"
            val parts = geminiTurnParts(turn)
            contents.put(JSONObject().put("role", role).put("parts", parts))
        }
        val generationConfig = JSONObject()
        if (config.temperature >= 0f) generationConfig.put("temperature", config.temperature)
        if (config.maxTokens > 0) generationConfig.put("maxOutputTokens", config.maxTokens)
        // 思考强度：gemini-3 用 thinkingLevel，2.5 系用 thinkingBudget；none 不发送
        val effort = config.reasoningEffort.trim().lowercase()
        if (effort.isNotBlank() && effort != "none") {
            if (model.contains("gemini-3", ignoreCase = true)) {
                val level = when (effort) {
                    "xhigh", "max" -> "high"
                    "minimal", "low", "medium", "high" -> effort
                    else -> null
                }
                if (level != null) {
                    generationConfig.put(
                        "thinkingConfig",
                        JSONObject().put("thinkingLevel", level).put("includeThoughts", true),
                    )
                }
            } else {
                val budget = when (effort) {
                    "low" -> 1024
                    "medium" -> 4096
                    "high", "xhigh", "max" -> 8192
                    else -> null
                }
                if (budget != null) {
                    generationConfig.put(
                        "thinkingConfig",
                        JSONObject().put("thinkingBudget", budget).put("includeThoughts", true),
                    )
                }
            }
        }
        val body = JSONObject().put("contents", contents)
        if (generationConfig.length() > 0) body.put("generationConfig", generationConfig)
        if (system.isNotBlank()) {
            body.put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", system)),
                ),
            )
        }
        return Request.Builder()
            .url(url)
            .header("x-goog-api-key", config.apiKey.trim())
            .header("Accept", "text/event-stream")
            .post(Codecs.jsonBody(body))
            .withCustomHeaders(config)
            .build()
    }

    override fun modelsRequest(url: String, apiKey: String): Request =
        Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey.trim())
            .get()
            .build()

    override fun decodeFrame(payload: String, state: StreamState): List<ChatChunk> {
        val root = Codecs.parseObject(payload) ?: return emptyList()
        root.optJSONObject("error")?.let { err ->
            val msg = err.opt("message") as? String ?: "Gemini 返回错误"
            return listOf(ChatChunk.Failure(msg))
        }
        val out = mutableListOf<ChatChunk>()
        root.optJSONObject("usageMetadata")?.let { meta ->
            val input = meta.optInt("promptTokenCount", 0)
            val output = meta.optInt("candidatesTokenCount", 0)
            val cached = meta.optInt("cachedContentTokenCount", 0)
            val thinking = meta.optInt("thoughtsTokenCount", 0).coerceAtLeast(0)
            if (input > 0 || output > 0) out.add(ChatChunk.Usage(input, output, cached, thinking))
        }
        val candidate = root.optJSONArray("candidates")?.optJSONObject(0) ?: return out
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val text = part.opt("text") as? String ?: continue
                if (text.isEmpty()) continue
                if (part.optBoolean("thought", false)) {
                    out.add(ChatChunk.Reasoning(text))
                } else {
                    out.add(ChatChunk.Delta(text))
                }
            }
        }
        val finish = candidate.opt("finishReason") as? String
        if (!finish.isNullOrBlank()) {
            val reason = when (finish.uppercase()) {
                "STOP" -> "stop"
                "MAX_TOKENS" -> "length"
                else -> finish.lowercase()
            }
            // 参考 Aiqyll / dsh-Go：任意 finishReason（含 STOP）都上报结束信号，上流据此判断流完整性
            out.add(ChatChunk.Done(reason))
        }
        return out
    }

    override fun parseModelIds(body: String): List<String> {
        val arr = JSONObject(body).optJSONArray("models")
            ?: throw IllegalStateException("接口没有返回模型列表（缺少 models 字段）")
        val ids = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val name = arr.optJSONObject(i)?.opt("name") as? String
            if (!name.isNullOrBlank()) ids.add(name.removePrefix("models/"))
        }
        return ids
    }
}

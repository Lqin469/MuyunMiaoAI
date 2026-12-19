package com.muyun.miao.core.ai

import java.io.IOException

/**
 * 拉取模型的调试信息（参考 Aiqyll FetchModelsResult / ModelTestResult）：
 * 记录耗时、实际请求地址（已脱敏请求头）、HTTP 状态码、响应预览与重试次数，
 * 失败时可据此定位是地址、Key、协议还是网络问题，并支持原参数一键重试。
 */
data class ModelFetchDebug(
    val latencyMs: Long = 0L,
    val requestUrl: String = "",
    val requestHeaders: Map<String, String> = emptyMap(),
    val responseCode: Int = 0,
    val responsePreview: String = "",
    val attempts: Int = 1,
    val errorDetail: String = "",
)

data class ModelFetchOutcome(
    val models: List<RemoteModelInfo>,
    val debug: ModelFetchDebug,
)

class ModelFetchException(
    override val message: String,
    val debug: ModelFetchDebug,
) : IOException(message)

/** 去掉首尾空白、换行与零宽字符，缺协议时自动补 https://（修复粘贴裸域名/主机导致 OkHttp 报 no scheme）。 */
fun ensureUrlScheme(raw: String): String {
    var s = raw.trim().replace(Regex("[\\s\\u200B-\\u200D\\uFEFF]+"), "")
    if (s.isEmpty()) return ""
    if (s.startsWith("//")) s = "https:$s"
    if (!Regex("^[a-zA-Z][a-zA-Z0-9+.\\-]*://").containsMatchIn(s)) s = "https://$s"
    return s
}

/**
 * 规范化 Base URL：补协议、去尾斜杠，并剥离用户误粘贴的完整端点后缀
 * （/chat/completions、/responses、/models、/messages 等），避免拼出 `.../v1/chat/completions/v1/models`。
 */
fun normalizeBaseUrl(raw: String): String {
    var s = ensureUrlScheme(raw)
    if (s.isEmpty()) return ""
    s = s.trimEnd('/')
    val suffixes = listOf(
        "/chat/completions", "/completions", "/responses", "/models",
        "/v1/messages", "/messages", ":streamGenerateContent", ":generateContent",
    )
    var changed = true
    while (changed) {
        changed = false
        for (suffix in suffixes) {
            if (s.endsWith(suffix, ignoreCase = true) && s.length > suffix.length) {
                s = s.dropLast(suffix.length).trimEnd('/')
                changed = true
            }
        }
    }
    return s
}

/** 清理模型 ID：去空白/零宽字符与用户误输入的尾部中英文逗号、句号。 */
fun normalizeModelId(raw: String): String =
    raw.replace(Regex("[\\u200B-\\u200D\\uFEFF]+"), "").trim().trim(',', '，', '.', '。', ';', '；').trim()

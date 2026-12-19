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

// SPDX-License-Identifier: GPL-3.0
// Source: Aiqyll / AiCode V2.22 (https://github.com/jieapi/aicode, GPL-3.0)
//    参考 feature/agent/domain/provider 下的多供应商分层（ProviderType）
// Modified by MuyunMiaoAI 2026-12-15（全新重写工程）: 收敛为三协议枚举与预设参数，独立实现。
package com.muyun.miao.core.model

/**
 * 云端服务协议（参考 Aiqyll 多供应商分层）。
 * 三家接口路径、鉴权头、SSE 事件格式各不相同，因此由用户显式选择，而不是按域名猜测。
 */
enum class CloudProvider(
    val id: String,
    val label: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val hint: String,
) {
    OPENAI(
        id = "openai",
        label = "OpenAI 兼容",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        hint = "DeepSeek / OpenAI / 通义千问 / 智谱 GLM / Moonshot 等兼容服务",
    ),
    ANTHROPIC(
        id = "anthropic",
        label = "Anthropic",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-sonnet-4-5",
        hint = "Claude Messages API（x-api-key 鉴权）",
    ),
    GEMINI(
        id = "gemini",
        label = "Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModel = "gemini-2.5-flash",
        hint = "Google AI Studio（streamGenerateContent 流式）",
    );

    companion object {
        fun fromId(id: String?): CloudProvider =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: OPENAI
    }
}

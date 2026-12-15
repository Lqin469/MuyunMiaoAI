package com.muyun.miao.core.model

import com.muyun.miao.core.ai.CloudProvider

/** 一条笔记（MVP 本地持久化，无数据库依赖）。 */
data class Note(
    val id: Long,
    val title: String,
    val body: String,
    val tag: String = "灵感",
    val updatedAt: Long = System.currentTimeMillis(),
    val pinned: Boolean = false,
)

/** 一条待办。 */
data class TodoItem(
    val id: Long,
    val text: String,
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/** 一条对话消息；pending = 正在流式生成中，error = 请求失败提示。 */
data class ChatMessage(
    val id: Long,
    val role: String,
    val content: String,
    val reasoning: String = "",
    val ts: Long = System.currentTimeMillis(),
    val pending: Boolean = false,
    val error: Boolean = false,
)

/** 一次会话（会话历史，参考 Aiqyll / dsh-Go 的多会话结构）。 */
data class Conversation(
    val id: Long,
    val title: String = "新对话",
    val messages: List<ChatMessage> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis(),
)

/**
 * 云端 AI 配置（全新定义）。
 * 本地引擎（MNN）本期只预留接口，不参与实际请求。
 */
data class AiConfig(
    val provider: CloudProvider = CloudProvider.OPENAI,
    val baseUrl: String = CloudProvider.OPENAI.defaultBaseUrl,
    val apiKey: String = "",
    val model: String = CloudProvider.OPENAI.defaultModel,
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()
}

/** 对话引擎模式：云端可用；本地引擎为后续接入预留。 */
enum class EngineMode(val label: String) {
    CLOUD("云端 API"),
    LOCAL("本地引擎"),
}

/** 一次性 Toast 消息（id 便于同文案重复触发）。 */
data class ToastMsg(val id: Long, val text: String)

/** 页面可用的标签。 */
val NoteTags = listOf("灵感", "工作", "生活", "学习")

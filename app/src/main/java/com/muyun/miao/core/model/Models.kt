package com.muyun.miao.core.model

import com.muyun.miao.core.ai.CloudProvider

/** 一条知识库条目（MVP 本地持久化，无数据库依赖；沿用 Note 模型）。 */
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
    /** 置顶（参考 Aiqyll 会话长按菜单：置顶后排在列表最前）。 */
    val pinned: Boolean = false,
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
    /** 采样温度（0~2，越低越稳，越高越发散）。 */
    val temperature: Float = 0.7f,
    /** 单次回复最大输出 tokens。 */
    val maxTokens: Int = 2048,
    /** 用户自定义系统提示词（追加在内置人设之后）。 */
    val customPrompt: String = "",
    /** Base URL 即完整请求地址，不再拼接默认协议路径。 */
    val fullUrl: Boolean = false,
    /** OpenAI 走 Responses API（新版端点）；Gemini 走新版统一端点。 */
    val responseApi: Boolean = false,
    /** 请求携带 prompt_cache_key 缓存键（OpenAI 兼容服务）。 */
    val cacheKey: Boolean = false,
    /** 多 Key 模式的备用 Key（主 Key 限流/失效时依次切换重发）。 */
    val fallbackKeys: List<String> = emptyList(),
    /** 自定义请求头：完全覆盖同名默认头，值支持 {{API_KEY}} / {{SESSION_ID}}。 */
    val customHeaders: Map<String, String> = emptyMap(),
    /** 单个供应商的网络代理（host:port，空 = 不使用代理）。 */
    val proxy: String = "",
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    /** 本次请求可依次尝试的 Key 列表（主 Key 在前）。 */
    val keyCandidates: List<String>
        get() = (listOf(apiKey) + fallbackKeys).map { it.trim() }.filter { it.isNotBlank() }.distinct()
}

/**
 * 单个模型的配置（参考 dsh-Go 模型编辑页：名称、上下文/输出上限、输入类型、思考档位）。
 * id 为模型调用的真实 id；name 为展示名（留空回退 id）。
 */
data class AiModelConfig(
    val id: String,
    val name: String = "",
    /** 上下文长度（tokens，0 = 未设置）。 */
    val contextTokens: Int = 0,
    /** 最大输出 tokens（0 = 未设置）。 */
    val maxOutputTokens: Int = 0,
    /** 输入类型：text / text_image（文本和图片）。 */
    val inputTypes: String = "text",
    /** 是否支持思考/推理。 */
    val thinking: Boolean = false,
    /** 可选档位（low / medium / high / xhigh / max）。 */
    val thinkingLevels: List<String> = listOf("low", "medium", "high", "xhigh", "max"),
    val updatedAt: Long = 0L,
) {
    val displayName: String get() = name.ifBlank { id }
    val supportsImage: Boolean get() = inputTypes == "text_image"
    val hasLimits: Boolean get() = contextTokens > 0 || maxOutputTokens > 0
}

/**
 * 一个 AI 供应商配置（参考 Aiqyll provider 实体精简）：
 * 支持多供应商并存、启用开关、已添加模型与当前选中模型、高级选项。
 */
data class AiProvider(
    val id: Long = 0L,
    val name: String = "",
    val protocol: CloudProvider = CloudProvider.OPENAI,
    val baseUrl: String = "",
    val apiKey: String = "",
    /** 当前选中使用的模型。 */
    val model: String = "",
    /** 该供应商已添加的模型列表（拉取或手动添加）。 */
    val models: List<String> = emptyList(),
    /** 各模型的详细配置（名称/Token 上限/能力/思考档位）。 */
    val modelConfigs: List<AiModelConfig> = emptyList(),
    val enabled: Boolean = true,
    val fullUrl: Boolean = false,
    val responseApi: Boolean = false,
    val cacheKey: Boolean = false,
    val multiKey: Boolean = false,
    /** 多 Key 模式下的附加 Key，每行一个。 */
    val multiKeys: String = "",
    /** 自定义请求头，每行 "Header: Value"。 */
    val customHeaders: String = "",
    /** 网络代理 host:port（空 = 未启用）。 */
    val proxy: String = "",
    val panelScript: String = "",
    val scriptParams: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val isConfigured: Boolean
        get() = enabled && baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    /** 取某个模型的配置；没有配置时返回以 id 为名的默认项。 */
    fun modelConfig(modelId: String): AiModelConfig =
        modelConfigs.firstOrNull { it.id == modelId } ?: AiModelConfig(id = modelId, name = modelId)
}

/** 根据使用习惯自动生成、可手动微调的用户记忆。 */
data class UserMemory(
    val nickname: String = "",
    val identity: String = "",
    val preferences: String = "",
    val habits: String = "",
    val notes: String = "",
    val updatedAt: Long = 0L,
) {
    val isBlank: Boolean
        get() = nickname.isBlank() && identity.isBlank() && preferences.isBlank() &&
            habits.isBlank() && notes.isBlank()
}

/** 一轮对话的费用估算结果（用于右上角/对话下方红字提示）。 */
data class TurnCost(
    val conversationId: Long,
    val cost: Double,
    val currency: String,
    val inputTokens: Int,
    val outputTokens: Int,
    val model: String,
) {
    val symbol: String
        get() = if (currency.equals("USD", ignoreCase = true)) "$" else "¥"
}

/** 云端余额（查询失败时由页面显示占位）。 */
data class Balance(
    val amount: Double,
    val currency: String = "CNY",
) {
    val symbol: String
        get() = if (currency.equals("USD", ignoreCase = true)) "$" else "¥"
}

/** 对话引擎模式：云端可用；本地引擎为后续接入预留。 */
enum class EngineMode(val label: String) {
    CLOUD("云端 API"),
    LOCAL("本地引擎"),
}

/**
 * 自定义背景图配置（参考 dsh-Go 壁纸：取景缩放/位置、模糊、浅色提亮 / 深色压暗、自动保证文字清晰）。
 * 图片导入后复制到应用私有目录，不依赖外置存储权限；on = 启用背景图。
 */
data class WallpaperConfig(
    val path: String = "",
    val enabled: Boolean = false,
    /** 1 = 恰好铺满屏幕，最大 5（画面放大裁切）。 */
    val zoom: Float = 1f,
    /** -1（左/上）到 1（右/下），与 Alignment 口径一致。 */
    val alignX: Float = 0f,
    val alignY: Float = 0f,
    /** 0–1 模糊程度。 */
    val blur: Float = 0.3f,
    /** 浅色模式下页面色覆盖（提亮）强度 0–1。 */
    val lighten: Float = 0.2f,
    /** 深色模式下页面色覆盖（压暗）强度 0–1。 */
    val dim: Float = 0.2f,
    /** 自动保证文字清晰：开启时至少保留一层页面色薄纱，保证文字对比度。 */
    val guard: Boolean = true,
) {
    val hasImage: Boolean get() = path.isNotBlank()
    val active: Boolean get() = enabled && path.isNotBlank()
    fun toneFor(dark: Boolean): Float = if (dark) dim else lighten
}

/** 一次性 Toast 消息（id 便于同文案重复触发）。 */
data class ToastMsg(val id: Long, val text: String)

/** 知识库可用的标签。 */
val NoteTags = listOf("灵感", "工作", "生活", "学习")

package com.muyun.miao.core.model

import com.muyun.miao.core.model.CloudProvider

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

/**
 * v0.2.03：原生函数调用记录（对齐 Aiqyll ToolCall）。
 * id：服务端 tool_call id；name：工具名；arguments：JSON 字符串（回放时按原样下发）。
 */
data class ToolCallRecord(
    val id: String = "",
    val name: String = "",
    val arguments: String = "{}",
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
    /** 内置开发沙盒 / MCP 工具名（role = tool 时用于 dsh-Go 风格工具行展示）。 */
    val toolName: String = "",
    /** 工具调用摘要（路径 / 命令）。 */
    val toolDetail: String = "",
    /** 工具完整输出（展开查看）。 */
    val toolOutput: String = "",
    /** 本次工具交付 / 写入的文件（相对 Mychangwu 的路径）。 */
    val files: List<String> = emptyList(),
    /** 本条 AI 回复匹配使用的技能名（role = assistant 时展示「使用技能」行）。 */
    val skillName: String = "",
    /** v0.1.54：文件类工具本次新增/更改的字数（AI 输出折叠时仍展示「+N 字」）。 */
    val toolAddedChars: Int = 0,
    /** v0.1.54：文件类工具本次删减/覆盖掉的字数（折叠时展示「-N 字」）。 */
    val toolRemovedChars: Int = 0,
    /** v0.1.87：工具调用的输入预览（写入文件为实际待写入内容，其它工具为参数 JSON），展开时查看。 */
    val toolInput: String = "",
    /** v0.2.03：assistant 消息本轮发起的原生工具调用（回放时与后续 tool 结果按 id 配对）。 */
    val toolCalls: List<ToolCallRecord> = emptyList(),
    /** v0.2.03：tool 消息对应的原生 tool_call id（旧文本协议工具为空串）。 */
    val toolCallId: String = "",
    /** v0.2.03：Aiqyll 风格结构化工具结果 JSON（status/data 或 status/error/message/code），仅用于回放与校验，不直接展示。 */
    val toolResultJson: String = "",
    /** v0.2.03：喂给模型的精简投影文本（文件写入/编辑类工具），为空时回退 toolResultJson。 */
    val toolModelResult: String = "",
)

/** v0.1.65：任务执行期间用户新发送、等待本轮读取/排队的消息（即时显示在输入框上方）。 */
data class PendingSend(
    val id: Long,
    val text: String,
    val queued: Boolean = false,
    val ts: Long = System.currentTimeMillis(),
    /** v0.2.00：目标会话 id（0=旧数据/当前会话）；其他会话执行中时排队的消息只在该会话显示。 */
    val convId: Long = 0L,
)

/** 一次会话（会话历史，参考 Aiqyll / dsh-Go 的多会话结构）。 */
data class Conversation(
    val id: Long,
    val title: String = "新对话",
    /** v0.1.90：标题是否由对话内容自动生成（用户手动重命名后置 false，后续不再覆盖）。 */
    val titleAuto: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** 置顶（参考 Aiqyll 会话长按菜单：置顶后排在列表最前）。 */
    val pinned: Boolean = false,
    /** 所属会话文件夹 id（0 = 未分组）；参考 Aiqyll 会话分组/移动文件夹。 */
    val folderId: Long = 0L,
    /** 绑定的本地目录（参考 Aiqyll 会话绑定工作区；存 SAF tree uri 字符串）。 */
    val boundDir: String = "",
    /** 绑定目录显示名（仅用于列表展示）。 */
    val boundDirName: String = "",
    /** v0.1.96：项目目录：本地为绝对路径/SAF URI，沙盒为 projects/<slug>/。 */
    val projectDir: String = "",
    /** v0.1.96：项目来源：local / sandbox；空 = 未绑定（旧数据 legacy 绑定也保持空以走旧逻辑）。 */
    val projectType: String = "",
    /** v0.1.96：项目显示名；本地默认目录名，沙盒必填。 */
    val projectName: String = "",
    /** v0.1.96：沙盒项目 slug（仅 sandbox 类型有值，local 为 null）。 */
    val projectSlug: String? = null,
    /** v0.1.90：项目名是否随自动标题生成/更新（用户手动绑定项目后置 false，不再自动改名）。 */
    val projectAuto: Boolean = false,
    /** 当前会话覆盖的供应商配置 id（0 = 跟随全局默认供应商）。 */
    val providerId: Long = 0L,
    /** 当前会话覆盖的模型 id（空 = 使用供应商当前模型）。 */
    val model: String = "",
    /** 思考强度（空 = 默认；none/minimal/low/medium/high/xhigh/max）。 */
    val reasoningEffort: String = "",
    /** 酒馆角色卡 id（0 = 普通对话；非 0 时系统提示注入角色扮演设定）。 */
    val tavernCardId: Long = 0L,
    /** 本会话累计消耗（v0.1.92：会话完成后显示本次会话总消耗）。 */
    val totalCost: Double = 0.0,
    val costCurrency: String = "CNY",
)

/** 会话文件夹（侧边栏「移动文件夹」目标）。 */
data class ChatFolder(
    val id: Long = 0L,
    val name: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    /** 绑定的开发项目名：文件夹内会话默认继续开发该项目（对应 Mychangwu 项目文件夹）。 */
    val boundProject: String = "",
)

/**
 * v0.1.96：沙盒项目（DataStore 与 conversations 同文件平级持久化，作为快选来源）。
 * dir 固定为相对 Mychangwu 的 `projects/<slug>/`；lastUsedAt 为空表示从未选用。
 */
data class SandboxProject(
    val name: String,
    val slug: String,
    val dir: String,
    val createdAt: Long = System.currentTimeMillis(),
    val lastUsedAt: Long? = null,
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
    /** 单次回复最大输出 tokens（来自模型配置/自动识别，未设置时回退全局默认）。 */
    val maxTokens: Int = 8192,
    /** 模型上下文窗口 tokens（0 = 未知，不裁剪历史；由模型配置/自动识别填充）。 */
    val contextTokens: Int = 0,
    /** 模型输入上限 tokens（0 = 跟随上下文窗口；参考 Aiqyll ModelContextPolicy 预留输出后的输入预算）。 */
    val inputTokens: Int = 0,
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
    /** 思考强度（空 = 不发送；none/minimal/low/medium/high/xhigh/max，按协议归一化）。 */
    val reasoningEffort: String = "",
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
    /** 上下文长度（tokens，0 = 未设置，跟随自动识别）。 */
    val contextTokens: Int = 0,
    /** 输入上限 tokens（0 = 跟随上下文窗口；参考 Aiqyll 总窗口/输入上限/输出上限三项独立设置）。 */
    val inputTokens: Int = 0,
    /** 最大输出 tokens（0 = 未设置，跟随自动识别）。 */
    val maxOutputTokens: Int = 0,
    /** 输入类型：text / text_image（文本和图片）。 */
    val inputTypes: String = "text",
    /** 是否支持思考/推理。 */
    val thinking: Boolean = false,
    /** 可选档位（low / medium / high / xhigh / max）。 */
    val thinkingLevels: List<String> = listOf("low", "medium", "high", "xhigh", "max"),
    /** 该模型的默认思考强度（空 = 不指定；会话内设置优先）。 */
    val defaultEffort: String = "",
    val updatedAt: Long = 0L,
) {
    val displayName: String get() = name.ifBlank { id }
    val supportsImage: Boolean get() = inputTypes == "text_image"
    val hasLimits: Boolean get() = contextTokens > 0 || inputTokens > 0 || maxOutputTokens > 0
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
    /** v0.4.0：本轮结算时间（余额胶囊 5 秒会话消耗提示的计时键，切换会话/重复消费重置）。 */
    val ts: Long = System.currentTimeMillis(),
    /** v0.5.3：本轮缓存命中的输入 token 数（计费分项：命中价远低于未命中价）。 */
    val cachedTokens: Int = 0,
) {
    val symbol: String
        get() = if (currency.equals("USD", ignoreCase = true)) "$" else "¥"
}

/** 一次 AI 调用/对话轮次的使用记录（使用统计：Token、金额、使用时间按日聚合）。 */
data class UsageRecord(
    val id: Long = 0L,
    val ts: Long = System.currentTimeMillis(),
    val model: String = "",
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val cost: Double = 0.0,
    val currency: String = "CNY",
    /** 本轮使用时长（毫秒）。 */
    val durationMs: Long = 0L,
    /** v0.5.3：缓存命中输入 token（老记录缺失按 0 处理）。 */
    val cachedTokens: Int = 0,
) {
    val totalTokens: Int get() = inputTokens + outputTokens
}

/** 云端余额（查询失败时由页面显示占位）。v0.2.02：补充可用状态与充值/赠送构成（对齐 Aiqyll 余额卡明细）。 */
data class Balance(
    val amount: Double,
    val currency: String = "CNY",
    val granted: Double? = null,
    val toppedUp: Double? = null,
    val available: Boolean = true,
    /** v0.4.0：服务商官方返回的累计消耗（如 OpenRouter total_usage；无此字段的服务商为 null）。 */
    val totalSpent: Double? = null,
) {
    val symbol: String
        get() = if (currency.equals("USD", ignoreCase = true)) "$" else "¥"
}

/** 对话引擎模式：云端可用；本地引擎为后续接入预留。 */
enum class EngineMode(val label: String) {
    CLOUD("云端 API"),
    LOCAL("本地引擎"),
}

/** 思考强度档位（空字符串 = 默认不指定）。 */
val ReasoningEffortOptions = listOf("" to "默认", "none" to "关闭", "low" to "低", "medium" to "中", "high" to "高", "xhigh" to "很高", "max" to "最高")

fun reasoningEffortLabel(value: String): String =
    ReasoningEffortOptions.firstOrNull { it.first == value.trim().lowercase() }?.second ?: "默认"

/**
 * 自定义主题配色（v0.1.53）：四个颜色槽位可分别点击调整并持久化；
 * 主色 = 主题色，强调色用于次要高亮，背景顶/背景底决定页面渐变。
 */
data class CustomThemeColors(
    val primary: Long = 0xFF4F6BEDL,
    val accent: Long = 0xFF7AA2FFL,
    val bgTop: Long = 0xFFF4F7FBL,
    val bgBottom: Long = 0xFFE7EEF9L,
) {
    /** 仍是初始默认配色（用户未改动过任一槽位）。 */
    val isDefault: Boolean
        get() = this == CustomThemeColors()
}

/**
 * 图片主题配色（v0.1.28）：从背景图 / 所选图片智能提取的主色、强调色与渐变底色 ARGB。
 * active = 已成功提取并可作为「图片主题」使用。
 */
data class ImageThemeColors(
    val primary: Long = 0xFF4F6BEDL,
    val accent: Long = 0xFF7AA2FFL,
    val bgTop: Long = 0xFFF4F7FBL,
    val bgBottom: Long = 0xFFE7EEF9L,
    val active: Boolean = false,
)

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
    /** 使用背景图提取主题色：开启后选择/更换背景图自动识别颜色并应用图片主题；关闭则保持当前配色。 */
    val extractTheme: Boolean = true,
) {
    val hasImage: Boolean get() = path.isNotBlank()
    val active: Boolean get() = enabled && path.isNotBlank()
    fun toneFor(dark: Boolean): Float = if (dark) dim else lighten
}

/**
 * 技能（Skills）：参考 Aiqyll 的 SKILL.md 技能体系（name/description/instructions）。
 * 启用的技能会在对话时注入系统提示，模型按技能指令执行；支持内置与自定义。
 */
data class SkillItem(
    val id: Long = 0L,
    val name: String = "",
    val description: String = "",
    val instructions: String = "",
    val enabled: Boolean = true,
    val builtin: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    /** 分类：plugin（插件：新建/导入）/ skill（内置技能）；页面用「插件 / Skills」双切换展示。 */
    val kind: String = "plugin",
)

/** MCP 服务器暴露的单个工具描述（tools/list 缓存）。 */
data class McpToolInfo(
    val name: String,
    val description: String = "",
    /** 原始 inputSchema JSON 字符串（展示/透传给模型参考）。 */
    val inputSchema: String = "",
    /** 单个工具开关（参考 Aiqyll disabledTools：关掉的工具不注入提示、也不允许被调用）。 */
    val enabled: Boolean = true,
)

/**
 * 远程 MCP 服务器配置（参考 Aiqyll McpServerConfig 的 HTTP 形态精简）：
 * Streamable HTTP 端点 + 自定义请求头 + 启用开关 + 最近一次连接状态与工具缓存。
 */
data class McpServer(
    val id: Long = 0L,
    val name: String = "",
    val url: String = "",
    /** 自定义请求头，每行 "Key: Value"。 */
    val headers: String = "",
    /** v0.6.6：访问令牌（可选）。非空且 headers 未显式配置 Authorization 时，作为 `Authorization: Bearer <token>` 发送。 */
    val token: String = "",
    /** 作用域：global（全局服务）/ project（项目服务），参考 Aiqyll McpScope。 */
    val scope: String = "global",
    val enabled: Boolean = true,
    val tools: List<McpToolInfo> = emptyList(),
    /** 最近一次连接状态文案（如「已连接 · 3 个工具」/「连接失败：…」）。 */
    val lastStatus: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    /** 内置服务标识（如 "locamcp"）：随包内置的本地 MCP 服务，由专用设置页管理、不参与普通删除/编辑。 */
    val builtin: String = "",
)

/**
 * 本地模型参数（替换原「生成参数」入口；本地推理引擎接入前仅保存配置）。
 * 参考本地 GGUF/llama.cpp 常用参数：模型文件、后端、线程数、上下文、最大输出、温度、Top-P。
 */
data class LocalModelConfig(
    val path: String = "",
    val backend: String = "cpu",
    val threads: Int = 4,
    val contextTokens: Int = 2048,
    val maxTokens: Int = 512,
    val temperature: Float = 0.7f,
    val topP: Float = 0.9f,
) {
    val isConfigured: Boolean get() = path.isNotBlank()
}

/** 扩展功能开关（通知 / 权限模式 / 悬浮球 / 防烧屏 / 后台运行 / 自动清理无效模型等），整体持久化。 */
data class FeatureSettings(
    /** 允许系统通知与顶部横幅。 */
    val notifyEnabled: Boolean = true,
    /** 一轮完成提醒。 */
    val notifyComplete: Boolean = true,
    /** 出错或被停下提醒。 */
    val notifyError: Boolean = true,
    /** 等你确认（工具调用/需要批准）提醒。 */
    val notifyConfirm: Boolean = true,
    /** 向你提问（AI 需要你回答）提醒。 */
    val notifyAsk: Boolean = true,
    /** 实时活动（状态栏/锁屏/灵动岛进度，Android 16 Live Updates 优先，其余回退应用内灵动岛）。 */
    val liveActivity: Boolean = true,
    /** 系统能力权限模式：auto / accessibility / shizuku / root（原手机控制开关已合并到内置逆向与系统能力）。 */
    val phoneMode: String = "auto",
    /** 防烧屏（移动像素点 + 轻微压暗，AMOLED 保护）。 */
    val burnInProtection: Boolean = false,
    /** 悬浮球（需要悬浮窗权限）。 */
    val floatingBall: Boolean = false,
    /** 后台运行（前台保活服务）。 */
    val backgroundRun: Boolean = false,
    /** 完全允许后台操作（v0.1.53）：更短看门狗、常驻唤醒锁/高性能网络锁、开机自启、引导加入电池优化白名单。 */
    val backgroundFull: Boolean = false,
    /** 拉取模型后自动移除无效模型。 */
    val autoPruneModels: Boolean = true,
    /** 思考过程翻译（切换思考行显示为中文提示 / 原文）。 */
    val thinkingTranslate: Boolean = false,
    /** 左下角模式（v0.3.07 三档）：risk=默认（按风险弹窗）/ plan=计划（先计划再输出，工具调用仍弹窗）/ none=危险（全部工具调用默认同意无需询问；兼容旧 "all"→plan）。 */
    val askMode: String = "risk",
    /** v0.1.92：DeepSeek 余额预警阈值（<=0 关闭；余额低于该值时点击余额可跳转官方充值页）。 */
    val balanceAlertLow: Double = 0.0,
    /** v0.1.93：模型路由开关（简单任务/日志分诊/错误归类 → 轻量小模型；复杂推理 → 当前云端大模型）。 */
    val modelRouteEnabled: Boolean = false,
    val modelRouteSimple: String = "",
    /** v0.3.12：轻量路由目标模型所属的供应商配置 id（0 = 未指定，按模型名在所有已配置供应商中查找）。 */
    val modelRouteSimpleProvider: Long = 0L,
    /** v0.1.94：语音识别方式 auto=系统优先失败切内置 / builtin=始终内置录音转写 / system=仅系统。 */
    val speechEngine: String = "auto",
    /** v0.1.94：内置语音识别转写接口（兼容 OpenAI /audio/transcriptions；留空复用当前云端配置）。 */
    val asrBaseUrl: String = "",
    val asrApiKey: String = "",
    val asrModel: String = "",
    /** v0.3.00（11/A5）：本地文件访问总开关，默认关闭；关闭时 AI 仅能访问当前项目工作区。 */
    val localFileAccess: Boolean = false,
    /** v0.3.00（11/A6）：device_shell 独立开关，默认关闭。 */
    val deviceShellEnabled: Boolean = false,
    /** v0.3.00（12）：后台只读读取当前屏幕开关，默认关闭。 */
    val backgroundScreenRead: Boolean = false,
    /** v0.3.00（15）：全自动持续执行（段界自动续接），默认开启。 */
    val autoRunEnabled: Boolean = true,
)

/** v0.1.92：「个性」内置默认提示词（可在设置中修改，留空使用本默认值）。 */
const val DEFAULT_PERSONA_PROMPT =
    "你是沐云杪AI，一个安静、可靠的个人 AI 助手。使用简体中文回复，结论先行、表达精简；不编造未验证的结果，不把计划或承诺当作已完成。直接以正文开头，未配置称呼时不要使用任何泛称或称呼前缀。"

/** v0.1.92：「个性」设置：称呼之外的自定义项（语音播报声音、导入声音、默认提示词覆盖）。 */
data class PersonaConfig(
    /** 系统 TTS 声音名称（空 = 自动简体中文/系统默认）。 */
    val voiceName: String = "",
    /** 导入的自定义播报音频路径（空 = 使用系统 TTS 合成）。 */
    val importedVoicePath: String = "",
    val importedVoiceName: String = "",
    /** 覆盖内置默认提示词（空 = 使用内置默认）。 */
    val basePrompt: String = "",
)

/** 酒馆角色卡（SillyTavern 风格：名称、人设、开场白、场景）。 */
data class TavernCard(
    val id: Long = 0L,
    val name: String = "",
    val persona: String = "",
    val greeting: String = "",
    val scenario: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

/** 一次子代理执行记录。 */
data class SubAgentRun(
    val id: Long = 0L,
    val role: String = "researcher",
    val roleName: String = "",
    val task: String = "",
    val result: String = "",
    val ok: Boolean = true,
    val ts: Long = System.currentTimeMillis(),
)

/** 一次性 Toast 消息（id 便于同文案重复触发）。 */
data class ToastMsg(val id: Long, val text: String)

/** 知识库可用的标签。 */
val NoteTags = listOf("灵感", "工作", "生活", "学习")

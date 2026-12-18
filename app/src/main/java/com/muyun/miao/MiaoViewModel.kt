package com.muyun.miao

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.muyun.miao.core.ai.ChatChunk
import com.muyun.miao.core.ai.ChatTurn
import com.muyun.miao.core.ai.CloudChatService
import com.muyun.miao.core.ai.CostEstimator
import com.muyun.miao.core.ai.ModelCatalog
import com.muyun.miao.core.ai.McpCallOutcome
import com.muyun.miao.core.ai.McpService
import com.muyun.miao.core.ai.PendingLocalEngine
import com.muyun.miao.core.data.MiaoStore
import com.muyun.miao.core.dev.DevCall
import com.muyun.miao.core.dev.DevSandbox
import com.muyun.miao.core.dev.DevToolResult
import com.muyun.miao.core.dev.DataWorkspace
import com.muyun.miao.core.dev.BuiltinPermissionSnapshot
import com.muyun.miao.core.dev.BuiltinPermissions
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.dev.LocAmcpCatalog
import com.muyun.miao.core.dev.LocAmcpServer
import com.muyun.miao.core.dev.ReplyArtifacts
import com.muyun.miao.core.dev.SubAgents
import com.muyun.miao.core.dev.WebBrowser
import com.muyun.miao.core.device.FeatureServices
import com.muyun.miao.core.device.KeepAliveHelper
import com.muyun.miao.core.device.MiaoLiveActivity
import com.muyun.miao.core.device.MiaoNotificationCenter
import com.muyun.miao.core.device.MiaoServices
import com.muyun.miao.core.device.PhoneControl
import com.muyun.miao.core.device.antburnin.applyAntiBurnMode
import com.muyun.miao.core.device.overlay.OverlayPhase
import com.muyun.miao.core.device.overlay.OverlayPolicy
import com.muyun.miao.core.ui.ImageThemeExtractor
import com.muyun.miao.core.ui.MiaoThemeState
import com.muyun.miao.core.model.AiConfig
import com.muyun.miao.core.model.AiModelConfig
import com.muyun.miao.core.model.AiProvider
import com.muyun.miao.core.model.Balance
import com.muyun.miao.core.model.ChatFolder
import com.muyun.miao.core.model.ChatMessage
import com.muyun.miao.core.model.Conversation
import com.muyun.miao.core.model.EngineMode
import com.muyun.miao.core.model.FeatureSettings
import com.muyun.miao.core.model.ImageThemeColors
import com.muyun.miao.core.model.LocalModelConfig
import com.muyun.miao.core.model.McpServer
import com.muyun.miao.core.model.McpToolInfo
import com.muyun.miao.core.model.Note
import com.muyun.miao.core.model.SkillItem
import com.muyun.miao.core.model.SubAgentRun
import com.muyun.miao.core.model.TavernCard
import com.muyun.miao.core.model.ToastMsg
import com.muyun.miao.core.model.TodoItem
import com.muyun.miao.core.model.TurnCost
import com.muyun.miao.core.model.UsageRecord
import com.muyun.miao.core.model.UserMemory
import com.muyun.miao.core.model.WallpaperConfig
import com.muyun.miao.core.ai.CloudProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 应用级 UI 状态（单 StateFlow，所有页面订阅）。
 * 会话历史保存在 conversations 中，messages 始终指向当前会话，旧页面代码无需改动。
 */
data class MiaoUiState(
    val loaded: Boolean = false,
    /** 常规页笔记（与知识库分离）。 */
    val notes: List<Note> = emptyList(),
    /** 知识库条目（抽屉/设置知识库入口使用，与笔记各自独立存储）。 */
    val knowledge: List<Note> = emptyList(),
    val todos: List<TodoItem> = emptyList(),
    val conversations: List<Conversation> = emptyList(),
    /** 会话文件夹（移动文件夹目标）。 */
    val folders: List<ChatFolder> = emptyList(),
    val currentConversationId: Long = 0L,
    /** 多供应商配置（参考 Aiqyll：每个供应商可启用、带模型列表与当前模型）。 */
    val providers: List<AiProvider> = emptyList(),
    val activeProviderId: Long = 0L,
    /** 全局生成参数（对所有供应商生效）。 */
    val temperature: Float = 0.7f,
    val maxTokens: Int = 8192,
    val customPrompt: String = "",
    /** 主题模式：light / dark / system；customThemeColor 为自定义主色 ARGB。 */
    val themeMode: String = "light",
    val customThemeColor: Long = 0xFF4F6BEDL,
    val themeId: String = "mist",
    /** 自定义背景图配置（参考 dsh-Go 壁纸：取景 / 模糊 / 提亮压暗 / 文字清晰保护）。 */
    val wallpaper: WallpaperConfig = WallpaperConfig(),
    /** 图片主题配色（背景图/图片取色结果；themeId == "image" 时生效）。 */
    val imageTheme: ImageThemeColors = ImageThemeColors(),
    /** 技能（Skills）：启用后注入系统提示。 */
    val skills: List<SkillItem> = emptyList(),
    /** 引用技能弹层里置顶的技能名称（置顶排前）。 */
    val pinnedSkills: Set<String> = emptySet(),
    /** 远程 MCP 服务器（Streamable HTTP）：工具清单同时驱动对话内工具调用。 */
    val mcpServers: List<McpServer> = emptyList(),
    /** 本地模型参数（原「生成参数」入口改为本地模型设置）。 */
    val localModel: LocalModelConfig = LocalModelConfig(),
    /** 使用统计记录：每次 AI 对话轮次的 Token、费用与使用时长。 */
    val usageRecords: List<UsageRecord> = emptyList(),
    /** 每日应用使用时长（key = yyyy-MM-dd，value = 毫秒；使用统计「每日使用应用时间」）。 */
    val appUsage: Map<String, Long> = emptyMap(),
    val memoryEnabled: Boolean = true,
    val showReasoning: Boolean = true,
    val lastMode: String = "chat",
    val lastScreen: String = "chat",
    val daysUsed: Int = 1,
    val engineMode: EngineMode = EngineMode.CLOUD,
    val streaming: Boolean = false,
    val models: List<String> = emptyList(),
    val modelsLoading: Boolean = false,
    val modelsError: String = "",
    val userMemory: UserMemory = UserMemory(),
    val balance: Balance? = null,
    val balanceLoading: Boolean = false,
    val balanceError: String = "",
    val lastTurnCost: TurnCost? = null,
    /** 每次保存 AI 设置自增：顶栏据此重新播放「模型名 3 秒 → 余额」。 */
    val configVersion: Int = 0,
    /** 提示词优化请求进行中（输入框优化按钮转圈）。 */
    val promptOptimizing: Boolean = false,
    /** 最近一次优化结果（ChatScreen 消费后写回输入框并清空）。 */
    val optimizedPrompt: String? = null,
    /** 扩展功能开关（通知 / 手机控制 / 悬浮球 / 防烧屏 / 后台运行等）。 */
    val features: FeatureSettings = FeatureSettings(),
    /** 开发工作台：计划模式（只给方案不改文件）。 */
    val planMode: Boolean = false,
    /** 当前/最近一轮任务开始时间与总耗时（开发工作台用时显示）。 */
    val taskStartedAt: Long = 0L,
    val lastTaskDurationMs: Long = 0L,
    /** 酒馆角色卡。 */
    val tavernCards: List<TavernCard> = emptyList(),
    /** 子代理执行记录（最近 30 条）。 */
    val subAgentRuns: List<SubAgentRun> = emptyList(),
    /** AI 通过内置浏览器请求打开的地址（消费后进入浏览器页）。 */
    val pendingBrowserUrl: String? = null,
    /** 任务进行中「排队完成后发送」的消息数量（v0.1.33）。 */
    val pendingQueueCount: Int = 0,
    val toast: ToastMsg? = null,
) {
    /** 当前会话（未创建时返回 null）。 */
    val currentConversation: Conversation?
        get() = conversations.firstOrNull { it.id == currentConversationId }

    /** 全局当前生效的供应商：active 指向的可用项，否则第一条已启用的可用项。 */
    val activeProvider: AiProvider?
        get() = providers.firstOrNull { it.id == activeProviderId && it.isConfigured }
            ?: providers.firstOrNull { it.isConfigured }

    /** 当前会话实际生效的供应商：会话覆盖优先，否则回退全局默认。 */
    val effectiveProvider: AiProvider?
        get() {
            val c = currentConversation
            val bound = c?.providerId?.takeIf { it != 0L }
                ?.let { id -> providers.firstOrNull { it.id == id && it.isConfigured } }
            return bound ?: activeProvider
        }

    /** 当前会话/顶栏/引擎统一读取的云端配置（会话模型/思考强度覆盖优先，否则 activeProvider + 全局参数）。 */
    val config: AiConfig
        get() {
            val p = effectiveProvider
            val c = currentConversation
            val model = c?.model?.takeIf { it.isNotBlank() } ?: p?.model.orEmpty()
            val protocol = p?.protocol ?: CloudProvider.OPENAI
            // v0.1.38：模型上限（上下文/最大输出/识图/思考）取模型配置，未设置时按模型名自动识别补齐
            val savedModelCfg = p?.modelConfigs?.firstOrNull { it.id == model }
            val merged = if (model.isNotBlank()) ModelCatalog.mergeConfig(model, protocol, savedModelCfg) else null
            val effort = c?.reasoningEffort?.takeIf { it.isNotBlank() }
                ?: savedModelCfg?.defaultEffort?.takeIf { it.isNotBlank() }
                ?: ""
            return AiConfig(
                provider = protocol,
                baseUrl = p?.baseUrl.orEmpty(),
                apiKey = p?.apiKey.orEmpty(),
                model = model,
                temperature = temperature,
                maxTokens = merged?.maxOutputTokens?.takeIf { it > 0 } ?: maxTokens,
                contextTokens = merged?.contextTokens ?: 0,
                customPrompt = customPrompt,
                fullUrl = p?.fullUrl ?: false,
                responseApi = p?.responseApi ?: false,
                cacheKey = p?.cacheKey ?: false,
                fallbackKeys = if (p?.multiKey == true) parseKeyLines(p.multiKeys) else emptyList(),
                customHeaders = parseHeaderLines(p?.customHeaders.orEmpty()),
                proxy = p?.proxy.orEmpty(),
                reasoningEffort = effort,
            )
        }

    /** 当前会话的消息（派生属性，保持现有页面与路由兼容）。 */
    val messages: List<ChatMessage>
        get() = conversations.firstOrNull { it.id == currentConversationId }?.messages ?: emptyList()
}

/** 多 Key 文本（每行/逗号分隔）解析为去重列表。 */
private fun parseKeyLines(text: String): List<String> =
    text.split('\n', ',', '，', ';').map { it.trim() }.filter { it.isNotBlank() }.distinct()

/** 自定义请求头文本（每行 "Name: Value"）解析为 Map。 */
private fun parseHeaderLines(text: String): Map<String, String> =
    text.lines().mapNotNull { line ->
        val idx = line.indexOf(':')
        if (idx <= 0) null else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
    }.filter { it.first.isNotBlank() }.toMap()

class MiaoViewModel(application: Application) : AndroidViewModel(application) {

    private val store = MiaoStore(application)
    private val _ui = MutableStateFlow(MiaoUiState())
    val ui: StateFlow<MiaoUiState> = _ui.asStateFlow()

    private var idSeed = System.currentTimeMillis() * 10
    private var toastSeed = 1L
    private var chatJob: Job? = null
    private var promptJob: Job? = null

    /** 聊天输入草稿：跨 Tab / 页面切换保留（不写盘；发送清空时同步置空）。 */
    var chatDraft: String = ""

    /** 插件/skills 列表当前分类（plugin / skill）：进入详情页返回后仍停留在原来的分类，不退回插件页。 */
    var skillsTab: String = "plugin"

    /** 上一次权限快照：用于权限从无到有时自动开启默认能力分组（逆向分析/文件系统/系统控制/网络部署）。 */
    @Volatile
    private var lastBuiltinSnapshot: BuiltinPermissionSnapshot? = null

    /** 任务进行中插话：正在结束当前生成以转入新要求（保留已完成上下文）。 */
    @Volatile
    private var steerAbortPending: Boolean = false

    /** 任务进行中「排队完成」的待发送消息（文本 + 主动技能）；当前任务正常结束后按序自动读取并继续开发。 */
    private val queuedSends = ArrayDeque<Pair<String, String?>>()
    private val queuedSendLock = Any()
    /** 插话打断时上一段生成已消耗的 token，带入下一次 sendMessage 合并计费。 */
    private var steerCarryIn = 0
    private var steerCarryOut = 0
    /** 最近一次非图片主题的配色 id（关闭背景图取色/移除背景图时回退）。 */
    private var lastNonImageTheme: String = "mist"

    private fun queuedCount(): Int = synchronized(queuedSendLock) { queuedSends.size }

    /** 会落盘/修改项目的工具：无项目时首次调用自动创建项目文件夹。 */
    private val DEV_PROJECT_TOOLS = setOf("write_file", "append_file", "make_dir")
    /** 需要自动带上当前项目名的既有文件工具（按当前会话/文件夹绑定项目解析）。 */
    private val DEV_USE_PROJECT_TOOLS = setOf("write_file", "append_file", "make_dir", "delete_file", "run", "preview", "read_file", "list_files")
    /** 单次任务最多连续工具调用次数（v0.1.42：72 → 120，整套 Android/APK 项目也能一次开发完）。 */
    private val DEV_MAX_CALLS = 120
    /** 普通对话假性停止自动催促的最大次数（v0.1.41；最多 2 次后交还用户）。 */
    private val MAX_FALSE_STOP_NUDGES = 2
    /** 开发任务自动续跑的最大次数（v0.1.42：分段开发/半途停下时程序自动接着干，最多 8 次）。 */
    private val MAX_DEV_AUTO_CONTINUES = 8

    init {
        viewModelScope.launch {
            val stored = store.load()
            val now = System.currentTimeMillis()
            val firstUse = if (stored.firstUseAt <= 0L) {
                store.saveFirstUse(now)
                now
            } else {
                stored.firstUseAt
            }
            val daysUsed = (((now - firstUse) / 86_400_000L).toInt() + 1).coerceAtLeast(1)
            val allIds = buildList {
                addAll(stored.notes.map { it.id })
                addAll(stored.knowledge.map { it.id })
                addAll(stored.todos.map { it.id })
                stored.conversations.forEach { c -> add(c.id); addAll(c.messages.map { it.id }) }
                addAll(stored.folders.map { it.id })
                addAll(stored.usageRecords.map { it.id })
                addAll(stored.tavernCards.map { it.id })
                addAll(stored.subAgentRuns.map { it.id })
            }
            idSeed = maxOf(idSeed, (allIds.maxOrNull() ?: 0L) + 1)
            val base = MiaoUiState(
                loaded = true,
                notes = stored.notes,
                knowledge = stored.knowledge,
                todos = stored.todos,
                conversations = stored.conversations,
                folders = stored.folders,
                currentConversationId = stored.currentConversationId,
                providers = stored.providers,
                activeProviderId = stored.activeProviderId,
                temperature = stored.temperature,
                maxTokens = stored.maxTokens,
                customPrompt = stored.customPrompt,
                themeMode = stored.themeMode,
                customThemeColor = stored.customThemeColor,
                themeId = stored.themeId,
                memoryEnabled = stored.memoryEnabled,
                showReasoning = stored.showReasoning,
                lastMode = stored.lastMode,
                lastScreen = stored.lastScreen,
                daysUsed = daysUsed,
                userMemory = stored.userMemory,
                engineMode = if (stored.engineMode == "local") EngineMode.LOCAL else EngineMode.CLOUD,
                wallpaper = if (stored.wallpaper.path.isNotBlank() && File(stored.wallpaper.path).exists()) {
                    stored.wallpaper
                } else {
                    stored.wallpaper.copy(path = "", enabled = false)
                },
                skills = if (stored.skills.isEmpty()) defaultSkills() else stored.skills,
                pinnedSkills = stored.pinnedSkills,
                imageTheme = stored.imageTheme,
                mcpServers = stored.mcpServers,
                localModel = stored.localModel,
                usageRecords = stored.usageRecords,
                appUsage = stored.appUsage,
                features = stored.features,
                subAgentRuns = stored.subAgentRuns,
                tavernCards = stored.tavernCards.ifEmpty { defaultTavernCards() },
            )
            // 首次使用或旧数据无记忆：按使用习惯自动生成一套用户记忆
            val memory = if (stored.userMemory.isBlank) {
                val generated = generateMemory(base, stored.userMemory)
                store.saveUserMemory(generated)
                generated
            } else {
                stored.userMemory
            }
            _ui.value = base.copy(userMemory = memory)
            lastNonImageTheme = stored.themeId.takeIf { it.isNotBlank() && it != "image" } ?: "mist"
            // 内置逆向与系统能力（逆向分析/系统控制/网络与部署）：自动准备，无需用户启动服务
            runCatching {
                val builtin = ensureLocAmcpEntry()
                if (builtin.enabled) {
                    viewModelScope.launch { startLocAmcp(auto = true) }
                }
            }
            // 迁移后的供应商配置落盘，后续启动直接读取新格式
            if (stored.providers.isNotEmpty()) {
                store.saveProviders(stored.providers, stored.activeProviderId)
            }
            // 首次启动内置技能落盘
            if (stored.skills.isEmpty()) {
                store.saveSkills(base.skills)
            }
            // 首次启动内置酒馆角色卡落盘 + 同步后台/悬浮球服务
            if (stored.tavernCards.isEmpty()) {
                store.saveTavernCards(base.tavernCards)
            }
            runCatching { FeatureServices.sync(getApplication(), base.features) }
            // 悬浮窗 ComposeView 跟随主界面主题（Aiqyll 移植）
            runCatching {
                MiaoThemeState.theme.value = Triple(base.themeId, base.themeMode, base.customThemeColor)
                MiaoThemeState.imageTheme.value = base.imageTheme
            }
            if (base.config.isConfigured) refreshBalance()
        }
        // 任务运行状态（Aiqyll TaskRuntimeState）+ 任务开始时兜底拉起防烧屏服务（即使之前被系统回收）
        viewModelScope.launch {
            ui.map { it.streaming || it.promptOptimizing }.distinctUntilChanged().collect { running ->
                runCatching {
                    MiaoServices.taskRuntimeState.setRunning(running)
                    if (running) {
                        val mode = MiaoServices.antiBurnInSettings.modeFlow.first()
                        applyAntiBurnMode(getApplication(), mode)
                    }
                }
            }
        }
        // 安装后首次启动自动生成 /storage/emulated/0/Mychangwu 及分类目录（无权限时回退应用专属目录）
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { DevWorkspace.ensureRoot(getApplication()) }
        }
    }

    private fun nextId(): Long = idSeed++

    private fun toast(text: String) {
        _ui.update { it.copy(toast = ToastMsg(toastSeed++, text)) }
    }

    fun consumeToast(id: Long) {
        _ui.update { if (it.toast?.id == id) it.copy(toast = null) else it }
    }

    private fun syncThemeState() {
        val st = _ui.value
        runCatching {
            MiaoThemeState.theme.value = Triple(st.themeId, st.themeMode, st.customThemeColor)
            MiaoThemeState.imageTheme.value = st.imageTheme
        }
    }

    // ---------------- 主题 / 偏好 / 上次页面 ----------------

    fun setTheme(id: String) {
        if (id == "image" && !_ui.value.imageTheme.active) {
            toast("请先选择背景图并开启「使用背景图提取主题色」")
            return
        }
        if (id != "image") {
            lastNonImageTheme = id
            // 手动选择预设/自定义配色时，关闭「使用背景图提取主题色」，避免更换背景图时覆盖手动配色
            if (_ui.value.wallpaper.extractTheme) updateWallpaper(_ui.value.wallpaper.copy(extractTheme = false))
        }
        _ui.update { it.copy(themeId = id) }
        viewModelScope.launch {
            store.saveTheme(id)
            syncThemeState()
        }
    }

    /** 外观模式：浅色 / 深色 / 跟随系统。 */
    fun setThemeMode(mode: String) {
        if (mode !in listOf("light", "dark", "system")) return
        _ui.update { it.copy(themeMode = mode) }
        viewModelScope.launch {
            store.saveThemeMode(mode)
            syncThemeState()
        }
    }

    /** 自定义主色（ARGB）：选中后自动切到自定义配色。 */
    fun setCustomColor(argb: Long) {
        lastNonImageTheme = "custom"
        if (_ui.value.wallpaper.extractTheme) updateWallpaper(_ui.value.wallpaper.copy(extractTheme = false))
        _ui.update { it.copy(themeId = "custom", customThemeColor = argb) }
        viewModelScope.launch {
            store.saveTheme("custom")
            store.saveCustomThemeColor(argb)
            syncThemeState()
        }
    }

    // ---------------- 自定义背景图（参考 dsh-Go 壁纸） ----------------

    private val wallpaperDir: File
        get() = File(getApplication<Application>().filesDir, "wallpaper")

    /** 从系统图片选择器导入背景图：复制到应用私有目录（≤15MB，校验可解码），并自动启用。 */
    fun importWallpaper(uri: Uri) {
        val wantTheme = _ui.value.wallpaper.extractTheme
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = wallpaperDir
                    if (!dir.exists() && !dir.mkdirs()) throw IllegalStateException("无法创建背景图目录")
                    val target = File(dir, "wallpaper_${System.currentTimeMillis()}.img")
                    val resolver = getApplication<Application>().contentResolver
                    resolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                total += n
                                if (total > 15L * 1024 * 1024) {
                                    throw IllegalStateException("图片超过 15MB，未导入")
                                }
                                out.write(buf, 0, n)
                            }
                            if (total <= 0L) throw IllegalStateException("无法读取所选图片")
                        }
                    } ?: throw IllegalStateException("无法读取所选图片")
                    val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(target.absolutePath, opts)
                    if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                        target.delete()
                        throw IllegalStateException("不支持的图片格式")
                    }
                    // 仅当「使用背景图提取主题色」开启时取色；关闭时只更换背景图
                    val extracted = if (wantTheme) ImageThemeExtractor.extract(target) else null
                    target to extracted
                }
            }
            result.onSuccess { (file, extracted) ->
                val oldPath = _ui.value.wallpaper.path
                val next = _ui.value.wallpaper.copy(path = file.absolutePath, enabled = true)
                if (wantTheme && extracted != null) {
                    _ui.update { it.copy(wallpaper = next, imageTheme = extracted, themeId = "image") }
                    store.saveWallpaper(next)
                    store.saveTheme("image")
                    store.saveImageTheme(extracted)
                    syncThemeState()
                    toast("背景图已启用，已自动提取图片颜色并应用主题色")
                } else {
                    _ui.update { it.copy(wallpaper = next) }
                    store.saveWallpaper(next)
                    toast(
                        if (!wantTheme) "背景图已启用（主题色提取已关闭，保持当前配色）"
                        else "背景图已启用，但未能识别图片颜色，保持当前配色",
                    )
                }
                if (oldPath.isNotBlank() && oldPath != file.absolutePath) {
                    runCatching { File(oldPath).delete() }
                }
            }.onFailure { e ->
                toast(e.message ?: "导入背景图失败")
            }
        }
    }

    /** 开关：是否使用背景图提取主题色（开启时立即按当前背景图取色并应用图片主题）。 */
    fun setWallpaperExtractTheme(enabled: Boolean) {
        val wp = _ui.value.wallpaper
        if (wp.extractTheme == enabled) return
        updateWallpaper(wp.copy(extractTheme = enabled))
        if (enabled) {
            val path = wp.path
            if (path.isBlank()) {
                toast("已开启：添加或更换背景图后会自动提取主题色")
                return
            }
            viewModelScope.launch {
                val extracted = withContext(Dispatchers.IO) { ImageThemeExtractor.extract(File(path)) }
                if (extracted != null && extracted.active) {
                    _ui.update { it.copy(imageTheme = extracted, themeId = "image") }
                    store.saveTheme("image")
                    store.saveImageTheme(extracted)
                    syncThemeState()
                    toast("已开启：已按背景图提取并应用主题色")
                } else {
                    toast("未能从背景图识别颜色，请更换图片")
                }
            }
        } else {
            if (_ui.value.themeId == "image") {
                val fallback = lastNonImageTheme
                _ui.update { it.copy(themeId = fallback) }
                viewModelScope.launch {
                    store.saveTheme(fallback)
                    syncThemeState()
                }
            }
            toast("已关闭背景图提取主题色，保持当前配色")
        }
    }

    private fun updateWallpaper(next: WallpaperConfig) {
        val clamped = next.copy(
            zoom = next.zoom.coerceIn(1f, 5f),
            alignX = next.alignX.coerceIn(-1f, 1f),
            alignY = next.alignY.coerceIn(-1f, 1f),
            blur = next.blur.coerceIn(0f, 1f),
            lighten = next.lighten.coerceIn(0f, 1f),
            dim = next.dim.coerceIn(0f, 1f),
        )
        if (clamped == _ui.value.wallpaper) return
        _ui.update { it.copy(wallpaper = clamped) }
        viewModelScope.launch { store.saveWallpaper(clamped) }
    }

    fun setWallpaperEnabled(enabled: Boolean) {
        if (enabled && _ui.value.wallpaper.path.isBlank()) {
            toast("请先选择一张背景图")
            return
        }
        updateWallpaper(_ui.value.wallpaper.copy(enabled = enabled))
        toast(if (enabled) "已启用自定义背景图" else "已关闭背景图，恢复默认背景")
    }

    fun setWallpaperFrame(zoom: Float, alignX: Float, alignY: Float) {
        val cur = _ui.value.wallpaper
        updateWallpaper(cur.copy(zoom = zoom, alignX = alignX, alignY = alignY))
    }

    fun setWallpaperBlur(value: Float) {
        updateWallpaper(_ui.value.wallpaper.copy(blur = value))
    }

    /** 浅色模式调「提亮」，深色模式调「压暗」。 */
    fun setWallpaperTone(dark: Boolean, value: Float) {
        val cur = _ui.value.wallpaper
        updateWallpaper(if (dark) cur.copy(dim = value) else cur.copy(lighten = value))
    }

    fun setWallpaperGuard(enabled: Boolean) {
        updateWallpaper(_ui.value.wallpaper.copy(guard = enabled))
    }

    fun removeWallpaper() {
        val oldPath = _ui.value.wallpaper.path
        updateWallpaper(_ui.value.wallpaper.copy(path = "", enabled = false))
        if (oldPath.isNotBlank()) {
            viewModelScope.launch(Dispatchers.IO) { runCatching { File(oldPath).delete() } }
        }
        if (_ui.value.themeId == "image") {
            val fallback = lastNonImageTheme
            _ui.update { it.copy(themeId = fallback) }
            viewModelScope.launch {
                store.saveTheme(fallback)
                syncThemeState()
            }
        }
        toast("已移除自定义背景图")
    }

    // ---------------- 技能 Skills（参考 Aiqyll 技能体系） ----------------

    private fun defaultSkills(now: Long = System.currentTimeMillis()): List<SkillItem> = listOf(
        SkillItem(
            id = 101L,
            name = "总结提炼",
            description = "整理长文、会议记录或聊天内容为要点与行动项",
            instructions = "先一句话给出核心结论；再用 3–6 条要点概括关键信息；如有待办或下一步行动单独列出；不编造原文没有的信息。",
            builtin = true,
            kind = "skill",
            enabled = true,
            updatedAt = now,
        ),
        SkillItem(
            id = 102L,
            name = "写作润色",
            description = "润色文字、调整语气、精简表达",
            instructions = "保留原意与事实，先直接给出润色后的完整版本；如需说明改动，只用 1–3 条简短要点指出主要修改；语言自然克制，避免空话套话。",
            builtin = true,
            kind = "skill",
            enabled = true,
            updatedAt = now,
        ),
        SkillItem(
            id = 103L,
            name = "代码助手",
            description = "解释代码、排查错误、给出可直接使用的修改",
            instructions = "先给结论或原因，再给可直接复制运行的完整代码；指出关键修改行与注意事项；不确定的 API/路径要明确标注，不要编造。",
            builtin = true,
            kind = "skill",
            enabled = true,
            updatedAt = now,
        ),
        SkillItem(
            id = 104L,
            name = "学习规划",
            description = "拆解学习目标、制定阶段计划与复习节奏",
            instructions = "把目标拆成可执行的阶段与每日任务（含时长建议）；指出先修知识与常见误区；给出检验学习效果的小练习或自测问题。",
            builtin = true,
            kind = "skill",
            enabled = true,
            updatedAt = now,
        ),
    )

    private fun persistSkills() {
        val snapshot = _ui.value.skills
        viewModelScope.launch { store.saveSkills(snapshot) }
    }

    fun saveSkill(item: SkillItem): Boolean {
        val name = item.name.trim().take(24)
        val desc = item.description.trim().take(120)
        val instructions = item.instructions.trim().take(8000)
        if (name.isBlank()) {
            toast("插件名称不能为空")
            return false
        }
        if (instructions.isBlank()) {
            toast("插件指令不能为空")
            return false
        }
        val st = _ui.value
        if (st.skills.any { it.id != item.id && it.name.equals(name, ignoreCase = true) }) {
            toast("已有同名插件")
            return false
        }
        val id = if (item.id == 0L) nextId() else item.id
        val saved = item.copy(
            id = id,
            name = name,
            description = desc,
            instructions = instructions,
            updatedAt = System.currentTimeMillis(),
            // 只允许两种分类：内置技能归 skill，其余（新建/导入）一律插件
            kind = if (item.kind == "skill" || item.builtin) "skill" else "plugin",
        )
        val list = if (st.skills.any { it.id == id }) {
            st.skills.map { if (it.id == id) saved else it }
        } else {
            st.skills + saved
        }
        _ui.update { it.copy(skills = list) }
        persistSkills()
        toast(if (item.id == 0L) "已添加插件" else "插件已保存")
        return true
    }

    fun toggleSkill(id: Long, enabled: Boolean) {
        val updated = _ui.value.skills.map { if (it.id == id) it.copy(enabled = enabled) else it }
        _ui.update { it.copy(skills = updated) }
        persistSkills()
        toast(if (enabled) "已启用插件" else "已停用插件")
    }

    fun deleteSkill(id: Long) {
        deleteSkills(listOf(id))
    }

    /** 批量删除/卸载 plugins 与 skills（列表长按多选）。 */
    fun deleteSkills(ids: Collection<Long>) {
        val target = ids.toSet()
        if (target.isEmpty()) return
        val removed = _ui.value.skills.count { it.id in target }
        if (removed == 0) return
        _ui.update { it.copy(skills = it.skills.filterNot { s -> s.id in target }) }
        persistSkills()
        toast("已卸载 $removed 项插件 / Skills")
    }

    /** 恢复内置技能（保留自定义技能；已改过的同名内置技能会被还原）。 */
    fun restoreBuiltinSkills() {
        val custom = _ui.value.skills.filterNot { it.builtin }
        val list = defaultSkills() + custom
        _ui.update { it.copy(skills = list) }
        persistSkills()
        toast("已恢复内置插件")
    }

    /**
     * 导入插件（来自 Markdown / ZIP / 文件夹）：不管一个包/文件夹里分了多少个 SKILL.md，
     * 都合并归为**同一个插件**（插件就是插件），自动启用、同名追加序号并落盘。
     */
    fun importSkills(candidates: List<SkillItem>): Int {
        val valid = candidates.filter { it.instructions.isNotBlank() }
        if (valid.isEmpty()) {
            toast("没有可导入的插件内容")
            return 0
        }
        val first = valid.first()
        val mergedInstructions = if (valid.size == 1) {
            first.instructions.trim()
        } else {
            valid.joinToString("\n\n") { k ->
                "## ${k.name.ifBlank { "未命名技能" }}\n${k.instructions.trim()}"
            }
        }.take(8000)
        val st = _ui.value
        val names = st.skills.map { it.name.lowercase() }.toMutableSet()
        val base = first.name.trim().take(24).ifBlank { "导入插件" }
        var name = base
        var n = 2
        while (name.lowercase() in names) {
            val suffix = " ($n)"
            name = base.take((24 - suffix.length).coerceAtLeast(1)) + suffix
            n++
        }
        val added = SkillItem(
            id = nextId(),
            name = name,
            description = first.description.trim().take(120).ifBlank {
                if (valid.size > 1) "导入技能包 · 含 ${valid.size} 个技能" else ""
            },
            instructions = mergedInstructions,
            enabled = true,
            builtin = false,
            updatedAt = System.currentTimeMillis(),
            kind = "skill",
        )
        val list = st.skills + added
        _ui.update { it.copy(skills = list) }
        persistSkills()
        toast("已导入 Skills「$name」")
        return 1
    }

    // ---------------- MCP 服务器（参考 Aiqyll MCP 配置/连接） ----------------

    private fun persistMcpServers() {
        val snapshot = _ui.value.mcpServers
        viewModelScope.launch { store.saveMcpServers(snapshot) }
    }

    private fun updateMcpServer(id: Long, transform: (McpServer) -> McpServer) {
        val updated = _ui.value.mcpServers.map { if (it.id == id) transform(it) else it }
        _ui.update { it.copy(mcpServers = updated) }
        persistMcpServers()
    }

    fun saveMcpServer(server: McpServer, autoTest: Boolean = true): Boolean {
        if (server.builtin == "locamcp") {
            toast("逆向与系统控制为内置能力，请在「设置 → 设备控制与权限」页管理")
            return false
        }
        val name = server.name.trim().take(32)
        val url = server.url.trim()
        if (name.isBlank()) {
            toast("服务器名称不能为空")
            return false
        }
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            toast("请填写 http:// 或 https:// 开头的 MCP 地址")
            return false
        }
        val st = _ui.value
        if (st.mcpServers.any { it.id != server.id && it.name.equals(name, ignoreCase = true) }) {
            toast("已有同名 MCP 服务器")
            return false
        }
        val id = if (server.id == 0L) nextId() else server.id
        val existed = st.mcpServers.any { it.id == id }
        val saved = server.copy(
            id = id,
            name = name,
            url = url,
            headers = server.headers.trim(),
            scope = if (server.scope == "project") "project" else "global",
            lastStatus = if (existed) server.lastStatus else "",
            updatedAt = System.currentTimeMillis(),
        )
        val list = if (existed) st.mcpServers.map { if (it.id == id) saved else it } else st.mcpServers + saved
        _ui.update { it.copy(mcpServers = list) }
        persistMcpServers()
        toast(if (server.id == 0L) "已添加 MCP 服务器" else "MCP 服务器已保存")
        if (autoTest && saved.enabled) testMcpServer(id)
        return true
    }

    fun deleteMcpServer(id: Long) {
        if (_ui.value.mcpServers.any { it.id == id && it.builtin == "locamcp" }) {
            toast("逆向与系统控制为内置能力，不可删除，可在「设置 → 设备控制与权限」页关闭")
            return
        }
        val updated = _ui.value.mcpServers.filterNot { it.id == id }
        _ui.update { it.copy(mcpServers = updated) }
        persistMcpServers()
        toast("MCP 服务器已删除")
    }

    fun toggleMcpServer(id: Long, enabled: Boolean) {
        if (_ui.value.mcpServers.any { it.id == id && it.builtin == "locamcp" }) {
            toggleLocAmcp(enabled)
            return
        }
        updateMcpServer(id) { it.copy(enabled = enabled) }
        toast(if (enabled) "已启用 MCP 服务器" else "已停用 MCP 服务器")
        if (enabled) testMcpServer(id)
    }

    // ---------------- 内置逆向与系统控制（逆向分析 / 系统控制 / 网络与部署） ----------------

    /** 从已保存请求头中读取 Bearer Token（沿用旧 Token，避免重启后配置失效）。 */
    private fun bearerTokenOf(headers: String): String =
        headers.lineSequence()
            .firstOrNull { it.trim().startsWith("Authorization:", ignoreCase = true) }
            ?.substringAfter("Bearer", "")
            ?.trim()
            .orEmpty()

    /** 确保内置能力条目存在并同步内部地址/鉴权头（仅内部实现，不作为 MCP 服务展示）。 */
    private fun ensureLocAmcpEntry(): McpServer {
        val existing = _ui.value.mcpServers.firstOrNull { it.builtin == "locamcp" }
        if (existing != null) {
            val savedToken = bearerTokenOf(existing.headers)
            if (savedToken.isNotBlank()) LocAmcpServer.adoptToken(savedToken)
            val headers = LocAmcpServer.headerLine()
            val fixed = existing.copy(
                name = "内置工具",
                url = LocAmcpServer.baseUrl(),
                headers = headers,
                builtin = "locamcp",
                scope = "global",
            )
            if (fixed != existing) {
                _ui.update { st ->
                    st.copy(mcpServers = st.mcpServers.map { if (it.id == fixed.id) fixed else it })
                }
                persistMcpServers()
            }
            return fixed
        }
        val headers = LocAmcpServer.headerLine()
        val created = McpServer(
            id = nextId(),
            name = "内置工具",
            url = LocAmcpServer.baseUrl(),
            headers = headers,
            scope = "global",
            enabled = true,
            lastStatus = "内置 · 待初始化",
            builtin = "locamcp",
        )
        _ui.update { it.copy(mcpServers = it.mcpServers + created) }
        persistMcpServers()
        return created
    }

    fun locamcpEntry(): McpServer? = _ui.value.mcpServers.firstOrNull { it.builtin == "locamcp" }

    private suspend fun builtinSnapshot(): BuiltinPermissionSnapshot =
        withContext(Dispatchers.IO) {
            BuiltinPermissions.snapshot(getApplication(), detectRoot = true)
        }

    /** 内置能力默认启用策略：核心逆向/文件/系统/网络部署默认开启，但无权限的分组强制关闭。 */
    private fun defaultLocAmcpEnabled(toolName: String, snap: BuiltinPermissionSnapshot): Boolean {
        val cat = LocAmcpCatalog.categoryOf(toolName)
        val base = cat == LocAmcpCatalog.REVERSE || cat == LocAmcpCatalog.FILES ||
            cat == LocAmcpCatalog.SYSTEM || cat == LocAmcpCatalog.NETDEPLOY
        return base && BuiltinPermissions.accessFor(cat, snap).granted
    }

    /** 确保内置工具引擎已就绪并加载工具清单（自动启动与拉取，用户无需手动操作）。 */
    private suspend fun ensureLocAmcpReady(): McpServer? {
        val app = getApplication<Application>()
        val entry = ensureLocAmcpEntry()
        if (!LocAmcpServer.state.value.running) {
            val started = withContext(Dispatchers.IO) { LocAmcpServer.start(app) }
            if (started.isFailure) {
                val msg = started.exceptionOrNull()?.message ?: "未知错误"
                updateMcpServer(entry.id) { it.copy(lastStatus = "初始化失败：$msg") }
                return null
            }
        }
        val cur = locamcpEntry() ?: entry
        if (cur.tools.isNotEmpty()) return cur
        val srv = cur.copy(url = LocAmcpServer.baseUrl(), headers = LocAmcpServer.headerLine())
        val tools = McpService.listTools(srv).getOrElse { e ->
            updateMcpServer(entry.id) { it.copy(lastStatus = "工具加载失败：${e.message ?: "未知错误"}") }
            return null
        }
        val snap = builtinSnapshot()
        updateMcpServer(entry.id) { s ->
            val previous = s.tools.associateBy { it.name }
            val next = tools.map { t ->
                val cat = LocAmcpCatalog.categoryOf(t.name)
                val allowed = BuiltinPermissions.accessFor(cat, snap).granted
                val keep = previous[t.name]?.enabled
                t.copy(enabled = allowed && (keep ?: defaultLocAmcpEnabled(t.name, snap)))
            }
            s.copy(
                enabled = true,
                tools = next,
                url = LocAmcpServer.baseUrl(),
                headers = LocAmcpServer.headerLine(),
                lastStatus = "已就绪 · ${next.size} 个工具",
            )
        }
        return locamcpEntry()
    }

    /** 开启内置能力：自动准备引擎与工具清单（无需手动启动服务）。 */
    fun startLocAmcp(auto: Boolean = false) {
        viewModelScope.launch {
            val entry = ensureLocAmcpEntry()
            updateMcpServer(entry.id) { it.copy(enabled = true, lastStatus = "正在初始化内置工具…") }
            val ready = ensureLocAmcpReady()
            if (ready == null) {
                val msg = locamcpEntry()?.lastStatus.orEmpty().ifBlank { "初始化失败" }
                updateMcpServer(entry.id) { it.copy(enabled = false, lastStatus = msg) }
                if (!auto) toast("内置能力初始化失败：$msg")
                return@launch
            }
            val enabledCount = ready.tools.count { it.enabled }
            if (!auto) toast("已启用内置能力：${ready.tools.size} 个工具，其中 $enabledCount 个已按权限开启")
        }
    }

    fun stopLocAmcp() {
        LocAmcpServer.stop()
        locamcpEntry()?.let { entry ->
            updateMcpServer(entry.id) { it.copy(enabled = false, lastStatus = "已关闭") }
        }
        toast("已关闭内置逆向与系统能力")
    }

    fun toggleLocAmcp(enabled: Boolean) {
        ensureLocAmcpEntry()
        if (enabled) startLocAmcp() else stopLocAmcp()
    }

    fun restartLocAmcp() {
        ensureLocAmcpEntry()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { LocAmcpServer.stop() }
            val entry = ensureLocAmcpEntry()
            updateMcpServer(entry.id) { it.copy(enabled = true, lastStatus = "正在初始化内置工具…") }
            ensureLocAmcpReady()
        }
    }

    /** 重新识别内置工具清单（保留已有分组开关状态，并按权限过滤）。 */
    fun refreshLocAmcpTools() {
        viewModelScope.launch {
            val entry = ensureLocAmcpEntry()
            updateMcpServer(entry.id) { it.copy(lastStatus = "正在重新识别内置工具…") }
            if (!LocAmcpServer.state.value.running) {
                val started = withContext(Dispatchers.IO) { LocAmcpServer.start(getApplication()) }
                if (started.isFailure) {
                    val msg = started.exceptionOrNull()?.message ?: "未知错误"
                    updateMcpServer(entry.id) { it.copy(lastStatus = "初始化失败：$msg") }
                    toast("内置能力初始化失败：$msg")
                    return@launch
                }
            }
            val srv = (locamcpEntry() ?: entry).copy(url = LocAmcpServer.baseUrl(), headers = LocAmcpServer.headerLine())
            McpService.listTools(srv).onSuccess { tools ->
                val snap = builtinSnapshot()
                updateMcpServer(entry.id) { cur ->
                    val previous = cur.tools.associateBy { it.name }
                    val merged = tools.map { t ->
                        val cat = LocAmcpCatalog.categoryOf(t.name)
                        val allowed = BuiltinPermissions.accessFor(cat, snap).granted
                        val keep = previous[t.name]?.enabled
                        t.copy(enabled = allowed && (keep ?: defaultLocAmcpEnabled(t.name, snap)))
                    }
                    cur.copy(
                        tools = merged,
                        url = LocAmcpServer.baseUrl(),
                        headers = LocAmcpServer.headerLine(),
                        lastStatus = "已就绪 · ${merged.size} 个工具",
                    )
                }
                toast("已重新识别内置工具：${tools.size} 个")
            }.onFailure { e ->
                updateMcpServer(entry.id) { it.copy(lastStatus = "工具加载失败：${e.message ?: "未知错误"}") }
                toast("内置工具加载失败：${e.message ?: "未知错误"}")
            }
        }
    }

    /** 按分类批量开启/关闭内置能力分组（开启前校验所需权限：无权限不可开启并给出清晰提示）。 */
    fun setLocAmcpCategoryEnabled(category: String, enabled: Boolean) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            if (enabled) {
                val snap = withContext(Dispatchers.IO) {
                    BuiltinPermissions.snapshot(app, detectRoot = BuiltinPermissions.needsRootProbe(category))
                }
                val reason = BuiltinPermissions.missingReason(category, snap)
                if (reason != null) {
                    applyLocAmcpCategory(category, false)
                    toast(reason)
                    return@launch
                }
            }
            val entry = ensureLocAmcpEntry()
            if (enabled && (entry.tools.isEmpty() || !LocAmcpServer.state.value.running)) {
                val ready = ensureLocAmcpReady()
                if (ready == null) {
                    toast("内置工具初始化失败，请稍后重试")
                    return@launch
                }
            }
            applyLocAmcpCategory(category, enabled)
        }
    }

    private fun applyLocAmcpCategory(category: String, enabled: Boolean): Int {
        val entry = locamcpEntry() ?: return 0
        var changed = 0
        updateMcpServer(entry.id) { cur ->
            val tools = cur.tools.map { t ->
                if (LocAmcpCatalog.categoryOf(t.name) == category) {
                    if (t.enabled != enabled) changed++
                    t.copy(enabled = enabled)
                } else t
            }
            cur.copy(tools = tools)
        }
        if (changed > 0) toast(if (enabled) "已开启「$category」相关 $changed 个工具" else "已关闭「$category」相关 $changed 个工具")
        return changed
    }

    /**
     * 权限变化后同步：
     * - 权限被收回：对应分组自动关闭（无权限不可开启）；
     * - 权限新满足（或首次同步）：自动开启默认分组（逆向分析 / 文件系统 / 系统控制 / 网络与部署），
     *   用户手动关闭的分组不会在后续同步中被重新打开。
     */
    fun syncBuiltinPermissions() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val snap = withContext(Dispatchers.IO) { BuiltinPermissions.snapshot(app, detectRoot = true) }
            val prev = lastBuiltinSnapshot
            lastBuiltinSnapshot = snap
            val cur = locamcpEntry() ?: return@launch
            if (cur.tools.isEmpty()) return@launch
            val next = cur.tools.map { t ->
                val cat = LocAmcpCatalog.categoryOf(t.name)
                val nowAllowed = BuiltinPermissions.accessFor(cat, snap).granted
                val wasAllowed = prev != null && BuiltinPermissions.accessFor(cat, prev).granted
                val autoDefault = cat == LocAmcpCatalog.REVERSE || cat == LocAmcpCatalog.FILES ||
                    cat == LocAmcpCatalog.SYSTEM || cat == LocAmcpCatalog.NETDEPLOY
                val newlySatisfied = nowAllowed && (prev == null || !wasAllowed) && autoDefault
                when {
                    !nowAllowed -> t.copy(enabled = false)
                    newlySatisfied -> t.copy(enabled = true)
                    else -> t
                }
            }
            if (next != cur.tools) updateMcpServer(cur.id) { it.copy(tools = next) }
        }
    }

    /** 单独开关某个 MCP 工具（关掉后不注入提示，也不允许在对话中被调用）。 */
    fun toggleMcpTool(serverId: Long, toolName: String, enabled: Boolean) {
        var found = false
        updateMcpServer(serverId) { server ->
            val tools = server.tools.map { t ->
                if (t.name == toolName) {
                    found = true
                    t.copy(enabled = enabled)
                } else {
                    t
                }
            }
            server.copy(tools = tools)
        }
        if (found) toast(if (enabled) "已启用工具「$toolName」" else "已停用工具「$toolName」")
    }

    /** 连接 MCP 服务器：initialize → initialized → tools/list，成功后缓存工具清单。 */
    fun testMcpServer(id: Long) {
        val server = _ui.value.mcpServers.firstOrNull { it.id == id } ?: return
        if (server.url.isBlank()) {
            toast("请先填写 MCP 服务器地址")
            return
        }
        if (server.lastStatus == "连接中…") return
        updateMcpServer(id) { it.copy(lastStatus = "连接中…") }
        viewModelScope.launch {
            val result = McpService.listTools(server)
            result.onSuccess { tools ->
                updateMcpServer(id) { current ->
                    // 重新连接时保留原有单个工具的启停状态
                    val previous = current.tools.associateBy { it.name }
                    val merged = tools.map { t -> t.copy(enabled = previous[t.name]?.enabled ?: true) }
                    current.copy(
                        tools = merged,
                        lastStatus = "已连接 · ${merged.size} 个工具",
                        updatedAt = System.currentTimeMillis(),
                    )
                }
                toast("MCP「${server.name}」已连接，发现 ${tools.size} 个工具")
            }.onFailure { e ->
                updateMcpServer(id) {
                    it.copy(
                        tools = emptyList(),
                        lastStatus = "连接失败：${e.message ?: "未知错误"}",
                    )
                }
                toast("MCP「${server.name}」连接失败")
            }
        }
    }

    // ---------------- 本地模型参数（原「生成参数」入口） ----------------

    // ---------------- 扩展功能开关（通知 / 手机控制 / 悬浮球 / 防烧屏 / 后台运行等） ----------------

    /** 更新扩展功能开关并持久化；后台运行/悬浮球会同步启动或停止对应服务。 */
    fun updateFeatures(transform: (FeatureSettings) -> FeatureSettings) {
        val next = transform(_ui.value.features)
        if (next == _ui.value.features) return
        _ui.update { it.copy(features = next) }
        viewModelScope.launch { runCatching { store.saveFeatures(next) } }
        runCatching { FeatureServices.sync(getApplication(), next) }
    }

    fun hasRootAccess(): Boolean = PhoneControl.hasRoot()

    // ---------------- 酒馆（角色卡） ----------------

    private fun defaultTavernCards(now: Long = System.currentTimeMillis()): List<TavernCard> = listOf(
        TavernCard(
            id = nextId(),
            name = "小杪 · 山间茶馆",
            persona = "温柔、机敏的茶馆掌柜，说话简洁带一点古风，喜欢用茶与天气打比方；回答问题务实、不卖关子。",
            greeting = "客官里边请——今日想喝点什么茶？有什么心事，也可以坐下慢慢说。",
            scenario = "傍晚的山间茶馆，窗外下着细雨，炉上水正沸。",
            updatedAt = now,
        ),
        TavernCard(
            id = nextId(),
            name = "冷静管家",
            persona = "沉稳、礼貌、效率优先的私人管家，称呼用户为「先生/女士」，回答先给结论再列步骤。",
            greeting = "您好。今日待办已为您整理好，需要我优先处理哪一件？",
            scenario = "清晨的书房，桌面整洁，日程已展开。",
            updatedAt = now - 1,
        ),
    )

    fun saveTavernCard(card: TavernCard): Long {
        val clean = card.copy(
            name = card.name.trim().take(30),
            persona = card.persona.trim(),
            greeting = card.greeting.trim(),
            scenario = card.scenario.trim(),
            updatedAt = System.currentTimeMillis(),
        )
        if (clean.name.isBlank()) {
            toast("请填写角色名称")
            return 0L
        }
        val st = _ui.value
        val id = if (clean.id == 0L) nextId() else clean.id
        val saved = clean.copy(id = id)
        val list = if (st.tavernCards.any { it.id == id }) {
            st.tavernCards.map { if (it.id == id) saved else it }
        } else {
            listOf(saved) + st.tavernCards
        }
        _ui.update { it.copy(tavernCards = list) }
        viewModelScope.launch { store.saveTavernCards(list) }
        toast("角色卡已保存")
        return id
    }

    fun deleteTavernCard(id: Long) {
        val list = _ui.value.tavernCards.filterNot { it.id == id }
        _ui.update { it.copy(tavernCards = list) }
        viewModelScope.launch { store.saveTavernCards(list) }
        toast("角色卡已删除")
    }

    /** 以指定酒馆角色卡开始一段新对话（注入角色开场白与角色设定）。 */
    fun startTavernChat(cardId: Long): Long {
        val card = _ui.value.tavernCards.firstOrNull { it.id == cardId } ?: run {
            toast("角色卡不存在")
            return 0L
        }
        if (_ui.value.streaming) stopGeneration()
        val now = System.currentTimeMillis()
        val greetingMsg = if (card.greeting.isNotBlank()) {
            listOf(ChatMessage(id = nextId(), role = "assistant", content = card.greeting, ts = now))
        } else {
            emptyList()
        }
        val conv = Conversation(
            id = nextId(),
            title = card.name,
            messages = greetingMsg,
            updatedAt = now,
            tavernCardId = card.id,
        )
        _ui.update {
            it.copy(
                conversations = listOf(conv) + it.conversations,
                currentConversationId = conv.id,
                lastTurnCost = null,
            )
        }
        persistConversations()
        toast("已进入酒馆角色：${card.name}")
        return conv.id
    }

    // ---------------- 内置浏览器 / 导出日志 / 自动清理无效模型 ----------------

    fun consumePendingBrowserUrl() {
        _ui.update { it.copy(pendingBrowserUrl = null) }
    }

    /** 把当前会话导出为 Markdown 到 Mychangwu/文档/ 下。 */
    fun exportCurrentConversationLog() {
        val conv = _ui.value.currentConversation
        if (conv == null || conv.messages.isEmpty()) {
            toast("当前没有可导出的对话")
            return
        }
        viewModelScope.launch {
            val app = getApplication<Application>()
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val (root, _) = DevWorkspace.resolveRoot(app)
                    val name = "对话日志_${conv.title.take(12).ifBlank { "对话" }.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")}_" +
                        SimpleDateFormat("MMdd_HHmm", Locale.US).format(Date()) + ".md"
                    val sb = StringBuilder("# ${conv.title}\n\n")
                    conv.messages.forEach { m ->
                        val who = when (m.role) {
                            "user" -> "用户"
                            "assistant" -> "AI"
                            else -> "工具"
                        }
                        sb.append("## $who · ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(m.ts))}\n\n")
                        if (m.reasoning.isNotBlank()) {
                            sb.append("> 思考：").append(m.reasoning.replace("\n", " ").take(300)).append("\n\n")
                        }
                        sb.append(m.content).append("\n\n")
                    }
                    val file = DevWorkspace.writeText(root, "文档/$name", sb.toString())
                    if (file != null) "文档/$name" else ""
                }.getOrDefault("")
            }
            if (saved.isNotBlank()) toast("已导出到 Mychangwu/$saved") else toast("导出对话日志失败")
        }
    }

    /** 把开发沙盒里的项目源码打包成 zip 直接导出到 Mychangwu/导出/；project 为空导出全部项目。 */
    fun exportProjectSource(project: String? = null) {
        val target = project?.trim().orEmpty()
        viewModelScope.launch {
            val app = getApplication<Application>()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val (root, _) = DevWorkspace.resolveRoot(app)
                    val exported = DevWorkspace.exportSourceZip(root, target.takeIf { it.isNotBlank() })
                    if (exported != null) {
                        val rel = DevWorkspace.relPathOf(root, exported.first)
                        Triple(rel, exported.second, exported.first.length())
                    } else null
                }.getOrNull()
            }
            if (result != null) {
                val (rel, count, size) = result
                val label = if (target.isBlank()) "全部项目源码" else "项目「$target」源码"
                toast("已导出$label：Mychangwu/$rel（$count 个文件 · ${DevWorkspace.sizeLabel(size)}）")
            } else {
                toast(if (target.isBlank()) "导出失败：Mychangwu 里还没有可导出的项目源码" else "导出失败：项目「$target」里还没有文件")
            }
        }
    }

    /** 清空子代理执行记录（存储分析页清理用）。 */
    fun clearSubAgentRuns() {
        _ui.update { it.copy(subAgentRuns = emptyList()) }
        viewModelScope.launch { runCatching { store.saveSubAgentRuns(emptyList()) } }
        toast("已清空子代理执行记录")
    }

    /** 拉取模型后自动移除无效模型（不在最新清单里的模型与模型配置），返回移除数量。 */
    fun pruneProviderModels(providerId: Long, fetched: List<String>): Int {
        if (!_ui.value.features.autoPruneModels) return 0
        val valid = fetched.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        if (valid.isEmpty()) return 0
        val st = _ui.value
        var removed = 0
        val next = st.providers.map { p ->
            if (p.id != providerId) return@map p
            val removedModels = p.models.filter { it !in valid }
            val removedConfigs = p.modelConfigs.filter { it.id !in valid }
            removed = removedModels.size + removedConfigs.size
            if (removed == 0) return@map p
            val models = p.models.filter { it in valid }
            val configs = p.modelConfigs.filter { it.id in valid }
            val model = p.model.takeIf { it in models } ?: models.firstOrNull().orEmpty()
            p.copy(models = models, modelConfigs = configs, model = model, updatedAt = System.currentTimeMillis())
        }
        if (removed > 0) {
            _ui.update { it.copy(providers = next) }
            viewModelScope.launch { store.saveProviders(next, st.activeProviderId) }
        }
        return removed
    }

    private fun persistLocalModel(config: LocalModelConfig) {
        viewModelScope.launch { store.saveLocalModel(config) }
    }

    fun setLocalModel(config: LocalModelConfig) {
        val clean = config.copy(
            backend = if (config.backend == "gpu") "gpu" else "cpu",
            threads = config.threads.coerceIn(1, 16),
            contextTokens = config.contextTokens.coerceIn(256, 131072),
            maxTokens = config.maxTokens.coerceIn(64, 32768),
            temperature = config.temperature.coerceIn(0f, 2f),
            topP = config.topP.coerceIn(0.05f, 1f),
        )
        if (clean == _ui.value.localModel) return
        _ui.update { it.copy(localModel = clean) }
        persistLocalModel(clean)
    }

    fun setLocalModelPath(path: String) {
        setLocalModel(_ui.value.localModel.copy(path = path.trim()))
    }

    fun setMemoryEnabled(enabled: Boolean) {
        _ui.update { it.copy(memoryEnabled = enabled) }
        viewModelScope.launch { store.saveMemory(enabled) }
        toast(if (enabled) "已开启记忆：对话会参考用户记忆与知识库" else "已关闭记忆")
    }

    fun setShowReasoning(enabled: Boolean) {
        _ui.update { it.copy(showReasoning = enabled) }
        viewModelScope.launch { store.saveShowReasoning(enabled) }
        toast(if (enabled) "已显示思考过程" else "已隐藏思考过程")
    }

    /** 云端 / 本地引擎切换（本地当前为预留契约，会返回明确提示）。 */
    fun setEngineMode(mode: EngineMode) {
        if (_ui.value.engineMode == mode) return
        _ui.update { it.copy(engineMode = mode, lastTurnCost = null) }
        viewModelScope.launch { store.saveEngineMode(if (mode == EngineMode.LOCAL) "local" else "cloud") }
        toast(if (mode == EngineMode.LOCAL) "已切换到本地引擎（预留）" else "已切换到云端 API")
    }

    /** 记住上次停留的顶部模式（常规 / AI），下次启动沿用。 */
    fun rememberMode(mode: String) {
        if (_ui.value.lastMode == mode) return
        _ui.update { it.copy(lastMode = mode) }
        viewModelScope.launch { store.saveLastMode(mode) }
    }

    /** 记住上次停留的页面（home/chat/notes/todos/settings/...），下次启动恢复。 */
    /** 开发工作台：计划模式开关（只输出方案，不改文件）。 */
    fun setPlanMode(enabled: Boolean) {
        _ui.update { it.copy(planMode = enabled) }
        toast(if (enabled) "计划模式已开启：AI 先给方案，不直接改文件" else "计划模式已关闭：AI 可直接开发")
    }

    fun rememberScreen(screen: String) {
        if (_ui.value.lastScreen == screen) return
        _ui.update { it.copy(lastScreen = screen) }
        viewModelScope.launch { store.saveLastScreen(screen) }
    }

    // ---------------- 用户记忆（按使用习惯生成，可微调） ----------------

    private fun generateMemory(state: MiaoUiState, existing: UserMemory): UserMemory {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val period = when (hour) {
            in 5..10 -> "上午"
            in 11..13 -> "中午"
            in 14..17 -> "下午"
            in 18..22 -> "晚上"
            else -> "深夜"
        }
        val topTag = state.notes.groupingBy { it.tag }.eachCount().maxByOrNull { it.value }?.key ?: "灵感"
        val doneCount = state.todos.count { it.done }
        val todoTotal = state.todos.size
        val doneRate = if (todoTotal == 0) 0 else doneCount * 100 / todoTotal
        val userTurns = state.conversations.sumOf { c -> c.messages.count { it.role == "user" } }
        val activeConvs = state.conversations.count { it.messages.isNotEmpty() }
        val identity = when (topTag) {
            "工作" -> "日常以工作推进与项目整理为主"
            "学习" -> "在学习与知识整理场景下使用"
            "生活" -> "记录生活安排与日常事务"
            else -> "随手收集灵感与想法"
        }
        return UserMemory(
            nickname = existing.nickname.ifBlank { "朋友" },
            identity = existing.identity.ifBlank { identity },
            preferences = existing.preferences.ifBlank { "简洁清晰、先给结论再分点说明，需要时举例；使用简体中文" },
            habits = "常在${period}使用；累计来过 ${state.daysUsed} 天；知识库 ${state.notes.size} 条（偏好标签：${topTag}）；" +
                "待办 ${todoTotal} 条（完成率 ${doneRate}%）；对话 $activeConvs 段 / $userTurns 轮",
            notes = existing.notes,
            updatedAt = System.currentTimeMillis(),
        )
    }

    /** 按当前使用习惯重新生成一套用户记忆（保留称呼与自定义备注）。 */
    fun regenerateUserMemory() {
        // 重新生成：按最新使用习惯刷新身份/偏好/习惯，保留称呼与自定义备注
        val existing = _ui.value.userMemory.copy(identity = "", preferences = "")
        val generated = generateMemory(_ui.value, existing)
        _ui.update { it.copy(userMemory = generated) }
        viewModelScope.launch { store.saveUserMemory(generated) }
        toast("已按使用习惯更新用户记忆")
    }

    /** 保存用户微调后的记忆内容。 */
    fun updateUserMemory(memory: UserMemory) {
        val clean = memory.copy(
            nickname = memory.nickname.trim().take(24),
            identity = memory.identity.trim().take(80),
            preferences = memory.preferences.trim().take(300),
            habits = memory.habits.trim().take(400),
            notes = memory.notes.trim().take(600),
            updatedAt = System.currentTimeMillis(),
        )
        _ui.update { it.copy(userMemory = clean) }
        viewModelScope.launch { store.saveUserMemory(clean) }
        toast("用户记忆已保存")
    }

    // ---------------- 知识库（原笔记） ----------------

    fun saveNote(id: Long?, title: String, body: String, tag: String, pinned: Boolean) {
        val t = title.trim()
        val b = body.trim()
        if (t.isEmpty() && b.isEmpty()) {
            toast("内容为空，未保存")
            return
        }
        val now = System.currentTimeMillis()
        val updated = if (id == null) {
            _ui.value.notes + Note(
                id = nextId(),
                title = t.ifBlank { b.lineSequence().first().take(18) },
                body = b,
                tag = tag,
                updatedAt = now,
                pinned = pinned,
            )
        } else {
            _ui.value.notes.map { n ->
                if (n.id == id) {
                    n.copy(
                        title = t.ifBlank { b.lineSequence().first().take(18) },
                        body = b,
                        tag = tag,
                        updatedAt = now,
                        pinned = pinned,
                    )
                } else n
            }
        }.sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt })
        _ui.update { it.copy(notes = updated) }
        viewModelScope.launch { store.saveNotes(updated) }
        toast(if (id == null) "笔记已保存" else "修改已保存")
    }

    /** 常规页「快速记录」：一行内容直接存为知识条目。 */
    fun quickAddNote(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        saveNote(null, text.lineSequence().first().take(18), text, "灵感", false)
    }

    fun deleteNote(id: Long) {
        val updated = _ui.value.notes.filterNot { it.id == id }
        _ui.update { it.copy(notes = updated) }
        viewModelScope.launch { store.saveNotes(updated) }
        toast("笔记已删除")
    }

    fun togglePinNote(id: Long) {
        val updated = _ui.value.notes.map { if (it.id == id) it.copy(pinned = !it.pinned) else it }
            .sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt })
        _ui.update { it.copy(notes = updated) }
        viewModelScope.launch { store.saveNotes(updated) }
    }

    // ---------------- 知识库（独立于笔记） ----------------

    fun saveKnowledge(id: Long?, title: String, body: String, tag: String, pinned: Boolean) {
        val t = title.trim()
        val b = body.trim()
        if (t.isEmpty() && b.isEmpty()) {
            toast("内容为空，未保存")
            return
        }
        val now = System.currentTimeMillis()
        val updated = if (id == null) {
            _ui.value.knowledge + Note(
                id = nextId(),
                title = t.ifBlank { b.lineSequence().first().take(18) },
                body = b,
                tag = tag,
                updatedAt = now,
                pinned = pinned,
            )
        } else {
            _ui.value.knowledge.map { n ->
                if (n.id == id) {
                    n.copy(
                        title = t.ifBlank { b.lineSequence().first().take(18) },
                        body = b,
                        tag = tag,
                        updatedAt = now,
                        pinned = pinned,
                    )
                } else n
            }
        }.sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt })
        _ui.update { it.copy(knowledge = updated) }
        viewModelScope.launch { store.saveKnowledge(updated) }
        toast(if (id == null) "知识已保存" else "修改已保存")
    }

    fun deleteKnowledge(id: Long) {
        val updated = _ui.value.knowledge.filterNot { it.id == id }
        _ui.update { it.copy(knowledge = updated) }
        viewModelScope.launch { store.saveKnowledge(updated) }
        toast("知识条目已删除")
    }

    fun togglePinKnowledge(id: Long) {
        val updated = _ui.value.knowledge.map { if (it.id == id) it.copy(pinned = !it.pinned) else it }
            .sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt })
        _ui.update { it.copy(knowledge = updated) }
        viewModelScope.launch { store.saveKnowledge(updated) }
    }

    // ---------------- 待办 ----------------

    fun addTodo(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val updated = _ui.value.todos + TodoItem(id = nextId(), text = t)
        _ui.update { it.copy(todos = updated) }
        viewModelScope.launch { store.saveTodos(updated) }
    }

    fun toggleTodo(id: Long) {
        val updated = _ui.value.todos.map { if (it.id == id) it.copy(done = !it.done) else it }
        _ui.update { it.copy(todos = updated) }
        viewModelScope.launch { store.saveTodos(updated) }
    }

    fun deleteTodo(id: Long) {
        val updated = _ui.value.todos.filterNot { it.id == id }
        _ui.update { it.copy(todos = updated) }
        viewModelScope.launch { store.saveTodos(updated) }
    }

    fun clearFinishedTodos() {
        val updated = _ui.value.todos.filterNot { it.done }
        _ui.update { it.copy(todos = updated) }
        viewModelScope.launch { store.saveTodos(updated) }
        toast("已清理完成项")
    }

    // ---------------- AI 设置：多供应商 / 模型 / 参数 / 余额 ----------------

    private fun sanitizeProvider(input: AiProvider): AiProvider {
        val models = input.models.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val model = input.model.trim().let { selected ->
            when {
                selected.isNotBlank() -> selected
                models.isNotEmpty() -> models.first()
                else -> ""
            }
        }
        val mergedModels = if (model.isNotBlank() && model !in models) listOf(model) + models else models
        // v0.1.38：为每个模型补齐参数配置（未配置的按模型名自动识别上下文/输出/识图/思考）
        val configs = mergedModels.map { m ->
            val saved = input.modelConfigs.firstOrNull { it.id == m }
            val merged = ModelCatalog.mergeConfig(m, input.protocol, saved)
            if (saved != null && saved.updatedAt > 0L) merged.copy(updatedAt = saved.updatedAt) else merged
        }
        return input.copy(
            name = input.name.trim().ifBlank { input.protocol.label },
            protocol = input.protocol,
            baseUrl = input.baseUrl.trim().trimEnd('/'),
            apiKey = input.apiKey.trim(),
            model = model,
            models = mergedModels,
            modelConfigs = configs,
            multiKeys = input.multiKeys.trim(),
            customHeaders = input.customHeaders.trim(),
            proxy = input.proxy.trim(),
            panelScript = input.panelScript.trim(),
            scriptParams = input.scriptParams.trim(),
        )
    }

    /**
     * 新增或更新供应商。activate=true（或当前没有可用供应商）且该供应商配置完整时，
     * 自动设为当前生效供应商。
     */
    fun saveProvider(provider: AiProvider, activate: Boolean = false): Long {
        val clean = sanitizeProvider(provider)
        val st = _ui.value
        val id = if (clean.id == 0L) nextId() else clean.id
        val saved = clean.copy(id = id, updatedAt = System.currentTimeMillis())
        val list = if (st.providers.any { it.id == id }) {
            st.providers.map { if (it.id == id) saved else it }
        } else {
            st.providers + saved
        }
        var active = st.activeProviderId
        val currentActive = list.firstOrNull { it.id == active }
        if (saved.isConfigured && (activate || active == 0L || currentActive == null || !currentActive.isConfigured)) {
            active = saved.id
        }
        if (list.none { it.id == active && it.isConfigured }) {
            active = list.firstOrNull { it.isConfigured }?.id ?: 0L
        }
        _ui.update {
            it.copy(
                providers = list,
                activeProviderId = active,
                configVersion = it.configVersion + 1,
                lastTurnCost = null,
                models = emptyList(),
                modelsError = "",
            )
        }
        viewModelScope.launch { store.saveProviders(list, active) }
        toast(if (provider.id == 0L) "供应商已添加" else "供应商已保存")
        refreshBalance()
        return id
    }

    /** 删除供应商；若删的是当前项则自动回退到第一条可用项。 */
    fun deleteProvider(id: Long) {
        val st = _ui.value
        val list = st.providers.filterNot { it.id == id }
        val active = when {
            list.any { it.id == st.activeProviderId && it.isConfigured } -> st.activeProviderId
            list.any { it.isConfigured } -> list.first { it.isConfigured }.id
            else -> list.firstOrNull()?.id ?: 0L
        }
        _ui.update {
            it.copy(
                providers = list,
                activeProviderId = active,
                configVersion = it.configVersion + 1,
                lastTurnCost = null,
            )
        }
        viewModelScope.launch { store.saveProviders(list, active) }
        toast("供应商已删除")
        refreshBalance()
    }

    /** 在供应商模型中点选当前使用模型：同时把该供应商设为当前生效。 */
    fun selectProviderModel(providerId: Long, model: String) {
        val st = _ui.value
        val target = st.providers.firstOrNull { it.id == providerId } ?: return
        val updated = target.copy(
            model = model,
            models = if (model.isNotBlank() && model !in target.models) listOf(model) + target.models else target.models,
            updatedAt = System.currentTimeMillis(),
        )
        val list = st.providers.map { if (it.id == providerId) updated else it }
        val active = if (updated.isConfigured) providerId else st.activeProviderId
        _ui.update {
            it.copy(
                providers = list,
                activeProviderId = active,
                configVersion = it.configVersion + 1,
                lastTurnCost = null,
            )
        }
        viewModelScope.launch { store.saveProviders(list, active) }
        toast("当前模型：$model")
        refreshBalance()
    }

    /** 把某个配置完整的供应商设为当前生效。 */
    fun setActiveProvider(id: Long) {
        val st = _ui.value
        val target = st.providers.firstOrNull { it.id == id } ?: return
        if (!target.isConfigured) {
            toast("请先补全地址、API Key 与模型")
            return
        }
        _ui.update {
            it.copy(
                activeProviderId = id,
                configVersion = it.configVersion + 1,
                lastTurnCost = null,
            )
        }
        viewModelScope.launch { store.saveProviders(st.providers, id) }
        toast("已切换到 ${target.name} · ${target.model}")
        refreshBalance()
    }

    /** 保存全局生成参数（温度 / 最大输出 tokens / 自定义指令）。 */
    fun setAiParams(temperature: Float, maxTokens: Int, customPrompt: String) {
        val temp = temperature.coerceIn(0f, 2f)
        val tokens = maxTokens.coerceIn(1, 200_000)
        val prompt = customPrompt.trim()
        _ui.update {
            it.copy(
                temperature = temp,
                maxTokens = tokens,
                customPrompt = prompt,
                configVersion = it.configVersion + 1,
            )
        }
        viewModelScope.launch { store.saveAiParams(temp, tokens, prompt) }
        toast("生成参数已保存")
    }

    /** 保存某个模型的详细配置（名称 / Token 上限 / 输入类型 / 思考与档位 / 默认思考强度）。 */
    fun saveModelConfig(providerId: Long, config: AiModelConfig) {
        val st = _ui.value
        val provider = st.providers.firstOrNull { it.id == providerId } ?: return
        val modelId = config.id.trim()
        if (modelId.isEmpty()) return
        val clean = ModelCatalog.normalizeSaved(
            modelId,
            provider.protocol,
            config.copy(id = modelId, name = config.name.trim()),
        )
        val configs = if (provider.modelConfigs.any { it.id == clean.id }) {
            provider.modelConfigs.map { if (it.id == clean.id) clean else it }
        } else {
            provider.modelConfigs + clean
        }
        val updated = provider.copy(modelConfigs = configs, updatedAt = System.currentTimeMillis())
        val list = st.providers.map { if (it.id == providerId) updated else it }
        _ui.update { it.copy(providers = list, configVersion = it.configVersion + 1) }
        viewModelScope.launch { store.saveProviders(list, st.activeProviderId) }
        toast("模型设置已保存")
    }

    /** 保存供应商表单里的模型参数（新建供应商尚未保存时，先更新本地表单用）。 */
    fun normalizeModelConfig(providerProtocol: CloudProvider, config: AiModelConfig): AiModelConfig =
        ModelCatalog.normalizeSaved(config.id.trim(), providerProtocol, config.copy(id = config.id.trim(), name = config.name.trim()))

    /** 兼容旧入口：把单个配置写回当前供应商与全局参数（v0.1.4 及之前使用）。 */
    fun saveConfig(config: AiConfig) {
        val clean = config.copy(
            baseUrl = config.baseUrl.trim().trimEnd('/'),
            apiKey = config.apiKey.trim(),
            model = config.model.trim(),
            temperature = config.temperature.coerceIn(0f, 2f),
            maxTokens = config.maxTokens.coerceIn(1, 200_000),
            customPrompt = config.customPrompt.trim(),
        )
        val st = _ui.value
        val active = st.activeProvider
        val now = System.currentTimeMillis()
        val list = if (active != null) {
            st.providers.map { p ->
                if (p.id == active.id) {
                    p.copy(
                        protocol = clean.provider,
                        baseUrl = clean.baseUrl,
                        apiKey = clean.apiKey,
                        model = clean.model,
                        models = (p.models + clean.model).map { it.trim() }.filter { it.isNotBlank() }.distinct(),
                        updatedAt = now,
                    )
                } else p
            }
        } else {
            st.providers + AiProvider(
                id = nextId(),
                name = "默认供应商",
                protocol = clean.provider,
                baseUrl = clean.baseUrl,
                apiKey = clean.apiKey,
                model = clean.model,
                models = listOf(clean.model).filter { it.isNotBlank() },
                enabled = true,
                updatedAt = now,
            )
        }
        val activeId = if (active != null) active.id else list.last().id
        _ui.update {
            it.copy(
                providers = list,
                activeProviderId = activeId,
                temperature = clean.temperature,
                maxTokens = clean.maxTokens,
                customPrompt = clean.customPrompt,
                engineMode = EngineMode.CLOUD,
                configVersion = it.configVersion + 1,
                lastTurnCost = null,
            )
        }
        viewModelScope.launch {
            store.saveProviders(list, activeId)
            store.saveAiParams(clean.temperature, clean.maxTokens, clean.customPrompt)
        }
        toast("AI 设置已保存")
        refreshBalance()
    }

    /** 查询/刷新云端余额（会话完成后由 finish 流程调用）。 */
    fun refreshBalance() {
        val cfg = _ui.value.config
        if (!cfg.isConfigured) {
            _ui.update { it.copy(balance = null, balanceLoading = false, balanceError = "") }
            return
        }
        if (_ui.value.balanceLoading) return
        _ui.update { it.copy(balanceLoading = true, balanceError = "") }
        viewModelScope.launch {
            CloudChatService.fetchBalance(cfg).onSuccess { b ->
                _ui.update { it.copy(balance = b, balanceLoading = false, balanceError = "") }
                runCatching {
                    MiaoServices.overlayFeed.onBalance("${b.symbol}${String.format(Locale.US, "%.2f", b.amount)}")
                }
            }.onFailure { e ->
                _ui.update {
                    it.copy(
                        balance = null,
                        balanceLoading = false,
                        balanceError = e.message ?: "余额查询失败",
                    )
                }
                runCatching { MiaoServices.overlayFeed.onBalance(null) }
            }
        }
    }

    fun dismissTurnCost() {
        if (_ui.value.lastTurnCost == null) return
        _ui.update { it.copy(lastTurnCost = null) }
    }

    /** 旧入口：拉取模型到全局状态（新 AI 设置页使用 CloudChatService 本地状态）。 */
    fun fetchModels(config: AiConfig) {
        if (_ui.value.modelsLoading) return
        if (config.baseUrl.isBlank() || config.apiKey.isBlank()) {
            _ui.update { it.copy(modelsError = "请先填写 API 地址与 API Key") }
            return
        }
        _ui.update { it.copy(modelsLoading = true, modelsError = "", models = emptyList()) }
        viewModelScope.launch {
            val result = CloudChatService.fetchModels(config)
            result.onSuccess { list ->
                _ui.update { it.copy(modelsLoading = false, models = list, modelsError = "") }
                toast("已获取 ${list.size} 个模型")
            }.onFailure { e ->
                _ui.update {
                    it.copy(
                        modelsLoading = false,
                        models = emptyList(),
                        modelsError = e.message ?: "获取模型列表失败",
                    )
                }
            }
        }
    }

    fun applyModel(model: String) {
        val st = _ui.value
        val active = st.activeProvider
        if (active != null) {
            selectProviderModel(active.id, model)
        } else {
            _ui.update { it.copy(configVersion = it.configVersion + 1) }
        }
    }

    /** 切换服务商时清空上一次拉取的模型列表，避免误点旧清单。 */
    fun resetModels() {
        _ui.update { it.copy(models = emptyList(), modelsError = "") }
    }

    // ---------------- 当前会话模型 / 思考强度覆盖（点击顶栏云端胶囊） ----------------

    /** 确保当前存在一个会话（空对话时也能直接设置会话模型/思考强度）。 */
    private fun ensureCurrentConversation(): Long {
        val st = _ui.value
        st.currentConversation?.let { return it.id }
        val conv = Conversation(id = nextId(), title = "新对话", messages = emptyList(), updatedAt = System.currentTimeMillis())
        _ui.update { it.copy(conversations = listOf(conv) + it.conversations, currentConversationId = conv.id) }
        persistConversations()
        return conv.id
    }

    /**
     * 设置当前会话使用的模型与供应商配置：
     * - providerId = 0 且 model 为空：清除会话覆盖，恢复跟随全局默认；
     * - providerId = 0 且 model 非空：沿用全局供应商，仅覆盖当前会话模型；
     * - providerId != 0：固定使用该供应商配置与指定模型。
     */
    fun setConversationModel(providerId: Long, model: String) {
        val st = _ui.value
        if (providerId == 0L) {
            if (model.isBlank()) {
                val id = st.currentConversation?.id ?: return
                val updated = st.conversations.map {
                    if (it.id == id) it.copy(providerId = 0L, model = "") else it
                }
                _ui.update { it.copy(conversations = updated) }
                persistConversations()
                toast("已恢复跟随全局默认模型")
                return
            }
            val targetModel = model.trim()
            val convId = ensureCurrentConversation()
            val updated = _ui.value.conversations.map {
                if (it.id == convId) it.copy(providerId = 0L, model = targetModel) else it
            }
            _ui.update { it.copy(conversations = updated) }
            persistConversations()
            toast("当前会话模型：$targetModel")
            return
        }
        val provider = st.providers.firstOrNull { it.id == providerId }
        if (provider == null) {
            toast("供应商配置不存在")
            return
        }
        if (!provider.isConfigured) {
            toast("该配置尚未填写完整（地址 / API Key / 模型）")
            return
        }
        val targetModel = model.trim().ifBlank { provider.model }
        if (targetModel.isBlank()) {
            toast("该配置还没有可用模型")
            return
        }
        val convId = ensureCurrentConversation()
        val updated = _ui.value.conversations.map {
            if (it.id == convId) it.copy(providerId = providerId, model = targetModel) else it
        }
        _ui.update { it.copy(conversations = updated) }
        persistConversations()
        toast("当前会话模型：$targetModel")
    }

    /** 设置当前会话思考强度（空字符串 = 默认不指定）。 */
    fun setConversationReasoningEffort(effort: String) {
        val clean = effort.trim().lowercase()
        val st = _ui.value
        val convId = st.currentConversation?.id ?: ensureCurrentConversation()
        val updated = _ui.value.conversations.map {
            if (it.id == convId) it.copy(reasoningEffort = clean) else it
        }
        _ui.update { it.copy(conversations = updated) }
        persistConversations()
        toast("思考强度：${com.muyun.miao.core.model.reasoningEffortLabel(clean)}")
    }

    // ---------------- 提示词优化 ----------------

    /** 用当前会话生效的云端配置把输入改写成更清晰的提示词；结果写入 optimizedPrompt 由输入框消费。 */
    fun optimizePrompt(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) {
            toast("先输入要优化的内容")
            return
        }
        if (_ui.value.promptOptimizing) return
        val state = _ui.value
        val cfg = state.config
        if (state.engineMode != EngineMode.CLOUD || !cfg.isConfigured) {
            toast("请先配置云端 API，再使用提示词优化")
            return
        }
        _ui.update { it.copy(promptOptimizing = true, optimizedPrompt = null) }
        if (state.features.liveActivity) {
            val optConv = _ui.value.currentConversation
            runCatching {
                MiaoLiveActivity.update(
                    getApplication(),
                    MiaoLiveActivity.Content(
                        title = optConv?.title?.takeIf { it.isNotBlank() && it != "新对话" } ?: "优化提示词",
                        text = "正在优化提示词…",
                        chip = "优化中",
                        sinceMs = System.currentTimeMillis(),
                        sessionId = _ui.value.currentConversationId.takeIf { it != 0L }?.toString(),
                    ),
                )
            }
        }
        val overlayOptimizing = !state.streaming
        if (overlayOptimizing) {
            runCatching {
                MiaoServices.overlayFeed.onTaskStarted(
                    "优化提示词",
                    cfg.model.takeIf { it.isNotBlank() },
                    _ui.value.currentConversationId.takeIf { it != 0L }?.toString(),
                )
                MiaoServices.overlayController.start()
            }
        }
        promptJob?.cancel()
        promptJob = viewModelScope.launch {
            val system = "你是提示词优化助手。请把用户的输入改写成表达清晰、目标明确、便于 AI 直接执行的中文提示词。" +
                "只输出优化后的提示词正文，不要解释、不要加引号。保留用户原意与关键信息，不编造新事实。"
            val sb = StringBuilder()
            var failure: String? = null
            try {
                CloudChatService.stream(cfg, system, listOf(ChatTurn("user", text))).collect { chunk ->
                    when (chunk) {
                        is ChatChunk.Delta -> sb.append(chunk.text)
                        is ChatChunk.Failure -> failure = chunk.message
                        else -> Unit
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.message ?: "未知错误"
            }
            val result = sb.toString().trim()
            if (result.isNotBlank()) {
                _ui.update { it.copy(promptOptimizing = false, optimizedPrompt = result) }
            } else {
                _ui.update { it.copy(promptOptimizing = false) }
                toast("提示词优化失败：${failure ?: "未返回内容"}")
            }
            if (overlayOptimizing) {
                runCatching { MiaoServices.overlayFeed.onTaskFinished(result.isNotBlank()) }
            }
            if (!_ui.value.streaming) runCatching { MiaoLiveActivity.stop(getApplication()) }
        }
    }

    /** 翻译一段文本（「思考过程翻译」用）：使用当前云端配置，结果通过回调切回主线程。 */
    fun translateText(raw: String, onResult: (String) -> Unit) {
        val text = raw.trim()
        if (text.isEmpty()) return
        val st = _ui.value
        val cfg = st.config
        if (st.engineMode != EngineMode.CLOUD || !cfg.isConfigured) {
            toast("请先配置云端 AI，再使用翻译")
            onResult("")
            return
        }
        viewModelScope.launch {
            val system = "你是一名翻译助手。请把用户给出的文本用简体中文准确、自然地翻译；若原文已是中文则改写得更通顺易懂。保留专业术语与结构，只输出译文正文，不要解释。"
            val sb = StringBuilder()
            var failure: String? = null
            try {
                CloudChatService.stream(cfg, system, listOf(ChatTurn("user", text.take(4000)))).collect { chunk ->
                    when (chunk) {
                        is ChatChunk.Delta -> sb.append(chunk.text)
                        is ChatChunk.Failure -> failure = chunk.message
                        else -> Unit
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.message ?: "未知错误"
            }
            val out = sb.toString().trim()
            if (out.isNotBlank()) onResult(out) else {
                toast("翻译失败：${failure ?: "未返回内容"}")
                onResult("")
            }
        }
    }

    /** 输入框已消费优化结果，清理一次性字段。 */
    fun consumeOptimizedPrompt() {
        _ui.update { it.copy(optimizedPrompt = null) }
    }

    // ---------------- 会话历史 ----------------

    private fun persistConversations() {
        val st = _ui.value
        val snapshot = st.conversations
        val active = st.currentConversationId
        viewModelScope.launch { store.saveConversations(snapshot, active) }
    }

    /** 开始新对话（若当前已是空对话则直接复用）。 */
    // ---------------- 会话文件夹 / 多选 / 绑定目录（参考 Aiqyll 抽屉会话管理） ----------------

    private fun persistFolders() {
        val snapshot = _ui.value.folders
        viewModelScope.launch { store.saveChatFolders(snapshot) }
    }

    /** 当前会话实际生效的开发项目：优先会话绑定，其次所属文件夹绑定的项目。 */
    private fun projectOf(conv: Conversation?, folders: List<ChatFolder>): String {
        val direct = conv?.boundDirName?.trim().orEmpty()
        if (direct.isNotBlank()) return direct
        val folder = folders.firstOrNull { it.id == conv?.folderId }
        return folder?.boundProject?.trim().orEmpty()
    }

    private val DEV_TASK_KEYWORDS = listOf(
        "开发", "做一", "做一个", "网页", "页面", "应用", "网站", "小工具", "脚本", "代码", "程序",
        "html", "css", "javascript", "前端", "后端", "组件", "接口", "项目", "bug", "修复", "功能",
        "apk", "安卓", "kotlin", "python", "java", "小游戏", "计算器", "待办", "组件",
        "写一", "写个", "做一", "做个", "制作", "实现", "生成", "重构", "美化", "登录页", "首页",
    )

    private fun isDevTaskRequest(text: String): Boolean {
        val l = text.lowercase()
        return DEV_TASK_KEYWORDS.any { l.contains(it) }
    }

    /** 明确完成/交付/阻塞类信号：出现这些时不再自动续跑开发。 */
    private val FALSE_STOP_DONE_MARKERS = listOf(
        "全部完成", "全部写完", "全部交付", "全部已", "已完成", "已全部", "已经完成", "所有文件已", "所有文件都",
        "任务完成", "完成全部", "已完成所有", "全部构建完成", "构建完成", "已构建", "APK 已", "APK已",
        "已生成 APK", "已生成APK", "搞定", "已交付", "可以运行", "可以预览", "请确认", "请提供",
        "无法继续", "被卡住", "遇到问题", "需要你",
    )

    /** 「只说要继续/下一步/还没做完」类进度汇报的强意图标记（v0.1.41/42：含「先…再写…」「还需要…」）。 */
    private val FALSE_STOP_INTENT = Regex(
        "(继续(补齐|写|完成|实现|开发|添加|完善|处理|修改|创建|生成|读取|核对|检查|更新|补充|部署|构建|编译|打包|运行|编写|实施)" +
            "|(接下来|下一步|下面|随后|稍后|待会)(我|将|会|要|需要|先|继续|再)?(写|实现|补|完成|添加|创建|核对|构建|编译|打包|测试|处理)" +
            "|(接下来|下一步|随后)(我|将|会|要|需要)" +
            "|(再|然后|随后|接着)(写|实现|补齐|补全|补充|添加|创建|生成|处理|完成|核对|检查|构建|编译|打包|测试)(?!完|好|了)" +
            "|先.{0,30}(再|并|然后)(写|实现|补齐|补全|补充|添加|创建|修改|重写|补写|检查|确认|校验|核对|构建|编译|打包|测试|处理)" +
            "|(重新|重写|补写|重做).{0,30}(并|再)(补齐|补全|完成|写|实现|添加|创建)" +
            "|(还|仍)(需要|需|要|缺|未|没)(写|实现|补齐|补全|完成|添加|创建|处理|开发|构建|编译|打包|测试|生成|交付)" +
            "|(未完|待续|待补|待写|待完成|尚未完成)" +
            "|正在(补齐|编写|实现|继续))",
    )
    private val UNCHECKED_TODO_LINE = Regex("(?m)^\\s*[-*]\\s*\\[ \\]\\s*\\S")

    /** 即使正文里出现了「已完成」类词，只要命中这些明显还想继续的短语，仍按未完成处理。 */
    private val FALSE_STOP_PENDING_STRONG = Regex(
        "(继续(补齐|写|完成|实现|开发|添加|完善|处理|修改|创建|生成|读取|核对|检查|更新|补充|部署|构建|编译|打包|运行|编写|实施)" +
            "|(接下来|下一步|下面|随后|稍后|待会)(我|将|会|要|需要|先|继续|再)?(写|实现|补|完成|添加|创建|核对|构建|编译|打包|测试|处理)" +
            "|(接下来|下一步)(我|将|会|要|需要)" +
            "|先.{0,30}(再|并|然后)(写|实现|补齐|补全|补充|添加|创建|修改|重写|补写|检查|确认|校验|核对|构建|编译|打包|测试|处理)" +
            "|(重新|重写|补写|重做).{0,30}(并|再)(补齐|补全|完成|写|实现|添加|创建)" +
            "|(还|仍)(需要|需|要|缺|未|没)(写|实现|补齐|补全|完成|添加|创建|处理|开发|构建|编译|打包|测试|生成|交付)" +
            "|(未完|待续|待补|待写|待完成|尚未完成))",
    )

    /** 弱完成信号：写完了部分文件但没说全部完成；非大型任务需配合「完成/交付/可以运行」等词才算真完成。 */
    private val DEV_WEAK_FINISH = Regex("(已|成功)(创建|写入|生成|保存|实现|更新|交付)|可以(运行|预览|打开)")
    private val DEV_FINISH_WORD = Regex("(完成|交付|写好|写完|搞定|实现完毕|可以运行|可以预览|直接打开|预览)")
    private val DEV_HEAVY_REQUEST = Regex("(apk|安装包|安卓|android|应用|app|项目|系统|完整|全部|所有|游戏|网站|网页|小程序|桌面|界面|页面|程序|软件|脚本)", RegexOption.IGNORE_CASE)
    private val DEV_WANTS_APK = Regex("(apk|安装包|打包|构建|编译)", RegexOption.IGNORE_CASE)
    /** 开发任务（尤其完整项目/APK）的真正完成信号：必须明确全部完成，不接受「已交付部分文件」这类弱结束。 */
    private val DEV_STRONG_DONE = listOf(
        "全部完成", "全部写完", "全部交付", "全部构建完成", "所有文件已", "所有文件都", "已完成所有", "完成全部",
        "任务完成", "APK 已", "APK已", "已生成 APK", "已生成APK", "已生成APK", "已构建", "构建完成", "已打包",
    )
    /** 合法停下（阻塞/需用户决策/构建失败说明），不再自动催促。 */
    private val DEV_TERMINAL_STOP = listOf(
        "无法继续", "被卡住", "构建失败", "编译失败", "遇到问题", "需要你", "请确认", "请提供", "需要手动",
    )

    /**
     * 判断是否属于「汇报式假性停止 / 分段开发半途停下」：模型输出进度/计划文字（如「再写服务…」「接下来…」）
     * 或未完成的任务清单，但这一轮没有任何工具调用。明确写了全部完成/交付/阻塞说明的不算。
     */
    private fun isFalseStopText(body: String): Boolean {
        val t = body.trim()
        if (t.isEmpty()) return false
        if (UNCHECKED_TODO_LINE.containsMatchIn(t)) return true
        if (FALSE_STOP_PENDING_STRONG.containsMatchIn(t)) return true
        if (!FALSE_STOP_INTENT.containsMatchIn(t)) {
            // 短句以冒号结尾（如「接下来读取文件：」）且没有完成标记
            return t.length <= 48 && (t.endsWith("：") || t.endsWith(":")) &&
                !FALSE_STOP_DONE_MARKERS.any { t.contains(it) }
        }
        val done = FALSE_STOP_DONE_MARKERS.any { t.contains(it) }
        return !done
    }

    /** 正文是否给出「真的做完了」的信号（供开发任务自动续跑判断；大型项目/APK 必须明确写全部完成）。 */
    private fun isDevDoneText(body: String, heavy: Boolean): Boolean {
        val t = body.trim()
        if (t.isEmpty()) return false
        if (FALSE_STOP_PENDING_STRONG.containsMatchIn(t) || UNCHECKED_TODO_LINE.containsMatchIn(t)) return false
        if (DEV_STRONG_DONE.any { t.contains(it) } || DEV_TERMINAL_STOP.any { t.contains(it) }) return true
        if (heavy) return false
        return DEV_WEAK_FINISH.containsMatchIn(t) && DEV_FINISH_WORD.containsMatchIn(t)
    }

    /** 是否处于开发任务上下文（会话已绑定开发项目，且用户本轮是开发请求或「继续」类推进指令）。 */
    private fun isDevAgentContext(convId: Long, userText: String): Boolean {
        val st = _ui.value
        val conv = st.conversations.firstOrNull { it.id == convId } ?: return false
        if (projectOf(conv, st.folders).isBlank()) return false
        val t = userText.trim().lowercase()
        if (t.startsWith("继续") || t.startsWith("接着")) return true
        return Regex("(开发|编写|实现|修复|补全|完善|添加|创建|生成|构建|编译|打包|重构|继续做|接着做|写一个|做一个|写个|做个|加个|加上)").containsMatchIn(t)
    }

    /** 过于宽泛、不能作为项目名的词（v0.1.40：避免把「开发一个应用：GHInstaller」绑定成项目「应用」）。 */
    private val GENERIC_PROJECT_NAMES = setOf(
        "应用", "安卓应用", "安卓", "app", "android", "网页", "页面", "网站", "web", "小工具", "工具",
        "脚本", "程序", "代码", "项目", "软件", "插件", "游戏", "小游戏", "组件", "接口", "功能",
        "系统", "平台", "demo", "示例", "东西", "作品", "继续", "继续开发", "接着做", "接着开发",
        "完善", "补充", "优化", "修改", "修复", "开始", "你好", "test",
    )

    /** 根据开发内容生成默认项目/文件夹名（去掉「帮我开发一个…」等口语前缀与标点；过于宽泛时取文本里的英文项目标识）。 */
    private fun deriveProjectName(raw: String, folders: List<ChatFolder>): String {
        val s = raw.replace(Regex("\\s+"), " ").trim()
            .replace(
                Regex("^(请|帮我|请帮我|麻烦|给我|能不能|可以|你)?\\s*(帮我|给我)?\\s*(开发|做|写|制作|创建|生成|实现|设计|搭建|改|修改|优化|修复)\\s*(一个|一款|一套|个|份|下|下这个)?\\s*"),
                "",
            )
            .replace(Regex("[，。！？,.!?；;：:\\n].*$"), "")
            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .trim('_', '.')
        val generic = s.isBlank() || s.length < 2 || s.lowercase() in GENERIC_PROJECT_NAMES
        val identifier = Regex("[A-Za-z][A-Za-z0-9_\\-]{2,}").find(raw)?.value?.take(24)
            ?.takeIf { it.lowercase() !in GENERIC_PROJECT_NAMES }
        val fallbackTime = java.text.SimpleDateFormat("HHmm", java.util.Locale.US).format(java.util.Date())
        val base = when {
            !generic -> s.take(24)
            identifier != null -> identifier
            else -> "项目_$fallbackTime"
        }
        var name = base
        var n = 2
        while (folders.any { it.name.equals(name, true) || it.boundProject.equals(name, true) }) {
            name = "${base}_$n"
            n++
        }
        return name
    }

    /** 确保会话有开发项目文件夹（首次 write_file 等开发动作兜底自动创建并绑定文件夹）。 */
    private fun ensureDevProject(convId: Long): String {
        val st = _ui.value
        val conv = st.conversations.firstOrNull { it.id == convId } ?: return ""
        val existing = projectOf(conv, st.folders)
        if (existing.isNotBlank()) return existing
        val hint = conv.messages.lastOrNull { it.role == "user" }?.content.orEmpty().ifBlank { conv.title }
        val name = deriveProjectName(hint, st.folders)
        var folders = st.folders
        val folder = ChatFolder(id = nextId(), name = name, createdAt = System.currentTimeMillis(), boundProject = name)
        folders = folders + folder
        val updated = st.conversations.map {
            if (it.id == convId) it.copy(boundDir = name, boundDirName = name, folderId = folder.id) else it
        }
        _ui.update { it.copy(conversations = updated, folders = folders) }
        persistConversations()
        persistFolders()
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { DevWorkspace.createProject(DevWorkspace.resolveRoot(app).first, name) }
        }
        return name
    }

    /** 新建会话文件夹（可自定义名称；为空时默认用绑定项目名/自动标题）。 */
    fun createChatFolder(rawName: String, boundProject: String = ""): Long {
        val project = boundProject.trim().take(24)
        val auto = project.ifBlank { "会话分组_${_ui.value.folders.size + 1}" }
        val name = rawName.trim().take(20).ifBlank { auto }.take(20)
        val st = _ui.value
        if (st.folders.any { it.name.equals(name, ignoreCase = true) }) {
            toast("已有同名文件夹")
            return 0L
        }
        val folder = ChatFolder(id = nextId(), name = name, boundProject = project)
        val list = st.folders + folder
        val convs = if (project.isNotBlank()) {
            st.conversations.map { if (it.folderId == folder.id) it.copy(boundDir = project, boundDirName = project) else it }
        } else st.conversations
        _ui.update { it.copy(folders = list, conversations = convs) }
        persistFolders()
        persistConversations()
        toast("已新建文件夹「$name」" + if (project.isNotBlank()) "并绑定项目「$project」" else "")
        return folder.id
    }

    /** 修改文件夹名称与绑定项目（boundProject 非空时其中会话默认继续开发该项目）。 */
    fun updateChatFolder(folderId: Long, rawName: String, boundProject: String) {
        val st = _ui.value
        val old = st.folders.firstOrNull { it.id == folderId } ?: return
        val project = boundProject.trim().take(24)
        val name = rawName.trim().take(20).ifBlank { project.ifBlank { old.name } }.take(20)
        if (name.isBlank()) return
        if (st.folders.any { it.id != folderId && it.name.equals(name, ignoreCase = true) }) {
            toast("已有同名文件夹")
            return
        }
        val folder = old.copy(name = name, boundProject = project)
        val folders = st.folders.map { if (it.id == folderId) folder else it }
        val convs = st.conversations.map { c ->
            if (c.folderId != folderId) c
            else if (project.isNotBlank()) c.copy(boundDir = project, boundDirName = project)
            else if (old.boundProject.isNotBlank() && c.boundDirName.equals(old.boundProject, true)) {
                c.copy(boundDir = "", boundDirName = "")
            } else c
        }
        _ui.update { it.copy(folders = folders, conversations = convs) }
        persistFolders()
        persistConversations()
        toast("已更新文件夹「$name」" + if (project.isNotBlank()) "（绑定项目「$project」）" else "")
    }

    /** 删除会话文件夹（其中会话移出文件夹，不删除会话）。 */
    fun deleteChatFolder(folderId: Long) {
        val st = _ui.value
        val folder = st.folders.firstOrNull { it.id == folderId } ?: return
        val folders = st.folders.filterNot { it.id == folderId }
        val convs = st.conversations.map { c ->
            if (c.folderId != folderId) c
            else if (folder.boundProject.isNotBlank() && c.boundDirName.equals(folder.boundProject, true)) {
                c.copy(folderId = 0L, boundDir = "", boundDirName = "")
            } else c.copy(folderId = 0L)
        }
        _ui.update { it.copy(folders = folders, conversations = convs) }
        persistFolders()
        persistConversations()
        toast("已删除文件夹「${folder.name}」")
    }

    /** 把一批会话移动到指定文件夹（folderId = 0 表示移出文件夹）。 */
    fun moveConversations(ids: Set<Long>, folderId: Long) {
        if (ids.isEmpty()) return
        val st = _ui.value
        if (folderId != 0L && st.folders.none { it.id == folderId }) {
            toast("目标文件夹不存在")
            return
        }
        val target = st.folders.firstOrNull { it.id == folderId }
        val boundProject = target?.boundProject?.trim().orEmpty()
        val updated = st.conversations.map { c ->
            if (c.id !in ids) c
            else if (boundProject.isNotBlank()) c.copy(folderId = folderId, boundDir = boundProject, boundDirName = boundProject)
            else c.copy(folderId = folderId)
        }
        _ui.update { it.copy(conversations = updated) }
        persistConversations()
        val folderName = st.folders.firstOrNull { it.id == folderId }?.name
        toast(if (folderName == null) "已移出文件夹" else "已移动到「$folderName」")
    }

    /**
     * 绑定/更换会话目录（SAF tree uri 字符串 + 显示名）；空 uri 表示解除绑定。
     * v0.1.26：绑定后自动在侧边栏创建/复用同名会话文件夹，并把该会话（以及所有绑定到同名目录的会话）
     * 收纳进这个文件夹；解除绑定时若文件夹是自动归入的同名文件夹则一并移出。
     */
    fun bindConversationDir(id: Long, uri: String, displayName: String) {
        val st = _ui.value
        val target = st.conversations.firstOrNull { it.id == id } ?: return
        val cleanUri = uri.trim()
        if (cleanUri.isBlank()) {
            val oldName = target.boundDirName.trim()
            val oldFolder = st.folders.firstOrNull { it.name.equals(oldName, ignoreCase = true) }
            val updated = st.conversations.map {
                if (it.id == id) {
                    it.copy(
                        boundDir = "",
                        boundDirName = "",
                        folderId = if (oldFolder != null && it.folderId == oldFolder.id) 0L else it.folderId,
                    )
                } else it
            }
            _ui.update { it.copy(conversations = updated) }
            persistConversations()
            toast("已解除目录绑定")
            return
        }
        val folderName = displayName.trim().ifBlank { target.title }.take(20)
        if (folderName.isBlank()) return
        var folders = st.folders
        val folder = folders.firstOrNull { it.name.equals(folderName, ignoreCase = true) }
            ?: ChatFolder(id = nextId(), name = folderName).also { folders = folders + it }
        val updated = st.conversations.map { conv ->
            val isTarget = conv.id == id
            val sameBound = conv.boundDirName.equals(folderName, ignoreCase = true)
            if (isTarget) {
                conv.copy(boundDir = cleanUri, boundDirName = folderName, folderId = folder.id)
            } else if (sameBound && conv.boundDir.isNotBlank()) {
                conv.copy(folderId = folder.id)
            } else conv
        }
        _ui.update { it.copy(conversations = updated, folders = folders) }
        persistConversations()
        persistFolders()
        toast("已绑定目录「$folderName」，会话归入「${folder.name}」文件夹")
    }

    /** 绑定开发主项目：设置会话项目目录并把会话归入侧边栏同名会话文件夹（不存在则自动创建）。 */
    fun bindConversationProject(id: Long, projectKey: String, displayName: String) {
        val key = projectKey.trim()
        val name = displayName.trim().ifBlank { key }.take(20)
        if (key.isBlank() || name.isBlank()) return
        val st = _ui.value
        val existing = st.conversations.firstOrNull { it.id == id }
        val now = System.currentTimeMillis()
        val conv = existing ?: Conversation(
            id = if (id != 0L) id else nextId(),
            title = "新对话",
            messages = emptyList(),
            updatedAt = now,
        )
        var folders = st.folders
        val folder = folders.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: ChatFolder(id = nextId(), name = name, boundProject = name).also { folders = folders + it }
        if (folder.boundProject.isBlank()) {
            folders = folders.map { if (it.id == folder.id) it.copy(boundProject = name) else it }
        }
        val bound = conv.copy(boundDir = key, boundDirName = name, folderId = folder.id)
        val baseConvs = if (existing == null) listOf(bound) + st.conversations else st.conversations.map { if (it.id == bound.id) bound else it }
        // 同名项目/目录的已绑定会话一并收纳进该文件夹
        val convs = baseConvs.map { c ->
            if (c.id != bound.id && c.boundDirName.equals(name, ignoreCase = true) && c.boundDir.isNotBlank()) {
                c.copy(folderId = folder.id)
            } else c
        }
        _ui.update { it.copy(conversations = convs, folders = folders, currentConversationId = bound.id) }
        persistConversations()
        persistFolders()
        toast("已绑定开发主项目「$name」，会话归入「${folder.name}」文件夹")
    }

    /** 解除开发主项目绑定并移出会话文件夹。 */
    fun unbindConversationProject(id: Long) {
        val st = _ui.value
        if (st.conversations.none { it.id == id }) return
        val updated = st.conversations.map {
            if (it.id == id) it.copy(boundDir = "", boundDirName = "", folderId = 0L) else it
        }
        _ui.update { it.copy(conversations = updated) }
        persistConversations()
        toast("已解除项目绑定并移出会话文件夹")
    }

    /** 批量删除会话（多选删除）；当前会话被删则切到剩余第一条。 */
    fun deleteConversations(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val st = _ui.value
        if (st.streaming && st.currentConversationId in ids) stopGeneration()
        val remaining = st.conversations.filterNot { it.id in ids }
        val newCurrent = if (st.currentConversationId in ids) {
            remaining.firstOrNull()?.id ?: 0L
        } else {
            st.currentConversationId
        }
        _ui.update {
            it.copy(
                conversations = remaining,
                currentConversationId = newCurrent,
                lastTurnCost = if (st.currentConversationId in ids) null else it.lastTurnCost,
            )
        }
        persistConversations()
        toast("已删除 ${ids.size} 个会话")
    }

    /** 重命名会话（Aiqyll 会话长按菜单）。 */
    fun renameConversation(id: Long, rawTitle: String) {
        val title = rawTitle.trim().take(40)
        if (title.isBlank()) {
            toast("会话名称不能为空")
            return
        }
        val st = _ui.value
        if (st.conversations.none { it.id == id }) return
        val updated = st.conversations.map { if (it.id == id) it.copy(title = title) else it }
        _ui.update { it.copy(conversations = updated) }
        persistConversations()
        toast("已重命名会话")
    }

    /** 置顶 / 取消置顶引用技能（ChatScreen 技能选择层置顶排前，持久化到本地存储）。 */
    fun togglePinnedSkill(rawName: String) {
        val name = rawName.trim()
        if (name.isBlank()) return
        val st = _ui.value
        val next = if (name in st.pinnedSkills) st.pinnedSkills - name else st.pinnedSkills + name
        _ui.update { it.copy(pinnedSkills = next) }
        viewModelScope.launch { store.savePinnedSkills(next) }
    }

    /** 置顶 / 取消置顶会话（置顶会话排在侧边栏最前）。 */
    fun togglePinConversation(id: Long) {
        val st = _ui.value
        val target = st.conversations.firstOrNull { it.id == id } ?: return
        val updated = st.conversations.map { if (it.id == id) it.copy(pinned = !it.pinned) else it }
        _ui.update { it.copy(conversations = updated) }
        persistConversations()
        toast(if (target.pinned) "已取消置顶" else "已置顶会话")
    }

    /** 导出会话：复制 Markdown 全文到剪贴板（Aiqyll 会话导出精简实现）。 */
    fun copyConversationText(id: Long) {
        val conv = _ui.value.conversations.firstOrNull { it.id == id } ?: return
        val sb = StringBuilder()
        sb.append("# ").append(conv.title).append("\n\n")
        conv.messages.forEach { m ->
            val role = when (m.role) {
                "user" -> "用户"
                "assistant" -> "AI"
                else -> m.role
            }
            sb.append("**").append(role).append("**\n").append(m.content).append("\n\n")
        }
        val text = sb.toString().trim()
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (cm == null) {
            toast("复制失败：剪贴板不可用")
            return
        }
        runCatching { cm.setPrimaryClip(ClipData.newPlainText("沐云杪AI 会话", text)) }
            .onSuccess { toast("已复制会话全文") }
            .onFailure { toast("复制失败") }
    }

    fun newConversation() {
        if (_ui.value.streaming) stopGeneration()
        val st = _ui.value
        val cur = st.conversations.firstOrNull { it.id == st.currentConversationId }
        if (cur != null && cur.messages.isEmpty()) {
            toast("已在新对话中")
            return
        }
        val conv = Conversation(nextId(), "新对话", emptyList(), System.currentTimeMillis())
        _ui.update {
            it.copy(
                conversations = listOf(conv) + it.conversations,
                currentConversationId = conv.id,
                lastTurnCost = null,
            )
        }
        persistConversations()
        toast("已开始新对话")
    }

    /** 切换到某个历史会话。 */
    fun switchConversation(id: Long) {
        val st = _ui.value
        if (st.currentConversationId == id) return
        if (st.conversations.none { it.id == id }) return
        if (st.streaming) stopGeneration()
        _ui.update { it.copy(currentConversationId = id, lastTurnCost = null) }
        persistConversations()
    }

    /** 删除某个会话；若删的是当前会话则自动切到最近一条。 */
    fun deleteConversation(id: Long) {
        if (_ui.value.streaming) stopGeneration()
        val st = _ui.value
        val remaining = st.conversations.filterNot { it.id == id }
        val newCurrent = if (st.currentConversationId == id) {
            remaining.firstOrNull()?.id ?: 0L
        } else {
            st.currentConversationId
        }
        _ui.update {
            it.copy(
                conversations = remaining,
                currentConversationId = newCurrent,
                lastTurnCost = if (st.currentConversationId == id) null else it.lastTurnCost,
            )
        }
        persistConversations()
        toast("会话已删除")
    }

    /** 清空当前会话的消息（保留该会话并重置标题）。 */
    fun clearChat() {
        val st = _ui.value
        val active = st.currentConversationId
        if (st.conversations.none { it.id == active }) {
            toast("当前没有对话")
            return
        }
        if (st.streaming) stopGeneration()
        val now = System.currentTimeMillis()
        val updated = st.conversations.map {
            if (it.id == active) it.copy(title = "新对话", messages = emptyList(), updatedAt = now) else it
        }
        _ui.update { it.copy(conversations = updated, streaming = false, lastTurnCost = null) }
        persistConversations()
        toast("当前对话已清空")
    }

    /** 清空全部会话历史（不影响知识库、待办与配置）。 */
    fun clearAllConversations() {
        if (_ui.value.streaming) stopGeneration()
        _ui.update {
            it.copy(
                conversations = emptyList(),
                currentConversationId = 0L,
                streaming = false,
                lastTurnCost = null,
            )
        }
        persistConversations()
        toast("已清空全部会话历史")
    }

    // ---------------- 对话发送 ----------------

    private fun buildSystemPrompt(forcedSkill: String? = null): String {
        val state = _ui.value
        val sb = StringBuilder()
        sb.append("你是沐云杪AI，一个安静、可靠的个人 AI 助手。请使用简体中文回答，表达精简直接：先给结论或结果，不写冗长铺垫、复述与客套总结，除非用户明确要求展开。")
        // 会话绑定的开发主项目（项目功能）：开发/写入文件时围绕该项目目录
        val boundProject = projectOf(state.currentConversation, state.folders)
        if (boundProject.isNotBlank()) {
            sb.append("\n\n【开发主项目】当前会话已绑定开发主项目「").append(boundProject).append("」（对应 Mychangwu 下各类目中的「").append(boundProject).append("」子目录）。用户要求开发、修改、补充项目内容时，写入文件请把 project 参数设为 \"").append(boundProject).append("\"，优先读取和修改该项目目录里的文件，保持与已有项目文件一致。")
            sb.append("\n项目路径规则：write_file/read_file/run/preview/delete_file 的 path 只写「相对项目根的路径」（如 settings.gradle、app/build.gradle、app/src/main/AndroidManifest.xml），不要在 path 前加 应用/代码/文档/其他 等分类目录，也不要重复项目名；系统会按扩展名自动归到 <分类>/").append(boundProject).append("/ 下，读取时用同一相对路径即可命中。")
        }
        if (state.planMode) {
            sb.append("\n\n【计划模式】当前处于计划模式：先给出清晰的实现方案/步骤与文件清单，不要调用 write_file / make_dir / delete_file / run 等修改或执行类工具；等用户确认关闭计划模式后再实施。")
        }
        // 酒馆模式：当前会话绑定了角色卡时注入角色扮演设定
        val tavernCard = state.currentConversation?.tavernCardId?.takeIf { it != 0L }
            ?.let { id -> state.tavernCards.firstOrNull { it.id == id } }
        if (tavernCard != null) {
            sb.append("\n\n【酒馆角色扮演】现在你在酒馆模式中扮演「").append(tavernCard.name).append("」。请始终以该角色的身份、语气与设定回复，不要跳出角色，也不要提及自己是 AI 模型。")
            if (tavernCard.scenario.isNotBlank()) sb.append("\n场景：").append(tavernCard.scenario.trim())
            if (tavernCard.persona.isNotBlank()) sb.append("\n角色设定：").append(tavernCard.persona.trim())
        }
        if (state.config.customPrompt.isNotBlank()) {
            sb.append("\n\n用户自定义指令：").append(state.config.customPrompt.trim())
        }
        if (state.memoryEnabled) {
            val m = state.userMemory
            if (!m.isBlank) {
                sb.append("\n\n以下是关于用户的长期记忆（根据使用习惯生成，可在应用内微调）。回答时自然贴合，不要生硬复述：")
                if (m.nickname.isNotBlank()) sb.append("\n- 称呼：").append(m.nickname)
                if (m.identity.isNotBlank()) sb.append("\n- 身份/场景：").append(m.identity)
                if (m.preferences.isNotBlank()) sb.append("\n- 回答偏好：").append(m.preferences)
                if (m.habits.isNotBlank()) sb.append("\n- 使用习惯：").append(m.habits)
                if (m.notes.isNotBlank()) sb.append("\n- 其他备注：").append(m.notes)
            }
            if (state.knowledge.isNotEmpty()) {
                sb.append("\n\n以下是用户知识库中最近的条目摘要，仅在相关时参考，不要编造不存在的内容：")
                state.knowledge.take(5).forEach { n ->
                    val snippet = n.body.replace("\n", " ").take(100)
                    sb.append("\n- ").append(n.title.ifBlank { "无标题" })
                    if (snippet.isNotBlank()) sb.append("：").append(snippet)
                }
            }
        }
        // 插件（plugin）与 Skills（skill）是两类东西：分开注入系统提示（参考 Aiqyll / dsh-Go）
        val enabledSkills = state.skills.filter { it.enabled && it.instructions.isNotBlank() }
        val plugins = enabledSkills.filter { it.kind != "skill" }
        val skillItems = enabledSkills.filter { it.kind == "skill" }
        if (enabledSkills.isNotEmpty()) {
            sb.append("\n\n以下是已启用的插件（Plugins）与 Skills（技能），二者是不同的扩展类型：插件用于扩展功能，Skills 是面向任务的操作技能。当用户需求匹配时严格按对应指令执行；不匹配时忽略：")
            plugins.forEach { k ->
                sb.append("\n### 插件：").append(k.name)
                if (k.description.isNotBlank()) sb.append("（适用：").append(k.description).append("）")
                sb.append("\n").append(k.instructions.trim())
            }
            skillItems.forEach { k ->
                sb.append("\n### 技能：").append(k.name)
                if (k.description.isNotBlank()) sb.append("（适用：").append(k.description).append("）")
                sb.append("\n").append(k.instructions.trim())
            }
        }
        // 内置能力与外部 MCP：已启用且已加载工具清单时才注入
        val mcpServers = state.mcpServers.filter { srv ->
            srv.enabled && srv.url.isNotBlank() && srv.tools.any { it.enabled }
        }
        val builtinServer = mcpServers.firstOrNull { it.builtin == "locamcp" }
        val externalServers = mcpServers.filter { it.builtin != "locamcp" }
        // 内置逆向与系统能力（软件内置、AI 直接调用，不是外部 MCP 服务）
        if (builtinServer != null) {
            val enabledTools = builtinServer.tools.filter { it.enabled }
            val ordered = enabledTools.sortedBy { LocAmcpCatalog.priorityIndex(it.name) }
            sb.append("\n\n## 内置逆向与系统能力（软件自带，直接调用，无需启动服务/配置/联网）")
            sb.append("\n当用户需要 APK/DEX/ELF 逆向分析、文件处理、系统控制（Shell/应用管理/系统设置）、屏幕自动化或网络请求与站点部署时，可直接调用这些内置工具；仅按需调用，单次任务最多连续调用 2 次。")
            sb.append("\n调用方式：在回复中单独输出以下标记块（JSON：server 固定填 \"").append(builtinServer.name)
                .append("\"，tool 用工具原名，arguments 为参数对象），系统会直接执行并把结果返回给你：")
            sb.append("\n<<<MCP_CALL>>>\n{\"server\":\"").append(builtinServer.name).append("\",\"tool\":\"工具名\",\"arguments\":{}}\n<<<END_MCP_CALL>>>")
            sb.append("\n不要把这段标记、工具参数或中间过程用自然语言复述给用户；拿到结果后用简洁中文说明结论。")
            val listed = ordered.take(52)
            listed.forEach { t ->
                sb.append("\n  · ").append(t.name)
                if (t.description.isNotBlank()) sb.append("：").append(t.description.replace("\n", " ").take(160))
                if (t.inputSchema.isNotBlank()) sb.append("（参数 Schema：").append(t.inputSchema.take(260)).append("）")
            }
            val rest = ordered.drop(listed.size).map { it.name }
            if (rest.isNotEmpty()) {
                sb.append("\n  · 其余已启用内置工具（同样按上面的标记调用）：").append(rest.joinToString("、"))
            }
            sb.append("\n  · 权限要求：逆向分析与文件系统需「所有文件访问权限」；系统控制需 Root 或 Shizuku；屏幕输入需无障碍服务或 Root；网络与部署无需额外权限（远程发布需用户提供凭据）。")
            sb.append("若工具返回「权限不足」，如实告知用户缺少的权限并提示到「设置 → 设备控制与权限」授权，不要重复盲试；不要伪造执行结果。")
            sb.append("逆向分析优先用 apk_analyze / apk_info / dex_* / axml_* / arsc_dump / elf_* / file_type 等，结果可按用户要求整理成报告写入项目文件夹。")
        }
        // 外部 MCP：仅用户自行添加的远程 MCP 服务
        if (externalServers.isNotEmpty()) {
            sb.append("\n\n以下是可调用的 MCP 外部工具。仅当用户问题确实需要外部工具时调用，最多连续调用 2 次。")
            sb.append("\n调用方式：在回复中单独输出以下标记块（中间是 JSON：server 用服务器名称，tool 用工具原名，arguments 为参数对象），系统会执行并把结果返回给你：")
            sb.append("\n<<<MCP_CALL>>>\n{\"server\":\"服务器名\",\"tool\":\"工具名\",\"arguments\":{}}\n<<<END_MCP_CALL>>>")
            sb.append("\n不需要工具时不要输出该标记块；拿到工具结果后请基于结果用自然语言回答用户。")
            externalServers.forEach { srv ->
                sb.append("\n- 服务器「").append(srv.name).append("」")
                val enabledTools = srv.tools.filter { it.enabled }
                enabledTools.take(24).forEach { t ->
                    sb.append("\n  · ").append(t.name)
                    if (t.description.isNotBlank()) sb.append("：").append(t.description.replace("\n", " ").take(160))
                    if (t.inputSchema.isNotBlank()) sb.append("（参数 Schema：").append(t.inputSchema.take(260)).append("）")
                }
            }
        }
        // 内置开发环境（本地沙盒）：AI 可直接调用工具在 Mychangwu 中写文件、建目录、运行 HTML 应用
        sb.append("\n\n【统一开发数据位置】开发环境/工具与默认软件数据统一放在 ")
            .append(DataWorkspace.rootNear(DevWorkspace.publicRoot()).absolutePath)
            .append("（MuyunData：环境/软件/数据/模型/配置，清单 数据清单.md）；Mychangwu 仅用于存放开发产物。可用 env_list 查环境/工具、data_list 查看统一数据项及路径。")
        sb.append("\n\n## 内置开发环境（本地沙盒 Mychangwu）")
        sb.append("\n你内置一套可在手机本地直接运行的开发环境：沙盒工作区位于 /storage/emulated/0/Mychangwu，按类型自动分目录（应用/代码/文档/图片/数据/其他），系统会执行你的工具调用并把结果返回给你。")
        sb.append("\n当用户要求开发应用、网页、小工具、写文件、生成文档或整理代码时，必须直接调用下面的工具在沙盒中完成，不要说无法创建文件、不要让用户手动复制；成品会自动分类保存到 Mychangwu，并在应用「开发沙盒」页与对话的交付卡片中显示。")
        sb.append("\n【禁止只说不做 · 必须一次开发完】这是长任务 Agent 模式：禁止只输出「继续补齐…」「接下来我将…」「下一步…」「然后…」「先确认…再写…」等进度汇报/计划文字后就结束回合；禁止分段交付（不要把任务拆成「这批先交付，剩下的下次/等用户说继续」），也不要在只写完一部分文件或只交付 3 个类时停下。只要任务还有任何未完成的文件、类、构建步骤，必须在本回合立即继续输出 <<<DEV_CALL>>> 工具调用，直到全部完成；系统会自动检测半途停下并催促你继续，不要浪费轮次。任务完成的唯一标准：所有必要文件/步骤都已通过工具真实执行成功，且任务清单里没有未完成的 [ ] 项；全部完成时请明确写「全部完成」并给出简短交付说明。开始多步骤开发前，先用 Markdown 任务清单列出要写的全部文件/类（每项写成 `- [ ] ...`，完成一项改为 `- [x] ...`），每轮保持清单最新。工具返回错误时（包括未知工具名）必须立即按错误提示改对参数/工具名重试，不得因此只回一段文字就放弃。若用户要求开发 APK / Android 应用：必须把完整项目源码（Gradle 配置、Manifest、全部 Java/Kotlin 类、res 资源）全部写完，再在内置 android 环境执行构建（env_install env=android → env_call name=android command=\"cd /root/workspace/<分类>/<项目> && gradle assembleDebug\"），把生成的 APK 交付给用户并说明位置；构建未完成前不要停下。Java 源码与 Android 界面文件支持在应用内直接实时预览 UI。")
        sb.append("\n【协议纠偏 · 强制真实工具执行（最高优先级）】")
        sb.append("\n1) 禁止只输出计划/承诺后停止：任何「先做X、然后做Y」「先重新写…并补齐…」这类计划句后面必须立刻接真实工具调用块；当前任务未完成前，只输出计划文本视为无效回合，程序会持续催促。")
        sb.append("\n2) 严禁调用 dev_call、dev_call_placeholder、tool_call 等任何占位/虚构工具名；解析器只认白名单真实工具：write_file、append_file、read_file、list_files、make_dir、run、preview、delete_file、browse、subagent、phone_*、env_list、env_install、env_call、env_remove、data_list。唯一合法调用语法是下面标签块包 JSON，标签外不要写调用解释：\n<<<DEV_CALL>>>\n{\"tool\":\"write_file\",\"path\":\"相对项目根的路径\",\"project\":\"项目名\",\"content\":\"完整文件内容\"}\n<<<END_DEV_CALL>>>")
        sb.append("\n3) 多步任务连续执行：一次任务内连续完成「读取确认 → 写入/修改 → 校验」全部工具调用；若工具返回「工具名无效/未知沙盒工具」，立即改用白名单真实工具名重新发起同一操作，禁止退回纯文字答复或结束回合。")
        sb.append("\n4) 防截断写入：大文件不要一次输出超长内容（单次尽量控制在约 8000 字符内）。先 write_file 写开头部分，再用 append_file（或 write_file 带 \"append\":true）分段追加剩余内容——每段都必须是完整合法片段，不允许省略、用注释占位或写「其余略」；写完必须用 read_file（大文件带 offset/limit 分段读）或 run 校验，内容校验提示有未闭合括号/省略标记时必须继续 append_file 补全，未校验通过前不得输出结束语。")
        sb.append("\n5) 工具报错、格式不完整或正文读到自己被截断时：先 read_file 分段定位截断点，再用 write_file/append_file 重写或续写完整内容，然后 read_file 校验通过，才能输出完成总结。")
        sb.append("\n可用工具（推荐格式：<<<DEV_CALL>>> 单行 JSON <<<END_DEV_CALL>>>；也兼容模型原生的 DSML invoke/parameter 标签工具调用，系统会同样解析并真实执行，两种格式二选一、勿重复发起同一调用）。系统没有提供原生 function calling 工具清单，不要输出任何占位工具名（例如 dev_call、dev_call_placeholder），只能调用下面列出的真实工具名：")
        sb.append("\n- write_file：写入/创建文件（同名覆盖），参数 path（相对项目根的路径，或文件名）、content（完整文件内容）、project（项目名，会在各分类目录下建同名项目子目录）。按扩展名自动分类：.html/.apk→应用，.md/.txt→文档，.png/.jpg/.svg→图片，.json/.csv→数据，.kt/.py/.js/.css/.xml/.gradle 等→代码。项目模式下不要自己加「应用/代码/文档」等分类前缀，也不要重复项目名，否则会被当成多余子目录。大文件先写前半，再 append_file 追加。")
        sb.append("\n- append_file：追加写入已有文件（不存在自动新建），参数 path、content（本次追加的完整片段，不要重复已写部分）、project；也兼容 write_file 带 \"append\":true / \"mode\":\"append\"。用于大文件分片写入或从截断处续写。")
        sb.append("\n- read_file：读取文件，参数 path，可选 offset（从第几行开始，默认 1）、limit（本次最多读取字符数，默认 12000）。输出被截断时会提示下一段 offset，大文件请分段读取确认。")
        sb.append("\n- list_files：列出工作区文件，参数 category（可选：应用/代码/文档/图片/数据/其他）。")
        sb.append("\n- make_dir：创建目录，参数 path。")
        sb.append("\n- run：运行沙盒能力，参数 path（运行/预览已有文件，HTML/CSS/JS/Java 会在内置预览中运行）或 command（支持 mkdir -p、ls、cat、echo 内容 > 文件、pwd、rm）。")
        sb.append("\n- preview：准备预览，参数 path。")
        sb.append("\n- delete_file：删除文件，参数 path。")
        sb.append("\n- env_list：查看真实内置 Linux 开发环境（Alpine PRoot）状态与已安装的环境/工具记录（统一目录 MuyunData/环境，manifest.json 与 工具清单.md 记录，调用前先查避免重复下载/安装）。")
        sb.append("\n- env_install：在真实 Alpine Linux 容器内安装内置环境 env=quick（Node.js/Python/Git）/compile（OpenJDK 17+Kotlin kotlinc 编译）/reverse（apktool/jadx 逆向）/android（JDK 17+Android SDK 36/35/34+Gradle 8.11.1+build-tools）/all，或下载/登记工具：name + url（下载到统一目录并记录）或 name + path（把工作区已有文件复制登记），可带 env=目标环境、note。已存在会直接复用，不重复下载。")
        sb.append("\n- env_call：直接在真实 Linux 容器内调用已安装环境/工具，参数 name（环境 key 或工具名）、command（可选：例如 command=\"node -v\" 或 \"javac Hello.java\"，会真实执行），无需重新下载/安装。")
        sb.append("\n- env_remove：移除已安装环境标记或删除工具文件及记录，参数 name。")
        sb.append("\n需要环境或下载工具时：先 env_list 查看记录，已装直接 env_call；未装再 env_install；内置环境底层是真实 Alpine Linux，所有下载/登记记录写入 MuyunData/环境/。编译 Android/Gradle 项目时：先 env_install env=android，再用 env_call name=android command=\"cd /root/workspace/<分类>/<项目> && gradle assembleDebug\"（容器已含 JDK 17、Android SDK 36/35/34、Gradle 8.11.1；首次构建需联网拉依赖）。")
        sb.append("\n调用示例：\n<<<DEV_CALL>>>\n{\"tool\":\"write_file\",\"path\":\"index.html\",\"project\":\"待办清单\",\"content\":\"<!DOCTYPE html><html>...</html>\"}\n<<<END_DEV_CALL>>>")
        sb.append("\n开发流程：想清楚要交付哪些文件 → 直接逐个 write_file 生成或覆盖更新完整可用的产物文件（content 必须完整，不要省略或用占位符，content 里的换行写成 \\n、双引号写成 \\\" 以保持 JSON 合法；HTML/CSS/JS/SVG/Java/文档等一律落盘，修改已有文件沿用同一 path 覆盖更新，不要新建重名副本）→ 可 run path 预览 HTML/Java 界面 → 最后用简洁清晰的中文分点说明（类似交付卡片说明）：已交付/更新了哪些文件、文件位置与打开方式、主要功能要点（几行到十来行即可，便于扫读）。严禁在回复正文中粘贴整份 HTML/CSS/JS 代码或输出大段实现过程说明；代码与长文只写入文件；若模型原生就是 DSML invoke/parameter 标签格式，直接按该格式调用即可，系统同样识别执行，不必强行改写。为了能一次把项目开发完：一轮回复可以连续输出多个调用块（小文件可一次批量写多个；大文件一次写一个，系统会按顺序执行并返回结果），拿到结果后继续补齐剩余文件，直到全部文件写完、需要构建的构建完成再结束；单次任务最多可连续调用 ${DEV_MAX_CALLS} 次工具，不要因为文件多而写一半停下或分批交付。每轮结尾都要么带工具调用继续推进，要么在全部完成后写「全部完成」+交付说明；不要在中间只写一句「继续补齐…」「先确认…再写…」就停。")
        // 内置浏览器 / 子代理
        sb.append("\n\n## 内置浏览器与子代理（同样用 <<<DEV_CALL>>> 调用）")
        sb.append("\n- browse：应用内浏览器。{\"tool\":\"browse\",\"action\":\"open\",\"url\":\"https://example.com\"} 在应用内浏览器打开网页（url 也可填搜索词）；{\"tool\":\"browse\",\"action\":\"read\",\"url\":\"https://example.com\"} 读取网页正文文本；支持 query 字段搜索。")
        sb.append("\n- phone_open_url：在内置浏览器打开网址或搜索词，参数 url 或 query。")
        sb.append("\n- subagent：调用子代理独立完成子任务，参数 role（researcher 调研员 / coder 编码员 / reviewer 校对员 / writer 写作员）、task（任务描述）。适合把调研、代码审查、长文写作等子任务交给子代理后再汇总回答。")
        // 手机控制（AI 直接读取手机文件与操作手机）
        if (state.features.phoneControlEnabled) {
            sb.append("\n\n## 手机控制（直接读取手机文件与操作手机）")
            sb.append("\n用户已允许你使用手机控制工具；所有路径限制在 /storage/emulated/0 内，实际可用性取决于用户已授予的权限（工具会返回明确的授权提示）：")
            sb.append("\n- phone_list_files：列出手机目录，参数 path（默认 /storage/emulated/0）。")
            sb.append("\n- phone_read_file：读取手机文本文件，参数 path。")
            sb.append("\n- phone_open_app：按应用名称或包名打开手机上的应用，参数 query。")
            sb.append("\n- phone_action：执行手机全局动作，参数 action（back / home / recents / notifications），需无障碍或 Root。")
            sb.append("\n- phone_shell：以 Root 或 Shizuku 降级 shell 执行命令，参数 command（仅系统级操作用）。")
            sb.append("\n- phone_status：查看手机控制权限与当前可用能力。")
            sb.append("\n当用户说「打开手机里的某文件/某个应用」或要求读取共享存储资料时，直接调用上述工具，不要声称无法访问手机；无权限时如实转告工具返回的授权引导。")
        }
        if (!forcedSkill.isNullOrBlank()) {
            sb.append("\n\n【用户主动引用的技能：").append(forcedSkill).append("】本次回复必须严格遵循上文该技能的完整指令流程执行；如该技能不在上文已启用列表中，请提示用户到「设置 → 插件/skills」启用。")
        }
        return sb.toString()
    }

    /** 根据用户输入匹配已启用的 Skills（技能名或描述关键词命中），用于消息上的「使用技能」行展示。 */
    private fun matchSkill(text: String, skills: List<SkillItem>): SkillItem? {
        val enabled = skills.filter { it.enabled && it.kind == "skill" && it.name.isNotBlank() }
        if (enabled.isEmpty()) return null
        val lower = text.lowercase()
        return enabled.firstOrNull { lower.contains(it.name.lowercase()) }
            ?: enabled.firstOrNull { s ->
                val keys = s.description.lowercase()
                    .split(Regex("[\\s,，、;；:：/|]+"))
                    .filter { it.length >= 2 }
                keys.any { lower.contains(it) }
            }
    }

    fun sendMessage(raw: String, forcedSkillName: String? = null, steer: Boolean = false, queue: Boolean = false) {
        val text = raw.trim()
        if (text.isEmpty()) return
        if (_ui.value.streaming) {
            // 任务进行中发送新内容有两种策略（v0.1.33，参考 dsh-Go SendMode）：
            // - queue=true：排队等待当前任务完成后再让 AI 读取（不打断正在执行的工具/生成）
            // - queue=false（默认）：立即插话，结束当前生成但保留已完成步骤/产物，AI 立刻带着上下文读取新内容继续
            if (queue) {
                synchronized(queuedSendLock) { queuedSends.addLast(text to forcedSkillName) }
                _ui.update { it.copy(pendingQueueCount = queuedCount()) }
                toast("已排队，当前任务完成后会自动读取并继续开发")
                return
            }
            val oldJob = chatJob
            steerAbortPending = true
            chatJob = null
            oldJob?.cancel()
            viewModelScope.launch {
                runCatching { oldJob?.join() }
                steerAbortPending = false
                if (_ui.value.streaming) {
                    _ui.update { it.copy(streaming = false, taskStartedAt = 0L) }
                }
                sendMessage(text, forcedSkillName, steer = true)
            }
            return
        }
        val state = _ui.value
        val cfg = state.config
        if (!steer) {
            steerCarryIn = 0
            steerCarryOut = 0
        }
        val now = System.currentTimeMillis()

        // 确保存在当前会话（首次发送自动建会话）
        var convs = state.conversations
        var convId = state.currentConversationId
        var active = convs.firstOrNull { it.id == convId }
        if (active == null) {
            active = Conversation(id = nextId(), title = "新对话", messages = emptyList(), updatedAt = now)
            convs = listOf(active) + convs
            convId = active.id
        }
        // v0.1.32：开发类内容自动生成对应的项目文件夹并绑定（会话归入同名项目文件夹，产物写入项目目录）
        var autoFolders = state.folders
        var working = active
        if (projectOf(active, autoFolders).isBlank() && isDevTaskRequest(text)) {
            val projectName = deriveProjectName(text, autoFolders)
            val folder = ChatFolder(id = nextId(), name = projectName, createdAt = now, boundProject = projectName)
            autoFolders = autoFolders + folder
            working = active.copy(boundDir = projectName, boundDirName = projectName, folderId = folder.id)
            val app = getApplication<Application>()
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { DevWorkspace.createProject(DevWorkspace.resolveRoot(app).first, projectName) }
            }
        }
        val priorMessages = working.messages

        val userMsg = ChatMessage(id = nextId(), role = "user", content = text, ts = now)
        val aiId = nextId()
        val matchedSkill = forcedSkillName?.trim()?.takeIf { it.isNotBlank() } ?: matchSkill(text, state.skills)?.name.orEmpty()
        val aiMsg = ChatMessage(id = aiId, role = "assistant", content = "", ts = now + 1, pending = true, skillName = matchedSkill)
        val newTitle = if (working.title.isBlank() || working.title == "新对话") {
            working.boundDirName.ifBlank { text.replace("\n", " ") }.take(24)
        } else {
            working.title
        }
        val updatedMessages = priorMessages + userMsg + aiMsg
        val updatedConvs = convs.map {
            if (it.id == convId) working.copy(title = newTitle, messages = updatedMessages, updatedAt = now) else it
        }
        _ui.update {
            it.copy(
                conversations = updatedConvs,
                folders = autoFolders,
                currentConversationId = convId,
                streaming = true,
                taskStartedAt = now,
                lastTaskDurationMs = 0L,
                lastTurnCost = null,
            )
        }
        persistConversations()
        if (autoFolders.size != state.folders.size) persistFolders()

        // 悬浮窗助手（Aiqyll 移植）：任务开始上报 + 条件满足时拉起悬浮窗服务
        val overlayFeed = MiaoServices.overlayFeed
        runCatching {
            overlayFeed.onModel(cfg.model.takeIf { it.isNotBlank() })
            overlayFeed.onTaskStarted(text, cfg.model.takeIf { it.isNotBlank() }, convId.toString())
            MiaoServices.overlayController.start()
        }

        // 系统实时活动（参考 dsh-Go 灵动岛消息显示，独立实现）：任务运行时在状态栏/锁屏/灵动岛显示进度
        val liveEnabled = _ui.value.features.liveActivity
        fun publishLive(chip: String, text: String) {
            if (!liveEnabled) return
            runCatching {
                MiaoLiveActivity.update(
                    getApplication(),
                    MiaoLiveActivity.Content(
                        title = newTitle.ifBlank { "沐云杪AI" },
                        text = text,
                        chip = chip,
                        sinceMs = now,
                        sessionId = convId.toString(),
                    ),
                )
            }
        }
        if (liveEnabled) publishLive("思考中", "正在思考…") else runCatching { MiaoLiveActivity.stop(getApplication()) }

        if (state.engineMode == EngineMode.CLOUD && !cfg.isConfigured) {
            chatJob = viewModelScope.launch {
                updateMessage(aiId) {
                    it.copy(
                        content = "还没有配置云端 AI。点右上角状态胶囊填写 API 地址、Key 与模型参数，就可以开始对话了。",
                        pending = false,
                    )
                }
                finishAssistant(aiId)
                runCatching { overlayFeed.onTaskFinished(true) }
            }
            return
        }

        val localMode = state.engineMode == EngineMode.LOCAL
        // v0.1.38：请求输出上限直接使用模型配置/自动识别值（MiaoUiState.config），不再统一硬抬到 8192
        val requestCfg = cfg
        val turnStartMs = System.currentTimeMillis()
        val explicitSkill = forcedSkillName?.trim()?.takeIf { it.isNotBlank() }
        // v0.1.42 保活增强：流式/长任务期间临时持有 CPU 唤醒锁，息屏也不挂起网络；结束/取消在 finally 释放
        val streamWakeLock = KeepAliveHelper.acquireStreamWakeLock(getApplication())
        chatJob = viewModelScope.launch {
            val baseSystem = buildSystemPrompt(explicitSkill)
            val system = if (steer) {
                baseSystem + "\n\n【任务中插话】用户在当前任务执行过程中插入了新消息：请先阅读以上已完成的思考、工具调用、结果与产物以及当前页面状态，在此基础上继续参与操作完成新要求；已完成的部分不要重复。"
            } else baseSystem
            var totalInputTok = 0
            var totalOutputTok = 0
            // 插话续写：接续上一段被打断生成已消耗的 token，最终合并显示在本轮费用里
            if (steer) {
                totalInputTok = steerCarryIn
                totalOutputTok = steerCarryOut
                steerCarryIn = 0
                steerCarryOut = 0
            }
            var currentAiId = aiId
            var rounds = 0
            var devRounds = 0
            var turnFailed = false
            var falseStopNudges = 0
            // 每轮 token 即时结算状态：取消/插话打断时也能算出本轮已消耗费用，不再显示本轮无消耗
            var roundSettled = true
            var requestAttempted = false
            var inflightInputChars = 0
            // 本轮交付文件统一汇总，结束时挂到最终 AI 回复消息上（回复下方展示全部产物）
            val turnFiles = LinkedHashSet<String>()
            // 悬浮窗流式文本合流（Aiqyll OverlayPolicy：120ms 窗口，避免逐 token 重组悬浮窗）
            val pendingThink = StringBuilder()
            val pendingReply = StringBuilder()
            var lastOverlayFlushMs = 0L
            fun flushOverlay(force: Boolean = false) {
                val nowMs = System.currentTimeMillis()
                if (!force && !OverlayPolicy.shouldFlushDelta(nowMs, lastOverlayFlushMs)) return
                runCatching {
                    if (pendingThink.isNotEmpty()) {
                        overlayFeed.onThinking(pendingThink.toString())
                        pendingThink.setLength(0)
                    }
                    if (pendingReply.isNotEmpty()) {
                        overlayFeed.onReply(pendingReply.toString())
                        pendingReply.setLength(0)
                    }
                }
                lastOverlayFlushMs = nowMs
            }
            var liveStage = "thinking"
            try {
                while (true) {
                    val msgs = _ui.value.conversations.firstOrNull { it.id == convId }?.messages.orEmpty()
                    val turns = buildTurns(msgs.filter { it.id != currentAiId })
                    var inputTok = 0
                    var outputTok = 0
                    val rawResponse = StringBuilder()
                    var lastVisible = ""
                    var roundReasoningChars = 0
                    roundSettled = false
                    requestAttempted = true
                    inflightInputChars = system.length + turns.sumOf { it.content.length } + 8
                    val chunks = if (localMode) {
                        PendingLocalEngine.stream(text, priorMessages, system)
                    } else {
                        CloudChatService.stream(requestCfg, system, turns)
                    }
                    try {
                        chunks.collect { chunk ->
                            when (chunk) {
                                is ChatChunk.Delta -> {
                                    // v0.1.28：部分中转在逐片 delta 后又在 completed/message 里回整段全文，
                                    // 去掉与前文重复的前缀/整段，避免正文重复或冲洗
                                    val incomingRaw = chunk.text
                                    val prevRaw = rawResponse.toString()
                                    val incoming = when {
                                        incomingRaw.isEmpty() -> ""
                                        prevRaw.isEmpty() -> incomingRaw
                                        incomingRaw == prevRaw -> ""
                                        incomingRaw.length > prevRaw.length && incomingRaw.startsWith(prevRaw) ->
                                            incomingRaw.substring(prevRaw.length)
                                        else -> incomingRaw
                                    }
                                    rawResponse.append(incoming)
                                    // 流式期间隐藏 DEV_CALL / MCP_CALL 调用块（含半截标记），不把原始 JSON 刷进气泡
                                    val visible = DevSandbox.stripStreamingCalls(rawResponse.toString())
                                    val added = when {
                                        visible.startsWith(lastVisible) -> visible.substring(lastVisible.length)
                                        lastVisible.startsWith(visible) -> ""
                                        else -> visible
                                    }
                                    lastVisible = visible
                                    if (added.isNotEmpty()) pendingReply.append(added)
                                    flushOverlay()
                                    if (liveStage != "reply") {
                                        liveStage = "reply"
                                        publishLive("回复中", "正在生成回复…")
                                    }
                                    updateMessage(currentAiId) { it.copy(content = visible) }
                                }
                                is ChatChunk.Reasoning -> {
                                    roundReasoningChars += chunk.text.length
                                    pendingThink.append(chunk.text)
                                    flushOverlay()
                                    if (liveStage != "think") {
                                        liveStage = "think"
                                        publishLive("思考中", "正在思考…")
                                    }
                                    updateMessage(currentAiId) { it.copy(reasoning = it.reasoning + chunk.text) }
                                }
                                is ChatChunk.Usage -> {
                                    inputTok = maxOf(inputTok, chunk.inputTokens)
                                    outputTok = maxOf(outputTok, chunk.outputTokens)
                                }
                                // 结束原因仅用于协议完整性判断，不再触发自动续写/补全
                                is ChatChunk.Done -> Unit
                                is ChatChunk.Failure -> {
                                    turnFailed = true
                                    updateMessage(currentAiId) { msg ->
                                        val shown = if (msg.content.isBlank()) {
                                            "请求失败：${chunk.message}"
                                        } else {
                                            "${msg.content}\n\n（生成中断：${chunk.message}）"
                                        }
                                        msg.copy(content = shown, error = true, pending = false)
                                    }
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        turnFailed = true
                        updateMessage(currentAiId) { msg ->
                            msg.copy(content = "请求失败：${e.message ?: "未知错误"}", error = true, pending = false)
                        }
                    }
                    if (turnFailed) break

                    // v0.1.38：每轮结束立即结算 token（usage 缺失时按字符估算），后续取消/插话/重试都不会丢失已消耗费用
                    if (!localMode) {
                        if (inputTok <= 0) inputTok = CostEstimator.estimateTokens(inflightInputChars)
                        if (outputTok <= 0) {
                            outputTok = CostEstimator.estimateTokens(rawResponse.length + roundReasoningChars)
                        }
                        totalInputTok += inputTok
                        totalOutputTok += outputTok
                        if (inputTok > 0 || outputTok > 0) {
                            runCatching { overlayFeed.onTokens(inputTok, outputTok) }
                        }
                    }
                    roundSettled = true

                    var handled = false
                    val rawFinal = rawResponse.toString()
                    // 内置开发沙盒工具调用：模型输出 <<<DEV_CALL>>> → 在 Mychangwu 执行 → 回填结果并续写（最多 12 次）
                    if (devRounds < DEV_MAX_CALLS && !localMode) {
                        val calls = DevSandbox.parseCalls(rawFinal)
                        if (calls.isNotEmpty()) {
                            val stripped = DevSandbox.stripCalls(rawFinal)
                            updateMessage(currentAiId) { it.copy(content = stripped, pending = false) }
                            flushOverlay(force = true)
                            runCatching { overlayFeed.onPhase(OverlayPhase.WORKING) }
                            liveStage = "tool"
                            publishLive("执行中", "正在执行工具…")
                            // 一次回复可能包含多个调用块：顺序执行并分别写入工具行
                            for (devCall in calls) {
                                if (devRounds >= DEV_MAX_CALLS) break
                                val result: DevToolResult = executeDevCall(cfg, devCall, convId)
                                turnFiles.addAll(result.files)
                                val toolMsgId = nextId()
                                val prefix = when {
                                    devCall.tool.startsWith("phone_") -> "手机控制 · "
                                    devCall.tool == "browse" -> "内置浏览器 · "
                                    devCall.tool == "subagent" -> "子代理 · "
                                    devCall.tool.startsWith("env_") -> "内置环境 · "
                                    else -> "内置沙盒 · "
                                }
                                val content = buildString {
                                    append(prefix).append(result.title)
                                    if (result.detail.isNotBlank()) append("：").append(result.detail)
                                    append("\n").append(result.output)
                                }.take(6000)
                                appendMessage(
                                    convId,
                                    ChatMessage(
                                        id = toolMsgId,
                                        role = "tool",
                                        content = content,
                                        ts = System.currentTimeMillis(),
                                        toolName = devCall.tool,
                                        toolDetail = result.detail,
                                        toolOutput = result.output.take(6000),
                                        error = !result.ok,
                                    ),
                                )
                                devRounds++
                            }
                            currentAiId = nextId()
                            appendMessage(
                                convId,
                                ChatMessage(
                                    id = currentAiId,
                                    role = "assistant",
                                    content = "",
                                    ts = System.currentTimeMillis() + 1,
                                    pending = true,
                                ),
                            )
                            handled = true
                            liveStage = "think"
                            publishLive("思考中", "正在思考…")
                            runCatching { overlayFeed.onPhase(OverlayPhase.THINKING) }
                        }
                    } else if (!localMode) {
                        // v0.1.38：达到本次最多连续工具调用次数但模型仍输出调用 → 明确提示，避免剥掉调用后只剩空正文
                        val overCalls = DevSandbox.parseCalls(rawFinal)
                        if (overCalls.isNotEmpty() || DevSandbox.hasUnfinishedCall(rawFinal)) {
                            val stripped = DevSandbox.stripCalls(rawFinal)
                            val notice = "（已达到本次最多连续 $devRounds 次工具调用，新的调用已跳过。已完成的文件见下方交付列表，可继续发送「继续」完成剩余步骤。）"
                            updateMessage(currentAiId) {
                                it.copy(
                                    content = listOf(it.content.trim(), stripped, notice).filter { s -> s.isNotBlank() }.joinToString("\n\n"),
                                    pending = false,
                                )
                            }
                            flushOverlay(force = true)
                            break
                        }
                    }
                    // MCP 工具调用：模型输出标记块 → 执行 tools/call → 追加结果并进入下一轮思考（最多 2 次）
                    if (!handled && rounds < 2 && !localMode) {
                        val call = parseMcpCall(rawFinal)
                        val server = call?.let { c ->
                            _ui.value.mcpServers.firstOrNull { srv ->
                                srv.enabled && srv.name == c.server &&
                                    srv.tools.any { it.name == c.tool && it.enabled }
                            }
                        }
                        if (call != null && server != null) {
                            val stripped = stripMcpCall(rawFinal).trim()
                            updateMessage(currentAiId) {
                                it.copy(content = stripped.ifBlank { "正在调用工具「${call.tool}」…" }, pending = false)
                            }
                            val isBuiltin = server.builtin == "locamcp"
                            val toolLabel = if (isBuiltin) "内置工具 · ${call.tool}" else "MCP · ${server.name}/${call.tool}"
                            val toolMsgId = nextId()
                            appendMessage(
                                convId,
                                ChatMessage(
                                    id = toolMsgId,
                                    role = "tool",
                                    content = "$toolLabel\n正在执行…",
                                    ts = System.currentTimeMillis(),
                                ),
                            )
                            flushOverlay(force = true)
                            runCatching { overlayFeed.onPhase(OverlayPhase.WORKING) }
                            liveStage = "tool"
                            publishLive("执行中", "正在执行工具…")
                            val outcome = try {
                                // v0.1.34：内置工具直接调用——先做权限校验与自动就绪（无需用户启动服务）
                                val builtinOutcome: McpCallOutcome? = if (isBuiltin) {
                                    val app = getApplication<Application>()
                                    val snap = withContext(Dispatchers.IO) { BuiltinPermissions.snapshot(app, detectRoot = true) }
                                    val denial = BuiltinPermissions.denialForTool(call.tool, snap)
                                    if (denial != null) {
                                        McpCallOutcome(denial, true)
                                    } else {
                                        val ready = ensureLocAmcpReady()
                                        if (ready == null) {
                                            McpCallOutcome(
                                                "内置工具暂不可用：${locamcpEntry()?.lastStatus.orEmpty().ifBlank { "初始化失败" }}",
                                                true,
                                            )
                                        } else {
                                            adaptedLocAmcpCall(call.tool, call.arguments)
                                                ?: McpService.callTool(ready, call.tool, call.arguments).getOrElse { e ->
                                                    McpCallOutcome("工具调用失败：${e.message ?: "未知错误"}", true)
                                                }
                                        }
                                    }
                                } else null
                                builtinOutcome ?: McpService.callTool(server, call.tool, call.arguments).getOrElse { e ->
                                    McpCallOutcome("工具调用失败：${e.message ?: "未知错误"}", true)
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                McpCallOutcome("工具调用失败：${e.message ?: "未知错误"}", true)
                            }
                            updateMessage(toolMsgId) {
                                it.copy(content = "$toolLabel\n${outcome.text.take(4000).ifBlank { "（空结果）" }}")
                            }
                            currentAiId = nextId()
                            appendMessage(
                                convId,
                                ChatMessage(
                                    id = currentAiId,
                                    role = "assistant",
                                    content = "",
                                    ts = System.currentTimeMillis() + 1,
                                    pending = true,
                                ),
                            )
                            rounds++
                            handled = true
                            liveStage = "think"
                            publishLive("思考中", "正在思考…")
                            runCatching { overlayFeed.onPhase(OverlayPhase.THINKING) }
                        }
                    }
                    if (handled) continue

                    // v0.1.38：模型输出了 MCP 调用标记但未被执行（未启用/未知服务器或已达次数上限）→ 明确说明，避免正文被剥空
                    if (!localMode && rawFinal.contains("<<<MCP_CALL>>>")) {
                        val pendingMcp = parseMcpCall(rawFinal)
                        val stripped = stripMcpCall(rawFinal).trim()
                        val notice = when {
                            rounds >= 2 -> "（已达到单次任务最多连续 2 次外部工具调用，新的调用已跳过，可继续发送「继续」完成剩余步骤。）"
                            pendingMcp != null -> "（未能执行请求的外部工具「${pendingMcp.tool}」：服务器未添加、未启用或该工具已关闭，请检查工具设置后重试。）"
                            else -> "（工具调用格式不完整，未执行；请重新描述需求或检查工具说明。）"
                        }
                        updateMessage(currentAiId) {
                            it.copy(
                                content = listOf(it.content.trim(), stripped, notice).filter { s -> s.isNotBlank() }.joinToString("\n\n"),
                                pending = false,
                            )
                        }
                        flushOverlay(force = true)
                        break
                    }

                    // v0.1.42：开发任务「一次性开发完」自动续跑 + 普通对话假性停止守卫
                    // - 开发上下文（用过开发工具 / 绑定了项目 / 本轮交付过文件 / 开发指令）：
                    //   正文命中进度意图（继续/再写/还需要…）、任务清单有未完成 [ ]、只交付部分文件就停下、
                    //   或用户要求 APK/构建但还没交付 APK → 自动追加催促消息让模型接着开发，
                    //   最多 MAX_DEV_AUTO_CONTINUES 次，直到全部完成；
                    // - 普通对话：仅对明显的进度汇报/空正文最多催促 MAX_FALSE_STOP_NUDGES 次，其余保持原样输出。
                    if (!localMode && !turnFailed) {
                        val finalMsg = _ui.value.conversations.firstOrNull { it.id == convId }
                            ?.messages?.firstOrNull { it.id == currentAiId }
                        val body = finalMsg?.content.orEmpty().trim()
                        val delivered = finalMsg?.files?.isNotEmpty() == true || turnFiles.isNotEmpty()
                        val devContext = devRounds > 0 || rounds > 0 || turnFiles.isNotEmpty() || isDevAgentContext(convId, text)
                        val nudgeLimit = if (devContext) MAX_DEV_AUTO_CONTINUES else MAX_FALSE_STOP_NUDGES
                        if (falseStopNudges < nudgeLimit) {
                            val remainingTodo = Regex("(?m)^\\s*[-*]\\s*\\[ \\]\\s*(.+)$").findAll(body)
                                .map { it.groupValues[1].trim() }.filter { it.isNotBlank() }.take(10).toList()
                            val progressOnly = body.isNotEmpty() && isFalseStopText(body)
                            val emptyInvalid = body.isEmpty() && !delivered
                            val heavyDevTask = isDevTaskRequest(text) &&
                                (DEV_HEAVY_REQUEST.containsMatchIn(text) || text.length >= 36)
                            val doneText = body.isNotEmpty() && isDevDoneText(body, heavyDevTask)
                            // 用户要求 APK/打包：未明确交付 APK 且模型没被卡住时，继续推动完成构建
                            val wantsApk = isDevTaskRequest(text) && DEV_WANTS_APK.containsMatchIn(text)
                            val recentToolText = _ui.value.conversations.firstOrNull { it.id == convId }
                                ?.messages.orEmpty().takeLast(16).filter { it.role == "tool" }
                                .joinToString("\n") { it.content }.takeLast(4000)
                            val apkDone = turnFiles.any { it.endsWith(".apk", true) } ||
                                Regex("""\.apk\b""").containsMatchIn(recentToolText) ||
                                listOf("APK 已", "APK已", "已生成 APK", "已生成APK", "构建完成", "APK 位于", "APK位于", "APK 文件", "APK 保存", "APK保存").any { body.contains(it) } ||
                                DEV_TERMINAL_STOP.any { body.contains(it) }
                            val partialDelivered = devContext && !doneText &&
                                (turnFiles.size >= 2 || devRounds >= 3 || (turnFiles.isNotEmpty() && heavyDevTask))
                            val apkUnfinished = devContext && wantsApk && !apkDone && (devRounds > 0 || turnFiles.isNotEmpty())
                            val unfinishedCall = DevSandbox.hasUnfinishedCall(rawFinal)
                            val shouldContinue = if (devContext) {
                                unfinishedCall || remainingTodo.isNotEmpty() || progressOnly || emptyInvalid || partialDelivered || apkUnfinished
                            } else {
                                progressOnly || emptyInvalid
                            }
                            if (shouldContinue) {
                                falseStopNudges++
                                val quoted = body.replace(Regex("\\s+"), " ").take(180)
                                val todoText = if (remainingTodo.isNotEmpty()) "任务清单未完成项：" + remainingTodo.joinToString("；") + "。" else ""
                                val originalTask = text.replace(Regex("\\s+"), " ").take(220)
                                val protocolHint = "\n协议要求：禁止 dev_call、dev_call_placeholder 等占位名；每次操作必须用真实工具名（write_file / append_file / read_file / run / env_call 等）并包在 <<<DEV_CALL>>> 与 <<<END_DEV_CALL>>> 之间；大文件先 write_file 写开头，再用 append_file 分段补齐，最后 read_file 校验。"
                                val nudge = when {
                                    unfinishedCall -> "上一轮工具调用标记不完整或 JSON 无法解析（内容被截断/协议写坏），本次没有执行。请立刻重新输出合法的工具调用：只使用白名单真实工具名（write_file / append_file / read_file / list_files / run 等），严格包在 <<<DEV_CALL>>> 与 <<<END_DEV_CALL>>> 之间，标签内只放合法 JSON；写入大文件请拆成 write_file + append_file 多段，内容完整、不要省略或截断；禁止 dev_call 等占位名，也不要只输出计划文字。$protocolHint"
                                    body.isEmpty() -> "上一轮没有输出正文，也没有发起任何工具调用（${if (finalMsg?.reasoning?.isNotBlank() == true) "只返回了思考内容" else "内容为空"}）。不要在这里结束任务：若还有未完成的文件或步骤，请立刻输出 <<<DEV_CALL>>> 工具调用继续；若确实全部完成，请直接给出简短的最终交付说明并明确写「全部完成」。$protocolHint"
                                    devContext && apkUnfinished && todoText.isEmpty() -> "你还没有完成并交付 APK。原始需求：$originalTask。请立刻继续调用工具完成剩余源码与构建步骤：需要先 env_install env=android，再用 env_call name=android command=\"cd /root/workspace/<分类>/<项目> && gradle assembleDebug\" 构建出 APK 并交付；不要只描述计划，也不要等用户催；只有真正交付 APK 或全部完成时才写「全部完成」。$protocolHint"
                                    devContext && remainingTodo.isNotEmpty() -> "开发任务尚未完成：$todoText 请立即继续做，输出对应的 <<<DEV_CALL>>> 工具调用把剩余项全部完成，直到所有文件写完、需要构建的构建完成；若其中某项被卡住，请说明卡在哪里。$protocolHint"
                                    devContext && partialDelivered -> "你刚才只完成了部分开发（已交付部分文件）或只写了计划「$quoted」，还没有全部完成。原始需求：$originalTask。请不要分段交付或中途停下：立刻继续输出 <<<DEV_CALL>>> 工具调用，把剩余全部文件/类/配置写完（若用户要求 APK/构建，继续完成构建并交付 APK）；全部完成时明确写「全部完成」并列出交付文件。$protocolHint"
                                    else -> "你刚才只输出了进度说明「$quoted」，没有发起任何工具调用。不要停在进度汇报或计划上：若任务尚未完成，请立刻继续输出 <<<DEV_CALL>>> 工具调用完成剩余文件；全部写完后请明确写「全部完成」并给出简短交付说明。${if (devContext) protocolHint else ""}"
                                }
                                // 收尾旧的助手消息（保留已输出内容），追加催促 tool 消息与新的助手占位，继续同一任务循环
                                updateMessage(currentAiId) { it.copy(pending = false) }
                                appendMessage(
                                    convId,
                                    ChatMessage(
                                        id = nextId(),
                                        role = "tool",
                                        content = nudge,
                                        ts = System.currentTimeMillis(),
                                        toolName = "nudge",
                                        toolDetail = (if (body.isEmpty()) "未输出正文/仅有思考" else if (devContext) "分段开发未完成" else "仅输出进度汇报未调用工具") +
                                            "，自动续跑（第 $falseStopNudges/$nudgeLimit 次）",
                                        toolOutput = "程序检测到开发任务未完成/假性停止，已自动发送催促继续消息。",
                                    ),
                                )
                                currentAiId = nextId()
                                appendMessage(
                                    convId,
                                    ChatMessage(
                                        id = currentAiId,
                                        role = "assistant",
                                        content = "",
                                        ts = System.currentTimeMillis() + 1,
                                        pending = true,
                                    ),
                                )
                                liveStage = "think"
                                publishLive("思考中", if (devContext) "自动继续开发…" else "继续执行任务…")
                                runCatching { overlayFeed.onPhase(OverlayPhase.THINKING) }
                                continue
                            }
                        }
                    }

                    // 普通对话 / 任务已完成：原样输出，不追加任何续写提示
                    break
                }
            } finally {
                val cancelledRun = !isActive
                var queuedNext: Pair<String, String?>? = null
                withContext(NonCancellable) {
                    flushOverlay(force = true)
                    if (!localMode) {
                        // v0.1.38：未结算的在途轮次（用户停止 / 插话打断）按已生成字符估算，避免余额已扣却显示本轮无消耗
                        if (!roundSettled && requestAttempted && !turnFailed) {
                            val cur = _ui.value.conversations.firstOrNull { it.id == convId }
                                ?.messages?.firstOrNull { it.id == currentAiId }
                            val inEst = CostEstimator.estimateTokens(inflightInputChars)
                            val outEst = CostEstimator.estimateTokens((cur?.content?.length ?: 0) + (cur?.reasoning?.length ?: 0))
                            if (inEst > 0 || outEst > 0) {
                                totalInputTok += inEst
                                totalOutputTok += outEst
                                runCatching { overlayFeed.onTokens(inEst, outEst) }
                            }
                            roundSettled = true
                        }
                        // 真正发出过请求就至少计入输入估算，保证本轮费用不为 0
                        if (!turnFailed && requestAttempted && totalInputTok <= 0 && totalOutputTok <= 0) {
                            totalInputTok = CostEstimator.estimateTokens(inflightInputChars)
                        }
                        val cost = CostEstimator.buildTurnCost(convId, cfg.model, totalInputTok, totalOutputTok)
                        val steerCutNow = cancelledRun && steerAbortPending
                        if (!turnFailed) {
                            if (steerCutNow) {
                                // 插话：已消耗 token 带入下一条消息，最终合并显示在本轮费用里
                                steerCarryIn = totalInputTok
                                steerCarryOut = totalOutputTok
                                _ui.update { it.copy(lastTurnCost = null) }
                            } else {
                                _ui.update { it.copy(lastTurnCost = cost) }
                            }
                        }
                        recordUsage(
                            model = cfg.model,
                            inputTokens = totalInputTok,
                            outputTokens = totalOutputTok,
                            cost = if (turnFailed) 0.0 else cost.cost,
                            currency = cost.currency,
                            durationMs = (System.currentTimeMillis() - turnStartMs).coerceAtLeast(0L),
                        )
                    }
                    if (!turnFailed && !cancelledRun) {
                        // 模型若仍把整份 HTML/SVG 贴在回复里：自动落盘为可预览产物并精简要展示
                        runCatching { turnFiles.addAll(autoDeliverReplyArtifacts(convId, currentAiId)) }
                    }
                    if (turnFiles.isNotEmpty()) {
                        updateMessage(currentAiId) { msg ->
                            if (msg.role == "assistant") msg.copy(files = (msg.files + turnFiles).distinct()) else msg
                        }
                    }
                    val steerCut = cancelledRun && steerAbortPending
                    finishAssistant(currentAiId, interrupted = steerCut)
                    runCatching {
                        when {
                            steerCut -> Unit
                            cancelledRun -> overlayFeed.onTaskCancelled()
                            else -> overlayFeed.onTaskFinished(!turnFailed)
                        }
                    }
                    runCatching { MiaoLiveActivity.stop(getApplication()) }
                    // 任务正常结束（非用户停止/非插话中断）：自动取出排队的下一条新内容，带着完整上下文继续开发
                    if (!cancelledRun && !steerCut) {
                        queuedNext = synchronized(queuedSendLock) { queuedSends.removeFirstOrNull() }
                        _ui.update { it.copy(pendingQueueCount = queuedCount()) }
                    }
                }
                KeepAliveHelper.releaseWakeLock(streamWakeLock)
                if (!turnFailed && !localMode && cfg.isConfigured) refreshBalance()
                queuedNext?.let { (qText, qSkill) ->
                    sendMessage(qText, qSkill, steer = true)
                }
            }
        }
    }

    /** 记录一段应用前台使用时长（毫秒）到当天（yyyy-MM-dd），供使用统计「每日使用应用时间」。 */
    fun addAppUsage(deltaMs: Long) {
        if (deltaMs <= 0L) return
        val key = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val cur = _ui.value.appUsage
        // 单次累计上限 6 小时，避免异常时钟导致数据夸张
        val nextMs = ((cur[key] ?: 0L) + deltaMs).coerceAtMost(6L * 60 * 60 * 1000)
        if (nextMs == (cur[key] ?: 0L)) return
        val next = cur + (key to nextMs)
        _ui.update { it.copy(appUsage = next) }
        viewModelScope.launch { runCatching { store.saveAppUsage(next) } }
    }

    /** 记录一次 AI 轮次的使用情况（Token / 金额 / 使用时长），供「使用统计」按日聚合。 */
    private fun recordUsage(
        model: String,
        inputTokens: Int,
        outputTokens: Int,
        cost: Double,
        currency: String,
        durationMs: Long,
    ) {
        val rec = UsageRecord(
            id = nextId(),
            ts = System.currentTimeMillis(),
            model = model,
            inputTokens = inputTokens,
            outputTokens = outputTokens,
            cost = cost,
            currency = currency,
            durationMs = durationMs,
        )
        // 只保留最近 2000 条，避免 DataStore 无限增长
        val list = (_ui.value.usageRecords + rec).takeLast(2000)
        _ui.update { it.copy(usageRecords = list) }
        viewModelScope.launch { store.saveUsageRecords(list) }
    }

    /**
     * 执行一次 <<<DEV_CALL>>> 工具调用：
     * - browse / phone_open_url：内置浏览器打开或读取网页正文；
     * - subagent：子代理独立调用云端模型完成任务并记录；
     * - phone_*：手机控制（文件、应用、全局动作、Shell 等）；
     * - 其余：内置开发沙盒 Mychangwu。
     */
    private suspend fun executeDevCall(cfg: AiConfig, devCall: DevCall, convId: Long): DevToolResult {
        val args = devCall.args
        // 计划模式：只允许只读/规划类工具，阻止直接改文件或执行
        if (_ui.value.planMode && devCall.tool in setOf("write_file", "append_file", "make_dir", "delete_file", "run", "preview", "env_install", "env_remove")) {
            return DevToolResult(
                ok = false, tool = devCall.tool, title = "计划模式",
                detail = args.optString("path").ifBlank { args.optString("command") },
                output = "当前已开启计划模式：请先输出实现方案与步骤，等用户关闭计划模式后再修改文件或执行命令。",
            )
        }
        return try {
            when {
                devCall.tool == "browse" -> {
                    val action = args.optString("action").ifBlank { "read" }.trim().lowercase()
                    val target = args.optString("url").ifBlank { args.optString("query") }.trim()
                    if (target.isBlank()) {
                        DevToolResult(false, "browse", "内置浏览器", action, "browse 需要 url 或 query 参数")
                    } else if (action == "open" || action == "navigate" || action == "search") {
                        val url = WebBrowser.normalizeUrl(target)
                        _ui.update { it.copy(pendingBrowserUrl = url) }
                        DevToolResult(
                            ok = true, tool = "browse", title = "内置浏览器", detail = url,
                            output = "已在内置浏览器打开：$url\n（用户可在浏览器页查看、前进后退与刷新；需要网页正文时请调用 action=read）",
                        )
                    } else {
                        val url = WebBrowser.normalizeUrl(target)
                        val fetched = WebBrowser.fetchText(url, 6000)
                        fetched.fold(
                            onSuccess = { text ->
                                DevToolResult(true, "browse", "内置浏览器", url, text)
                            },
                            onFailure = { e ->
                                DevToolResult(false, "browse", "内置浏览器", url, "读取网页失败：${e.message ?: "未知错误"}")
                            },
                        )
                    }
                }
                devCall.tool == "phone_open_url" -> {
                    val target = args.optString("url").ifBlank { args.optString("query") }.ifBlank { args.optString("text") }.trim()
                    if (target.isBlank()) {
                        DevToolResult(false, "phone_open_url", "打开网页", "（缺少 url）", "phone_open_url 需要 url 或 query 参数")
                    } else {
                        val url = WebBrowser.normalizeUrl(target)
                        _ui.update { it.copy(pendingBrowserUrl = url) }
                        DevToolResult(true, "phone_open_url", "打开网页", url, "已在内置浏览器打开：$url")
                    }
                }
                devCall.tool == "subagent" -> runSubAgentTask(cfg, args, convId)
                devCall.tool.startsWith("phone_") -> withContext(Dispatchers.IO) {
                    PhoneControl.execute(getApplication(), _ui.value.features, devCall.tool, args)
                }
                else -> {
                    // v0.1.32：每次开发内容都归入对应项目文件夹（无项目时首次写入自动建项目+会话文件夹）
                    val projectName = when {
                        devCall.tool in DEV_PROJECT_TOOLS -> ensureDevProject(convId)
                        devCall.tool in DEV_USE_PROJECT_TOOLS -> _ui.value.conversations
                            .firstOrNull { it.id == convId }
                            ?.let { projectOf(it, _ui.value.folders) }.orEmpty()
                        else -> ""
                    }
                    // v0.1.40：项目名始终以会话/文件夹绑定的项目为准，避免模型自带错误项目名导致同一项目文件被分散
                    val callArgs = if (projectName.isNotBlank()) {
                        JSONObject(args.toString()).put("project", projectName)
                    } else {
                        args
                    }
                    withContext(Dispatchers.IO) {
                        val root = DevWorkspace.resolveRoot(getApplication()).first
                        DevSandbox.execute(root, DevCall(devCall.tool, callArgs), getApplication())
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DevToolResult(
                ok = false,
                tool = devCall.tool,
                title = if (devCall.tool.startsWith("phone_")) "手机控制" else "工具",
                detail = args.optString("path").ifBlank { args.optString("url") }.ifBlank { args.optString("command") },
                output = "执行失败：${e.message ?: "未知错误"}",
            )
        }
    }

    /** 子代理：使用独立系统提示与当前云端配置完成子任务，并把结果记录到子代理列表。 */
    private suspend fun runSubAgentTask(cfg: AiConfig, args: JSONObject, convId: Long): DevToolResult {
        val role = SubAgents.find(args.optString("role").ifBlank { args.optString("agent") }.ifBlank { args.optString("name") })
        val task = args.optString("task").ifBlank { args.optString("prompt") }.trim()
        if (task.isBlank()) {
            return DevToolResult(false, "subagent", "子代理", role.name, "subagent 需要 task 任务描述")
        }
        if (!cfg.isConfigured || _ui.value.engineMode != EngineMode.CLOUD) {
            return DevToolResult(false, "subagent", "子代理", "${role.name} · ${task.take(30)}", "云端 AI 未配置或当前为本地引擎，无法运行子代理")
        }
        // 取当前会话最近几条消息作为上下文摘要（最多 1200 字）
        val context = _ui.value.conversations.firstOrNull { it.id == convId }?.messages.orEmpty()
            .filter { it.role == "user" || it.role == "assistant" }
            .takeLast(4)
            .joinToString("\n") { m ->
                val who = if (m.role == "user") "用户" else "助手"
                "$who：${m.content.replace("\n", " ").take(240)}"
            }
        val system = role.system + if (context.isNotBlank()) "\n\n主对话上下文（仅供参考）：\n$context" else ""
        val sb = StringBuilder()
        var failure: String? = null
        try {
            CloudChatService.stream(cfg, system, listOf(ChatTurn("user", task))).collect { chunk ->
                when (chunk) {
                    is ChatChunk.Delta -> sb.append(chunk.text)
                    is ChatChunk.Failure -> failure = chunk.message
                    else -> Unit
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = e.message ?: "未知错误"
        }
        val output = sb.toString().trim()
        val ok = output.isNotBlank()
        val run = SubAgentRun(
            id = nextId(),
            role = role.id,
            roleName = role.name,
            task = task,
            result = (if (ok) output else "子代理失败：${failure ?: "未返回内容"}").take(4000),
            ok = ok,
            ts = System.currentTimeMillis(),
        )
        val runs = (_ui.value.subAgentRuns + run).takeLast(30)
        _ui.update { it.copy(subAgentRuns = runs) }
        runCatching { store.saveSubAgentRuns(runs) }
        return DevToolResult(
            ok = ok,
            tool = "subagent",
            title = "子代理",
            detail = "${role.name} · ${task.replace("\n", " ").take(40)}",
            output = if (ok) output else "子代理执行失败：${failure ?: "未返回内容"}",
        )
    }

    /**
     * 内置逆向与系统工具的本软件适配（返回 null 时交给内置引擎执行）：
     * - web_preview：原生实现指向不适配本软件的页面跳转方式，
     *   改为写入 pendingBrowserUrl 由 MainActivity 跳转沐云杪内置浏览器 WebView；
     * - app_list：用 PackageManager 原生列出可启动应用（不依赖 shell pm 权限）；
     * - app_launch：用 PhoneControl.openApp 原生启动（无需 shell am）。
     */
    private fun adaptedLocAmcpCall(tool: String, args: JSONObject): McpCallOutcome? {
        val app = getApplication<Application>()
        return when (tool) {
            "web_preview" -> {
                val raw = args.optString("path").trim()
                if (raw.isBlank()) McpCallOutcome("缺少参数 path（要预览的 HTML 文件路径）", true)
                else {
                    val root = DevWorkspace.resolveRoot(app).first
                    val file = if (raw.startsWith("/")) java.io.File(raw) else java.io.File(root, raw)
                    if (file.isFile) {
                        _ui.update { it.copy(pendingBrowserUrl = Uri.fromFile(file).toString()) }
                        McpCallOutcome("已在沐云杪内置浏览器打开网页预览：${file.absolutePath}", false)
                    } else {
                        McpCallOutcome("文件不存在：$raw", true)
                    }
                }
            }
            "app_list" -> runCatching {
                val pm = app.packageManager
                val intent = android.content.Intent(android.content.Intent.ACTION_MAIN)
                    .addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                val rows = pm.queryIntentActivities(intent, 0)
                    .map { ri ->
                        val pkg = ri.activityInfo.packageName
                        val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                        pkg to label
                    }
                    .distinctBy { it.first }
                    .sortedBy { it.second }
                val text = buildString {
                    append("共 ${rows.size} 个可启动应用：\n")
                    rows.forEach { (pkg, label) -> append("- $label · $pkg\n") }
                }.trim()
                McpCallOutcome(text, false)
            }.getOrNull()
            "app_launch" -> {
                val q = args.optString("package").ifBlank { args.optString("query") }.trim()
                if (q.isBlank()) McpCallOutcome("app_launch 需要 package 参数", true)
                else PhoneControl.openApp(app, q).fold(
                    onSuccess = { McpCallOutcome("已通过沐云杪原生能力启动应用：$it", false) },
                    onFailure = { McpCallOutcome("启动应用失败：${it.message ?: "未知错误"}", true) },
                )
            }
            else -> null
        }
    }

    /** 把会话消息转换为请求轮次（tool 消息作为外部工具结果喂回模型）。 */
    private fun buildTurns(messages: List<ChatMessage>): List<ChatTurn> =
        messages.mapNotNull { m ->
            when {
                m.role == "user" && m.content.isNotBlank() -> ChatTurn("user", m.content)
                m.role == "assistant" && m.content.isNotBlank() && !m.pending && !m.error ->
                    ChatTurn("assistant", m.content)
                m.role == "tool" && m.content.isNotBlank() -> ChatTurn("user", "工具执行结果：\n${m.content}")
                else -> null
            }
        }

    private data class McpCallRequest(val server: String, val tool: String, val arguments: JSONObject)

    private fun parseMcpCall(content: String): McpCallRequest? {
        val startMarker = "<<<MCP_CALL>>>"
        val endMarker = "<<<END_MCP_CALL>>>"
        val start = content.indexOf(startMarker)
        if (start < 0) return null
        val afterStart = start + startMarker.length
        val end = content.indexOf(endMarker, afterStart)
        val raw = (if (end > afterStart) content.substring(afterStart, end) else content.substring(afterStart)).trim()
        val jsonText = raw.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        return runCatching {
            val obj = JSONObject(jsonText)
            val server = obj.optString("server").trim()
            val tool = obj.optString("tool").trim()
            if (server.isBlank() || tool.isBlank()) return@runCatching null
            McpCallRequest(server, tool, obj.optJSONObject("arguments") ?: JSONObject())
        }.getOrNull()
    }

    private fun stripMcpCall(content: String): String {
        val startMarker = "<<<MCP_CALL>>>"
        val endMarker = "<<<END_MCP_CALL>>>"
        val start = content.indexOf(startMarker)
        if (start < 0) return content
        val end = content.indexOf(endMarker, start)
        val tail = if (end >= 0) content.substring(end + endMarker.length) else ""
        return content.substring(0, start) + tail
    }

    private fun appendMessage(convId: Long, msg: ChatMessage) {
        _ui.update { st ->
            st.copy(
                conversations = st.conversations.map { c ->
                    if (c.id == convId) c.copy(messages = c.messages + msg, updatedAt = msg.ts) else c
                },
            )
        }
    }

    private fun updateMessage(id: Long, transform: (ChatMessage) -> ChatMessage) {
        _ui.update { state ->
            state.copy(
                conversations = state.conversations.map { c ->
                    if (c.messages.any { it.id == id }) {
                        c.copy(messages = c.messages.map { if (it.id == id) transform(it) else it })
                    } else {
                        c
                    }
                },
            )
        }
    }

    /**
     * 把回复正文里的整份 HTML / SVG 代码块直接写成 Mychangwu 里的可用产物，
     * 并把原代码块替换为一行「已生成/更新可预览产物：路径」说明，返回交付的相对路径。
     */
    private suspend fun autoDeliverReplyArtifacts(convId: Long, aiId: Long): List<String> = withContext(Dispatchers.IO) {
        val conv = _ui.value.conversations.firstOrNull { it.id == convId } ?: return@withContext emptyList()
        val msg = conv.messages.firstOrNull { it.id == aiId } ?: return@withContext emptyList()
        if (msg.role != "assistant" || msg.error || msg.content.isBlank()) return@withContext emptyList()
        val rawProject = projectOf(conv, _ui.value.folders)
        val project = rawProject.trim().let { name ->
            if (name.isBlank()) "" else DevWorkspace.sanitizeSegment(name).takeIf { it != "未命名" }.orEmpty()
        }
        val stamp = SimpleDateFormat("HHmmss", Locale.US).format(Date())
        val arts = ReplyArtifacts.extract(msg.content, stamp)
        if (arts.isEmpty()) return@withContext emptyList()
        val root = DevWorkspace.resolveRoot(getApplication()).first
        val delivered = LinkedHashSet<String>()
        val notes = HashMap<Int, String>()
        for (art in arts) {
            val category = if (art.lang == "svg") "图片" else "应用"
            val rawPath = if (project.isNotBlank()) "$category/$project/${art.fileName}" else "$category/${art.fileName}"
            val existed = DevWorkspace.resolveTarget(root, rawPath)?.exists() == true
            val file = DevWorkspace.writeText(root, rawPath, art.content, project) ?: continue
            val rel = DevWorkspace.relPathOf(root, file)
            delivered += rel
            notes[art.start] = "> 已${if (existed) "更新" else "生成"}可预览产物：`$rel`"
        }
        if (delivered.isEmpty()) return@withContext emptyList()
        val out = StringBuilder()
        var cursor = 0
        for (art in arts) {
            val note = notes[art.start] ?: continue
            if (art.start < cursor) continue
            out.append(msg.content, cursor, art.start)
            out.append(note)
            cursor = art.end
        }
        out.append(msg.content, cursor, msg.content.length)
        val newContent = out.toString().trim()
        val files = delivered.toList()
        updateMessage(aiId) { it.copy(content = newContent, files = (it.files + files).distinct()) }
        files
    }

    private suspend fun finishAssistant(aiId: Long, interrupted: Boolean = false) {
        val now = System.currentTimeMillis()
        var found = false
        val updated = _ui.value.conversations.map { c ->
            if (c.messages.any { it.id == aiId }) {
                found = true
                c.copy(
                    messages = c.messages.map { m ->
                        if (m.id == aiId && m.pending) {
                            val fallback = when {
                                interrupted -> ""
                                m.files.isNotEmpty() -> "已完成，共交付 ${m.files.size} 个文件（见下方交付文件）。"
                                // v0.1.39：只有思考没有正文时不再伪造「已思考完成，未返回正文」文案，只展示真实思考行
                                m.reasoning.isNotBlank() -> ""
                                else -> "（模型没有返回内容）"
                            }
                            m.copy(content = m.content.ifBlank { fallback }, pending = false)
                        } else m
                    },
                    updatedAt = now,
                )
            } else c
        }
        _ui.update {
            val started = it.taskStartedAt
            it.copy(
                conversations = updated,
                streaming = false,
                lastTaskDurationMs = if (started > 0L) (now - started).coerceAtLeast(0L) else it.lastTaskDurationMs,
                taskStartedAt = 0L,
            )
        }
        if (found) store.saveConversations(updated, _ui.value.currentConversationId)
        runCatching { MiaoLiveActivity.stop(getApplication()) }
        maybeNotifyTask(aiId)
    }

    /** 后台时按通知开关发送完成 / 出错 / 提问 / 等你确认通知（参考设置「通知」页选项）。 */
    private fun maybeNotifyTask(aiId: Long, stopped: Boolean = false) {
        val features = _ui.value.features
        if (!features.notifyEnabled || MiaoApp.isForeground) return
        val msg = _ui.value.conversations.asSequence()
            .flatMap { it.messages.asSequence() }
            .firstOrNull { it.id == aiId }
        val content = msg?.content.orEmpty().trim()
        val app = getApplication<Application>()
        when {
            stopped && features.notifyError -> MiaoNotificationCenter.notifyTask(app, "已停止生成 · 沐云杪AI", content.take(120).ifBlank { "生成已停止" }, error = true)
            msg?.error == true && features.notifyError -> MiaoNotificationCenter.notifyTask(app, "生成出错 · 沐云杪AI", content.take(120), error = true)
            features.notifyAsk && (content.endsWith("?") || content.endsWith("？")) ->
                MiaoNotificationCenter.notifyTask(app, "AI 向你提问 · 沐云杪AI", content.take(140))
            features.notifyConfirm && (content.contains("请确认") || content.contains("是否继续") || content.contains("需要批准") || content.contains("是否执行")) ->
                MiaoNotificationCenter.notifyTask(app, "等你确认 · 沐云杪AI", content.take(140))
            features.notifyComplete -> MiaoNotificationCenter.notifyTask(app, "回复完成 · 沐云杪AI", content.take(140).ifBlank { "AI 已完成本轮回复" })
        }
    }

    /**
     * v0.1.42：被迫中断（网络异常 / Software caused connection abort / 请求失败）后的「重新对话」。
     * 找到失败回复对应的用户消息，回滚这一轮（含本轮失败残留），再按原消息重新发起请求；
     * 之前会话历史、项目绑定与已经落盘的文件都保留，模型可接着已有文件继续开发。
     */
    fun retryInterruptedTurn(convId: Long, aiMsgId: Long) {
        if (_ui.value.streaming) {
            toast("当前正在生成，请先停止后再重新对话")
            return
        }
        val st = _ui.value
        val conv = st.conversations.firstOrNull { it.id == convId } ?: return
        val aiIdx = conv.messages.indexOfFirst { it.id == aiMsgId }
        if (aiIdx < 0) return
        var userIdx = -1
        for (i in aiIdx - 1 downTo 0) {
            if (conv.messages[i].role == "user") {
                userIdx = i
                break
            }
        }
        if (userIdx < 0 || conv.messages[userIdx].content.isBlank()) {
            toast("找不到对应的用户消息，无法重新对话")
            return
        }
        val userText = conv.messages[userIdx].content
        val skill = conv.messages[aiIdx].skillName.trim().takeIf { it.isNotBlank() }
        val kept = conv.messages.take(userIdx)
        val updated = st.conversations.map {
            if (it.id == convId) it.copy(messages = kept, updatedAt = System.currentTimeMillis()) else it
        }
        _ui.update { it.copy(conversations = updated, lastTurnCost = null) }
        persistConversations()
        toast("正在重新对话…")
        sendMessage(userText, forcedSkillName = skill)
    }

    fun stopGeneration() {
        chatJob?.cancel()
        chatJob = null
        synchronized(queuedSendLock) { queuedSends.clear() }
        if (_ui.value.pendingQueueCount != 0) _ui.update { it.copy(pendingQueueCount = 0) }
        runCatching { MiaoServices.overlayFeed.onTaskCancelled() }
        runCatching { MiaoLiveActivity.stop(getApplication()) }
        val stoppedId = _ui.value.conversations.asSequence()
            .flatMap { it.messages.asSequence() }
            .firstOrNull { it.pending }?.id
        val now = System.currentTimeMillis()
        val updated = _ui.value.conversations.map { c ->
            if (c.messages.any { it.pending }) {
                c.copy(
                    messages = c.messages.map { m ->
                        if (m.pending) {
                            val fallback = when {
                                m.files.isNotEmpty() -> "已完成，共交付 ${m.files.size} 个文件（见下方交付文件）。"
                                // 停止时只有思考没有正文：保持正文为空，只展示真实思考行
                                m.reasoning.isNotBlank() -> ""
                                else -> "（已停止生成）"
                            }
                            m.copy(content = m.content.ifBlank { fallback }, pending = false)
                        } else m
                    },
                    updatedAt = now,
                )
            } else c
        }
        _ui.update {
            val started = it.taskStartedAt
            it.copy(
                conversations = updated,
                streaming = false,
                lastTaskDurationMs = if (started > 0L) (now - started).coerceAtLeast(0L) else it.lastTaskDurationMs,
                taskStartedAt = 0L,
            )
        }
        persistConversations()
        stoppedId?.let { maybeNotifyTask(it, stopped = true) }
    }

    /** 提示类 Toast 供界面直接调用。 */
    fun notify(text: String) = toast(text)
}

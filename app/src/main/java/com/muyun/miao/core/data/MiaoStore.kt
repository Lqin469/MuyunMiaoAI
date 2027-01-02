package com.muyun.miao.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.muyun.miao.core.model.CloudProvider
import com.muyun.miao.core.model.AiConfig
import com.muyun.miao.core.model.AiModelConfig
import com.muyun.miao.core.model.AiProvider
import com.muyun.miao.core.model.ChatFolder
import com.muyun.miao.core.util.ReplyTextSanitizer
import com.muyun.miao.core.model.ChatMessage
import com.muyun.miao.core.model.Conversation
import com.muyun.miao.core.model.CustomThemeColors
import com.muyun.miao.core.model.FeatureSettings
import com.muyun.miao.core.model.ImageThemeColors
import com.muyun.miao.core.model.Note
import com.muyun.miao.core.model.PersonaConfig
import com.muyun.miao.core.model.SandboxProject
import com.muyun.miao.core.model.SandboxProjects
import com.muyun.miao.core.model.TodoItem
import com.muyun.miao.core.model.LocalModelConfig
import com.muyun.miao.core.model.McpServer
import com.muyun.miao.core.model.McpToolInfo
import com.muyun.miao.core.model.SkillItem
import com.muyun.miao.core.model.SubAgentRun
import com.muyun.miao.core.model.TavernCard
import com.muyun.miao.core.model.UsageRecord
import com.muyun.miao.core.model.UserMemory
import com.muyun.miao.core.model.WallpaperConfig
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/**
 * v0.4.7：DataStore 损坏兜底。
 * 闪退/异常断电导致偏好文件损坏时，旧实现没有 corruptionHandler：每次读取抛 CorruptionException，
 * 表现为「重启后数据全部消失且再也读不回来」。现在先把损坏文件备份到 filesDir/backup/ 再从空配置恢复，
 * 保证 App 可继续使用，且原始数据留档可人工恢复。
 */
object MiaoPrefsRecovery {
    @Volatile var storeFile: java.io.File? = null
    @Volatile var backupDir: java.io.File? = null

    fun backupCorrupt() {
        runCatching {
            val src = storeFile ?: return@runCatching
            val dir = backupDir ?: return@runCatching
            if (!src.exists()) return@runCatching
            if (!dir.exists()) dir.mkdirs()
            val dst = java.io.File(dir, "miao_store.corrupt-${System.currentTimeMillis()}.pb")
            src.copyTo(dst, overwrite = true)
            src.delete()
            com.muyun.miao.core.util.FileLogger.w("MiaoStore", "偏好文件损坏，已备份到 ${dst.absolutePath} 并重建")
        }
    }
}

/** DataStore 委托：单一偏好文件，键值均以 JSON 字符串保存（无数据库/无注解处理器）。v0.4.7：带损坏兜底处理器。 */
private val Context.miaoDataStore by preferencesDataStore(
    name = "miao_store",
    corruptionHandler = androidx.datastore.core.handlers.ReplaceFileCorruptionHandler {
        // 损坏触发：先尽量备份原文件再从空配置恢复，避免永久读不出也无法启动
        MiaoPrefsRecovery.backupCorrupt()
        androidx.datastore.preferences.core.emptyPreferences()
    },
)

/** v0.4.7：单字段落盘上限（字符数）——防止工具长输出把会话 JSON 撑到几十 MB 触发写入/加载 OOM 闪退。 */
private const val MAX_PERSIST_TEXT = 120_000
private fun capPersistText(text: String): String =
    if (text.length <= MAX_PERSIST_TEXT) text
    else text.take(MAX_PERSIST_TEXT) + "\n…（落盘时已截断 ${text.length - MAX_PERSIST_TEXT} 字符，避免存储过大）"

data class StoredState(
    val notes: List<Note> = emptyList(),
    /** 知识库条目（与笔记分离的独立数据）。 */
    val knowledge: List<Note> = emptyList(),
    val todos: List<TodoItem> = emptyList(),
    val conversations: List<Conversation> = emptyList(),
    val folders: List<ChatFolder> = emptyList(),
    /** v0.1.96：沙盒项目快选列表（与 conversations 同文件平级持久化）。 */
    val sandboxProjects: List<SandboxProject> = emptyList(),
    val currentConversationId: Long = 0L,
    val config: AiConfig = AiConfig(),
    val providers: List<AiProvider> = emptyList(),
    val activeProviderId: Long = 0L,
    val engineMode: String = "cloud",
    val themeMode: String = "light",
    val customThemeColor: Long = 0xFF4F6BEDL.toLong(),
    /** 自定义主题四槽位配色（v0.1.53，主色/强调色/背景顶/背景底）。 */
    val customThemeColors: CustomThemeColors = CustomThemeColors(),
    val temperature: Float = 0.7f,
    val maxTokens: Int = 8192,
    val customPrompt: String = "",
    val themeId: String = "mist",
    val memoryEnabled: Boolean = true,
    val showReasoning: Boolean = true,
    val lastMode: String = "chat",
    val lastScreen: String = "chat",
    val firstUseAt: Long = 0L,
    val userMemory: UserMemory = UserMemory(),
    /** v0.1.92：「个性」语音播报声音/导入声音/默认提示词。 */
    val persona: PersonaConfig = PersonaConfig(),
    val wallpaper: WallpaperConfig = WallpaperConfig(),
    /** 图片主题配色（从背景图/所选图片提取）。 */
    val imageTheme: ImageThemeColors = ImageThemeColors(),
    val skills: List<SkillItem> = emptyList(),
    val mcpServers: List<McpServer> = emptyList(),
    val localModel: LocalModelConfig = LocalModelConfig(),
    val usageRecords: List<UsageRecord> = emptyList(),
    /** 每日应用使用时长（key = yyyy-MM-dd，value = 毫秒）。 */
    val appUsage: Map<String, Long> = emptyMap(),
    val features: FeatureSettings = FeatureSettings(),
    val tavernCards: List<TavernCard> = emptyList(),
    val subAgentRuns: List<SubAgentRun> = emptyList(),
    /** 引用技能弹层里置顶的技能名称（置顶排前，持久化）。 */
    val pinnedSkills: Set<String> = emptySet(),
    /** 首次启动权限申请页是否已跳过/完成（v0.1.55）。 */
    val onboardingDone: Boolean = false,
    /** v0.6.0：玻璃液态模式（全局按钮/输入框/卡片液态玻璃质感）。 */
    val glassLiquid: Boolean = false,
    /** v0.6.3（B31）：插话打断轮次待合并入账的 token 快照（进程被杀后重启兜底入账）。 */
    val steerCarry: String = "",
)

/** 本地存储仓库（全新实现）：读取一次快照，按模块原子写入。 */
class MiaoStore(private val context: Context) {
    init {
        // v0.4.7：在任何 DataStore 读取前登记损坏备份路径，供损坏处理器备份原文件
        val root = context.applicationContext.filesDir
        MiaoPrefsRecovery.backupDir = java.io.File(root, "backup")
        MiaoPrefsRecovery.storeFile = java.io.File(java.io.File(root, "datastore"), "miao_store.preferences_pb")
    }

    /** v0.4.7：把解析失败的原始 JSON 落一份备份，避免「解码失败 → 静默变空 → 被新数据覆盖」导致永久丢失。 */
    private fun backupRaw(name: String, raw: String, cause: Throwable) {
        if (raw.isBlank()) return
        runCatching {
            val dir = java.io.File(context.applicationContext.filesDir, "backup").apply { mkdirs() }
            val dst = java.io.File(dir, "$name-${System.currentTimeMillis()}.json")
            dst.writeText(raw)
            com.muyun.miao.core.util.FileLogger.e("MiaoStore", "本地数据解析失败，原文已备份：${dst.name}", cause)
        }
    }

    private object Keys {
        val NOTES = stringPreferencesKey("notes_json")
        val KNOWLEDGE = stringPreferencesKey("knowledge_json")
        val TODOS = stringPreferencesKey("todos_json")
        val CHAT = stringPreferencesKey("chat_json")               // 旧版单会话消息（迁移用）
        val CONVERSATIONS = stringPreferencesKey("conversations_json")
        val CHAT_FOLDERS = stringPreferencesKey("chat_folders_json")
        val SANDBOX_PROJECTS = stringPreferencesKey("sandbox_projects_json")
        val CURRENT_CONV = longPreferencesKey("current_conversation_id")
        val CONFIG = stringPreferencesKey("config_json")
        val THEME = stringPreferencesKey("theme_id")
        val GLASS_LIQUID = booleanPreferencesKey("glass_liquid")
        val MEMORY = stringPreferencesKey("memory_enabled")
        val SHOW_REASONING = stringPreferencesKey("show_reasoning")
        val LAST_MODE = stringPreferencesKey("last_mode")
        val LAST_SCREEN = stringPreferencesKey("last_screen")
        val FIRST_USE = longPreferencesKey("first_use_at")
        val USER_MEMORY = stringPreferencesKey("user_memory_json")
        val PERSONA = stringPreferencesKey("persona_json")
        val AI_PROVIDERS = stringPreferencesKey("ai_providers_json")
        val ACTIVE_PROVIDER = longPreferencesKey("active_provider_id")
        val AI_TEMPERATURE = doublePreferencesKey("ai_temperature")
        val AI_MAX_TOKENS = intPreferencesKey("ai_max_tokens")
        val AI_CUSTOM_PROMPT = stringPreferencesKey("ai_custom_prompt")
        val ENGINE_MODE = stringPreferencesKey("engine_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CUSTOM_THEME_COLOR = longPreferencesKey("custom_theme_color")
        val CUSTOM_THEME_PALETTE = stringPreferencesKey("custom_theme_palette_json")
        val WALLPAPER_PATH = stringPreferencesKey("wallpaper_path")
        val WALLPAPER_ENABLED = stringPreferencesKey("wallpaper_enabled")
        val WALLPAPER_ZOOM = doublePreferencesKey("wallpaper_zoom")
        val WALLPAPER_ALIGN_X = doublePreferencesKey("wallpaper_align_x")
        val WALLPAPER_ALIGN_Y = doublePreferencesKey("wallpaper_align_y")
        val WALLPAPER_BLUR = doublePreferencesKey("wallpaper_blur")
        val WALLPAPER_LIGHTEN = doublePreferencesKey("wallpaper_lighten")
        val WALLPAPER_DIM = doublePreferencesKey("wallpaper_dim")
        val WALLPAPER_GUARD = stringPreferencesKey("wallpaper_guard")
        val WALLPAPER_EXTRACT_THEME = stringPreferencesKey("wallpaper_extract_theme")
        val SKILLS = stringPreferencesKey("skills_json")
        val MCP_SERVERS = stringPreferencesKey("mcp_servers_json")
        val LOCAL_MODEL = stringPreferencesKey("local_model_json")
        val USAGE_RECORDS = stringPreferencesKey("usage_records_json")
        val APP_USAGE = stringPreferencesKey("app_usage_json")
        val FEATURES = stringPreferencesKey("features_json")
        val TAVERN_CARDS = stringPreferencesKey("tavern_cards_json")
        val SUBAGENT_RUNS = stringPreferencesKey("subagent_runs_json")
        val PINNED_SKILLS = stringSetPreferencesKey("pinned_skills")
        val IMAGE_THEME_PRIMARY = longPreferencesKey("image_theme_primary")
        val IMAGE_THEME_ACCENT = longPreferencesKey("image_theme_accent")
        val IMAGE_THEME_BG_TOP = longPreferencesKey("image_theme_bg_top")
        val IMAGE_THEME_BG_BOTTOM = longPreferencesKey("image_theme_bg_bottom")
        val IMAGE_THEME_ACTIVE = stringPreferencesKey("image_theme_active")
        val ONBOARDING_DONE = stringPreferencesKey("onboarding_done")
        val STEER_CARRY = stringPreferencesKey("steer_carry")
        val DEVICE_GRANTS = stringPreferencesKey("device_folder_grants")
        val AUTO_RUNS = stringPreferencesKey("auto_runs_v1")
        /** v0.3.01：执行展示展开态覆盖（按会话保存，13/EX-01）。 */
        val EXEC_OVERRIDES = stringPreferencesKey("exec_overrides_v1")
    }

    suspend fun load(): StoredState {
        // v0.4.7：读取瞬时失败重试两次（IO 抖动），仍失败则抛出交给 ViewModel 进入只读保护，绝不用空数据覆盖磁盘
        val prefs = run {
            var last: Throwable? = null
            for (attempt in 0..2) {
                val r = runCatching { context.miaoDataStore.data.first() }
                if (r.isSuccess) return@run r.getOrThrow()
                last = r.exceptionOrNull()
                if (attempt < 2) runCatching { kotlinx.coroutines.delay(150L) }
            }
            throw last ?: IllegalStateException("读取本地数据失败")
        }
        val decodedConversations = runCatching {
            decodeConversations(prefs[Keys.CONVERSATIONS].orEmpty())
        }.getOrElse { e ->
            // v0.4.7：解析失败不静默丢弃——原文备份到 filesDir/backup，便于事后恢复
            backupRaw("conversations", prefs[Keys.CONVERSATIONS].orEmpty(), e)
            emptyList()
        }
        // 旧版本只有单会话 chat_json：迁移成一个会话，避免升级丢记录
        val legacyMessages = runCatching {
            decodeMessages(JSONArray(prefs[Keys.CHAT].orEmpty().ifBlank { "[]" }))
        }.getOrDefault(emptyList())
        val conversations = if (decodedConversations.isEmpty() && legacyMessages.isNotEmpty()) {
            val firstUser = legacyMessages.firstOrNull { it.role == "user" }?.content
            val title = firstUser?.lineSequence()?.firstOrNull()?.trim()?.take(24)?.ifBlank { "历史对话" } ?: "历史对话"
            listOf(
                Conversation(
                    id = System.currentTimeMillis(),
                    title = title,
                    messages = legacyMessages,
                    updatedAt = legacyMessages.lastOrNull()?.ts ?: System.currentTimeMillis(),
                ),
            )
        } else {
            decodedConversations.sortedByDescending { it.updatedAt }
        }
        val storedCurrent = prefs[Keys.CURRENT_CONV] ?: 0L
        val currentId = when {
            conversations.any { it.id == storedCurrent } -> storedCurrent
            conversations.isNotEmpty() -> conversations.first().id
            else -> 0L
        }
        val legacyRaw = prefs[Keys.CONFIG].orEmpty()
        val legacyConfig = runCatching { decodeConfig(legacyRaw) }.getOrDefault(AiConfig())
        val storedProviders = runCatching { decodeProviders(prefs[Keys.AI_PROVIDERS].orEmpty()) }.getOrElse { e ->
            // v0.4.7：API 配置解析失败同样留备份，避免静默清空后用户以为「配置全没了」
            backupRaw("providers", prefs[Keys.AI_PROVIDERS].orEmpty(), e)
            emptyList()
        }
        val providers = if (storedProviders.isEmpty() && legacyRaw.isNotBlank() &&
            (legacyConfig.baseUrl.isNotBlank() || legacyConfig.apiKey.isNotBlank())
        ) {
            // 旧版单一 config_json 迁移为一个「默认供应商」，避免升级丢配置
            listOf(
                AiProvider(
                    id = 1L,
                    name = "默认供应商",
                    protocol = legacyConfig.provider,
                    baseUrl = legacyConfig.baseUrl,
                    apiKey = legacyConfig.apiKey,
                    model = legacyConfig.model,
                    models = listOf(legacyConfig.model).filter { it.isNotBlank() },
                    enabled = true,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        } else {
            storedProviders
        }
        val storedActive = prefs[Keys.ACTIVE_PROVIDER] ?: 0L
        val activeId = when {
            providers.any { it.id == storedActive } -> storedActive
            providers.any { it.isConfigured } -> providers.first { it.isConfigured }.id
            else -> providers.firstOrNull()?.id ?: 0L
        }
        val temperature = (prefs[Keys.AI_TEMPERATURE]?.toFloat() ?: legacyConfig.temperature).coerceIn(0f, 2f)
        val maxTokens = (prefs[Keys.AI_MAX_TOKENS] ?: legacyConfig.maxTokens).coerceIn(1, 200_000)
        val customPrompt = prefs[Keys.AI_CUSTOM_PROMPT] ?: legacyConfig.customPrompt
        return StoredState(
            notes = runCatching { decodeNotes(prefs[Keys.NOTES].orEmpty()) }.getOrDefault(emptyList()),
            knowledge = runCatching { decodeNotes(prefs[Keys.KNOWLEDGE].orEmpty()) }.getOrDefault(emptyList()),
            todos = runCatching { decodeTodos(prefs[Keys.TODOS].orEmpty()) }.getOrDefault(emptyList()),
            conversations = conversations,
            folders = runCatching { decodeChatFolders(prefs[Keys.CHAT_FOLDERS].orEmpty()) }.getOrDefault(emptyList()),
            sandboxProjects = runCatching {
                SandboxProjects.sortedForPicker(decodeSandboxProjects(prefs[Keys.SANDBOX_PROJECTS].orEmpty()))
            }.getOrDefault(emptyList()),
            currentConversationId = currentId,
            config = legacyConfig,
            providers = providers,
            activeProviderId = activeId,
            engineMode = prefs[Keys.ENGINE_MODE]?.takeIf { it == "local" } ?: "cloud",
            themeMode = prefs[Keys.THEME_MODE]?.takeIf { it in listOf("light", "dark", "system") } ?: "light",
            customThemeColor = prefs[Keys.CUSTOM_THEME_COLOR] ?: 0xFF4F6BEDL.toLong(),
            customThemeColors = runCatching {
                val raw = prefs[Keys.CUSTOM_THEME_PALETTE].orEmpty()
                if (raw.isBlank()) null else {
                    val o = JSONObject(raw)
                    CustomThemeColors(
                        primary = o.optLong("primary", 0xFF4F6BEDL.toLong()),
                        accent = o.optLong("accent", 0xFF7AA2FFL.toLong()),
                        bgTop = o.optLong("bgTop", 0xFFF4F7FBL.toLong()),
                        bgBottom = o.optLong("bgBottom", 0xFFE7EEF9L.toLong()),
                    )
                }
            }.getOrNull() ?: CustomThemeColors(primary = prefs[Keys.CUSTOM_THEME_COLOR] ?: 0xFF4F6BEDL.toLong()),
            temperature = temperature,
            maxTokens = maxTokens,
            customPrompt = customPrompt,
            themeId = prefs[Keys.THEME]?.takeIf { it.isNotBlank() } ?: "mist",
            memoryEnabled = prefs[Keys.MEMORY] != "0",
            showReasoning = prefs[Keys.SHOW_REASONING] != "0",
            lastMode = prefs[Keys.LAST_MODE]?.takeIf { it == "home" || it == "chat" } ?: "chat",
            lastScreen = prefs[Keys.LAST_SCREEN]?.takeIf { it.isNotBlank() } ?: "chat",
            firstUseAt = prefs[Keys.FIRST_USE] ?: 0L,
            userMemory = runCatching { decodeUserMemory(prefs[Keys.USER_MEMORY].orEmpty()) }.getOrDefault(UserMemory()),
            persona = runCatching { decodePersona(prefs[Keys.PERSONA].orEmpty()) }.getOrDefault(PersonaConfig()),
            wallpaper = WallpaperConfig(
                path = prefs[Keys.WALLPAPER_PATH].orEmpty(),
                enabled = prefs[Keys.WALLPAPER_ENABLED] == "1",
                zoom = (prefs[Keys.WALLPAPER_ZOOM]?.toFloat() ?: 1f).coerceIn(1f, 5f),
                alignX = (prefs[Keys.WALLPAPER_ALIGN_X]?.toFloat() ?: 0f).coerceIn(-1f, 1f),
                alignY = (prefs[Keys.WALLPAPER_ALIGN_Y]?.toFloat() ?: 0f).coerceIn(-1f, 1f),
                blur = (prefs[Keys.WALLPAPER_BLUR]?.toFloat() ?: 0.3f).coerceIn(0f, 1f),
                lighten = (prefs[Keys.WALLPAPER_LIGHTEN]?.toFloat() ?: 0.2f).coerceIn(0f, 1f),
                dim = (prefs[Keys.WALLPAPER_DIM]?.toFloat() ?: 0.2f).coerceIn(0f, 1f),
                guard = prefs[Keys.WALLPAPER_GUARD] != "0",
                extractTheme = prefs[Keys.WALLPAPER_EXTRACT_THEME] != "0",
            ),
            skills = runCatching { decodeSkills(prefs[Keys.SKILLS].orEmpty()) }.getOrDefault(emptyList()),
            mcpServers = runCatching { decodeMcpServers(prefs[Keys.MCP_SERVERS].orEmpty()) }.getOrDefault(emptyList()),
            localModel = runCatching { decodeLocalModel(prefs[Keys.LOCAL_MODEL].orEmpty()) }.getOrDefault(LocalModelConfig()),
            usageRecords = runCatching { decodeUsageRecords(prefs[Keys.USAGE_RECORDS].orEmpty()) }.getOrDefault(emptyList()),
            appUsage = runCatching { decodeAppUsage(prefs[Keys.APP_USAGE].orEmpty()) }.getOrDefault(emptyMap()),
            features = runCatching { decodeFeatures(prefs[Keys.FEATURES].orEmpty()) }.getOrDefault(FeatureSettings()),
            tavernCards = runCatching { decodeTavernCards(prefs[Keys.TAVERN_CARDS].orEmpty()) }.getOrDefault(emptyList()),
            subAgentRuns = runCatching { decodeSubAgentRuns(prefs[Keys.SUBAGENT_RUNS].orEmpty()) }.getOrDefault(emptyList()),
            pinnedSkills = prefs[Keys.PINNED_SKILLS] ?: emptySet(),
            imageTheme = prefs[Keys.IMAGE_THEME_PRIMARY]?.let { ip ->
                ImageThemeColors(
                    primary = ip,
                    accent = prefs[Keys.IMAGE_THEME_ACCENT] ?: 0xFF7AA2FFL,
                    bgTop = prefs[Keys.IMAGE_THEME_BG_TOP] ?: 0xFFF4F7FBL,
                    bgBottom = prefs[Keys.IMAGE_THEME_BG_BOTTOM] ?: 0xFFE7EEF9L,
                    active = prefs[Keys.IMAGE_THEME_ACTIVE] != "0",
                )
            } ?: ImageThemeColors(),
            onboardingDone = prefs[Keys.ONBOARDING_DONE] == "1",
            glassLiquid = prefs[Keys.GLASS_LIQUID] ?: false,
            steerCarry = prefs[Keys.STEER_CARRY].orEmpty(),
        )
    }

    /** 记录首次启动权限申请页已处理（跳过或完成）。 */
    suspend fun saveOnboardingDone(done: Boolean) {
        context.miaoDataStore.edit { it[Keys.ONBOARDING_DONE] = if (done) "1" else "0" }
    }

    suspend fun saveNotes(notes: List<Note>) {
        val arr = JSONArray()
        notes.forEach { n ->
            arr.put(
                JSONObject()
                    .put("id", n.id)
                    .put("title", n.title)
                    .put("body", n.body)
                    .put("tag", n.tag)
                    .put("updatedAt", n.updatedAt)
                    .put("pinned", n.pinned),
            )
        }
        context.miaoDataStore.edit { it[Keys.NOTES] = arr.toString() }
    }

    suspend fun saveKnowledge(notes: List<Note>) {
        val arr = JSONArray()
        notes.forEach { n ->
            arr.put(
                JSONObject()
                    .put("id", n.id)
                    .put("title", n.title)
                    .put("body", n.body)
                    .put("tag", n.tag)
                    .put("updatedAt", n.updatedAt)
                    .put("pinned", n.pinned),
            )
        }
        context.miaoDataStore.edit { it[Keys.KNOWLEDGE] = arr.toString() }
    }

    suspend fun saveTodos(todos: List<TodoItem>) {
        val arr = JSONArray()
        todos.forEach { t ->
            arr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("text", t.text)
                    .put("done", t.done)
                    .put("createdAt", t.createdAt),
            )
        }
        context.miaoDataStore.edit { it[Keys.TODOS] = arr.toString() }
    }

    suspend fun saveConversations(conversations: List<Conversation>, currentId: Long) {
        val arr = JSONArray()
        conversations.forEach { c ->
            val obj = JSONObject()
                .put("id", c.id)
                .put("title", c.title)
                .put("titleAuto", c.titleAuto)
                .put("updatedAt", c.updatedAt)
                .put("pinned", c.pinned)
                .put("folderId", c.folderId)
                .put("boundDir", c.boundDir)
                .put("boundDirName", c.boundDirName)
                .put("projectDir", c.projectDir)
                .put("projectType", c.projectType)
                .put("projectName", c.projectName)
                .put("projectSlug", c.projectSlug ?: JSONObject.NULL)
                .put("projectAuto", c.projectAuto)
                .put("providerId", c.providerId)
                .put("model", c.model)
                .put("reasoningEffort", c.reasoningEffort)
                .put("tavernCardId", c.tavernCardId)
                .put("totalCost", c.totalCost)
                .put("costCurrency", c.costCurrency)
                .put("messages", encodeMessages(c.messages))
            arr.put(obj)
        }
        context.miaoDataStore.edit {
            it[Keys.CONVERSATIONS] = arr.toString()
            it[Keys.CURRENT_CONV] = currentId
        }
    }

    suspend fun saveChatFolders(folders: List<ChatFolder>) {
        val arr = JSONArray()
        folders.forEach { f ->
            arr.put(
                JSONObject()
                    .put("id", f.id)
                    .put("name", f.name)
                    .put("createdAt", f.createdAt)
                    .put("boundProject", f.boundProject),
            )
        }
        context.miaoDataStore.edit { it[Keys.CHAT_FOLDERS] = arr.toString() }
    }

    /** v0.1.96：持久化沙盒项目列表（与 conversations 同文件平级键 sandbox_projects_json）。 */
    suspend fun saveSandboxProjects(projects: List<SandboxProject>) {
        val arr = JSONArray()
        SandboxProjects.sortedForPicker(projects).forEach { p ->
            val obj = JSONObject()
                .put("name", p.name)
                .put("slug", p.slug)
                .put("dir", p.dir)
                .put("createdAt", p.createdAt)
            if (p.lastUsedAt != null) obj.put("lastUsedAt", p.lastUsedAt)
            arr.put(obj)
        }
        context.miaoDataStore.edit { it[Keys.SANDBOX_PROJECTS] = arr.toString() }
    }

    suspend fun saveConfig(config: AiConfig) {
        val obj = JSONObject()
            .put("provider", config.provider.id)
            .put("baseUrl", config.baseUrl)
            .put("apiKey", SecretBox.encrypt(config.apiKey))
            .put("model", config.model)
            .put("temperature", config.temperature.toDouble())
            .put("maxTokens", config.maxTokens)
            .put("customPrompt", config.customPrompt)
        context.miaoDataStore.edit { it[Keys.CONFIG] = obj.toString() }
    }

    suspend fun saveProviders(providers: List<AiProvider>, activeId: Long) {
        val arr = JSONArray()
        providers.forEach { p ->
            val models = JSONArray()
            p.models.forEach { models.put(it) }
            val configs = JSONArray()
            p.modelConfigs.forEach { c ->
                val levels = JSONArray()
                c.thinkingLevels.forEach { levels.put(it) }
                configs.put(
                    JSONObject()
                        .put("id", c.id)
                        .put("name", c.name)
                        .put("contextTokens", c.contextTokens)
                        .put("inputTokens", c.inputTokens)
                        .put("maxOutputTokens", c.maxOutputTokens)
                        .put("inputTypes", c.inputTypes)
                        .put("thinking", c.thinking)
                        .put("thinkingLevels", levels)
                        .put("defaultEffort", c.defaultEffort)
                        .put("updatedAt", c.updatedAt),
                )
            }
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("protocol", p.protocol.id)
                    .put("baseUrl", p.baseUrl)
                    .put("apiKey", SecretBox.encrypt(p.apiKey))
                    .put("model", p.model)
                    .put("models", models)
                    .put("modelConfigs", configs)
                    .put("enabled", p.enabled)
                    .put("fullUrl", p.fullUrl)
                    .put("responseApi", p.responseApi)
                    .put("cacheKey", p.cacheKey)
                    .put("multiKey", p.multiKey)
                    .put("multiKeys", SecretBox.encrypt(p.multiKeys))
                    .put("customHeaders", SecretBox.encrypt(p.customHeaders))
                    .put("proxy", p.proxy)
                    .put("panelScript", p.panelScript)
                    .put("scriptParams", p.scriptParams)
                    .put("updatedAt", p.updatedAt),
            )
        }
        context.miaoDataStore.edit {
            it[Keys.AI_PROVIDERS] = arr.toString()
            it[Keys.ACTIVE_PROVIDER] = activeId
        }
    }

    suspend fun saveAiParams(temperature: Float, maxTokens: Int, customPrompt: String) {
        context.miaoDataStore.edit {
            it[Keys.AI_TEMPERATURE] = temperature.toDouble()
            it[Keys.AI_MAX_TOKENS] = maxTokens
            it[Keys.AI_CUSTOM_PROMPT] = customPrompt
        }
    }

    suspend fun saveTheme(themeId: String) {
        context.miaoDataStore.edit { it[Keys.THEME] = themeId }
    }

    suspend fun saveThemeMode(mode: String) {
        context.miaoDataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    /** v0.6.0：持久化玻璃液态模式开关。 */
    suspend fun saveGlassLiquid(enabled: Boolean) {
        context.miaoDataStore.edit { it[Keys.GLASS_LIQUID] = enabled }
    }

    /** v0.6.3（B31）：持久化插话待入账 token 快照（空串表示清除）。 */
    suspend fun saveSteerCarry(raw: String) {
        context.miaoDataStore.edit { prefs ->
            if (raw.isBlank()) prefs.remove(Keys.STEER_CARRY) else prefs[Keys.STEER_CARRY] = raw
        }
    }

    suspend fun saveCustomThemeColor(argb: Long) {
        context.miaoDataStore.edit { it[Keys.CUSTOM_THEME_COLOR] = argb }
    }

    /** 保存自定义主题四槽位配色（v0.1.53）；同时把主色写入旧键保持兼容。 */
    suspend fun saveCustomThemeColors(colors: CustomThemeColors) {
        val obj = JSONObject()
            .put("primary", colors.primary)
            .put("accent", colors.accent)
            .put("bgTop", colors.bgTop)
            .put("bgBottom", colors.bgBottom)
        context.miaoDataStore.edit {
            it[Keys.CUSTOM_THEME_PALETTE] = obj.toString()
            it[Keys.CUSTOM_THEME_COLOR] = colors.primary
        }
    }

    suspend fun saveImageTheme(theme: ImageThemeColors) {
        context.miaoDataStore.edit {
            it[Keys.IMAGE_THEME_PRIMARY] = theme.primary
            it[Keys.IMAGE_THEME_ACCENT] = theme.accent
            it[Keys.IMAGE_THEME_BG_TOP] = theme.bgTop
            it[Keys.IMAGE_THEME_BG_BOTTOM] = theme.bgBottom
            it[Keys.IMAGE_THEME_ACTIVE] = if (theme.active) "1" else "0"
        }
    }

    suspend fun saveEngineMode(mode: String) {
        context.miaoDataStore.edit { it[Keys.ENGINE_MODE] = mode }
    }

    suspend fun saveMemory(enabled: Boolean) {
        context.miaoDataStore.edit { it[Keys.MEMORY] = if (enabled) "1" else "0" }
    }

    suspend fun saveShowReasoning(enabled: Boolean) {
        context.miaoDataStore.edit { it[Keys.SHOW_REASONING] = if (enabled) "1" else "0" }
    }

    suspend fun saveLastMode(mode: String) {
        context.miaoDataStore.edit { it[Keys.LAST_MODE] = mode }
    }

    suspend fun saveLastScreen(screen: String) {
        context.miaoDataStore.edit { it[Keys.LAST_SCREEN] = screen }
    }

    suspend fun saveFirstUse(timestamp: Long) {
        context.miaoDataStore.edit { it[Keys.FIRST_USE] = timestamp }
    }

    suspend fun saveWallpaper(config: WallpaperConfig) {
        context.miaoDataStore.edit {
            it[Keys.WALLPAPER_PATH] = config.path
            it[Keys.WALLPAPER_ENABLED] = if (config.enabled) "1" else "0"
            it[Keys.WALLPAPER_ZOOM] = config.zoom.toDouble()
            it[Keys.WALLPAPER_ALIGN_X] = config.alignX.toDouble()
            it[Keys.WALLPAPER_ALIGN_Y] = config.alignY.toDouble()
            it[Keys.WALLPAPER_BLUR] = config.blur.toDouble()
            it[Keys.WALLPAPER_LIGHTEN] = config.lighten.toDouble()
            it[Keys.WALLPAPER_DIM] = config.dim.toDouble()
            it[Keys.WALLPAPER_GUARD] = if (config.guard) "1" else "0"
            it[Keys.WALLPAPER_EXTRACT_THEME] = if (config.extractTheme) "1" else "0"
        }
    }

    suspend fun savePinnedSkills(names: Set<String>) {
        context.miaoDataStore.edit { it[Keys.PINNED_SKILLS] = names }
    }

    suspend fun saveSkills(skills: List<SkillItem>) {
        val arr = JSONArray()
        skills.forEach { k ->
            arr.put(
                JSONObject()
                    .put("id", k.id)
                    .put("name", k.name)
                    .put("description", k.description)
                    .put("instructions", k.instructions)
                    .put("enabled", k.enabled)
                    .put("builtin", k.builtin)
                    .put("kind", k.kind)
                    .put("updatedAt", k.updatedAt),
            )
        }
        context.miaoDataStore.edit { it[Keys.SKILLS] = arr.toString() }
    }

    suspend fun saveUsageRecords(records: List<UsageRecord>) {
        val arr = JSONArray()
        records.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("ts", r.ts)
                    .put("model", r.model)
                    .put("inputTokens", r.inputTokens)
                    .put("outputTokens", r.outputTokens)
                    .put("cost", r.cost)
                    .put("currency", r.currency)
                    .put("durationMs", r.durationMs)
                    .put("cachedTokens", r.cachedTokens),
            )
        }
        context.miaoDataStore.edit { it[Keys.USAGE_RECORDS] = arr.toString() }
    }

    /** 保存每日应用使用时长（按日期 key 的毫秒映射）。 */
    suspend fun saveAppUsage(map: Map<String, Long>) {
        val obj = JSONObject()
        map.toSortedMap().forEach { (k, v) -> obj.put(k, v.coerceAtLeast(0L)) }
        context.miaoDataStore.edit { it[Keys.APP_USAGE] = obj.toString() }
    }

    /** 保存扩展功能开关。 */
    suspend fun saveFeatures(features: FeatureSettings) {
        val obj = JSONObject()
            .put("notifyEnabled", features.notifyEnabled)
            .put("notifyComplete", features.notifyComplete)
            .put("notifyError", features.notifyError)
            .put("notifyConfirm", features.notifyConfirm)
            .put("notifyAsk", features.notifyAsk)
            .put("liveActivity", features.liveActivity)
            .put("phoneMode", features.phoneMode)
            .put("burnInProtection", features.burnInProtection)
            .put("floatingBall", features.floatingBall)
            .put("backgroundRun", features.backgroundRun)
            .put("backgroundFull", features.backgroundFull)
            .put("autoPruneModels", features.autoPruneModels)
            .put("thinkingTranslate", features.thinkingTranslate)
            .put("askMode", features.askMode)
            .put("balanceAlertLow", features.balanceAlertLow)
            .put("modelRouteEnabled", features.modelRouteEnabled)
            .put("modelRouteSimple", features.modelRouteSimple)
            .put("modelRouteSimpleProvider", features.modelRouteSimpleProvider)
            .put("speechEngine", features.speechEngine)
            .put("asrBaseUrl", features.asrBaseUrl)
            .put("asrApiKey", features.asrApiKey)
            .put("asrModel", features.asrModel)
            .put("localFileAccess", features.localFileAccess)
            .put("deviceShellEnabled", features.deviceShellEnabled)
            .put("backgroundScreenRead", features.backgroundScreenRead)
            .put("autoRunEnabled", features.autoRunEnabled)
        context.miaoDataStore.edit { it[Keys.FEATURES] = obj.toString() }
    }

    /** v0.1.92：保存「个性」语音/提示词配置。 */
    suspend fun savePersona(config: PersonaConfig) {
        val obj = JSONObject()
            .put("voiceName", config.voiceName)
            .put("importedVoicePath", config.importedVoicePath)
            .put("importedVoiceName", config.importedVoiceName)
            .put("basePrompt", config.basePrompt)
        context.miaoDataStore.edit { it[Keys.PERSONA] = obj.toString() }
    }

    private fun decodePersona(json: String): PersonaConfig {
        if (json.isBlank()) return PersonaConfig()
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return PersonaConfig()
        return PersonaConfig(
            voiceName = o.optString("voiceName"),
            importedVoicePath = o.optString("importedVoicePath"),
            importedVoiceName = o.optString("importedVoiceName"),
            basePrompt = o.optString("basePrompt"),
        )
    }

    suspend fun saveTavernCards(cards: List<TavernCard>) {
        val arr = JSONArray()
        cards.forEach { c ->
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("persona", c.persona)
                    .put("greeting", c.greeting)
                    .put("scenario", c.scenario)
                    .put("updatedAt", c.updatedAt),
            )
        }
        context.miaoDataStore.edit { it[Keys.TAVERN_CARDS] = arr.toString() }
    }

    suspend fun saveSubAgentRuns(runs: List<SubAgentRun>) {
        val arr = JSONArray()
        runs.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("role", r.role)
                    .put("roleName", r.roleName)
                    .put("task", r.task)
                    .put("result", r.result)
                    .put("ok", r.ok)
                    .put("ts", r.ts),
            )
        }
        context.miaoDataStore.edit { it[Keys.SUBAGENT_RUNS] = arr.toString() }
    }

    suspend fun saveMcpServers(servers: List<McpServer>) {
        val arr = JSONArray()
        servers.forEach { s ->
            val tools = JSONArray()
            s.tools.forEach { t ->
                tools.put(
                    JSONObject()
                        .put("name", t.name)
                        .put("description", t.description)
                        .put("inputSchema", t.inputSchema)
                        .put("enabled", t.enabled),
                )
            }
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("url", s.url)
                    .put("headers", s.headers)
                    .put("token", s.token)
                    .put("scope", s.scope)
                    .put("enabled", s.enabled)
                    .put("tools", tools)
                    .put("lastStatus", s.lastStatus)
                    .put("updatedAt", s.updatedAt)
                    .put("builtin", s.builtin),
            )
        }
        context.miaoDataStore.edit { it[Keys.MCP_SERVERS] = arr.toString() }
    }

    suspend fun saveLocalModel(config: LocalModelConfig) {
        val obj = JSONObject()
            .put("path", config.path)
            .put("backend", config.backend)
            .put("threads", config.threads)
            .put("contextTokens", config.contextTokens)
            .put("maxTokens", config.maxTokens)
            .put("temperature", config.temperature.toDouble())
            .put("topP", config.topP.toDouble())
        context.miaoDataStore.edit { it[Keys.LOCAL_MODEL] = obj.toString() }
    }

    suspend fun saveUserMemory(memory: UserMemory) {
        val obj = JSONObject()
            .put("nickname", memory.nickname)
            .put("identity", memory.identity)
            .put("preferences", memory.preferences)
            .put("habits", memory.habits)
            .put("notes", memory.notes)
            .put("updatedAt", memory.updatedAt)
        context.miaoDataStore.edit { it[Keys.USER_MEMORY] = obj.toString() }
    }

    // ---------------- JSON 编解码 ----------------

    private fun encodeMessages(messages: List<ChatMessage>): JSONArray {
        val arr = JSONArray()
        messages.forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("role", m.role)
                    .put("content", capPersistText(m.content))
                    .put("reasoning", capPersistText(m.reasoning))
                    .put("ts", m.ts)
                    // v0.1.78：落盘 pending 标记，重启后识别「上次被系统回收的进行中回复」并恢复为可重试中断态
                    .put("pending", m.pending)
                    .put("error", m.error)
                    .put("toolName", m.toolName)
                    .put("toolDetail", m.toolDetail)
                    .put("toolOutput", capPersistText(m.toolOutput))
                    .put("files", JSONArray(m.files))
                    .put("skillName", m.skillName)
                    .put("toolAddedChars", m.toolAddedChars)
                    .put("toolRemovedChars", m.toolRemovedChars)
                    .put("toolInput", capPersistText(m.toolInput))
                    .put("toolCalls", JSONArray().apply {
                        m.toolCalls.forEach { tc ->
                            put(JSONObject().put("id", tc.id).put("name", tc.name).put("arguments", capPersistText(tc.arguments)))
                        }
                    })
                    .put("toolCallId", m.toolCallId)
                    .put("toolResultJson", capPersistText(m.toolResultJson))
                    .put("toolModelResult", capPersistText(m.toolModelResult)),
            )
        }
        return arr
    }

    private fun decodeMessages(arr: JSONArray): List<ChatMessage> =
        (0 until arr.length()).mapNotNull { i ->
            // v0.4.7：单条坏数据不连累整个会话/全部数据
            runCatching { decodeMessage(arr.optJSONObject(i)) }.getOrNull()
        }

    private fun decodeMessage(o: JSONObject?): ChatMessage? {
        if (o == null) return null
        val role = o.optString("role", "user")
        val rawContent = o.optString("content")
        return ChatMessage(
                id = o.optLong("id"),
                role = role,
                // v0.1.91：旧消息里以「朋友」开头的助手回复在加载时清洗掉称呼前缀
                content = if (role == "assistant" && !o.optBoolean("pending", false)) ReplyTextSanitizer.sanitizeAssistantReply(rawContent) else rawContent,
                reasoning = o.optString("reasoning"),
                ts = o.optLong("ts", System.currentTimeMillis()),
                pending = o.optBoolean("pending", false),
                error = o.optBoolean("error", false),
                toolName = o.optString("toolName"),
                toolDetail = o.optString("toolDetail"),
                toolOutput = o.optString("toolOutput"),
                files = o.optJSONArray("files")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } } ?: emptyList(),
                skillName = o.optString("skillName"),
                toolAddedChars = o.optInt("toolAddedChars", 0),
                toolRemovedChars = o.optInt("toolRemovedChars", 0),
                toolInput = o.optString("toolInput"),
                toolCalls = o.optJSONArray("toolCalls")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        val item = arr.optJSONObject(i) ?: return@mapNotNull null
                        com.muyun.miao.core.model.ToolCallRecord(
                            id = item.optString("id"),
                            name = item.optString("name"),
                            arguments = item.optString("arguments", "{}"),
                        )
                    }
                } ?: emptyList(),
                toolCallId = o.optString("toolCallId"),
                toolResultJson = o.optString("toolResultJson"),
                toolModelResult = o.optString("toolModelResult"),
            )
        }

    private fun decodeConversations(json: String): List<Conversation> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        // v0.4.7：单条会话坏数据只丢该条，不连累其余会话
        return (0 until arr.length()).mapNotNull { i ->
            runCatching { decodeConversation(arr.optJSONObject(i)) }.getOrNull()
        }.sortedWith(compareByDescending<Conversation> { it.pinned }.thenByDescending { it.updatedAt })
    }

    private fun decodeConversation(o: JSONObject?): Conversation? {
        if (o == null) return null
        val msgs = o.optJSONArray("messages")?.let { decodeMessages(it) } ?: emptyList()
        val legacyBoundDir = o.optString("boundDir")
        val legacyBoundName = o.optString("boundDirName")
        val projectType = o.optString("projectType").trim()
        // v0.1.96：旧数据没有 projectDir/projectName 时从 boundDir/boundDirName 回填；projectType 保持空走旧逻辑
        val projectDir = o.optString("projectDir").ifBlank { legacyBoundDir }
        val projectName = o.optString("projectName").ifBlank { legacyBoundName }.ifBlank {
            if (legacyBoundDir.startsWith("content://")) "" else legacyBoundDir
        }
        val projectSlug = if (o.isNull("projectSlug")) null else o.optString("projectSlug").trim().takeIf { it.isNotBlank() }
        return Conversation(
            id = o.optLong("id"),
            title = o.optString("title", "新对话").ifBlank { "新对话" },
            // 旧数据没有该字段：按 false 处理，避免覆盖用户曾经手动改过的标题
            titleAuto = o.optBoolean("titleAuto", false),
            messages = msgs,
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            pinned = o.optBoolean("pinned", false),
            folderId = o.optLong("folderId", 0L),
            boundDir = legacyBoundDir,
            boundDirName = legacyBoundName,
            projectDir = projectDir,
            projectType = projectType,
            projectName = projectName,
            projectSlug = projectSlug,
            projectAuto = o.optBoolean("projectAuto", false),
            providerId = o.optLong("providerId", 0L),
            model = o.optString("model"),
            reasoningEffort = o.optString("reasoningEffort"),
            tavernCardId = o.optLong("tavernCardId", 0L),
            totalCost = o.optDouble("totalCost", 0.0),
            costCurrency = o.optString("costCurrency", "CNY").ifBlank { "CNY" },
        )
    }

    private fun decodeChatFolders(json: String): List<ChatFolder> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("name")
            if (name.isBlank()) return@mapNotNull null
            ChatFolder(
                id = o.optLong("id"),
                name = name,
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                boundProject = o.optString("boundProject").trim(),
            )
        }.sortedBy { it.createdAt }
    }

    private fun decodeSandboxProjects(json: String): List<SandboxProject> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("name").trim()
            val slug = o.optString("slug").trim()
            if (name.isBlank() || slug.isBlank()) return@mapNotNull null
            val dir = o.optString("dir").trim().ifBlank { SandboxProjects.dirOf(slug) }
            SandboxProject(
                name = name,
                slug = slug,
                dir = dir,
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                lastUsedAt = if (o.isNull("lastUsedAt")) null else o.optLong("lastUsedAt", 0L).takeIf { it > 0L },
            )
        }.sortedWith(compareByDescending<SandboxProject> { it.createdAt }.thenBy { it.slug })
    }

    private fun decodeNotes(json: String): List<Note> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Note(
                id = o.optLong("id"),
                title = o.optString("title"),
                body = o.optString("body"),
                tag = o.optString("tag", "灵感"),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                pinned = o.optBoolean("pinned", false),
            )
        }.sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt })
    }

    private fun decodeTodos(json: String): List<TodoItem> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            TodoItem(
                id = o.optLong("id"),
                text = o.optString("text"),
                done = o.optBoolean("done", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }
    }

    private fun decodeProviders(json: String): List<AiProvider> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val models = mutableListOf<String>()
            o.optJSONArray("models")?.let { m ->
                for (k in 0 until m.length()) {
                    val v = m.optString(k)
                    if (v.isNotBlank()) models.add(v)
                }
            }
            val configs = mutableListOf<AiModelConfig>()
            o.optJSONArray("modelConfigs")?.let { arrCfg ->
                for (j in 0 until arrCfg.length()) {
                    val c = arrCfg.optJSONObject(j) ?: continue
                    val levels = mutableListOf<String>()
                    c.optJSONArray("thinkingLevels")?.let { la ->
                        for (k in 0 until la.length()) {
                            val v = la.optString(k)
                            if (v.isNotBlank()) levels.add(v)
                        }
                    }
                    val cid = c.optString("id")
                    if (cid.isNotBlank()) {
                        configs.add(
                            AiModelConfig(
                                id = cid,
                                name = c.optString("name"),
                                contextTokens = c.optInt("contextTokens", 0),
                                inputTokens = c.optInt("inputTokens", 0),
                                maxOutputTokens = c.optInt("maxOutputTokens", 0),
                                inputTypes = c.optString("inputTypes", "text"),
                                thinking = c.optBoolean("thinking", false),
                                thinkingLevels = levels,
                                defaultEffort = c.optString("defaultEffort", ""),
                                updatedAt = c.optLong("updatedAt", 0L),
                            ),
                        )
                    }
                }
            }
            AiProvider(
                id = o.optLong("id"),
                name = o.optString("name"),
                protocol = CloudProvider.fromId(o.optString("protocol")),
                baseUrl = o.optString("baseUrl"),
                apiKey = SecretBox.decrypt(o.optString("apiKey")),
                model = o.optString("model"),
                models = models.distinct(),
                modelConfigs = configs,
                enabled = o.optBoolean("enabled", true),
                fullUrl = o.optBoolean("fullUrl", false),
                responseApi = o.optBoolean("responseApi", false),
                cacheKey = o.optBoolean("cacheKey", false),
                multiKey = o.optBoolean("multiKey", false),
                multiKeys = SecretBox.decrypt(o.optString("multiKeys")),
                customHeaders = SecretBox.decrypt(o.optString("customHeaders")),
                proxy = o.optString("proxy"),
                panelScript = o.optString("panelScript"),
                scriptParams = o.optString("scriptParams"),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
        }.sortedBy { it.updatedAt }
    }

    private fun decodeConfig(json: String): AiConfig {
        if (json.isBlank()) return AiConfig()
        val o = JSONObject(json)
        return AiConfig(
            provider = CloudProvider.fromId(o.optString("provider")),
            baseUrl = o.optString("baseUrl", CloudProvider.OPENAI.defaultBaseUrl),
            apiKey = SecretBox.decrypt(o.optString("apiKey")),
            model = o.optString("model", CloudProvider.OPENAI.defaultModel),
            temperature = o.optDouble("temperature", 0.7).toFloat().coerceIn(0f, 2f),
            maxTokens = o.optInt("maxTokens", 8192).coerceIn(1, 200_000),
            customPrompt = o.optString("customPrompt", ""),
        )
    }

    private fun decodeSkills(json: String): List<SkillItem> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("name")
            if (name.isBlank()) return@mapNotNull null
            SkillItem(
                id = o.optLong("id"),
                name = name,
                description = o.optString("description"),
                instructions = o.optString("instructions"),
                enabled = o.optBoolean("enabled", true),
                builtin = o.optBoolean("builtin", false),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                // 兼容旧数据：内置默认归为 skill，其余归为 plugin
                kind = run {
                    val raw = o.optString("kind")
                    val builtin = o.optBoolean("builtin", false)
                    when {
                        builtin -> "skill"
                        raw == "skill" -> "skill"
                        raw == "plugin" -> {
                            // 兼容修复：旧版导入的 Skills 被误存为 plugin，按导入标记/多技能合并特征迁回 skill
                            val desc = o.optString("description")
                            val ins = o.optString("instructions")
                            if (desc.startsWith("导入技能包") || desc.contains("导入 Skills") || ins.contains("\n## ")) "skill" else "plugin"
                        }
                        else -> "skill"
                    }
                },
            )
        }
    }

    private fun decodeFeatures(json: String): FeatureSettings {
        if (json.isBlank()) return FeatureSettings()
        val o = JSONObject(json)
        return FeatureSettings(
            notifyEnabled = o.optBoolean("notifyEnabled", true),
            notifyComplete = o.optBoolean("notifyComplete", true),
            notifyError = o.optBoolean("notifyError", true),
            notifyConfirm = o.optBoolean("notifyConfirm", true),
            notifyAsk = o.optBoolean("notifyAsk", true),
            liveActivity = o.optBoolean("liveActivity", true),
            phoneMode = o.optString("phoneMode", "auto").ifBlank { "auto" },
            burnInProtection = o.optBoolean("burnInProtection", false),
            floatingBall = o.optBoolean("floatingBall", false),
            backgroundRun = o.optBoolean("backgroundRun", false),
            backgroundFull = o.optBoolean("backgroundFull", false),
            autoPruneModels = o.optBoolean("autoPruneModels", true),
            thinkingTranslate = o.optBoolean("thinkingTranslate", false),
            askMode = o.optString("askMode", "risk").let { key ->
                when (key) {
                    "plan", "all" -> "plan"
                    "none" -> "none"
                    "risk" -> "risk"
                    else -> "risk"
                }
            },
            balanceAlertLow = o.optDouble("balanceAlertLow", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0,
            modelRouteEnabled = o.optBoolean("modelRouteEnabled", false),
            modelRouteSimple = o.optString("modelRouteSimple", ""),
            modelRouteSimpleProvider = o.optLong("modelRouteSimpleProvider", 0L),
            speechEngine = o.optString("speechEngine", "auto").let { if (it == "builtin" || it == "system") it else "auto" },
            asrBaseUrl = o.optString("asrBaseUrl", ""),
            asrApiKey = o.optString("asrApiKey", ""),
            asrModel = o.optString("asrModel", ""),
            localFileAccess = o.optBoolean("localFileAccess", false),
            deviceShellEnabled = o.optBoolean("deviceShellEnabled", false),
            backgroundScreenRead = o.optBoolean("backgroundScreenRead", false),
            autoRunEnabled = o.optBoolean("autoRunEnabled", true),
        )
    }

    private fun decodeTavernCards(json: String): List<TavernCard> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("name").trim()
            if (name.isBlank()) return@mapNotNull null
            TavernCard(
                id = o.optLong("id"),
                name = name,
                persona = o.optString("persona"),
                greeting = o.optString("greeting"),
                scenario = o.optString("scenario"),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            )
        }.sortedByDescending { it.updatedAt }
    }

    private fun decodeSubAgentRuns(json: String): List<SubAgentRun> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            SubAgentRun(
                id = o.optLong("id"),
                role = o.optString("role", "researcher"),
                roleName = o.optString("roleName"),
                task = o.optString("task"),
                result = o.optString("result"),
                ok = o.optBoolean("ok", true),
                ts = o.optLong("ts", System.currentTimeMillis()),
            )
        }.sortedByDescending { it.ts }
    }

    private fun decodeAppUsage(json: String): Map<String, Long> {
        if (json.isBlank()) return emptyMap()
        val obj = JSONObject(json)
        val out = linkedMapOf<String, Long>()
        obj.keys().forEach { key ->
            val v = obj.optLong(key, 0L)
            if (key.isNotBlank() && v > 0L) out[key] = v
        }
        return out
    }

    private fun decodeUsageRecords(json: String): List<UsageRecord> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            UsageRecord(
                id = o.optLong("id"),
                ts = o.optLong("ts", System.currentTimeMillis()),
                model = o.optString("model"),
                inputTokens = o.optInt("inputTokens", 0),
                outputTokens = o.optInt("outputTokens", 0),
                cost = o.optDouble("cost", 0.0),
                currency = o.optString("currency", "CNY").ifBlank { "CNY" },
                durationMs = o.optLong("durationMs", 0L),
                cachedTokens = o.optInt("cachedTokens", 0),
            )
        }.sortedBy { it.ts }
    }

    private fun decodeMcpServers(json: String): List<McpServer> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val tools = mutableListOf<McpToolInfo>()
            o.optJSONArray("tools")?.let { ta ->
                for (j in 0 until ta.length()) {
                    val t = ta.optJSONObject(j) ?: continue
                    val name = t.optString("name")
                    if (name.isNotBlank()) {
                        tools.add(
                            McpToolInfo(
                                name = name,
                                description = t.optString("description"),
                                inputSchema = t.optString("inputSchema"),
                                enabled = t.optBoolean("enabled", true),
                            ),
                        )
                    }
                }
            }
            McpServer(
                id = o.optLong("id"),
                name = o.optString("name"),
                url = o.optString("url"),
                headers = o.optString("headers"),
                token = o.optString("token"),
                scope = if (o.optString("scope") == "project") "project" else "global",
                enabled = o.optBoolean("enabled", true),
                tools = tools,
                lastStatus = o.optString("lastStatus"),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                builtin = o.optString("builtin"),
            )
        }.sortedBy { it.updatedAt }
    }

    private fun decodeLocalModel(json: String): LocalModelConfig {
        if (json.isBlank()) return LocalModelConfig()
        val o = JSONObject(json)
        return LocalModelConfig(
            path = o.optString("path"),
            backend = o.optString("backend", "cpu").let { if (it == "gpu") "gpu" else "cpu" },
            threads = o.optInt("threads", 4).coerceIn(1, 16),
            contextTokens = o.optInt("contextTokens", 2048).coerceIn(256, 131072),
            maxTokens = o.optInt("maxTokens", 512).coerceIn(64, 32768),
            temperature = o.optDouble("temperature", 0.7).toFloat().coerceIn(0f, 2f),
            topP = o.optDouble("topP", 0.9).toFloat().coerceIn(0.05f, 1f),
        )
    }

    private fun decodeUserMemory(json: String): UserMemory {
        if (json.isBlank()) return UserMemory()
        val o = JSONObject(json)
        return UserMemory(
            // v0.1.91：历史默认称呼「朋友」迁移为空，避免模型继续用「朋友你好」开头
            nickname = ReplyTextSanitizer.sanitizeNickname(o.optString("nickname", "")),
            identity = o.optString("identity", ""),
            preferences = o.optString("preferences", ""),
            habits = o.optString("habits", ""),
            notes = o.optString("notes", ""),
            updatedAt = o.optLong("updatedAt", 0L),
        )
    }
    /** v0.3.00：设备直连文件夹授权单（11 §3.3）。 */
    suspend fun saveDeviceGrants(grants: List<com.muyun.miao.core.device.link.FolderGrant>) {
        val arr = JSONArray()
        grants.forEach { g ->
            arr.put(JSONObject()
                .put("id", g.id).put("displayPath", g.displayPath).put("canonicalPath", g.canonicalPath)
                .put("mode", g.mode.name).put("source", g.source)
                .put("createdAt", g.createdAt).put("expiresAt", g.expiresAt))
        }
        context.miaoDataStore.edit { it[Keys.DEVICE_GRANTS] = arr.toString() }
    }

    suspend fun loadDeviceGrants(): List<com.muyun.miao.core.device.link.FolderGrant> {
        val raw = context.miaoDataStore.data.first()[Keys.DEVICE_GRANTS] ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            com.muyun.miao.core.device.link.FolderGrant(
                id = o.optString("id"), displayPath = o.optString("displayPath"),
                canonicalPath = o.optString("canonicalPath"),
                mode = runCatching { com.muyun.miao.core.device.link.DeviceLinkMode.valueOf(o.optString("mode")) }
                    .getOrDefault(com.muyun.miao.core.device.link.DeviceLinkMode.READ_ONLY),
                source = o.optString("source", "USER_PICKER"),
                createdAt = o.optLong("createdAt"),
                expiresAt = if (o.has("expiresAt") && !o.isNull("expiresAt")) o.optLong("expiresAt") else null,
            )
        }
    }

    /** v0.3.01：全自动 Run 持久化（15 §3.9，`auto_runs_v1`）。 */
    suspend fun saveAutoRuns(runs: List<com.muyun.miao.core.ai.autorun.RunState>) {
        val raw = com.muyun.miao.core.ai.autorun.AutoRunsCodec.encode(runs)
        context.miaoDataStore.edit { it[Keys.AUTO_RUNS] = raw }
    }

    suspend fun loadAutoRuns(): List<com.muyun.miao.core.ai.autorun.RunState> {
        val raw = context.miaoDataStore.data.first()[Keys.AUTO_RUNS] ?: return emptyList()
        return runCatching { com.muyun.miao.core.ai.autorun.AutoRunsCodec.decode(raw) }.getOrDefault(emptyList())
    }

    /** v0.3.01：执行展示展开/折叠覆盖（仅覆盖表，不存瞬时状态与 live 输出）。 */
    suspend fun saveExecOverrides(raw: String) {
        context.miaoDataStore.edit { it[Keys.EXEC_OVERRIDES] = raw }
    }

    suspend fun loadExecOverrides(): String? = context.miaoDataStore.data.first()[Keys.EXEC_OVERRIDES]

}

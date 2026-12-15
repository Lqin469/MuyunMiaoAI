package com.muyun.miao

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.muyun.miao.core.ai.ChatChunk
import com.muyun.miao.core.ai.ChatTurn
import com.muyun.miao.core.ai.CloudChatService
import com.muyun.miao.core.ai.PendingLocalEngine
import com.muyun.miao.core.data.MiaoStore
import com.muyun.miao.core.model.AiConfig
import com.muyun.miao.core.model.ChatMessage
import com.muyun.miao.core.model.Conversation
import com.muyun.miao.core.model.EngineMode
import com.muyun.miao.core.model.Note
import com.muyun.miao.core.model.ToastMsg
import com.muyun.miao.core.model.TodoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 应用级 UI 状态（单 StateFlow，所有页面订阅）。
 * 会话历史保存在 conversations 中，messages 始终指向当前会话，旧页面代码无需改动。
 */
data class MiaoUiState(
    val loaded: Boolean = false,
    val notes: List<Note> = emptyList(),
    val todos: List<TodoItem> = emptyList(),
    val conversations: List<Conversation> = emptyList(),
    val currentConversationId: Long = 0L,
    val config: AiConfig = AiConfig(),
    val themeId: String = "mist",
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
    val toast: ToastMsg? = null,
) {
    /** 当前会话的消息（派生属性，保持现有页面与路由兼容）。 */
    val messages: List<ChatMessage>
        get() = conversations.firstOrNull { it.id == currentConversationId }?.messages ?: emptyList()
}

class MiaoViewModel(application: Application) : AndroidViewModel(application) {

    private val store = MiaoStore(application)
    private val _ui = MutableStateFlow(MiaoUiState())
    val ui: StateFlow<MiaoUiState> = _ui.asStateFlow()

    private var idSeed = System.currentTimeMillis() * 10
    private var toastSeed = 1L
    private var chatJob: Job? = null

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
                addAll(stored.todos.map { it.id })
                stored.conversations.forEach { c -> add(c.id); addAll(c.messages.map { it.id }) }
            }
            idSeed = maxOf(idSeed, (allIds.maxOrNull() ?: 0L) + 1)
            _ui.update {
                it.copy(
                    loaded = true,
                    notes = stored.notes,
                    todos = stored.todos,
                    conversations = stored.conversations,
                    currentConversationId = stored.currentConversationId,
                    config = stored.config,
                    themeId = stored.themeId,
                    memoryEnabled = stored.memoryEnabled,
                    showReasoning = stored.showReasoning,
                    lastMode = stored.lastMode,
                    lastScreen = stored.lastScreen,
                    daysUsed = daysUsed,
                )
            }
        }
    }

    private fun nextId(): Long = idSeed++

    private fun toast(text: String) {
        _ui.update { it.copy(toast = ToastMsg(toastSeed++, text)) }
    }

    fun consumeToast(id: Long) {
        _ui.update { if (it.toast?.id == id) it.copy(toast = null) else it }
    }

    // ---------------- 主题 / 偏好 / 上次页面 ----------------

    fun setTheme(id: String) {
        _ui.update { it.copy(themeId = id) }
        viewModelScope.launch { store.saveTheme(id) }
    }

    fun setMemoryEnabled(enabled: Boolean) {
        _ui.update { it.copy(memoryEnabled = enabled) }
        viewModelScope.launch { store.saveMemory(enabled) }
        toast(if (enabled) "已开启笔记记忆：对话会参考最近笔记" else "已关闭笔记记忆")
    }

    fun setShowReasoning(enabled: Boolean) {
        _ui.update { it.copy(showReasoning = enabled) }
        viewModelScope.launch { store.saveShowReasoning(enabled) }
        toast(if (enabled) "已显示思考过程" else "已隐藏思考过程")
    }

    fun setEngineMode(mode: EngineMode) {
        if (mode == EngineMode.LOCAL) {
            toast("本地引擎（MNN）为后续版本预留，当前请使用云端 API")
            return
        }
        _ui.update { it.copy(engineMode = mode) }
    }

    /** 记住上次停留的顶部模式（常规 / AI），下次启动沿用。 */
    fun rememberMode(mode: String) {
        if (_ui.value.lastMode == mode) return
        _ui.update { it.copy(lastMode = mode) }
        viewModelScope.launch { store.saveLastMode(mode) }
    }

    /** 记住上次停留的页面（home/chat/notes/todos/settings），下次启动恢复。 */
    fun rememberScreen(screen: String) {
        if (_ui.value.lastScreen == screen) return
        _ui.update { it.copy(lastScreen = screen) }
        viewModelScope.launch { store.saveLastScreen(screen) }
    }

    // ---------------- 笔记 ----------------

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

    // ---------------- 云端配置 ----------------

    fun saveConfig(config: AiConfig) {
        val clean = config.copy(
            baseUrl = config.baseUrl.trim().trimEnd('/'),
            apiKey = config.apiKey.trim(),
            model = config.model.trim(),
        )
        _ui.update { it.copy(config = clean, engineMode = EngineMode.CLOUD) }
        viewModelScope.launch { store.saveConfig(clean) }
        toast("API 设置已保存")
    }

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
        val updated = _ui.value.config.copy(model = model)
        _ui.update { it.copy(config = updated) }
        viewModelScope.launch { store.saveConfig(updated) }
    }

    /** 切换服务商时清空上一次拉取的模型列表，避免误点旧清单。 */
    fun resetModels() {
        _ui.update { it.copy(models = emptyList(), modelsError = "") }
    }

    // ---------------- 会话历史 ----------------

    private fun persistConversations() {
        val st = _ui.value
        val snapshot = st.conversations
        val active = st.currentConversationId
        viewModelScope.launch { store.saveConversations(snapshot, active) }
    }

    /** 开始新对话（若当前已是空对话则直接复用）。 */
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
        _ui.update { it.copy(currentConversationId = id) }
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
        _ui.update { it.copy(conversations = remaining, currentConversationId = newCurrent) }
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
        _ui.update { it.copy(conversations = updated, streaming = false) }
        persistConversations()
        toast("当前对话已清空")
    }

    /** 清空全部会话历史（不影响笔记、待办与配置）。 */
    fun clearAllConversations() {
        if (_ui.value.streaming) stopGeneration()
        _ui.update { it.copy(conversations = emptyList(), currentConversationId = 0L, streaming = false) }
        persistConversations()
        toast("已清空全部会话历史")
    }

    // ---------------- 对话发送 ----------------

    private fun buildSystemPrompt(): String {
        val state = _ui.value
        val sb = StringBuilder()
        sb.append("你是沐云杪AI，一个安静、可靠的个人 AI 助手。请使用简体中文回答，表达简洁清晰，需要时分点说明。")
        if (state.memoryEnabled && state.notes.isNotEmpty()) {
            sb.append("\n\n以下是用户最近的笔记摘要，仅在相关时参考，不要编造不存在的内容：")
            state.notes.take(5).forEach { n ->
                val snippet = n.body.replace("\n", " ").take(100)
                sb.append("\n- ").append(n.title.ifBlank { "无标题" })
                if (snippet.isNotBlank()) sb.append("：").append(snippet)
            }
        }
        return sb.toString()
    }

    fun sendMessage(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || _ui.value.streaming) return
        val state = _ui.value
        val cfg = state.config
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
        val priorMessages = active.messages

        val userMsg = ChatMessage(id = nextId(), role = "user", content = text, ts = now)
        val aiId = nextId()
        val aiMsg = ChatMessage(id = aiId, role = "assistant", content = "", ts = now + 1, pending = true)
        val newTitle = if (active.title.isBlank() || active.title == "新对话") {
            text.replace("\n", " ").take(24)
        } else {
            active.title
        }
        val updatedMessages = priorMessages + userMsg + aiMsg
        val updatedConvs = convs.map {
            if (it.id == convId) it.copy(title = newTitle, messages = updatedMessages, updatedAt = now) else it
        }
        _ui.update { it.copy(conversations = updatedConvs, currentConversationId = convId, streaming = true) }
        persistConversations()

        val history = priorMessages
            .filter { it.content.isNotBlank() && !it.pending && !it.error }
            .map { ChatTurn(it.role, it.content) } + ChatTurn("user", text)

        if (state.engineMode == EngineMode.CLOUD && !cfg.isConfigured) {
            chatJob = viewModelScope.launch {
                updateMessage(aiId) {
                    it.copy(
                        content = "还没有配置云端 API。点右上角的状态胶囊，或从左侧菜单进入设置，选择服务商并填入 API Key 与模型，就可以开始对话了。",
                        pending = false,
                    )
                }
                finishAssistant(aiId)
            }
            return
        }

        chatJob = viewModelScope.launch {
            val system = buildSystemPrompt()
            val chunks = when {
                state.engineMode == EngineMode.LOCAL ->
                    PendingLocalEngine.stream(text, priorMessages, system)
                else -> CloudChatService.stream(cfg, system, history)
            }
            try {
                chunks.collect { chunk ->
                    when (chunk) {
                        is ChatChunk.Delta -> updateMessage(aiId) { it.copy(content = it.content + chunk.text) }
                        is ChatChunk.Reasoning -> updateMessage(aiId) { it.copy(reasoning = it.reasoning + chunk.text) }
                        is ChatChunk.Done -> Unit
                        is ChatChunk.Failure -> updateMessage(aiId) { msg ->
                            val shown = if (msg.content.isBlank()) {
                                "请求失败：${chunk.message}"
                            } else {
                                "${msg.content}\n\n（生成中断：${chunk.message}）"
                            }
                            msg.copy(content = shown, error = true, pending = false)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateMessage(aiId) { msg ->
                    msg.copy(content = "请求失败：${e.message ?: "未知错误"}", error = true, pending = false)
                }
            } finally {
                finishAssistant(aiId)
            }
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

    private suspend fun finishAssistant(aiId: Long) {
        val now = System.currentTimeMillis()
        var found = false
        val updated = _ui.value.conversations.map { c ->
            if (c.messages.any { it.id == aiId }) {
                found = true
                c.copy(
                    messages = c.messages.map { m ->
                        if (m.id == aiId && m.pending) {
                            val fallback = if (m.reasoning.isNotBlank()) m.reasoning.trim() else "（已停止生成）"
                            m.copy(content = m.content.ifBlank { fallback }, pending = false)
                        } else m
                    },
                    updatedAt = now,
                )
            } else c
        }
        _ui.update { it.copy(conversations = updated, streaming = false) }
        if (found) store.saveConversations(updated, _ui.value.currentConversationId)
    }

    fun stopGeneration() {
        chatJob?.cancel()
        chatJob = null
        val now = System.currentTimeMillis()
        val updated = _ui.value.conversations.map { c ->
            if (c.messages.any { it.pending }) {
                c.copy(
                    messages = c.messages.map { m ->
                        if (m.pending) {
                            val fallback = if (m.reasoning.isNotBlank()) m.reasoning.trim() else "（已停止生成）"
                            m.copy(content = m.content.ifBlank { fallback }, pending = false)
                        } else m
                    },
                    updatedAt = now,
                )
            } else c
        }
        _ui.update { it.copy(conversations = updated, streaming = false) }
        persistConversations()
    }

    /** 提示类 Toast 供界面直接调用。 */
    fun notify(text: String) = toast(text)
}

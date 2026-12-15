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
import com.muyun.miao.core.model.EngineMode
import com.muyun.miao.core.model.Note
import com.muyun.miao.core.model.ToastMsg
import com.muyun.miao.core.model.TodoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 应用级 UI 状态（单 StateFlow，所有页面订阅）。 */
data class MiaoUiState(
    val loaded: Boolean = false,
    val notes: List<Note> = emptyList(),
    val todos: List<TodoItem> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val config: AiConfig = AiConfig(),
    val themeId: String = "mist",
    val memoryEnabled: Boolean = true,
    val engineMode: EngineMode = EngineMode.CLOUD,
    val streaming: Boolean = false,
    val models: List<String> = emptyList(),
    val modelsLoading: Boolean = false,
    val modelsError: String = "",
    val toast: ToastMsg? = null,
)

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
            idSeed = maxOf(
                idSeed,
                (stored.notes.map { it.id } + stored.todos.map { it.id } + stored.messages.map { it.id })
                    .maxOrNull()?.plus(1) ?: idSeed,
            )
            _ui.update {
                it.copy(
                    loaded = true,
                    notes = stored.notes,
                    todos = stored.todos,
                    messages = stored.messages,
                    config = stored.config,
                    themeId = stored.themeId,
                    memoryEnabled = stored.memoryEnabled,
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

    // ---------------- 主题与偏好 ----------------

    fun setTheme(id: String) {
        _ui.update { it.copy(themeId = id) }
        viewModelScope.launch { store.saveTheme(id) }
    }

    fun setMemoryEnabled(enabled: Boolean) {
        _ui.update { it.copy(memoryEnabled = enabled) }
        viewModelScope.launch { store.saveMemory(enabled) }
        toast(if (enabled) "已开启笔记记忆：对话会参考最近笔记" else "已关闭笔记记忆")
    }

    fun setEngineMode(mode: EngineMode) {
        if (mode == EngineMode.LOCAL) {
            toast("本地引擎（MNN）为后续版本预留，当前请使用云端 API")
            return
        }
        _ui.update { it.copy(engineMode = mode) }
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

    // ---------------- 对话 ----------------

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
        val userMsg = ChatMessage(id = nextId(), role = "user", content = text, ts = now)
        val aiId = nextId()
        val aiMsg = ChatMessage(id = aiId, role = "assistant", content = "", ts = now + 1, pending = true)
        val history = state.messages
            .filter { it.content.isNotBlank() && !it.pending && !it.error }
            .map { ChatTurn(it.role, it.content) } + ChatTurn("user", text)
        _ui.update { it.copy(messages = it.messages + userMsg + aiMsg, streaming = true) }

        if (state.engineMode == EngineMode.CLOUD && !cfg.isConfigured) {
            // 未配置不请求网络，直接给出引导（自然语言，不标红）
            viewModelScope.launch {
                updateMessage(aiId) {
                    it.copy(
                        content = "还没有配置云端 API。点右上角的设置按钮，选择服务商并填入 API Key 与模型，就可以开始对话了。",
                        pending = false,
                    )
                }
                _ui.update { it.copy(streaming = false) }
                store.saveChat(_ui.value.messages)
            }
            return
        }

        chatJob = viewModelScope.launch {
            val system = buildSystemPrompt()
            val chunks = when {
                state.engineMode == EngineMode.LOCAL ->
                    PendingLocalEngine.stream(text, state.messages, system)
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
                // 用户点击停止：finally 收尾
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
            state.copy(messages = state.messages.map { if (it.id == id) transform(it) else it })
        }
    }

    private suspend fun finishAssistant(aiId: Long) {
        val state = _ui.value
        val updated = state.messages.map { m ->
            if (m.id == aiId && m.pending) {
                val fallback = if (m.reasoning.isNotBlank()) m.reasoning.trim() else "（已停止生成）"
                m.copy(content = m.content.ifBlank { fallback }, pending = false)
            } else m
        }
        _ui.update { it.copy(messages = updated, streaming = false) }
        store.saveChat(updated)
    }

    fun stopGeneration() {
        chatJob?.cancel()
        chatJob = null
        val updated = _ui.value.messages.map { m ->
            if (m.pending) {
                val fallback = if (m.reasoning.isNotBlank()) m.reasoning.trim() else "（已停止生成）"
                m.copy(content = m.content.ifBlank { fallback }, pending = false)
            } else m
        }
        _ui.update { it.copy(messages = updated, streaming = false) }
        viewModelScope.launch { store.saveChat(updated) }
    }

    fun clearChat() {
        chatJob?.cancel()
        chatJob = null
        _ui.update { it.copy(messages = emptyList(), streaming = false) }
        viewModelScope.launch { store.saveChat(emptyList()) }
        toast("对话已清空")
    }

    /** 提示类 Toast 供界面直接调用。 */
    fun notify(text: String) = toast(text)
}

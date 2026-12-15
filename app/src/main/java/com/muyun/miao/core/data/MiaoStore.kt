package com.muyun.miao.core.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.muyun.miao.core.ai.CloudProvider
import com.muyun.miao.core.model.AiConfig
import com.muyun.miao.core.model.ChatMessage
import com.muyun.miao.core.model.Note
import com.muyun.miao.core.model.TodoItem
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/** DataStore 委托：单一偏好文件，键值均以 JSON 字符串保存（无数据库/无注解处理器）。 */
private val Context.miaoDataStore by preferencesDataStore(name = "miao_store")

data class StoredState(
    val notes: List<Note> = emptyList(),
    val todos: List<TodoItem> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val config: AiConfig = AiConfig(),
    val themeId: String = "mist",
    val memoryEnabled: Boolean = true,
)

/** 本地存储仓库（全新实现）：读取一次快照，按模块原子写入。 */
class MiaoStore(private val context: Context) {

    private object Keys {
        val NOTES = stringPreferencesKey("notes_json")
        val TODOS = stringPreferencesKey("todos_json")
        val CHAT = stringPreferencesKey("chat_json")
        val CONFIG = stringPreferencesKey("config_json")
        val THEME = stringPreferencesKey("theme_id")
        val MEMORY = stringPreferencesKey("memory_enabled")
    }

    suspend fun load(): StoredState {
        val prefs = context.miaoDataStore.data.first()
        return StoredState(
            notes = runCatching { decodeNotes(prefs[Keys.NOTES].orEmpty()) }.getOrDefault(emptyList()),
            todos = runCatching { decodeTodos(prefs[Keys.TODOS].orEmpty()) }.getOrDefault(emptyList()),
            messages = runCatching { decodeChat(prefs[Keys.CHAT].orEmpty()) }.getOrDefault(emptyList()),
            config = runCatching { decodeConfig(prefs[Keys.CONFIG].orEmpty()) }.getOrDefault(AiConfig()),
            themeId = prefs[Keys.THEME]?.takeIf { it.isNotBlank() } ?: "mist",
            memoryEnabled = prefs[Keys.MEMORY] != "0",
        )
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

    suspend fun saveChat(messages: List<ChatMessage>) {
        val arr = JSONArray()
        messages.forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("role", m.role)
                    .put("content", m.content)
                    .put("reasoning", m.reasoning)
                    .put("ts", m.ts)
                    .put("error", m.error),
            )
        }
        context.miaoDataStore.edit { it[Keys.CHAT] = arr.toString() }
    }

    suspend fun saveConfig(config: AiConfig) {
        val obj = JSONObject()
            .put("provider", config.provider.id)
            .put("baseUrl", config.baseUrl)
            .put("apiKey", config.apiKey)
            .put("model", config.model)
        context.miaoDataStore.edit { it[Keys.CONFIG] = obj.toString() }
    }

    suspend fun saveTheme(themeId: String) {
        context.miaoDataStore.edit { it[Keys.THEME] = themeId }
    }

    suspend fun saveMemory(enabled: Boolean) {
        context.miaoDataStore.edit { it[Keys.MEMORY] = if (enabled) "1" else "0" }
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

    private fun decodeChat(json: String): List<ChatMessage> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            ChatMessage(
                id = o.optLong("id"),
                role = o.optString("role", "user"),
                content = o.optString("content"),
                reasoning = o.optString("reasoning"),
                ts = o.optLong("ts", System.currentTimeMillis()),
                error = o.optBoolean("error", false),
            )
        }
    }

    private fun decodeConfig(json: String): AiConfig {
        if (json.isBlank()) return AiConfig()
        val o = JSONObject(json)
        return AiConfig(
            provider = CloudProvider.fromId(o.optString("provider")),
            baseUrl = o.optString("baseUrl", CloudProvider.OPENAI.defaultBaseUrl),
            apiKey = o.optString("apiKey"),
            model = o.optString("model", CloudProvider.OPENAI.defaultModel),
        )
    }
}

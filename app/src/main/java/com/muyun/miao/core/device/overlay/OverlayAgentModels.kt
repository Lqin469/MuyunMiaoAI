package com.muyun.miao.core.device.overlay

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// ============================================================
// 以下模型与管理器移植自 Aiqyll（GPL-3.0）：
//   - feature/agent/domain/tool/question/UserQuestionModels.kt
//   - feature/agent/domain/tool/question/AskUserQuestionManager.kt
//   - feature/agent/domain/tool/ToolPermissionManager.kt
//   - feature/agent/domain/permission/PermissionModels.kt（PermissionChoice）
//   - feature/agent/domain/tool/AgentTool.kt（PendingToolPermission）
// 沐云杪AI 暂无工具授权/提问编排层，保留这两个管理器与模型，让悬浮窗的
// 问题卡片 / 授权卡片保持 Aiqyll 原样可渲染（后续接入提问/授权工具即可直接复用）。
// 改动：去掉 Hilt 注解，由 MiaoServices 持有单例；PendingToolPermission 仅保留悬浮窗用到的字段。
// SPDX-License-Identifier: GPL-3.0-only
// Modified: 沐云杪AI 适配版本。
// ============================================================

/**
 * AI 调用 ask_user_question 工具后，挂起等待用户回答的请求对象。
 *
 * @param id 本次调用的唯一标识（对应 ToolCall.id），用于 resolve 时配对。
 * @param questions 本次要问用户的 1-4 个问题。
 */
data class PendingUserQuestion(
    val id: String,
    val questions: List<QuestionItem>
)

/**
 * 单个问题。
 *
 * @param question 完整问题文本，如「该用哪个库做 HTTP 请求？」
 * @param header 短标签（≤12 字符），展示为 Chip/Tag，如「库」「方案」。
 * @param options 2-4 个预设选项（UI 会自动追加一个「其他」选项）。
 * @param multiSelect 是否允许多选。false = 单选 RadioButton，true = 多选 Checkbox。
 */
data class QuestionItem(
    val question: String,
    val header: String,
    val options: List<QuestionOption>,
    val multiSelect: Boolean = false
)

/**
 * 单个选项。
 *
 * @param label 选项标签（简短 1-5 个词），如「OkHttp（推荐）」。
 * @param description 选项说明，解释选它的含义或利弊。
 */
data class QuestionOption(
    val label: String,
    val description: String
)

/**
 * 用户对一次 ask_user_question 的全部回答。
 *
 * @param answers 每个问题对应一个 [SingleAnswer]。若用户点了「补充」，此列表为空。
 */
data class UserQuestionAnswer(
    val answers: List<SingleAnswer>
)

/**
 * 对单个问题的回答。
 *
 * @param question 原问题文本（便于 AI 对应回答是针对哪个问题的）。
 * @param selected 用户选中的选项 label 列表（单选=1 个元素，多选可能多个）。
 * @param customText 若用户选了「其他」并输入了自定义文本，存于此字段；否则为 null。
 */
data class SingleAnswer(
    val question: String,
    val selected: List<String>,
    val customText: String? = null
)

/** 授权弹窗的用户选择。- [REJECT]：拒绝本次调用；- [ONCE]：仅放行本次；- [ALWAYS]：放行并记忆为规则。 */
enum class PermissionChoice { REJECT, ONCE, ALWAYS }

/** 悬浮窗授权卡片所需的待决授权请求（精简自 Aiqyll PendingToolPermission）。 */
data class PendingToolPermission(
    val id: String,
    val toolName: String,
    val title: String = "",
    val summary: String = "",
    val details: String = "",
    val argsPreview: String = "",
    val rememberablePatterns: List<String> = emptyList(),
    val rememberDisabledReason: String? = null,
    val sessionId: String = ""
)

/**
 * 管理 ask_user_question 工具的 park-and-resume 流程。
 *
 * 镜像 [ToolPermissionManager] 的设计：
 * 工具侧调用 [awaitAnswer] 挂起；UI 侧观察 [pendingQuestion] 渲染面板；
 * 用户选择后调用 [resolve] 唤醒工具侧。
 *
 * 同一时刻只允许一个待决问题（mutex 串行化），与权限弹窗互不干扰。
 */
class AskUserQuestionManager {

    private val requestMutex = Mutex()

    private val _pendingQuestion = MutableStateFlow<PendingUserQuestion?>(null)

    /** UI 观察此 StateFlow 来决定是否显示问题面板。 */
    val pendingQuestion: StateFlow<PendingUserQuestion?> = _pendingQuestion.asStateFlow()

    private var currentId: String? = null
    private var currentDecision: CompletableDeferred<UserQuestionAnswer>? = null

    /**
     * 工具侧调用：发起一个问题请求，挂起等待用户回答。
     * 同一时刻只允许一个请求（由 [requestMutex] 保证串行）。
     */
    suspend fun awaitAnswer(question: PendingUserQuestion): UserQuestionAnswer = requestMutex.withLock {
        val decision = CompletableDeferred<UserQuestionAnswer>()
        currentId = question.id
        currentDecision = decision
        _pendingQuestion.value = question

        try {
            decision.await()
        } finally {
            if (currentId == question.id) {
                currentId = null
                currentDecision = null
                _pendingQuestion.value = null
            }
        }
    }

    /**
     * UI 侧调用：用户完成选择后，将答案回传，唤醒挂起的 [awaitAnswer]。
     */
    @Synchronized
    fun resolve(id: String, answer: UserQuestionAnswer) {
        if (currentId != id) return
        _pendingQuestion.value = null
        currentDecision?.complete(answer)
    }
}

/**
 * 工具授权管理器：所有待决授权请求按插入顺序保存（key = 请求 id）。
 * 弹窗展示用：当前应展示的单个请求（取最早进入的），解决后自动切到下一个。
 */
class ToolPermissionManager {
    private val pending = LinkedHashMap<String, Entry>()
    private val lock = Any()

    /** 弹窗展示用：当前应展示的单个请求（取最早进入的），解决后自动切到下一个。 */
    private val _pendingRequest = MutableStateFlow<PendingToolPermission?>(null)
    val pendingRequest: StateFlow<PendingToolPermission?> = _pendingRequest.asStateFlow()

    /** 侧边栏用：当前正在等待授权的会话 id 集合。 */
    private val _awaitingSessionIds = MutableStateFlow<Set<String>>(emptySet())
    val awaitingSessionIds: StateFlow<Set<String>> = _awaitingSessionIds.asStateFlow()

    /** 挂起等待用户在弹窗中的选择（拒绝/本次/始终）。不同会话可并行挂起，互不阻塞。 */
    suspend fun awaitApproval(request: PendingToolPermission): PermissionChoice {
        val decision = CompletableDeferred<PermissionChoice>()
        synchronized(lock) {
            pending[request.id] = Entry(request, decision)
            publish()
        }
        try {
            return decision.await()
        } finally {
            synchronized(lock) {
                pending.remove(request.id)
                publish()
            }
        }
    }

    /** UI 回传用户选择，唤醒对应 id 的挂起请求。 */
    fun resolve(id: String, choice: PermissionChoice) {
        val entry = synchronized(lock) { pending[id] } ?: return
        entry.decision.complete(choice)
    }

    /** 取某会话当前的待决请求（stopAgent 停止单个会话时用，避免误取其它会话的弹窗）。 */
    fun pendingForSession(sessionId: String): PendingToolPermission? =
        synchronized(lock) { pending.values.firstOrNull { it.request.sessionId == sessionId }?.request }

    /** 在持锁区内调用：把内部表投影到两个对外 StateFlow。 */
    private fun publish() {
        _pendingRequest.value = pending.values.firstOrNull()?.request
        _awaitingSessionIds.value = pending.values.mapNotNull { it.request.sessionId.ifBlank { null } }.toSet()
    }

    private class Entry(
        val request: PendingToolPermission,
        val decision: CompletableDeferred<PermissionChoice>
    )
}

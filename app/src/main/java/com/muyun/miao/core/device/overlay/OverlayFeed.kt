package com.muyun.miao.core.device.overlay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 悬浮窗要表达的阶段。决定状态点颜色、气泡标题词、以及"该不该自动收起"。 */
enum class OverlayPhase { IDLE, THINKING, WORKING, WAITING_USER, DONE, FAILED, CANCELLED, DELIVERED }

/** 待办进度：done/total + 当前项标题。 */
data class OverlayProgress(val done: Int, val total: Int, val current: String?)

/**
 * 悬浮窗渲染所需的全部状态（纯数据，不含任何 Android 类型）。
 *
 * [question] / [permission] 不在 [OverlayFeed] 内部维护：它们来自
 * `AskUserQuestionManager` / `ToolPermissionManager` 两个单例，服务侧 combine 时填入，
 * 避免同一份"待决策"状态被存两份、出现不一致。
 */
data class OverlayUiState(
    val phase: OverlayPhase = OverlayPhase.IDLE,
    /**
     * 本次任务所属会话 id。
     *
     * 气泡里「打开会话」要用它精确跳到同一个会话：只回主软件会把用户丢在"上次停留的页面"，
     * 后台任务开着好几个时无法分辨是哪一条。为空表示任务还没有归属会话（未开始/已清空）。
     */
    val sessionId: String? = null,
    /** 当前任务：首条用户消息前 40 字。 */
    val title: String? = null,
    /** 思维链最新 240 字。 */
    val thinking: String? = null,
    /** 回复最新 240 字。 */
    val reply: String? = null,
    val progress: OverlayProgress? = null,
    val model: String? = null,
    val balance: String? = null,
    /** 本次任务累计的 token（多轮 LLM 调用累加）；任务开始时清零。 */
    val tokensIn: Int = 0,
    val tokensOut: Int = 0,
    val startedAtMs: Long? = null,
    val updatedAtMs: Long = 0L,
    val question: PendingUserQuestion? = null,
    val permission: PendingToolPermission? = null
)

/**
 * 任务状态的"上报总线"：Agent 侧只往里写，服务侧只读。
 *
 * 刻意不持 Context / ViewModel 引用：它会被前台服务与 ViewModel 同时持有，
 * 任何一端持另一端都会变成泄漏源。
 *
 * 文本一律尾部截断（[tail]）——思维链可能一次吐几千字，原样塞进 StateFlow 会让
 * 每秒重组的气泡反复测量超长文本，掉帧到手都拖不动。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 feature/overlay/domain/OverlayFeed.kt
 * Modified: 去掉 Hilt 注解，由 MiaoServices 持有单例；其余逻辑照搬。
 */
class OverlayFeed {

    companion object {
        const val MAX_TITLE_CHARS = 40
        const val MAX_THINKING_CHARS = 240
        const val MAX_REPLY_CHARS = 240

        /**
         * 只保留末尾 [max] 个字符，并在前面补省略号表示"上面还有"。
         *
         * 用尾部而不是头部：内心独白/回复最有信息量的是最新一句。
         */
        fun tail(text: String, max: Int): String {
            if (max <= 0) return ""
            val trimmed = text.trim()
            if (trimmed.length <= max) return trimmed
            return "…" + trimmed.takeLast(max)
        }

        /**
         * token 数量的紧凑显示：<1000 原样，否则 k/M 保留一位小数。
         *
         * 悬浮窗宽度固定，四位数字以上会把 meta 行撑到换行，所以必须压缩。
         */
        fun formatTokens(n: Int): String {
            if (n < 0) return "0"
            if (n < 1_000) return n.toString()
            if (n < 1_000_000) return String.format(java.util.Locale.US, "%.1fk", n / 1_000f)
            return String.format(java.util.Locale.US, "%.1fM", n / 1_000_000f)
        }

        /** 进度百分比（0..100）；total 非法时返回 0，避免除零。 */
        fun progressPercent(done: Int, total: Int): Int {
            if (total <= 0) return 0
            return ((done.coerceAtLeast(0) * 100) / total).coerceIn(0, 100)
        }
    }

    private val _state = MutableStateFlow(OverlayUiState())
    val state: StateFlow<OverlayUiState> = _state.asStateFlow()

    fun onTaskStarted(title: String?, model: String?, sessionId: String? = null) {
        val now = System.currentTimeMillis()
        _state.update {
            it.copy(
                phase = OverlayPhase.THINKING,
                sessionId = sessionId?.takeIf { id -> id.isNotBlank() },
                title = title?.let { t -> tail(t, MAX_TITLE_CHARS) },
                thinking = null,
                reply = null,
                progress = null,
                tokensIn = 0,
                tokensOut = 0,
                model = model?.takeIf { m -> m.isNotBlank() },
                startedAtMs = now,
                updatedAtMs = now,
                question = null,
                permission = null
            )
        }
    }

    fun onThinking(delta: String) {
        if (delta.isEmpty()) return
        _state.update {
            it.copy(
                thinking = tail((it.thinking.orEmpty().removePrefix("…")) + delta, MAX_THINKING_CHARS),
                updatedAtMs = System.currentTimeMillis()
            )
        }
    }

    fun onReply(delta: String) {
        if (delta.isEmpty()) return
        _state.update {
            it.copy(
                reply = tail((it.reply.orEmpty().removePrefix("…")) + delta, MAX_REPLY_CHARS),
                updatedAtMs = System.currentTimeMillis()
            )
        }
    }

    /**
     * v0.5.0（Bug B8）：以全量文本覆盖回复（用于流式内容「收缩」时回退悬浮窗文本——
     * 例如清洗掉被剥离的工具调用标签片段，避免悬浮窗残留随后被丢弃的文字）。
     */
    fun onReplySnapshot(full: String) {
        _state.update {
            it.copy(
                reply = tail(full.removePrefix("…"), MAX_REPLY_CHARS),
                updatedAtMs = System.currentTimeMillis()
            )
        }
    }

    fun onPhase(phase: OverlayPhase) {
        _state.update { it.copy(phase = phase, updatedAtMs = System.currentTimeMillis()) }
    }

    /**
     * 上报待办进度。
     *
     * 归一化：`total <= 0` 表示"没有待办"，把 [OverlayUiState.progress] 置回 null。
     * 调用方在待办被清空时也会调一次 `onProgress(0, 0, null)`；若无条件写入，
     * 气泡就会画一条 0% 的空进度条加「0/0」。调用方语义不变。
     */
    fun onProgress(done: Int, total: Int, current: String?) {
        val safeTotal = total.coerceAtLeast(0)
        _state.update {
            it.copy(
                progress = if (safeTotal > 0) {
                    OverlayProgress(
                        done = done.coerceAtLeast(0),
                        total = safeTotal,
                        current = current?.let { c -> tail(c, MAX_TITLE_CHARS) }
                    )
                } else {
                    null
                },
                updatedAtMs = System.currentTimeMillis()
            )
        }
    }

    fun onModel(model: String?) {
        _state.update { it.copy(model = model?.takeIf { m -> m.isNotBlank() }) }
    }

    /** 累加本次任务的 token 消耗（每轮 LLM 调用结束后调一次）。 */
    fun onTokens(inputTokens: Int, outputTokens: Int) {
        _state.update {
            it.copy(
                tokensIn = it.tokensIn + inputTokens.coerceAtLeast(0),
                tokensOut = it.tokensOut + outputTokens.coerceAtLeast(0)
            )
        }
    }

    fun onBalance(text: String?) {
        _state.update { it.copy(balance = text?.takeIf { t -> t.isNotBlank() }) }
    }

    fun onTaskFinished(success: Boolean) {
        val now = System.currentTimeMillis()
        _state.update {
            it.copy(
                phase = if (success) OverlayPhase.DONE else OverlayPhase.FAILED,
                updatedAtMs = now
            )
        }
    }

    /**
     * 用户主动停止（或协程被取消）：与"出错"必须分开。
     *
     * 取消也走 [onTaskFinished] 的失败分支，气泡上会写「出错了」——用户明明是自己按的停止，
     * 却被告知出错了，属于误报。这里单独一个终态，文案是「已停止」、状态点用中性灰。
     */
    fun onTaskCancelled() {
        _state.update { it.copy(phase = OverlayPhase.CANCELLED, updatedAtMs = System.currentTimeMillis()) }
    }

    /**
     * v0.1.45：本轮交付了文件/跑过工具，但模型没有明确声明任务完成。
     *
     * 交付代码文件不等于任务完成——不能标成「已完成」，也不能报「出错了」；
     * 用中性终态「已交付文件」，由用户决定是否继续。
     */
    fun onTaskDelivered() {
        _state.update { it.copy(phase = OverlayPhase.DELIVERED, updatedAtMs = System.currentTimeMillis()) }
    }

    fun clear() {
        _state.value = OverlayUiState()
    }
}

/**
 * 收起/隐藏的判定规则，单独抽成纯函数便于单测（服务里的 timing 逻辑没法在 JVM 上验）。
 *
 * 两条规则分开：
 * - [shouldCollapse]：展开态 → 形象（还在屏幕上，只是变小）；
 * - [shouldHideBody]：形象也收掉 → 窗口暂时移除（服务保留，下次任务自动回来）。
 */
object OverlayPolicy {

    /** 流式文本上报的合流窗口：太密→每 token 一次重组；太疏→尾字明显延迟。 */
    const val DELTA_FLUSH_INTERVAL_MS = 120L

    /**
     * 是否该把累积的 delta 推给悬浮窗。
     *
     * 用"距上次推送是否超过窗口"判断，而不是起定时器：流式输出本身就是连续事件，
     * 事件到达时刻天然充当时钟；真正的"最后一段不丢"由 phase 切换/任务结束时的强制 flush 保证。
     */
    fun shouldFlushDelta(nowMs: Long, lastFlushMs: Long, intervalMs: Long = DELTA_FLUSH_INTERVAL_MS): Boolean {
        if (intervalMs <= 0) return true
        return nowMs - lastFlushMs >= intervalMs
    }


    /** 任务结束/空闲后自动收起的等待时长（默认 30s），与设置里的收起时机区分开。 */
    const val HIDE_BODY_DELAY_MS = 30_000L

    /**
     * 是否该把展开态收成形象。
     *
     * 运行中（思考/执行）与等待用户决策时不收：前者正在展示进度，后者用户必须看得到选项，
     * 收起来等于把"需要你拍板"藏了。`idleSeconds <= 0` 表示用户选了"不收起"。
     *
     * [updatedAtMs] 为 0 表示"从来没有过真实事件"（服务刚启动、任务还没开始）。用户在展开态
     * 退出、服务重启后，服务会先把 latestDisplay.collapsed 对齐成持久化的 false，
     * 此时 `now - 0` 恒 >= idleHideSeconds → 第一秒就把刚恢复的展开气泡收掉，
     * 表现为"刚打开就自己收起"。所以时间戳非正时一律不判"安静够久"。
     */
    fun shouldCollapse(
        nowMs: Long,
        updatedAtMs: Long,
        phase: OverlayPhase,
        idleHideSeconds: Int
    ): Boolean {
        if (updatedAtMs <= 0L) return false
        if (idleHideSeconds <= 0) return false
        if (phase == OverlayPhase.WAITING_USER) return false
        if (phase == OverlayPhase.THINKING || phase == OverlayPhase.WORKING) return false
        return nowMs - updatedAtMs >= idleHideSeconds * 1000L
    }

    /**
     * 是否该把窗口主体也隐藏（服务保留）。
     *
     * 前提是已经收起：只有"任务结束 + 已缩成形象 + 又静了 30s"才隐藏，
     * 否则用户刚做完任务、画面还没看就被收走会莫名其妙。
     *
     * [updatedAtMs] 为 0 表示"从来没有过真实事件"（服务刚起来、任务还没开始）。
     * 这种状态下 `now - 0` 一定大于阈值，会把窗口在启动第一秒就摘掉，随后又被
     * "补上窗口"分支挂回来 → 每秒 attach/detach 一次，表现成球一闪一闪。
     * 所以时间戳非正时一律不判"安静够久"。
     */
    fun shouldHideBody(
        nowMs: Long,
        updatedAtMs: Long,
        phase: OverlayPhase,
        collapsed: Boolean,
        hideDelayMs: Long = HIDE_BODY_DELAY_MS
    ): Boolean {
        if (updatedAtMs <= 0L) return false
        if (!collapsed) return false
        if (phase == OverlayPhase.THINKING || phase == OverlayPhase.WORKING ||
            phase == OverlayPhase.WAITING_USER
        ) {
            return false
        }
        return nowMs - updatedAtMs >= hideDelayMs
    }
}

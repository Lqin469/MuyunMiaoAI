package com.muyun.miao.core.ai

import com.muyun.miao.core.model.ChatMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * 本地端侧引擎契约（本期预留，不引入原沐云杪AI 的 MNN 代码/二进制）。
 * 后续独立接入本地推理时，实现该接口即可在设置页切换引擎模式。
 */
interface LocalChatEngine {
    val isReady: Boolean
    fun stream(prompt: String, history: List<ChatMessage>, system: String): Flow<ChatChunk>
}

object PendingLocalEngine : LocalChatEngine {
    override val isReady: Boolean = false
    override fun stream(prompt: String, history: List<ChatMessage>, system: String): Flow<ChatChunk> =
        flowOf(ChatChunk.Failure("本地引擎尚未接入：当前版本请使用云端 API，MNN 本地推理将在后续版本独立接入。"))
}

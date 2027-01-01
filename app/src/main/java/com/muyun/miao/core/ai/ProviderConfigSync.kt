package com.muyun.miao.core.ai

import com.muyun.miao.core.model.AiProvider
import com.muyun.miao.core.model.Conversation

/**
 * v0.4.7：供应商配置保存/切换后的会话级同步（纯逻辑可单测）。
 *
 * 解决问题：重新配置 API（改模型/换供应商）后，会话上残留的旧模型覆盖（conversation.model）
 * 会被 `MiaoUiState.config` 优先采用，导致请求继续使用旧模型名而一直失败；
 * 清理过期覆盖后立即回退到供应商当前模型，配置保存即生效、无需重启。
 */
object ProviderConfigSync {

    /** 该供应商可用的模型集合（当前模型 + 模型列表 + 模型配置）。 */
    fun knownModels(provider: AiProvider): Set<String> = buildSet {
        if (provider.model.isNotBlank()) add(provider.model.trim())
        provider.models.forEach { if (it.isNotBlank()) add(it.trim()) }
        provider.modelConfigs.forEach { if (it.id.isNotBlank()) add(it.id.trim()) }
    }

    /**
     * 清理会话级过期模型覆盖：
     * - 会话归属该供应商（providerId == provider.id）或跟随全局（providerId == 0）且覆盖的模型已不在供应商模型集内 → 清空覆盖；
     * - 清空后 config 自动使用供应商当前模型，立即生效。
     */
    fun pruneStaleOverrides(conversations: List<Conversation>, provider: AiProvider): List<Conversation> {
        if (!provider.isConfigured) return conversations
        val known = knownModels(provider)
        var changed = false
        val out = conversations.map { c ->
            val owns = c.providerId == provider.id || c.providerId == 0L
            val model = c.model.trim()
            if (owns && model.isNotBlank() && model !in known) {
                changed = true
                c.copy(model = "", providerId = if (c.providerId == provider.id) 0L else c.providerId)
            } else {
                c
            }
        }
        return if (changed) out else conversations
    }

    /**
     * 保存后应生效的 activeProviderId：被保存项已配置且（要求激活 / 当前无可用项 / 当前激活项未配置 / 正在编辑当前激活项）→ 指向被保存项。
     * 返回 0L 表示仍需由调用方回退到首个已配置项。
     */
    fun resolveActiveAfterSave(
        providers: List<AiProvider>,
        saved: AiProvider,
        currentActiveId: Long,
        activate: Boolean,
    ): Long {
        val currentActive = providers.firstOrNull { it.id == currentActiveId }
        return when {
            saved.isConfigured && (
                activate ||
                    currentActiveId == 0L ||
                    currentActive == null ||
                    !currentActive.isConfigured ||
                    currentActive.id == saved.id
                ) -> saved.id
            providers.any { it.id == currentActiveId && it.isConfigured } -> currentActiveId
            else -> providers.firstOrNull { it.isConfigured }?.id ?: 0L
        }
    }
}

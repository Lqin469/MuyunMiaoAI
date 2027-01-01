package com.muyun.miao.core.ai

import com.muyun.miao.core.model.AiProvider
import com.muyun.miao.core.model.Conversation
import com.muyun.miao.core.model.CloudProvider
import org.junit.Assert.assertEquals
import org.junit.Test

/** v0.4.7：配置保存即生效——清理会话级过期模型覆盖 + 生效供应商选择。 */
class ProviderConfigSyncTest {

    private fun provider(id: Long, model: String, models: List<String> = listOf(model), key: String = "k") = AiProvider(
        id = id, name = "p$id", protocol = CloudProvider.OPENAI, baseUrl = "https://api.example.com/v1",
        apiKey = key, model = model, models = models, enabled = true,
    )

    @Test
    fun prune_clears_session_model_override_not_in_new_provider_models() {
        val saved = provider(1L, "glm-4", listOf("glm-4"))
        val convs = listOf(
            Conversation(id = 10L, model = "deepseek-chat", providerId = 0L, messages = emptyList()),
            Conversation(id = 11L, model = "glm-4", providerId = 0L, messages = emptyList()),
            Conversation(id = 12L, model = "other-model", providerId = 99L, messages = emptyList()),
        )
        val out = ProviderConfigSync.pruneStaleOverrides(convs, saved)
        assertEquals("", out[0].model)
        assertEquals("glm-4", out[1].model)
        // 明确绑定到其他供应商的会话不受影响
        assertEquals("other-model", out[2].model)
        assertEquals(99L, out[2].providerId)
    }

    @Test
    fun prune_is_noop_when_provider_not_configured() {
        val saved = provider(1L, "glm-4", key = "")
        val convs = listOf(Conversation(id = 10L, model = "old-model", messages = emptyList()))
        assertEquals(convs, ProviderConfigSync.pruneStaleOverrides(convs, saved))
    }

    @Test
    fun active_resolves_to_saved_when_editing_current_active_or_no_current() {
        val p1 = provider(1L, "a")
        val p2 = provider(2L, "b")
        val p1Unconfigured = provider(1L, "a", key = "")
        // 当前激活项未配置 → 回退到已配置项
        assertEquals(2L, ProviderConfigSync.resolveActiveAfterSave(listOf(p1Unconfigured, p2), p2, 1L, activate = false))
        // 正在编辑当前激活项 → 仍为自身
        assertEquals(1L, ProviderConfigSync.resolveActiveAfterSave(listOf(p1, p2), p1, 1L, activate = false))
        // 无激活 → 指向保存项
        assertEquals(1L, ProviderConfigSync.resolveActiveAfterSave(listOf(p1), p1, 0L, activate = false))
        // activate=true → 立即切换
        assertEquals(2L, ProviderConfigSync.resolveActiveAfterSave(listOf(p1, p2), p2, 1L, activate = true))
    }
}

package com.muyun.miao.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.1.93：模型路由（简单任务→轻量模型，复杂任务→云端大模型，可手动关闭）。 */
class ModelRouterTest {
    @Test
    fun simpleTasksRouteToLightModelWhenEnabled() {
        assertTrue(ModelRouter.shouldRouteSimple("帮我翻译这句话：hello", false))
        assertTrue(ModelRouter.shouldRouteSimple("请总结一下这段内容", false))
        assertTrue(ModelRouter.shouldRouteSimple("日志分诊", false))
        assertEquals("small-3b", ModelRouter.resolveModel("big-model", "small-3b", true, "把这段文字分类", false))
    }

    @Test
    fun complexOrDevTasksStayOnCurrentModel() {
        assertFalse(ModelRouter.shouldRouteSimple("帮我开发一个记事本APP并编译APK", false))
        assertFalse(ModelRouter.shouldRouteSimple("分析这个报错并修复代码", false))
        assertFalse(ModelRouter.shouldRouteSimple("翻译一下", hasDevContext = true))
        assertEquals("big-model", ModelRouter.resolveModel("big-model", "small-3b", true, "帮我重构这个项目", true))
    }

    @Test
    fun toggleOffOrBlankModelKeepsCurrent() {
        assertEquals("big-model", ModelRouter.resolveModel("big-model", "small-3b", false, "翻译一下", false))
        assertEquals("big-model", ModelRouter.resolveModel("big-model", "", true, "翻译一下", false))
    }

    @Test
    fun decisionLabelShowsWhichModelWasUsed() {
        assertEquals("会话模型 · deepseek-chat", ModelRouter.decisionLabel("deepseek-chat", "deepseek-chat"))
        assertEquals("轻量模型 · deepseek-flash", ModelRouter.decisionLabel("deepseek-flash", "deepseek-chat"))
        assertEquals("已回退会话模型 · deepseek-chat", ModelRouter.decisionLabel("deepseek-chat", "deepseek-chat", fallback = true))
    }
}

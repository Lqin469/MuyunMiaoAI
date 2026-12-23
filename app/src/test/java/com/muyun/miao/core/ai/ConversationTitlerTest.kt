package com.muyun.miao.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.1.90：会话标题 / 项目名自动生成规则回归。 */
class ConversationTitlerTest {

    @Test
    fun compressesDevRequestIntoKeywordTitle() {
        assertEquals("搜索桌面应用APP开发", ConversationTitler.generate("开发可以搜索桌面上应用的APP"))
        assertEquals("搜索桌面应用APP开发", ConversationTitler.generate("帮我开发一个可以搜索桌面上应用的APP"))
        assertEquals("搜索桌面应用APP开发", ConversationTitler.generate("做一个能搜索桌面上应用的APP"))
        assertEquals("搜索桌面应用APP开发", ConversationTitler.generate("开发可以搜索桌面上应用的APP，最好带深色模式"))
    }

    @Test
    fun keepsTechWordAndActionSuffix() {
        assertEquals("Python 计算器开发", ConversationTitler.generate("帮我用 Python 写一个计算器"))
        assertEquals("待办事项APP开发", ConversationTitler.generate("开发一个待办事项App"))
        assertEquals("APK安装失败修复", ConversationTitler.generate("修复apk安装失败"))
        assertEquals("登录页修改", ConversationTitler.generate("修改登录页"))
    }

    @Test
    fun trivialMessagesDoNotProduceTitle() {
        assertEquals("", ConversationTitler.generate("你好"))
        assertEquals("", ConversationTitler.generate("在吗？"))
        assertEquals("", ConversationTitler.generate("继续"))
        assertEquals("", ConversationTitler.generate("  "))
        assertTrue(ConversationTitler.isTrivial("谢谢"))
        assertFalse(ConversationTitler.isTrivial("开发可以搜索桌面上应用的APP"))
    }

    @Test
    fun stripsQuotedContextBeforeSummarizing() {
        val raw = "开发可以搜索桌面上应用的APP\n\n[引用文件：代码/demo/README.md]"
        assertEquals("搜索桌面应用APP开发", ConversationTitler.generate(raw))
    }

    @Test
    fun placeholderConversationTakesLatestSubstantiveRequest() {
        val title = ConversationTitler.updatedTitle(
            "新对话",
            listOf("你好", "开发可以搜索桌面上应用的APP", "继续"),
        )
        assertEquals("搜索桌面应用APP开发", title)
        assertEquals("搜索桌面应用APP开发", ConversationTitler.updatedTitle("", listOf("开发可以搜索桌面上应用的APP")))
    }

    @Test
    fun genericTitleIsRefinedWithNewDetails() {
        val refined = ConversationTitler.updatedTitle(
            "APP开发",
            listOf("帮我开发一个APP", "可以搜索桌面上应用"),
        )
        assertEquals("搜索桌面应用APP开发", refined)
    }

    @Test
    fun shortFollowUpKeepsExistingTitle() {
        assertNull(
            ConversationTitler.updatedTitle(
                "搜索桌面应用APP开发",
                listOf("开发可以搜索桌面上应用的APP", "修复apk安装失败"),
            ),
        )
        assertNull(
            ConversationTitler.updatedTitle(
                "搜索桌面应用APP开发",
                listOf("开发可以搜索桌面上应用的APP", "继续"),
            ),
        )
    }

    @Test
    fun longUnrelatedNewRequestUpdatesTitle() {
        val updated = ConversationTitler.updatedTitle(
            "搜索桌面应用APP开发",
            listOf("开发可以搜索桌面上应用的APP", "帮我写一个能够记录每天饮食热量并生成周报的工具"),
        )
        assertEquals("记录每天饮食热量并生成周报工具开发", updated)
        assertTrue(updated!!.contains("饮食"))
    }

    @Test
    fun titleLengthIsBoundedKeepingActionSuffix() {
        val long = "开发一个可以在手机桌面上快速搜索应用并且支持分类筛选和快捷启动的APP"
        val title = ConversationTitler.generate(long)
        assertTrue(title.length <= ConversationTitler.MAX_TITLE_LENGTH)
        assertTrue(title.endsWith("开发"))
    }

    @Test
    fun manualTitleIsNotOverwrittenByCallerFlagContract() {
        assertFalse(ConversationTitler.isPlaceholder("我的自定义标题"))
        assertTrue(ConversationTitler.isPlaceholder("新对话"))
        assertTrue(ConversationTitler.isPlaceholder(""))
    }
}

/** v0.1.90 追加：已绑定项目的会话只细化泛化标题，不被后续长指令替换为新话题标题。 */
class ConversationTitlerProjectGuardTest {
    @Test
    fun projectConversationKeepsTitleOnNewTopicButStillRefinesGeneric() {
        val history = listOf("开发可以搜索桌面上应用的APP", "帮我写一个能够记录每天饮食热量并生成周报的工具")
        // 默认允许新话题切换（普通聊天）
        assertEquals(
            "记录每天饮食热量并生成周报工具开发",
            ConversationTitler.updatedTitle("搜索桌面应用APP开发", history),
        )
        // 已绑定项目：不允许新话题替换，保持原产品标题
        org.junit.Assert.assertNull(
            ConversationTitler.updatedTitle("搜索桌面应用APP开发", history, allowTopicSwitch = false),
        )
        // 泛化标题仍可被细化
        assertEquals(
            "搜索桌面应用APP开发",
            ConversationTitler.updatedTitle("APP开发", listOf("帮我开发一个APP", "可以搜索桌面上应用"), allowTopicSwitch = false),
        )
    }
}

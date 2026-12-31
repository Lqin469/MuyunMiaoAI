package com.muyun.miao.core.ai

import com.muyun.miao.core.util.ReplyTextSanitizer

import org.junit.Assert.assertEquals
import org.junit.Test

/** v0.1.91：去掉回复开头「朋友」称呼前缀与旧默认称呼清洗。 */
class ReplyTextSanitizerTest {
    @Test
    fun stripsLeadingFriendGreetingVariants() {
        assertEquals("你好，我是沐云杪AI。", ReplyTextSanitizer.stripLeadingFriendPrefix("朋友你好，我是沐云杪AI。"))
        assertEquals("你好，我是沐云杪AI。", ReplyTextSanitizer.stripLeadingFriendPrefix("朋友，你好，我是沐云杪AI。"))
        assertEquals("你好", ReplyTextSanitizer.stripLeadingFriendPrefix("朋友：你好"))
        assertEquals("你好", ReplyTextSanitizer.stripLeadingFriendPrefix("朋友 你好"))
        assertEquals("我是沐云杪AI", ReplyTextSanitizer.stripLeadingFriendPrefix("  朋友我是沐云杪AI"))
        assertEquals("想了解什么？", ReplyTextSanitizer.stripLeadingFriendPrefix("朋友，想了解什么？"))
    }

    @Test
    fun keepsNormalWordsThatStartWithFriendCharacters() {
        assertEquals("朋友圈很好用", ReplyTextSanitizer.stripLeadingFriendPrefix("朋友圈很好用"))
        assertEquals("朋友的坚果", ReplyTextSanitizer.stripLeadingFriendPrefix("朋友的坚果"))
        assertEquals("你好", ReplyTextSanitizer.stripLeadingFriendPrefix("你好"))
    }

    @Test
    fun streamingHidesIncompletePrefix() {
        assertEquals("", ReplyTextSanitizer.stripLeadingFriendPrefix("朋", streaming = true))
        assertEquals("", ReplyTextSanitizer.stripLeadingFriendPrefix("朋友", streaming = true))
        assertEquals("朋友", ReplyTextSanitizer.stripLeadingFriendPrefix("朋友", streaming = false))
        assertEquals("你好", ReplyTextSanitizer.stripLeadingFriendPrefix("朋友你好", streaming = true))
    }

    @Test
    fun sanitizeNicknameClearsLegacyDefaultOnly() {
        assertEquals("", ReplyTextSanitizer.sanitizeNickname("朋友"))
        assertEquals("", ReplyTextSanitizer.sanitizeNickname("  朋友  "))
        assertEquals("小林", ReplyTextSanitizer.sanitizeNickname(" 小林 "))
        assertEquals("朋友的朋友", ReplyTextSanitizer.sanitizeNickname("朋友的朋友"))
    }

    @Test
    fun sanitizeAssistantReplyFallsBackWhenOnlyPrefix() {
        assertEquals("朋友", ReplyTextSanitizer.sanitizeAssistantReply("朋友"))
        assertEquals("你好，我能帮你做什么？", ReplyTextSanitizer.sanitizeAssistantReply("朋友你好，我能帮你做什么？"))
    }
}

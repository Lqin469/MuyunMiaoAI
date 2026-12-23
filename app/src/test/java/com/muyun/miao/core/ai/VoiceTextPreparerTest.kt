package com.muyun.miao.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.1.91：语音播报文本预处理（跳过代码块、去 Markdown 标记与链接）。 */
class VoiceTextPreparerTest {
    @Test
    fun removesCodeBlocksAndKeepsProse() {
        val text = VoiceTextPreparer.prepare("先看结论：\n```kotlin\nfun main() {}\n```\n然后执行即可。")
        assertFalse(text.contains("fun main"))
        assertTrue(text.contains("先看结论"))
        assertTrue(text.contains("然后执行即可"))
    }

    @Test
    fun convertsLinksAndRemovesMarkdownMarkers() {
        val text = VoiceTextPreparer.prepare("## 标题\n- 参考 [官方文档](https://example.com/doc)\n- 访问 https://example.com/a 查看")
        assertEquals("标题 参考 官方文档 访问 链接 查看", text)
    }

    @Test
    fun trimsAndReturnsEmptyForBlankOrCodeOnly() {
        assertEquals("", VoiceTextPreparer.prepare("   "))
        val codeOnly = VoiceTextPreparer.prepare("```\ncode only\n```")
        assertTrue(codeOnly.contains("代码块已省略"))
        assertFalse(codeOnly.contains("code only"))
        assertEquals("你好", VoiceTextPreparer.prepare("**你好**。"))
    }

    @Test
    fun truncatesLongText() {
        val long = "这是一个很长的回复。".repeat(400)
        val out = VoiceTextPreparer.prepare(long)
        assertTrue(out.length <= VoiceTextPreparer.MAX_SPEECH_CHARS + 20)
        assertTrue(out.endsWith("内容较长，已截断。"))
    }
}

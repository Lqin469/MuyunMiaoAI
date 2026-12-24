package com.muyun.miao.core.device

import org.junit.Assert.assertEquals
import org.junit.Test

/** v0.1.95：本地语音识别纯逻辑（Vosk 中文输出规范化）。 */
class SpeechUtilsTest {
    @Test
    fun removesSpacesBetweenChineseChars() {
        assertEquals("今天天气怎么样", SpeechUtils.normalizeVoskText("今天 天气 怎么样"))
    }

    @Test
    fun keepsSpacesBetweenEnglishWords() {
        assertEquals("打开 app 设置", SpeechUtils.normalizeVoskText("打开 app 设置"))
        assertEquals("hello world", SpeechUtils.normalizeVoskText("hello   world"))
    }

    @Test
    fun removesSpacesAroundPunctuation() {
        assertEquals("你好，世界。", SpeechUtils.normalizeVoskText("你好 ， 世界 。"))
    }

    @Test
    fun blankInputStaysEmpty() {
        assertEquals("", SpeechUtils.normalizeVoskText("   "))
        assertEquals("", SpeechUtils.normalizeVoskText(""))
    }
}

package com.muyun.miao.core.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** v0.1.94：内置语音识别纯逻辑（端点拼接 / 模型默认值 / WAV 头）。 */
class SpeechUtilsTest {
    @Test
    fun endpointNormalizesBaseUrlVariants() {
        assertEquals("https://api.siliconflow.cn/v1/audio/transcriptions", SpeechUtils.asrEndpoint("https://api.siliconflow.cn/v1"))
        assertEquals("https://api.siliconflow.cn/v1/audio/transcriptions", SpeechUtils.asrEndpoint("https://api.siliconflow.cn"))
        assertEquals("https://api.openai.com/v1/audio/transcriptions", SpeechUtils.asrEndpoint("https://api.openai.com/v1/audio/transcriptions"))
        assertEquals("", SpeechUtils.asrEndpoint("  "))
    }

    @Test
    fun defaultModelFollowsProviderHost() {
        assertEquals("FunAudioLLM/SenseVoiceSmall", SpeechUtils.defaultAsrModel("https://api.siliconflow.cn/v1"))
        assertEquals("whisper-large-v3-turbo", SpeechUtils.defaultAsrModel("https://api.groq.com/openai/v1"))
        assertEquals("whisper-1", SpeechUtils.defaultAsrModel("https://api.openai.com/v1"))
    }

    @Test
    fun deepSeekIsNotAsrCapable() {
        assertFalse(SpeechUtils.asrCapable("https://api.deepseek.com/v1"))
        assertFalse(SpeechUtils.asrCapable(""))
        assertTrue(SpeechUtils.asrCapable("https://api.siliconflow.cn/v1"))
    }

    @Test
    fun wavHeaderHasExpectedFields() {
        val pcm = ByteArray(320) { 1 }
        val wav = SpeechUtils.wrapWav(pcm, 16000, 1, 16)
        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
        val buf = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(36 + pcm.size, buf.getInt(4))
        assertEquals(1, buf.getShort(20).toInt())
        assertEquals(1, buf.getShort(22).toInt())
        assertEquals(16000, buf.getInt(24))
        assertEquals(32000, buf.getInt(28))
        assertEquals(2, buf.getShort(32).toInt())
        assertEquals(16, buf.getShort(34).toInt())
        assertEquals(pcm.size, buf.getInt(40))
    }
}

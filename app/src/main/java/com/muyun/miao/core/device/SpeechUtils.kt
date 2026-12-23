package com.muyun.miao.core.device

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** v0.1.94：语音识别的纯逻辑工具（可单测，不依赖 Android 运行时）。 */
object SpeechUtils {
    /** 当前配置是否可能支持内置转写（DeepSeek 等纯文本接口不支持 /audio/transcriptions）。 */
    fun asrCapable(baseUrl: String): Boolean {
        val b = baseUrl.trim().lowercase()
        if (b.isBlank() || !(b.startsWith("http://") || b.startsWith("https://"))) return false
        if (b.contains("deepseek")) return false
        return true
    }

    fun defaultAsrModel(baseUrl: String): String {
        val b = baseUrl.lowercase()
        return when {
            b.contains("siliconflow") -> "FunAudioLLM/SenseVoiceSmall"
            b.contains("groq") -> "whisper-large-v3-turbo"
            else -> "whisper-1"
        }
    }

    /** 兼容不同 baseUrl 写法，拼出 `/audio/transcriptions` 端点。 */
    fun asrEndpoint(baseUrl: String): String {
        val b = baseUrl.trim().trimEnd('/')
        return when {
            b.isBlank() -> ""
            b.endsWith("/audio/transcriptions") -> b
            b.endsWith("/v1") -> "$b/audio/transcriptions"
            else -> "$b/v1/audio/transcriptions"
        }
    }

    /** PCM16 LE → WAV 文件字节（含 44 字节标准头）。 */
    fun wrapWav(pcm: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataLen = pcm.size
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataLen)
        }.array()
        return header + pcm
    }
}

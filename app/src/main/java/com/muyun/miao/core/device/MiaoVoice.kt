package com.muyun.miao.core.device

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.muyun.miao.core.ai.VoiceTextPreparer
import java.util.Locale

/**
 * v0.1.91：系统 TTS 语音播报（补齐「语音播报」未完成功能）。
 * - 使用 Android 原生 TextToSpeech，无额外依赖；优先简体中文，缺少中文语音时回退系统语言；
 * - 任何失败都通过回调返回可读原因，不抛异常、不崩溃；
 * - 重复点击会停止上一段并播报新内容。
 */
object MiaoVoice {
    private var tts: TextToSpeech? = null
    private var initializing = false
    private var ready = false
    @Volatile
    private var syncInitFailed = false
    private var pending: Pending? = null

    @Volatile
    private var activeError: ((String) -> Unit)? = null

    private data class Pending(val text: String, val onError: (String) -> Unit)

    /** 播报一段回复文本；[raw] 会自动经 [VoiceTextPreparer.prepare] 清洗为可读纯文本。 */
    fun speak(context: Context, raw: String, onError: (String) -> Unit = {}) {
        val text = VoiceTextPreparer.prepare(raw)
        if (text.isBlank()) {
            onError("没有可播报的正文")
            return
        }
        val app = context.applicationContext
        val current = tts
        if (current != null && ready) {
            activeError = onError
            runCatching {
                current.stop()
                current.setLanguage(Locale.SIMPLIFIED_CHINESE)
                current.speak(text, TextToSpeech.QUEUE_FLUSH, null, "miao-${System.currentTimeMillis()}")
            }.onFailure {
                activeError = null
                onError("语音播报失败：${it.message ?: "未知错误"}")
            }
            return
        }
        pending = Pending(text, onError)
        if (initializing) return
        initializing = true
        syncInitFailed = false
        val createResult = runCatching {
            TextToSpeech(app) { status ->
                initializing = false
                if (status != TextToSpeech.SUCCESS) {
                    syncInitFailed = true
                    runCatching { tts?.shutdown() }
                    tts = null
                    ready = false
                    val p = pending
                    pending = null
                    p?.onError?.invoke("当前设备没有可用的语音播报引擎")
                    return@TextToSpeech
                }
                val engine = tts
                if (engine == null) {
                    syncInitFailed = true
                    val p = pending
                    pending = null
                    p?.onError?.invoke("语音播报初始化失败")
                    return@TextToSpeech
                }
                val zh = engine.setLanguage(Locale.SIMPLIFIED_CHINESE)
                if (zh == TextToSpeech.LANG_MISSING_DATA || zh == TextToSpeech.LANG_NOT_SUPPORTED) {
                    val fallback = engine.setLanguage(Locale.getDefault())
                    if (fallback == TextToSpeech.LANG_MISSING_DATA || fallback == TextToSpeech.LANG_NOT_SUPPORTED) {
                        ready = false
                        val p = pending
                        pending = null
                        p?.onError?.invoke("当前语音引擎缺少可用语音数据，请在系统设置中安装语音包")
                        return@TextToSpeech
                    }
                }
                engine.setSpeechRate(1.05f)
                // 合成失败（如缺少中文语音包）时通过回调提示，而不是静默无反应
                runCatching {
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) {
                            activeError = null
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            reportError("语音播报失败：当前语音引擎无法合成语音，请在系统设置中安装中文语音包")
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            reportError("语音播报失败（错误码 $errorCode）：请检查系统语音引擎与中文语音包")
                        }
                    })
                }
                ready = true
                val p = pending
                pending = null
                if (p != null) {
                    activeError = p.onError
                    runCatching {
                        engine.speak(p.text, TextToSpeech.QUEUE_FLUSH, null, "miao-${System.currentTimeMillis()}")
                    }.onFailure {
                        activeError = null
                        p.onError("语音播报失败：${it.message ?: "未知错误"}")
                    }
                }
            }
        }
        if (createResult.isSuccess) {
            val created = createResult.getOrNull()
            tts = created
            if (created == null) {
                initializing = false
                val p = pending
                pending = null
                p?.onError?.invoke("当前设备没有可用的语音播报引擎")
            } else if (syncInitFailed && !ready) {
                // 部分设备在构造 TextToSpeech 时同步回调失败：立即释放，避免持有坏引擎反复重试
                runCatching { created.shutdown() }
                if (tts === created) tts = null
                initializing = false
                syncInitFailed = false
            }
        } else {
            initializing = false
            pending = null
            onError("语音播报不可用：${createResult.exceptionOrNull()?.message ?: "未知错误"}")
        }
    }

    private fun reportError(message: String) {
        val cb = activeError ?: return
        activeError = null
        runCatching { Handler(Looper.getMainLooper()).post { cb(message) } }
    }

    /** 停止当前播报。 */
    fun stop() {
        runCatching { tts?.stop() }
    }
}

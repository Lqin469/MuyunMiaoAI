package com.muyun.miao.core.device

import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.muyun.miao.core.ai.VoiceTextPreparer
import com.muyun.miao.core.model.PersonaConfig
import java.io.File
import java.util.Locale

/**
 * v0.1.91：系统 TTS 语音播报（补齐「语音播报」未完成功能）。
 * v0.1.92：「个性」支持选择系统 TTS 声音、导入自定义播报音频（导入后优先播放该音频）。
 * - 使用 Android 原生 TextToSpeech，无额外依赖；优先简体中文，缺少中文语音时回退系统语言；
 * - 任何失败都通过回调返回可读原因，不抛异常、不崩溃；
 * - 重复点击会停止上一段并播报新内容。
 */
object MiaoVoice {
    data class VoiceOption(val name: String, val label: String)

    private var tts: TextToSpeech? = null
    private var initializing = false
    private var ready = false
    @Volatile
    private var syncInitFailed = false
    private var pending: Pending? = null
    private var customPlayer: MediaPlayer? = null

    @Volatile
    private var activeError: ((String) -> Unit)? = null

    private data class Pending(val text: String, val voiceName: String, val onError: (String) -> Unit)

    /**
     * 播报一段回复文本。
     * @param persona 个性配置：导入声音优先播放；否则按 [PersonaConfig.voiceName] 选择系统 TTS 声音。
     */
    fun speak(
        context: Context,
        raw: String,
        persona: PersonaConfig = PersonaConfig(),
        onError: (String) -> Unit = {},
    ) {
        val text = VoiceTextPreparer.prepare(raw)
        if (text.isBlank()) {
            onError("没有可播报的正文")
            return
        }
        val app = context.applicationContext
        // 导入的自定义播报声音优先（替换系统合成）
        val imported = persona.importedVoicePath
        if (imported.isNotBlank() && File(imported).isFile) {
            stopTts()
            val started = playCustomAudio(imported, onError)
            if (started) return
            // 自定义音频不可用时回退系统 TTS
        }
        stopCustomAudio()
        val current = tts
        if (current != null && ready) {
            activeError = onError
            runCatching {
                current.stop()
                applyVoice(current, persona.voiceName)
                current.speak(text, TextToSpeech.QUEUE_FLUSH, null, "miao-${System.currentTimeMillis()}")
            }.onFailure {
                activeError = null
                onError("语音播报失败：${it.message ?: "未知错误"}")
            }
            return
        }
        pending = Pending(text, persona.voiceName, onError)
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
                val voiceName = pending?.voiceName.orEmpty()
                val languageOk = applyVoice(engine, voiceName)
                if (!languageOk) {
                    ready = false
                    val p = pending
                    pending = null
                    p?.onError?.invoke("当前语音引擎缺少可用语音数据，请在系统设置中安装语音包")
                    return@TextToSpeech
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

    /** 应用设置的系统声音；未命中或失败时回退简体中文 → 系统语言。 */
    private fun applyVoice(engine: TextToSpeech, voiceName: String): Boolean {
        if (voiceName.isNotBlank()) {
            val voice = runCatching { engine.voices?.firstOrNull { it.name == voiceName } }.getOrNull()
            if (voice != null && runCatching { engine.setVoice(voice) }.getOrDefault(TextToSpeech.ERROR) == TextToSpeech.SUCCESS) {
                return true
            }
        }
        val zh = runCatching { engine.setLanguage(Locale.SIMPLIFIED_CHINESE) }.getOrDefault(TextToSpeech.ERROR)
        if (zh != TextToSpeech.LANG_MISSING_DATA && zh != TextToSpeech.LANG_NOT_SUPPORTED && zh != TextToSpeech.ERROR) return true
        val fallback = runCatching { engine.setLanguage(Locale.getDefault()) }.getOrDefault(TextToSpeech.ERROR)
        return fallback != TextToSpeech.LANG_MISSING_DATA && fallback != TextToSpeech.LANG_NOT_SUPPORTED && fallback != TextToSpeech.ERROR
    }

    /** 播放导入的播报音频（替换系统 TTS 合成）。 */
    private fun playCustomAudio(path: String, onError: (String) -> Unit): Boolean {
        return runCatching {
            val player = MediaPlayer()
            player.setDataSource(path)
            runCatching {
                player.setOnCompletionListener {
                    stopCustomAudio()
                }
                player.setOnErrorListener { _, _, _ ->
                    stopCustomAudio()
                    onError("自定义播报声音播放失败，请重新导入音频文件")
                    true
                }
            }
            player.prepare()
            player.start()
            customPlayer = player
            activeError = onError
            true
        }.getOrElse {
            stopCustomAudio()
            onError("自定义播报声音播放失败：${it.message ?: "文件不兼容"}")
            false
        }
    }

    private fun stopCustomAudio() {
        val player = customPlayer
        customPlayer = null
        if (player != null) runCatching { player.stop() }
        if (player != null) runCatching { player.release() }
    }

    private fun stopTts() {
        runCatching { tts?.stop() }
    }

    /** 查询系统可用 TTS 声音（中文优先），供「个性」设置页选择播报声音。 */
    fun queryVoices(context: Context, onResult: (List<VoiceOption>) -> Unit) {
        val current = tts
        if (current != null && ready) {
            onResult(collectVoices(current))
            return
        }
        val app = context.applicationContext
        var probe: TextToSpeech? = null
        val main = Handler(Looper.getMainLooper())
        val started = runCatching {
            probe = TextToSpeech(app) { status ->
                main.post {
                    val p = probe
                    val list = if (status == TextToSpeech.SUCCESS && p != null) {
                        runCatching { collectVoices(p) }.getOrDefault(emptyList())
                    } else emptyList()
                    runCatching { p?.shutdown() }
                    onResult(list)
                }
            }
        }
        if (started.isFailure) {
            onResult(emptyList())
        }
    }

    private fun collectVoices(engine: TextToSpeech): List<VoiceOption> {
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        return voices
            .filter { it.name.isNotBlank() }
            .map { v ->
                val lang = v.locale.displayName.ifBlank { v.locale.toString() }
                val quality = if (v.quality >= android.speech.tts.Voice.QUALITY_HIGH) "高质量" else "标准"
                VoiceOption(v.name, "$lang · $quality")
            }
            .sortedWith(
                compareBy<VoiceOption> { !(it.label.startsWith("中文") || it.label.contains("中国")) }
                    .thenBy { it.label },
            )
            .take(60)
    }

    private fun reportError(message: String) {
        val cb = activeError ?: return
        activeError = null
        runCatching { Handler(Looper.getMainLooper()).post { cb(message) } }
    }

    /** 停止当前播报（系统 TTS 与导入音频）。 */
    fun stop() {
        stopTts()
        stopCustomAudio()
    }
}

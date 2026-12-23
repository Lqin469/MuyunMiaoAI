package com.muyun.miao.core.device

import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.muyun.miao.core.ai.VoiceTextPreparer
import com.muyun.miao.core.model.PersonaConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

/**
 * v0.1.91：系统 TTS 语音播报（补齐「语音播报」未完成功能）。
 * v0.1.92：「个性」支持选择系统 TTS 声音、导入自定义播报音频（导入后优先播放该音频）。
 * v0.1.94：播放状态可观察（[playingKey]）——点击播放键后显示停止图标，再次点击立即停止。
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
    private var activeUtteranceId: String? = null
    private var currentKey: String? = null

    private val _playingKey = MutableStateFlow<String?>(null)
    /** 当前正在播报的消息 key；null 表示未在播放。 */
    val playingKey: StateFlow<String?> = _playingKey.asStateFlow()

    private data class Pending(val text: String, val voiceName: String, val key: String, val onError: (String) -> Unit)

    /** 是否正在播放指定消息。 */
    fun isPlaying(key: String): Boolean = key.isNotBlank() && _playingKey.value == key

    /** 点击播放/停止切换：正在播放同一段则停止，否则开始播报。 */
    fun toggle(
        context: Context,
        raw: String,
        persona: PersonaConfig = PersonaConfig(),
        key: String = "",
        onError: (String) -> Unit = {},
    ) {
        if (isPlaying(key)) {
            stop()
            return
        }
        speak(context, raw, persona, key, onError)
    }

    /**
     * 播报一段回复文本。
     * @param persona 个性配置：导入声音优先播放；否则按 [PersonaConfig.voiceName] 选择系统 TTS 声音。
     * @param key 消息唯一标识（用于 UI 显示播放/停止状态；空则内部生成）。
     */
    fun speak(
        context: Context,
        raw: String,
        persona: PersonaConfig = PersonaConfig(),
        key: String = "",
        onError: (String) -> Unit = {},
    ) {
        val text = VoiceTextPreparer.prepare(raw)
        if (text.isBlank()) {
            finishKey(key)
            onError("没有可播报的正文")
            return
        }
        val app = context.applicationContext
        val playKey = key.trim().ifBlank { "miao-${System.currentTimeMillis()}" }
        // 先停止上一段并标记新的播放 key（UI 立即切换为停止图标）
        releasePlayback()
        currentKey = playKey
        _playingKey.value = playKey

        // 导入的自定义播报声音优先（替换系统合成）
        val imported = persona.importedVoicePath
        if (imported.isNotBlank() && File(imported).isFile) {
            if (playCustomAudio(imported, playKey, onError)) return
            // 自定义音频不可用时回退系统 TTS
        }
        val current = tts
        if (current != null && ready) {
            activeError = onError
            activeUtteranceId = "miao-${System.currentTimeMillis()}"
            runCatching {
                current.stop()
                applyVoice(current, persona.voiceName)
                current.speak(text, TextToSpeech.QUEUE_FLUSH, null, activeUtteranceId)
            }.onFailure {
                activeError = null
                finishKey(playKey)
                onError("语音播报失败：${it.message ?: "未知错误"}")
            }
            return
        }
        pending = Pending(text, persona.voiceName, playKey, onError)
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
                    finishKey(p?.key.orEmpty())
                    p?.onError?.invoke("当前设备没有可用的语音播报引擎")
                    return@TextToSpeech
                }
                val engine = tts
                if (engine == null) {
                    syncInitFailed = true
                    val p = pending
                    pending = null
                    finishKey(p?.key.orEmpty())
                    p?.onError?.invoke("语音播报初始化失败")
                    return@TextToSpeech
                }
                val voiceName = pending?.voiceName.orEmpty()
                val languageOk = applyVoice(engine, voiceName)
                if (!languageOk) {
                    ready = false
                    val p = pending
                    pending = null
                    finishKey(p?.key.orEmpty())
                    p?.onError?.invoke("当前语音引擎缺少可用语音数据，请在系统设置中安装语音包")
                    return@TextToSpeech
                }
                engine.setSpeechRate(1.05f)
                // 合成失败（如缺少中文语音包）时通过回调提示，而不是静默无反应
                runCatching {
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            if (utteranceId != null && utteranceId == activeUtteranceId) {
                                currentKey?.let { _playingKey.value = it }
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            if (utteranceId == null || utteranceId == activeUtteranceId) {
                                activeError = null
                                clearKey(currentKey)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            clearKey(currentKey)
                            reportError("语音播报失败：当前语音引擎无法合成语音，请在系统设置中安装中文语音包")
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            clearKey(currentKey)
                            reportError("语音播报失败（错误码 $errorCode）：请检查系统语音引擎与中文语音包")
                        }
                    })
                }
                ready = true
                val p = pending
                pending = null
                if (p != null) {
                    currentKey = p.key
                    _playingKey.value = p.key
                    activeError = p.onError
                    activeUtteranceId = "miao-${System.currentTimeMillis()}"
                    runCatching {
                        engine.speak(p.text, TextToSpeech.QUEUE_FLUSH, null, activeUtteranceId)
                    }.onFailure {
                        activeError = null
                        finishKey(p.key)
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
                finishKey(p?.key.orEmpty().ifBlank { playKey })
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
            finishKey(playKey)
            onError("语音播报不可用：${createResult.exceptionOrNull()?.message ?: "未知错误"}")
        }
    }

    /** 仅当当前播放 key 匹配时清除，避免旧回调把新播放状态清掉。 */
    private fun clearKey(key: String?) {
        if (key != null && _playingKey.value == key) {
            _playingKey.value = null
            if (currentKey == key) currentKey = null
        } else if (_playingKey.value == key || (key == null && _playingKey.value != null)) {
            _playingKey.value = null
        }
    }

    private fun finishKey(key: String) {
        if (key.isNotBlank() && _playingKey.value == key) {
            _playingKey.value = null
            currentKey = null
        } else if (key.isNotBlank() && currentKey == key) {
            currentKey = null
            _playingKey.value = null
        }
    }

    /** 停止当前播报但不清除外部错误回调（供内部切换使用）。 */
    private fun releasePlayback() {
        runCatching { tts?.stop() }
        stopCustomAudio()
        activeUtteranceId = null
        _playingKey.value = null
        currentKey = null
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
    private fun playCustomAudio(path: String, playKey: String, onError: (String) -> Unit): Boolean {
        return runCatching {
            val player = MediaPlayer()
            player.setDataSource(path)
            runCatching {
                player.setOnCompletionListener {
                    stopCustomAudio()
                    clearKey(playKey)
                }
                player.setOnErrorListener { _, _, _ ->
                    stopCustomAudio()
                    clearKey(playKey)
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
            clearKey(playKey)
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

    /** 停止当前播报（系统 TTS 与导入音频），并清除播放状态。 */
    fun stop() {
        pending = null
        activeError = null
        releasePlayback()
    }
}

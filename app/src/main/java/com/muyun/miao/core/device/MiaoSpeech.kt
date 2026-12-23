package com.muyun.miao.core.device

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.muyun.miao.core.model.AiConfig
import com.muyun.miao.core.model.FeatureSettings
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

/**
 * v0.1.94：内置语音识别（解决系统语音服务不可用 / 错误码 5）。
 *
 * 三条路径：
 * 1. system：系统 SpeechRecognizer（正确主线程生命周期 + 官方 extras + 错误 5 重试 + 离线识别优先）；
 * 2. builtin：应用内 AudioRecord 16k 单声道录音 + 静音自动断句 + WAV 封装，
 *    调用兼容 OpenAI `/v1/audio/transcriptions` 的转写接口（SiliconFlow SenseVoice / OpenAI whisper / Groq 等）；
 * 3. auto（默认）：系统可用先系统，系统失败或不可用时自动切换内置录音转写；未配置转写接口时给可读引导。
 *
 * 所有回调都在主线程；任何失败都转成可读提示，不抛异常。
 */
object MiaoSpeech {
    const val ENGINE_AUTO = "auto"
    const val ENGINE_BUILTIN = "builtin"
    const val ENGINE_SYSTEM = "system"

    data class AsrConfig(
        val engine: String = ENGINE_AUTO,
        val baseUrl: String = "",
        val apiKey: String = "",
        val model: String = "",
    ) {
        val builtInReady: Boolean get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && asrCapable(baseUrl)
    }

    interface Listener {
        fun onStatus(text: String)
        fun onPartial(text: String)
        fun onFinal(text: String)
        fun onError(message: String)
        fun onEnd()
    }

    interface Session {
        fun stop()
        fun cancel()
    }

    private object NoopSession : Session {
        override fun stop() = Unit
        override fun cancel() = Unit
    }

    private val main = Handler(Looper.getMainLooper())
    private var activeSession: Session = NoopSession

    private const val MAX_RECORD_MS = 60_000L
    private const val NO_SPEECH_LIMIT_MS = 12_000L
    private const val SILENCE_AFTER_SPEECH_MS = 1_100L
    private const val SPEECH_THRESHOLD_DB = -42.0

    private const val ERR_CLIENT = SpeechRecognizer.ERROR_CLIENT
    private const val ERR_NETWORK_TIMEOUT = SpeechRecognizer.ERROR_NETWORK_TIMEOUT
    private const val ERR_NETWORK = SpeechRecognizer.ERROR_NETWORK
    private const val ERR_AUDIO = SpeechRecognizer.ERROR_AUDIO
    private const val ERR_SERVER = SpeechRecognizer.ERROR_SERVER
    private const val ERR_SPEECH_TIMEOUT = SpeechRecognizer.ERROR_SPEECH_TIMEOUT
    private const val ERR_NO_MATCH = SpeechRecognizer.ERROR_NO_MATCH
    private const val ERR_INSUFFICIENT_PERMISSIONS = SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
    private const val ERR_RECOGNIZER_BUSY = 8

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build()
    }

    /** 根据设置与当前 AI 配置解析语音识别参数；未单独配置时尝试复用当前云端配置。 */
    fun resolveConfig(features: FeatureSettings, ai: AiConfig): AsrConfig {
        val engine = features.speechEngine.trim().lowercase().let {
            if (it == ENGINE_BUILTIN || it == ENGINE_SYSTEM) it else ENGINE_AUTO
        }
        val ownBase = features.asrBaseUrl.trim()
        val baseUrl = ownBase.ifBlank { ai.baseUrl.trim() }
        val apiKey = features.asrApiKey.trim().ifBlank { if (ownBase.isBlank()) ai.apiKey.trim() else "" }
        val model = features.asrModel.trim().ifBlank { defaultAsrModel(baseUrl) }
        return AsrConfig(engine, baseUrl, apiKey, model)
    }

    /** 当前配置是否支持内置录音转写（DeepSeek 等纯文本接口不支持 /audio/transcriptions）。 */
    fun asrCapable(baseUrl: String): Boolean = SpeechUtils.asrCapable(baseUrl)

    fun defaultAsrModel(baseUrl: String): String = SpeechUtils.defaultAsrModel(baseUrl)

    /** 兼容不同 baseUrl 写法，拼出 `/audio/transcriptions` 端点。 */
    fun asrEndpoint(baseUrl: String): String = SpeechUtils.asrEndpoint(baseUrl)

    fun systemAvailable(context: Context): Boolean = runCatching {
        SpeechRecognizer.isRecognitionAvailable(context)
    }.getOrDefault(false)

    fun onDeviceAvailable(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 31 && runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

    fun hasRecordPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** 开始语音输入：内部按 engine/availability 自动选择系统识别或内置录音转写。 */
    fun start(context: Context, cfg: AsrConfig, listener: Listener) {
        activeSession.cancel()
        activeSession = NoopSession
        if (!hasRecordPermission(context)) {
            postError(listener, "未授予录音权限，无法使用语音识别；请在系统设置允许麦克风权限后重试")
            return
        }
        when (cfg.engine) {
            ENGINE_BUILTIN -> {
                if (cfg.builtInReady) {
                    startBuiltIn(context, cfg, listener, "正在录音（内置语音识别），说完自动结束…")
                } else {
                    postError(listener, builtInNotConfiguredMessage())
                }
            }
            ENGINE_SYSTEM -> {
                if (systemAvailable(context)) {
                    startSystem(context, cfg, listener, fallback = false)
                } else {
                    postError(listener, "当前设备未启用系统语音识别服务；可将「设置 → 个性与语音 → 语音识别」改为自动/内置并配置转写接口")
                }
            }
            else -> {
                if (systemAvailable(context)) {
                    startSystem(context, cfg, listener, fallback = true)
                } else if (cfg.builtInReady) {
                    startBuiltIn(context, cfg, listener, "系统语音服务不可用，已切换内置语音识别，正在录音…")
                } else {
                    postError(
                        listener,
                        "当前设备没有可用的系统语音识别服务。${
                            builtInNotConfiguredMessage()
                        }",
                    )
                }
            }
        }
    }

    private fun builtInNotConfiguredMessage(): String =
        "内置语音识别需要配置转写接口：设置 → 个性与语音 → 语音识别，填写支持 /audio/transcriptions 的接口地址与 Key（如 SiliconFlow SenseVoice / OpenAI whisper）"

    /** 停止当前输入：系统识别请求最终结果；内置录音结束并开始转写。 */
    fun stop() {
        activeSession.stop()
    }

    /** 取消当前输入（不回调最终文本）。 */
    fun cancel() {
        activeSession.cancel()
        activeSession = NoopSession
    }

    private fun startSystem(context: Context, cfg: AsrConfig, listener: Listener, fallback: Boolean) {
        val session = SystemSession(
            context = context,
            cfg = cfg,
            listener = listener,
            onFatal = { reason ->
                if (fallback && cfg.builtInReady) {
                    listener.onStatus("系统语音服务不可用（$reason），已切换内置语音识别…")
                    startBuiltIn(context, cfg, listener, "正在录音（内置语音识别），说完自动结束…")
                } else {
                    activeSession = NoopSession
                    val extra = if (cfg.builtInReady) "" else "；可在「设置 → 个性与语音 → 语音识别」配置内置转写接口（SiliconFlow SenseVoice / OpenAI whisper）"
                    listener.onError("系统语音识别不可用（$reason）$extra")
                    listener.onEnd()
                }
            },
        )
        activeSession = session
    }

    private fun startBuiltIn(context: Context, cfg: AsrConfig, listener: Listener, initialStatus: String) {
        val session = BuiltInSession(context.applicationContext, cfg, listener, initialStatus)
        activeSession = session
    }

    private fun postError(listener: Listener, message: String) {
        main.post {
            listener.onError(message)
            listener.onEnd()
        }
    }

    private fun mainPost(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    // ── 系统 SpeechRecognizer 会话 ──────────────────────────────────────────

    private class SystemSession(
        private val context: Context,
        private val cfg: AsrConfig,
        private val listener: Listener,
        private val onFatal: (String) -> Unit,
    ) : Session {
        private val handler = Handler(Looper.getMainLooper())
        private var recognizer: SpeechRecognizer? = null
        private var attempt = 0
        private var terminal = false
        private var stopTimeout: Runnable? = null

        private val retryRunnable = Runnable { createAndStart() }

        init {
            handler.post { createAndStart() }
        }

        private fun createAndStart() {
            if (terminal) return
            releaseRecognizer()
            val useOnDevice = attempt > 0 && MiaoSpeech.onDeviceAvailable(context)
            val created = runCatching {
                if (useOnDevice) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                else SpeechRecognizer.createSpeechRecognizer(context)
            }.getOrNull()
            if (created == null) {
                fatalOrRetry(ERR_CLIENT, "无法创建语音识别客户端")
                return
            }
            recognizer = created
            created.setRecognitionListener(object : RecognitionListener {
                private fun current() = recognizer === created && !terminal

                override fun onReadyForSpeech(params: Bundle?) {
                    if (current()) listener.onStatus(if (useOnDevice) "正在聆听（离线识别）…" else "正在聆听…")
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    if (!current()) return
                    val text = firstText(partialResults)
                    if (text.isNotEmpty()) listener.onPartial(text)
                }

                override fun onResults(results: Bundle?) {
                    if (!current()) return
                    val text = firstText(results)
                    terminal = true
                    clearStopTimeout()
                    releaseRecognizer()
                    if (text.isNotEmpty()) {
                        listener.onFinal(text)
                    } else {
                        listener.onError("没有识别到语音内容，请再试一次")
                    }
                    listener.onEnd()
                }

                override fun onError(error: Int) {
                    if (!current()) return
                    clearStopTimeout()
                    releaseRecognizer()
                    when (error) {
                        ERR_NO_MATCH -> finishError("没有识别到语音内容，请再试一次")
                        ERR_SPEECH_TIMEOUT -> finishError("没有检测到说话声，请重试")
                        ERR_INSUFFICIENT_PERMISSIONS -> finishError("缺少录音权限，请在系统设置允许麦克风权限后重试")
                        else -> fatalOrRetry(error, errorLabel(error))
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "zh-CN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "请说出你的问题")
                if (useOnDevice) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            val started = runCatching { created.startListening(intent) }.isSuccess
            if (!started) {
                fatalOrRetry(ERR_CLIENT, "语音识别启动失败")
            } else {
                listener.onStatus(if (useOnDevice) "正在聆听（离线识别）…" else "正在聆听…")
            }
        }

        private fun firstText(bundle: Bundle?): String =
            bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()

        /** 客户端/网络/服务/音频类错误：首次尝试换离线/新实例重试一次，仍失败则走兜底。 */
        private fun fatalOrRetry(code: Int, label: String) {
            if (terminal) return
            if (attempt == 0 && code in FATAL_CODES) {
                attempt++
                releaseRecognizer()
                handler.postDelayed(retryRunnable, 260L)
                return
            }
            terminal = true
            releaseRecognizer()
            onFatal("${errorLabel(code)}，错误码 $code")
        }

        private fun finishError(message: String) {
            if (terminal) return
            terminal = true
            clearStopTimeout()
            releaseRecognizer()
            listener.onError(message)
            listener.onEnd()
        }

        override fun stop() {
            handler.post {
                if (terminal) return@post
                val r = recognizer
                if (r == null) {
                    finishError("语音识别尚未就绪")
                    return@post
                }
                val ok = runCatching { r.stopListening() }.isSuccess
                if (!ok) {
                    fatalOrRetry(ERR_CLIENT, "语音识别停止失败")
                    return@post
                }
                listener.onStatus("正在识别…")
                val timeout = Runnable {
                    if (!terminal) finishError("语音识别没有返回结果，请重试")
                }
                stopTimeout = timeout
                handler.postDelayed(timeout, 3500L)
            }
        }

        override fun cancel() {
            terminal = true
            clearStopTimeout()
            handler.removeCallbacks(retryRunnable)
            handler.post { releaseRecognizer() }
        }

        private fun clearStopTimeout() {
            stopTimeout?.let { handler.removeCallbacks(it) }
            stopTimeout = null
        }

        private fun releaseRecognizer() {
            val r = recognizer ?: return
            recognizer = null
            runCatching { r.setRecognitionListener(null) }
            runCatching { r.cancel() }
            runCatching { r.destroy() }
        }

        private fun errorLabel(code: Int): String = when (code) {
            ERR_NETWORK_TIMEOUT -> "网络超时"
            ERR_NETWORK -> "网络不可用"
            ERR_AUDIO -> "录音失败"
            ERR_SERVER -> "语音服务异常"
            ERR_CLIENT -> "语音服务客户端异常"
            ERR_RECOGNIZER_BUSY -> "语音识别忙"
            ERR_INSUFFICIENT_PERMISSIONS -> "缺少录音权限"
            else -> "语音识别错误"
        }

        companion object {
            private val FATAL_CODES = setOf(
                ERR_CLIENT, ERR_NETWORK_TIMEOUT, ERR_NETWORK, ERR_AUDIO, ERR_SERVER, ERR_RECOGNIZER_BUSY,
            )
        }
    }

    // ── 内置录音 + 转写会话 ─────────────────────────────────────────────────

    private class BuiltInSession(
        private val app: Context,
        private val cfg: AsrConfig,
        private val listener: Listener,
        private val initialStatus: String,
    ) : Session {
        @Volatile
        private var stopRequested = false
        @Volatile
        private var canceled = false
        @Volatile
        private var recording = false
        private var record: AudioRecord? = null
        private val worker = Thread({ runRecord() }, "MiaoSpeechRecord")

        init {
            mainPost {
                listener.onStatus(initialStatus)
                runCatching { worker.start() }.onFailure { fail("无法启动录音线程：${it.message ?: "未知错误"}") }
            }
        }

        private fun runRecord() {
            if (canceled) return
            val sampleRate = 16_000
            val minBuf = runCatching {
                AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            }.getOrDefault(3200)
            val bufBytes = maxOf(minBuf * 2, sampleRate / 5 * 2)
            val rec = runCatching {
                AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.MIC)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(bufBytes)
                    .build()
            }.getOrNull()
            if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { rec?.release() }
                fail("无法打开麦克风，请检查录音权限或是否被其他应用占用")
                return
            }
            record = rec
            val pcm = ByteArrayOutputStream()
            val buffer = ShortArray(1600)
            var totalMs = 0L
            var silentMs = 0L
            var speechStarted = false
            try {
                rec.startRecording()
                recording = true
                while (!stopRequested && !canceled && totalMs < MAX_RECORD_MS) {
                    val n = rec.read(buffer, 0, buffer.size)
                    if (n <= 0) {
                        if (n < 0) break
                        continue
                    }
                    val bytes = ByteArray(n * 2)
                    var sum = 0.0
                    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until n) {
                        val s = buffer[i]
                        bb.putShort(s)
                        sum += s.toDouble() * s.toDouble()
                    }
                    if (!canceled) pcm.write(bytes)
                    val ms = n * 1000L / sampleRate
                    totalMs += ms
                    val rms = sqrt(sum / n) / 32768.0
                    val db = if (rms <= 1e-5) -100.0 else 20.0 * kotlin.math.log10(rms)
                    if (db > SPEECH_THRESHOLD_DB) {
                        speechStarted = true
                        silentMs = 0L
                    } else if (speechStarted) {
                        silentMs += ms
                        if (silentMs >= SILENCE_AFTER_SPEECH_MS) break
                    } else if (totalMs >= NO_SPEECH_LIMIT_MS) {
                        break
                    }
                }
            } catch (e: Exception) {
                fail("录音失败：${e.message ?: "未知错误"}")
                return
            } finally {
                recording = false
                runCatching { if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop() }
                runCatching { rec.release() }
                record = null
            }
            if (canceled) return
            val raw = pcm.toByteArray()
            if (!speechStarted || raw.size < 3200) {
                fail("没有检测到说话声，请再试一次")
                return
            }
            mainPost { listener.onStatus("正在识别语音…") }
            val wav = wrapWav(raw, sampleRate, 1, 16)
            transcribeRemote(cfg, wav) { result ->
                if (canceled) return@transcribeRemote
                result.onSuccess { text ->
                    if (text.isBlank()) {
                        mainPost {
                            listener.onError("没有识别到语音内容，请再试一次")
                            listener.onEnd()
                        }
                    } else {
                        mainPost {
                            listener.onFinal(text)
                            listener.onEnd()
                        }
                    }
                }.onFailure { e ->
                    mainPost {
                        listener.onError(e.message ?: "语音识别失败")
                        listener.onEnd()
                    }
                }
            }
        }

        private fun transcribeRemote(cfg: AsrConfig, wav: ByteArray, done: (Result<String>) -> Unit) {
            val endpoint = asrEndpoint(cfg.baseUrl)
            if (endpoint.isBlank() || cfg.apiKey.isBlank()) {
                done(Result.failure(IllegalStateException(builtInNotConfiguredMessage())))
                return
            }
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("model", cfg.model)
                .addFormDataPart("language", "zh")
                .addFormDataPart("response_format", "json")
                .addFormDataPart("file", "speech.wav", wav.toRequestBody("audio/wav".toMediaType()))
                .build()
            val request = Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer ${cfg.apiKey}")
                .header("Accept", "application/json")
                .post(body)
                .build()
            runCatching {
                client.newCall(request).enqueue(object : okhttp3.Callback {
                    override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                        done(Result.failure(IllegalStateException("内置语音转写网络失败：${e.message ?: "请检查网络与转写接口地址"}")))
                    }

                    override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                        response.use { res ->
                            val text = runCatching { res.body?.string().orEmpty() }.getOrDefault("")
                            if (!res.isSuccessful) {
                                val hint = when (res.code) {
                                    401, 403 -> "转写接口鉴权失败（${res.code}），请检查语音识别 API Key"
                                    404, 405 -> "当前转写接口不支持 /audio/transcriptions（${res.code}），请在「设置 → 个性与语音 → 语音识别」配置支持 ASR 的服务"
                                    413 -> "录音文件过大，请缩短语音内容后重试"
                                    else -> "语音转写失败（HTTP ${res.code}）：${text.take(160)}"
                                }
                                done(Result.failure(IllegalStateException(hint)))
                                return
                            }
                            val parsed = runCatching { JSONObject(text).optString("text").trim() }.getOrNull().orEmpty()
                            if (parsed.isEmpty()) {
                                done(Result.failure(IllegalStateException("转写接口未返回文本：${text.take(160)}")))
                            } else {
                                done(Result.success(parsed))
                            }
                        }
                    }
                })
            }.onFailure { done(Result.failure(it)) }
        }

        private fun fail(message: String) {
            if (canceled) return
            mainPost {
                listener.onError(message)
                listener.onEnd()
            }
        }

        override fun stop() {
            stopRequested = true
        }

        override fun cancel() {
            canceled = true
            stopRequested = true
            runCatching { record?.stop() }
        }

        private fun mainPost(block: () -> Unit) =
            if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    /** PCM16 LE 单声道 → WAV 文件字节（含 44 字节标准头）。 */
    fun wrapWav(pcm: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray =
        SpeechUtils.wrapWav(pcm, sampleRate, channels, bitsPerSample)

}

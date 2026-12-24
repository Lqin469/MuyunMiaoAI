package com.muyun.miao.core.device

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/**
 * v0.1.95：内置本地语音识别（Vosk 离线中文小模型，完全离线，不接入任何云端语音识别服务）。
 *
 * - 模型随 APK 内置（assets/vosk-model-small-cn-0.22.zip，约 42MB 压缩 / 约 68MB 解压），首次使用时解压到应用私有目录；
 * - 使用 AudioRecord 采集 16k 单声道 PCM16，直接喂给 Vosk Recognizer，实时返回中文/英文混合识别片段与最终文本；
 * - 所有回调都在主线程；模型加载/权限/没说话等失败都转成可读提示，不抛异常。
 */
object MiaoSpeech {
    private const val ASSET_ZIP = "vosk-model-small-cn-0.22.zip"
    private const val MODEL_DIR_NAME = "vosk-model-small-cn-0.22"
    private const val SAMPLE_RATE = 16_000
    private const val MAX_RECORD_MS = 60_000L
    private const val SILENCE_AFTER_SPEECH_MS = 1_500L
    private const val NO_SPEECH_LIMIT_MS = 12_000L
    private const val SPEECH_THRESHOLD_DB = -42.0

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

    private val modelLock = Any()
    @Volatile
    private var model: Model? = null

    fun hasRecordPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun modelDir(context: Context): File =
        File(File(context.filesDir, "vosk"), MODEL_DIR_NAME)

    private fun isReadyDir(dir: File): Boolean =
        File(dir, "am/final.mdl").isFile &&
            File(dir, "conf/model.conf").isFile &&
            File(dir, "graph/HCLr.fst").isFile &&
            File(dir, "graph/words.txt").let { it.isFile || File(dir, "graph/Gr.fst").isFile }

    /** 本地模型是否已解压就绪。 */
    fun isLocalModelReady(context: Context): Boolean = isReadyDir(modelDir(context))

    /** 已解压模型占用字节数（未解压返回 0）。 */
    fun localModelSizeBytes(context: Context): Long {
        val dir = modelDir(context)
        if (!dir.isDirectory) return 0L
        return runCatching { dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)
    }

    /** 仅解压模型（供设置页预热/检查）。 */
    fun prepareLocalModel(context: Context): Boolean = runCatching {
        ensureModelExtracted(context.applicationContext, null)
        true
    }.getOrDefault(false)

    /** 释放内存中的模型并删除已解压缓存（下次使用会重新从内置 assets 解压）。 */
    fun clearLocalModel(context: Context) {
        activeSession.cancel()
        activeSession = NoopSession
        synchronized(modelLock) {
            runCatching { model?.close() }
            model = null
            runCatching { File(context.filesDir, "vosk").deleteRecursively() }
        }
    }

    /** 开始本地语音识别。 */
    fun start(context: Context, listener: Listener) {
        activeSession.cancel()
        activeSession = NoopSession
        if (!hasRecordPermission(context)) {
            postError(listener, "未授予录音权限，无法使用语音识别；请在系统设置允许麦克风权限后重试")
            return
        }
        val session = LocalSession(context.applicationContext, listener)
        activeSession = session
    }

    /** 停止当前识别：结束录音并把剩余音频识别为最终文本。 */
    fun stop() {
        activeSession.stop()
    }

    /** 取消当前识别（不回调最终文本）。 */
    fun cancel() {
        activeSession.cancel()
        activeSession = NoopSession
    }

    private fun postError(listener: Listener, message: String) {
        main.post {
            listener.onError(message)
            listener.onEnd()
        }
    }

    private fun ensureModelExtracted(context: Context, onStatus: ((String) -> Unit)?) {
        val base = File(context.filesDir, "vosk").apply { mkdirs() }
        val target = File(base, MODEL_DIR_NAME)
        if (isReadyDir(target)) return
        onStatus?.invoke("正在解压本地语音模型（首次约 10–30 秒）…")
        val zipFile = File(base, "model.zip")
        if (!zipFile.isFile || zipFile.length() < 10_000_000L) {
            val tmp = File(base, "model.zip.tmp")
            context.assets.open(ASSET_ZIP).use { ins ->
                tmp.outputStream().use { out -> ins.copyTo(out, 128 * 1024) }
            }
            if (zipFile.exists()) zipFile.delete()
            if (!tmp.renameTo(zipFile)) {
                tmp.copyTo(zipFile, overwrite = true)
                tmp.delete()
            }
        }
        val staging = File(base, "unpack-${System.currentTimeMillis()}").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            ZipFile(zipFile).use { zf ->
                val entries = zf.entries()
                val canonicalBase = staging.canonicalPath + File.separator
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val name = entry.name.replace('\\', '/').trimStart('/')
                    if (name.isEmpty() || name.contains("..")) continue
                    val dest = File(staging, name)
                    if (!dest.canonicalPath.startsWith(canonicalBase) && dest.canonicalPath != staging.canonicalPath) continue
                    if (entry.isDirectory) {
                        dest.mkdirs()
                        continue
                    }
                    dest.parentFile?.mkdirs()
                    zf.getInputStream(entry).use { ins ->
                        dest.outputStream().use { out -> ins.copyTo(out, 64 * 1024) }
                    }
                }
            }
            val extracted = File(staging, MODEL_DIR_NAME)
            if (!isReadyDir(extracted)) throw IOException("内置语音模型包不完整，请重新安装应用")
            if (target.exists()) target.deleteRecursively()
            if (!extracted.renameTo(target)) {
                extracted.copyRecursively(target, overwrite = true)
                extracted.deleteRecursively()
            }
            // 解压成功后删除中间 zip，节省约 42MB 空间
            runCatching { zipFile.delete() }
        } finally {
            runCatching { staging.deleteRecursively() }
        }
    }

    @Throws(IOException::class)
    private fun loadModel(context: Context, onStatus: ((String) -> Unit)? = null): Model {
        synchronized(modelLock) {
            model?.let { return it }
            ensureModelExtracted(context, onStatus)
            onStatus?.invoke("正在加载本地语音模型…")
            val loaded = Model(modelDir(context).absolutePath)
            model = loaded
            return loaded
        }
    }

    private class LocalSession(
        private val app: Context,
        private val listener: Listener,
    ) : Session {
        @Volatile
        private var stopRequested = false
        @Volatile
        private var canceled = false
        @Volatile
        private var record: AudioRecord? = null
        private val worker = Thread({ runRecognition() }, "MiaoLocalSpeech")

        init {
            runCatching { worker.start() }.onFailure { fail("无法启动本地语音识别线程：${it.message ?: "未知错误"}") }
        }

        private fun runRecognition() {
            if (canceled) return
            mainPost { listener.onStatus("正在准备本地语音模型…") }
            val loaded = try {
                loadModel(app) { msg -> mainPost { if (!canceled) listener.onStatus(msg) } }
            } catch (e: Throwable) {
                fail("本地语音模型加载失败：${e.message ?: "未知错误"}")
                return
            }
            if (canceled) return
            var recognizer: Recognizer? = null
            try {
                recognizer = Recognizer(loaded, SAMPLE_RATE.toFloat())
            } catch (e: Throwable) {
                fail("本地语音识别器初始化失败：${e.message ?: "未知错误"}")
                return
            }
            val sampleRate = SAMPLE_RATE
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
                runCatching { recognizer.close() }
                fail("无法打开麦克风，请检查录音权限或是否被其他应用占用")
                return
            }
            record = rec
            val finalParts = ArrayList<String>()
            val buffer = ShortArray(1600)
            var totalMs = 0L
            var silentMs = 0L
            var partialTimerMs = 0L
            var speechStarted = false
            var lastPartial = ""
            try {
                rec.startRecording()
                mainPost { if (!canceled) listener.onStatus("正在聆听（本地语音识别，不联网）…") }
                while (!stopRequested && !canceled && totalMs < MAX_RECORD_MS) {
                    val n = rec.read(buffer, 0, buffer.size)
                    if (n <= 0) {
                        if (n < 0) break
                        continue
                    }
                    val endpoint = runCatching { recognizer.acceptWaveForm(buffer, n) }.getOrDefault(false)
                    if (endpoint) {
                        val text = SpeechUtils.normalizeVoskText(parseField(recognizer.getResult(), "text"))
                        if (text.isNotBlank()) finalParts.add(text)
                        lastPartial = ""
                        mainPost { if (!canceled) listener.onPartial("") }
                    }
                    val ms = n * 1000L / sampleRate
                    totalMs += ms
                    partialTimerMs += ms
                    if (partialTimerMs >= 220L && !endpoint) {
                        partialTimerMs = 0L
                        val partial = SpeechUtils.normalizeVoskText(parseField(recognizer.getPartialResult(), "partial"))
                        if (partial != lastPartial) {
                            lastPartial = partial
                            mainPost { if (!canceled) listener.onPartial(partial) }
                        }
                    }
                    var sum = 0.0
                    for (i in 0 until n) {
                        val v = buffer[i].toDouble()
                        sum += v * v
                    }
                    val rms = kotlin.math.sqrt(sum / n) / 32768.0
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
            } catch (e: Throwable) {
                runCatching { if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop() }
                runCatching { rec.release() }
                runCatching { recognizer.close() }
                record = null
                fail("本地语音识别失败：${e.message ?: "未知错误"}")
                return
            } finally {
                runCatching { if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop() }
                runCatching { rec.release() }
                record = null
            }
            if (canceled) {
                runCatching { recognizer.close() }
                return
            }
            val tail = runCatching { SpeechUtils.normalizeVoskText(parseField(recognizer.finalResult, "text")) }.getOrDefault("")
            runCatching { recognizer.close() }
            val combined = buildString {
                if (finalParts.isNotEmpty()) append(finalParts.joinToString(" "))
                if (tail.isNotBlank()) {
                    if (isNotEmpty()) append(' ')
                    append(tail)
                }
            }.let { SpeechUtils.normalizeVoskText(it) }
            if (combined.isBlank()) {
                fail(if (speechStarted || stopRequested) "没有识别到语音内容，请再试一次" else "没有检测到说话声，请再试一次")
            } else {
                mainPost {
                    if (!canceled) {
                        listener.onFinal(combined)
                        listener.onEnd()
                    }
                }
            }
        }

        private fun parseField(json: String, key: String): String =
            runCatching { JSONObject(json).optString(key) }.getOrNull().orEmpty()

        private fun fail(message: String) {
            if (canceled) return
            mainPost {
                if (!canceled) {
                    listener.onError(message)
                    listener.onEnd()
                }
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
}

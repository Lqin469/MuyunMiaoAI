package com.muyun.miao.core.ai

import com.muyun.miao.core.model.CloudProvider

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 模型元数据目录（迁移自 Aiqyll ModelMetadataService，精简为无 DI 单例）：
 * - 解析 models.dev 风格目录（limit.context / limit.input / limit.output、tool_call、modalities、reasoning、cost）；
 * - 读取顺序：内存 → 本地磁盘缓存 → APK 内置 assets/models.json → 空目录；
 * - [refreshIfStale] 按 assets/config/model_sources.json 顺序尝试多个源（含镜像），每个源自动重试，
 *   12 小时缓存，全部失败时保留内置/缓存目录不中断使用；
 * - [specFor] 按模型 id 匹配：精确 → 忽略大小写 → 去掉 vendor 前缀 → 去掉 -preview/-thinking 等后缀。
 */
object ModelMetadataCatalog {
    private const val DEFAULT_TTL_HOURS = 12
    private const val DEFAULT_RETRIES = 2
    private const val CACHE_DIR = "model_catalog"
    private const val CACHE_FILE = "models.json"
    private const val SOURCES_ASSET = "config/model_sources.json"
    private const val BUNDLED_ASSET = "models.json"
    private const val MAX_BODY_BYTES = 20 * 1024 * 1024

    data class RefreshOutcome(
        val ok: Boolean,
        val message: String,
        val source: String = "",
        val models: Int = 0,
        val attempts: Int = 0,
    )

    private data class Catalog(
        val byProvider: Map<String, Map<String, Meta>>,
        val lowerByProvider: Map<String, Map<String, Meta>>,
    ) {
        val count: Int get() = byProvider.values.sumOf { it.size }
    }

    @Volatile private var catalog: Catalog? = null
    @Volatile private var loaded = false
    @Volatile private var lastRefreshAt = 0L
    private val lock = Any()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private fun cacheFile(context: Context): File = File(File(context.filesDir, CACHE_DIR), CACHE_FILE)

    /** 同步加载一次（内存 → 磁盘缓存 → APK 内置），供 [ModelCatalog.detect] 查询。 */
    fun ensureLoaded(context: Context): Boolean {
        if (loaded && catalog != null) return true
        synchronized(lock) {
            if (loaded && catalog != null) return true
            val app = context.applicationContext
            val cache = cacheFile(app)
            val disk = if (cache.isFile) runCatching { parseCatalog(cache.readText(Charsets.UTF_8)) }.getOrNull() else null
            if (disk != null && disk.count > 0) {
                catalog = disk
                lastRefreshAt = cache.lastModified()
                loaded = true
                return true
            }
            val bundled = runCatching {
                app.assets.open(BUNDLED_ASSET).bufferedReader(Charsets.UTF_8).use { parseCatalog(it.readText()) }
            }.getOrNull()
            catalog = bundled ?: Catalog(emptyMap(), emptyMap())
            loaded = true
            if (bundled != null) lastRefreshAt = 0L
            return bundled != null
        }
    }

    fun isLoaded(): Boolean = loaded && catalog != null
    fun catalogCount(): Int = catalog?.count ?: 0
    fun lastRefreshMs(): Long = lastRefreshAt

    /**
     * 按镜像顺序刷新模型元数据（带重试、TTL 缓存、原子写入、失败回退）。
     * 不抛异常：失败时返回 ok=false 并保留现有内存/内置目录。
     */
    suspend fun refreshIfStale(context: Context, force: Boolean = false): RefreshOutcome = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        ensureLoaded(app)
        val cfg = loadConfig(app)
        val ttlMs = cfg.ttlHours.coerceAtLeast(1) * 3_600_000L
        val now = System.currentTimeMillis()
        if (!force && lastRefreshAt > 0L && now - lastRefreshAt in 0L..ttlMs && catalogCount() > 0) {
            return@withContext RefreshOutcome(true, "使用缓存模型元数据（${catalogCount()} 个模型）", "cache", catalogCount(), 0)
        }
        if (cfg.sources.isEmpty()) {
            return@withContext RefreshOutcome(false, "未配置模型元数据源，已使用内置目录（${catalogCount()} 个模型）", "bundled", catalogCount(), 0)
        }
        var attempts = 0
        var lastErr = ""
        for (src in cfg.sources) {
            for (tryIndex in 0..cfg.retries) {
                attempts++
                val result = runCatching {
                    val req = Request.Builder()
                        .url(src)
                        .header("User-Agent", "MuyunMiaoAI/${com.muyun.miao.BuildConfig.VERSION_NAME}")
                        .header("Accept", "application/json")
                        .get()
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        val body = resp.body?.string().orEmpty()
                        if (body.length > MAX_BODY_BYTES) error("响应过大")
                        val parsed = parseCatalog(body)
                        if (parsed.count <= 0) error("目录为空或格式不兼容")
                        parsed to body
                    }
                }
                result.onSuccess { (parsed, body) ->
                    synchronized(lock) {
                        catalog = parsed
                        lastRefreshAt = System.currentTimeMillis()
                        loaded = true
                    }
                    cacheLastBody(app, body)
                    return@withContext RefreshOutcome(true, "已从 $src 更新模型元数据（${parsed.count} 个模型，重试 $tryIndex 次）", src, parsed.count, attempts)
                }.onFailure { e ->
                    lastErr = e.message ?: "未知错误"
                }
                if (tryIndex < cfg.retries) runCatching { kotlinx.coroutines.delay(350L * (tryIndex + 1)) }
            }
        }
        RefreshOutcome(false, "模型元数据刷新失败（已回退内置/缓存目录 ${catalogCount()} 个模型）：$lastErr", "bundled", catalogCount(), attempts)
    }

    private fun cacheLastBody(context: Context, body: String) {
        if (body.isBlank()) return
        runCatching {
            val file = cacheFile(context)
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "$CACHE_FILE.tmp")
            tmp.writeText(body, Charsets.UTF_8)
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                file.writeText(body, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    /** 查询模型规格（同步、纯内存）：匹配规则移植自 Aiqyll findMetadata。 */
    fun specFor(modelId: String, provider: CloudProvider): ModelSpec? {
        val current = catalog ?: return null
        val raw = modelId.trim()
        if (raw.isEmpty()) return null
        val strippedPrefix = if (raw.startsWith("models/", ignoreCase = true)) raw.substring("models/".length) else raw
        // 清理用户误输入的尾部标点与空格（"DeepSeek," → "DeepSeek"；"Deep Seek" → "DeepSeek"）
        val normalized = strippedPrefix.trimEnd(',', '。', '，', '.', ';', '；').trim()
        val compact = normalized.replace(Regex("[\\s,，、]+"), "")
        val names = (listOf(normalized, compact) + vendorStrippedCandidates(normalized) + vendorStrippedCandidates(compact))
            .distinct()
            .filter { it.isNotEmpty() }
        val preferred = preferredProviders(provider)
        for (name in names) {
            lookup(current.byProvider, preferred, listOf(name))?.let { return toSpec(it) }
            lookup(current.lowerByProvider, preferred, listOf(name.lowercase(Locale.ROOT)))?.let { return toSpec(it) }
            val stripped = strippedCandidates(name)
            if (stripped.size > 1) {
                lookup(current.byProvider, preferred, stripped.drop(1))?.let { return toSpec(it) }
                lookup(current.lowerByProvider, preferred, stripped.drop(1).map { s -> s.lowercase(Locale.ROOT) })?.let { return toSpec(it) }
            }
        }
        // 逐级去掉最后一个连字符后缀（如 -20250101 日期版本）
        for (name in names) {
            val lastDash = name.lastIndexOf('-')
            if (lastDash <= name.lastIndexOf('/') + 1) continue
            val candidate = name.substring(0, lastDash)
            lookup(current.byProvider, preferred, listOf(candidate))?.let { return toSpec(it) }
            lookup(current.lowerByProvider, preferred, listOf(candidate.lowercase(Locale.ROOT)))?.let { return toSpec(it) }
        }
        return null
    }

    private data class Meta(
        val id: String,
        val contextTokens: Int,
        val inputTokens: Int,
        val outputTokens: Int,
        val supportsImage: Boolean,
        val supportsThinking: Boolean,
        val thinkingLevels: List<String>,
        val priceIn: Double?,
        val priceOut: Double?,
    )

    private fun toSpec(m: Meta): ModelSpec? {
        val ctx = m.contextTokens.takeIf { it > 0 } ?: m.inputTokens.takeIf { it > 0 } ?: return null
        val input = m.inputTokens.takeIf { it > 0 }?.coerceAtMost(ctx) ?: 0
        val out = m.outputTokens.takeIf { it > 0 }?.coerceAtMost(ctx) ?: minOf(8192, ctx)
        return ModelSpec(
            contextTokens = ctx,
            maxOutputTokens = out,
            supportsImage = m.supportsImage,
            supportsThinking = m.supportsThinking,
            thinkingLevels = m.thinkingLevels,
            source = "模型元数据",
            inputTokens = input,
        )
    }

    private fun preferredProviders(type: CloudProvider): List<String> = when (type) {
        CloudProvider.OPENAI -> listOf(
            "openai", "openrouter", "deepseek", "groq", "xai", "mistral",
            "togetherai", "alibaba", "moonshot", "moonshotai", "zhipu", "minimax", "meta", "siliconflow", "github-copilot",
        )
        CloudProvider.ANTHROPIC -> listOf("anthropic", "google-vertex-anthropic", "openrouter")
        CloudProvider.GEMINI -> listOf("google", "google-vertex")
    }

    private fun lookup(
        map: Map<String, Map<String, Meta>>,
        preferred: List<String>,
        candidates: List<String>,
    ): Meta? {
        for (candidate in candidates) {
            for (provider in preferred) map[provider]?.get(candidate)?.let { return it }
            map.values.firstNotNullOfOrNull { models -> models[candidate] }?.let { return it }
        }
        return null
    }

    private fun vendorStrippedCandidates(modelId: String): List<String> {
        val out = mutableListOf<String>()
        var current = modelId
        while (true) {
            val slash = current.indexOf('/')
            if (slash < 0 || slash == current.lastIndex) break
            current = current.substring(slash + 1)
            out.add(current)
        }
        return out
    }

    private fun strippedCandidates(modelId: String): List<String> {
        val suffixes = listOf("-thinking", "-preview", "-high", "-low", "-latest", "(thinking)", "(xhigh)", "(high)", "(low)")
        val out = mutableListOf(modelId)
        var current = modelId
        var changed: Boolean
        do {
            changed = false
            for (suffix in suffixes) {
                if (current.length > suffix.length && current.endsWith(suffix, ignoreCase = true)) {
                    current = current.dropLast(suffix.length)
                    out.add(current)
                    changed = true
                    break
                }
            }
        } while (changed)
        return out
    }

    // ---------------- 配置 / 解析 ----------------

    private data class SourceConfig(val sources: List<String>, val ttlHours: Int, val retries: Int)

    private fun loadConfig(context: Context): SourceConfig {
        val obj = runCatching {
            context.assets.open(SOURCES_ASSET).bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
        }.getOrNull()
        val arr = obj?.optJSONArray("sources")
        val sources = buildList {
            if (arr != null) for (i in 0 until arr.length()) arr.optString(i).trim().takeIf { it.startsWith("http") }?.let { add(it) }
        }
        return SourceConfig(
            sources = sources,
            ttlHours = obj?.optInt("ttlHours", DEFAULT_TTL_HOURS) ?: DEFAULT_TTL_HOURS,
            retries = (obj?.optInt("retries", DEFAULT_RETRIES) ?: DEFAULT_RETRIES).coerceIn(0, 4),
        )
    }

    private fun parseCatalog(body: String): Catalog {
        val root = JSONObject(body)
        val byProvider = HashMap<String, MutableMap<String, Meta>>()
        val lower = HashMap<String, MutableMap<String, Meta>>()
        val providerKeys = root.keys()
        while (providerKeys.hasNext()) {
            val providerKey = providerKeys.next()
            val providerObj = root.optJSONObject(providerKey) ?: continue
            val models = providerObj.optJSONObject("models") ?: continue
            val target = HashMap<String, Meta>()
            val targetLower = HashMap<String, Meta>()
            val keys = models.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val item = models.optJSONObject(key) ?: continue
                val id = item.optString("id").ifBlank { key }
                val limit = item.optJSONObject("limit") ?: item.optJSONObject("limits")
                val ctx = limit?.optInt("context", 0)?.takeIf { it > 0 }
                    ?: limit?.optInt("context_length", 0)?.takeIf { it > 0 } ?: 0
                val input = limit?.optInt("input", 0)?.takeIf { it > 0 } ?: 0
                val output = limit?.optInt("output", 0)?.takeIf { it > 0 } ?: 0
                if (ctx <= 0 && input <= 0) continue
                val modalities = item.optJSONObject("modalities")
                val inputMods = modalities?.optJSONArray("input")
                val image = runCatching {
                    inputMods != null && (0 until inputMods.length()).any {
                        val v = inputMods.optString(it)
                        v == "image" || v == "pdf" || v == "video"
                    }
                }.getOrDefault(false)
                val reasoning = item.optBoolean("reasoning", false) || item.optBoolean("supports_reasoning", false)
                val options = item.optJSONArray("reasoning_options")
                val levels = buildList {
                    if (options != null) {
                        for (i in 0 until options.length()) {
                            val o = options.optJSONObject(i) ?: continue
                            if (o.optString("type") == "effort") {
                                val vals = o.optJSONArray("values") ?: continue
                                for (j in 0 until vals.length()) vals.optString(j).takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }
                    }
                }.ifEmpty { if (reasoning) listOf("low", "medium", "high") else emptyList() }
                val cost = item.optJSONObject("cost")
                val meta = Meta(
                    id = id,
                    contextTokens = if (ctx > 0) ctx else input,
                    inputTokens = input,
                    outputTokens = output,
                    supportsImage = image,
                    supportsThinking = reasoning,
                    thinkingLevels = levels,
                    priceIn = cost?.optDoubleOrNull("input"),
                    priceOut = cost?.optDoubleOrNull("output"),
                )
                target[key] = meta
                targetLower[key.lowercase(Locale.ROOT)] = meta
                if (id != key) {
                    target[id] = meta
                    targetLower[id.lowercase(Locale.ROOT)] = meta
                }
            }
            if (target.isNotEmpty()) {
                byProvider[providerKey.lowercase(Locale.ROOT)] = target
                lower[providerKey.lowercase(Locale.ROOT)] = targetLower
            }
        }
        return Catalog(byProvider, lower)
    }

    private fun JSONObject.optDoubleOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = opt(key)
        return when (v) {
            is Number -> v.toDouble()
            is String -> v.toDoubleOrNull()
            else -> null
        }
    }
}

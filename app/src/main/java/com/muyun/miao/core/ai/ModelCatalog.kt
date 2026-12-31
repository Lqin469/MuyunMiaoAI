package com.muyun.miao.core.ai

import com.muyun.miao.core.model.CloudProvider

import com.muyun.miao.core.model.AiModelConfig
import java.util.Locale

/**
 * 模型规格（上下文 / 最大输出 / 识图 / 思考）。
 * 参考 Aiqyll ModelMetadataService：优先用接口返回的模型元数据，其次内置常见模型表，
 * 最后回退通用默认值；用于模型参数表单预填与请求上限计算。
 */
data class ModelSpec(
    val contextTokens: Int,
    val maxOutputTokens: Int,
    val supportsImage: Boolean = false,
    val supportsThinking: Boolean = false,
    val thinkingLevels: List<String> = emptyList(),
    /** 来源说明：远程元数据 / 内置识别 / 默认值。 */
    val source: String = "内置识别",
    /** 接口返回的输入上限（0 = 未提供，跟随上下文窗口）。 */
    val inputTokens: Int = 0,
)

/** 接口 /models 返回的单个模型及其附带规格（无规格字段时为 null）。 */
data class RemoteModelInfo(val id: String, val spec: ModelSpec? = null)

object ModelCatalog {
    const val FALLBACK_CONTEXT = 131_072
    const val FALLBACK_OUTPUT = 8_192

    private val BASIC_LEVELS = listOf("low", "medium", "high")
    private val FULL_LEVELS = listOf("low", "medium", "high", "xhigh", "max")

    /**
     * 自动识别模型支持规格（按模型名关键字，大小写不敏感；协议作为补充判断）。
     * 规则参考各服务商公开文档口径，仅作预填与上限参考，用户可在模型参数里手动修改。
     */
    fun detect(modelId: String, provider: CloudProvider = CloudProvider.OPENAI): ModelSpec {
        // 去空白/标点后再匹配，避免用户误输入「DeepSeek,」「Deep Seek」时识别失败回退 128K/8K
        val m = modelId.trim().lowercase(Locale.ROOT).replace(Regex("[\\s,，、;；:：]+"), "")
        if (m.isEmpty()) return ModelSpec(FALLBACK_CONTEXT, FALLBACK_OUTPUT)
        // 优先使用已加载的模型元数据目录（models.dev 风格：limit.context/input/output、modalities、reasoning）
        ModelMetadataCatalog.specFor(modelId, provider)?.let { return it }

        // Gemini 系
        if (provider == CloudProvider.GEMINI || m.contains("gemini")) {
            val thinking = m.contains("2.5") || m.contains("gemini-3") || m.contains("thinking")
            return ModelSpec(
                contextTokens = 1_048_576,
                maxOutputTokens = if (thinking) 65_536 else 8_192,
                supportsImage = true,
                supportsThinking = thinking,
                thinkingLevels = if (thinking) BASIC_LEVELS else emptyList(),
            )
        }
        // Claude 系
        if (m.contains("claude")) {
            val is4 = m.contains("claude-4") || m.contains("sonnet-4") || m.contains("opus-4") || m.contains("haiku-4")
            val is37 = m.contains("3-7") || m.contains("3.7")
            val thinking = is4 || is37
            return ModelSpec(
                contextTokens = 200_000,
                maxOutputTokens = when {
                    is4 -> 65_536
                    is37 -> 32_768
                    else -> 8_192
                },
                supportsImage = true,
                supportsThinking = thinking,
                thinkingLevels = if (thinking) listOf("low", "medium", "high", "max") else emptyList(),
            )
        }
        // DeepSeek 系（v0.1.44：deepseek-flash 最大输出 384K、上下文 1M；v4 系列同为 1M/384K；旧 chat 8K、reasoner 64K）
        if (m.contains("deepseek")) {
            val v4 = m.contains("flash") || m.contains("v4") || m == "deepseek"
            if (v4) {
                return ModelSpec(
                    contextTokens = 1_048_576,
                    maxOutputTokens = 393_216,
                    supportsImage = m.contains("v4"),
                    supportsThinking = true,
                    thinkingLevels = BASIC_LEVELS,
                )
            }
            val reasoning = m.contains("reasoner") || m.contains("r1") || m.contains("deepseek-r") || m.contains("thinking") || m.contains("v3.2")
            return if (reasoning) {
                ModelSpec(
                    contextTokens = 131_072,
                    maxOutputTokens = 65_536,
                    supportsThinking = true,
                    thinkingLevels = BASIC_LEVELS,
                )
            } else {
                ModelSpec(contextTokens = 131_072, maxOutputTokens = 8_192)
            }
        }
        // OpenAI 系
        if (m.contains("gpt-5") || m.startsWith("o1") || m.startsWith("o3") || m.startsWith("o4")) {
            return ModelSpec(
                contextTokens = if (m.contains("gpt-5")) 400_000 else 200_000,
                maxOutputTokens = 65_536,
                supportsImage = m.contains("gpt-5") || m.contains("o4"),
                supportsThinking = true,
                thinkingLevels = BASIC_LEVELS,
            )
        }
        if (m.contains("gpt-4.1")) {
            return ModelSpec(1_047_576, 32_768, supportsImage = true)
        }
        if (m.contains("gpt-4o") || m.contains("chatgpt-4o")) {
            return ModelSpec(128_000, 16_384, supportsImage = true)
        }
        if (m.contains("gpt-4") || m.contains("gpt-3.5")) {
            return ModelSpec(128_000, 8_192, supportsImage = m.contains("vision") || m.contains("turbo"))
        }
        // 通义千问系
        if (m.contains("qwen") || m.contains("qwq")) {
            val thinking = m.contains("qwq") || m.contains("thinking") || m.contains("qwen3")
            return ModelSpec(
                contextTokens = 131_072,
                maxOutputTokens = if (thinking) 32_768 else 8_192,
                supportsImage = m.contains("vl") || m.contains("omni"),
                supportsThinking = thinking,
                thinkingLevels = if (thinking) BASIC_LEVELS else emptyList(),
            )
        }
        // Kimi / Moonshot 系
        if (m.contains("kimi") || m.contains("moonshot")) {
            val thinking = m.contains("k2") || m.contains("thinking")
            return ModelSpec(
                contextTokens = 262_144,
                maxOutputTokens = 16_384,
                supportsThinking = thinking,
                thinkingLevels = if (thinking) BASIC_LEVELS else emptyList(),
            )
        }
        // 智谱 GLM 系
        if (m.contains("glm")) {
            val thinking = m.contains("4.5") || m.contains("4.6") || m.contains("z1") || m.contains("thinking")
            return ModelSpec(
                contextTokens = 131_072,
                maxOutputTokens = 16_384,
                supportsImage = m.contains("v"),
                supportsThinking = thinking,
                thinkingLevels = if (thinking) BASIC_LEVELS else emptyList(),
            )
        }
        // 其他常见开源模型
        if (m.contains("llama") || m.contains("mistral") || m.contains("mixtral") || m.contains("grok")) {
            return ModelSpec(131_072, 8_192)
        }
        return ModelSpec(FALLBACK_CONTEXT, FALLBACK_OUTPUT, source = "默认值")
    }

    /**
     * 合并出一份可直接使用的模型配置：
     * 已手动保存（updatedAt > 0）的模型参数优先；未设置的字段按「接口元数据 > 内置识别」补齐。
     */
    fun mergeConfig(
        modelId: String,
        provider: CloudProvider,
        saved: AiModelConfig?,
        remote: ModelSpec? = null,
    ): AiModelConfig {
        val auto = detect(modelId, provider)
        val userSet = saved?.takeIf { it.updatedAt > 0L }
        val ctx = userSet?.contextTokens?.takeIf { it > 0 }
            ?: remote?.contextTokens?.takeIf { it > 0 }
            ?: auto.contextTokens
        val inputCap = (userSet?.inputTokens?.takeIf { it > 0 }
            ?: remote?.inputTokens?.takeIf { it > 0 }
            ?: auto.inputTokens.takeIf { it > 0 }
            ?: 0).coerceAtMost(ctx)
        val maxOut = userSet?.maxOutputTokens?.takeIf { it > 0 }
            ?: remote?.maxOutputTokens?.takeIf { it > 0 }
            ?: auto.maxOutputTokens
        val autoThinking = (remote?.supportsThinking == true) || auto.supportsThinking
        val autoLevels = remote?.thinkingLevels?.takeIf { it.isNotEmpty() }
            ?: auto.thinkingLevels.ifEmpty { BASIC_LEVELS }
        val thinking = userSet?.thinking ?: autoThinking
        val levels = userSet?.thinkingLevels?.takeIf { it.isNotEmpty() } ?: autoLevels
        val image = userSet?.let { it.inputTypes == "text_image" } ?: (remote?.supportsImage == true || auto.supportsImage)
        return AiModelConfig(
            id = modelId,
            name = if (saved != null && saved.name.isNotBlank()) saved.name else modelId,
            contextTokens = ctx,
            inputTokens = inputCap,
            maxOutputTokens = maxOut.coerceAtMost(ctx),
            inputTypes = if (image) "text_image" else "text",
            thinking = thinking,
            thinkingLevels = levels,
            defaultEffort = saved?.defaultEffort.orEmpty(),
            updatedAt = saved?.updatedAt ?: 0L,
        )
    }

    /** 未保存过的手动/自动新增模型默认配置（按识别结果预填）。 */
    fun defaultConfig(modelId: String, provider: CloudProvider, remote: ModelSpec? = null): AiModelConfig =
        mergeConfig(modelId, provider, null, remote)

    /**
     * 规范化用户保存的模型配置（参考 Aiqyll「0/留空 = 跟随自动」语义）：
     * 总窗口 / 输入上限 / 输出上限允许存 0（跟随接口元数据或内置识别），合并使用时由 mergeConfig 补齐；
     * 非 0 值时保证输入/输出不超过上下文窗口。
     */
    fun normalizeSaved(modelId: String, provider: CloudProvider, config: AiModelConfig): AiModelConfig {
        val auto = detect(modelId, provider)
        val ctxSaved = config.contextTokens.coerceAtLeast(0)
        val capCtx = ctxSaved.takeIf { it > 0 } ?: auto.contextTokens
        val input = config.inputTokens.coerceIn(0, capCtx)
        val out = config.maxOutputTokens.takeIf { it > 0 }?.coerceAtMost(capCtx) ?: 0
        val levels = config.thinkingLevels.map { it.trim().lowercase(Locale.ROOT) }
            .filter { it in FULL_LEVELS }.distinct()
            .ifEmpty { if (config.thinking) BASIC_LEVELS else config.thinkingLevels }
        val effort = config.defaultEffort.trim().lowercase(Locale.ROOT)
            .takeIf { it.isNotBlank() && it != "none" && it in levels }.orEmpty()
        return config.copy(
            contextTokens = ctxSaved,
            inputTokens = input,
            maxOutputTokens = out,
            inputTypes = if (config.inputTypes == "text_image") "text_image" else "text",
            thinkingLevels = levels,
            defaultEffort = effort,
            updatedAt = System.currentTimeMillis(),
        )
    }
}

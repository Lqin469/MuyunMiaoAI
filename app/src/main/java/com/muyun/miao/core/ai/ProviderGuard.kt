package com.muyun.miao.core.ai

import com.muyun.miao.core.model.AiProvider
import java.net.URI

/**
 * API 与模型配置防呆（v0.1.53）：
 * - 统一清洗粘贴的 API Key（空格/换行/引号/Bearer 前缀）、Base URL、模型 ID 与代理；
 * - 提供可读的中文校验原因，供供应商编辑页、模型编辑页与保存前统一调用；
 * - 只做清洗与提示，不替用户编造配置。
 */
object ProviderGuard {
    private val ZERO_WIDTH = Regex("[\\u200B-\\u200D\\uFEFF]+")

    /** 清洗粘贴的 API Key：去空白/换行/零宽字符、首尾引号与「Bearer 」前缀（支持边输边清洗）。 */
    fun cleanApiKey(raw: String): String {
        var s = ZERO_WIDTH.replace(raw, "").trim()
        if (s.length >= 2 && ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'")))) {
            s = s.substring(1, s.length - 1)
        }
        s = s.replace(Regex("[\\s\\u00A0]+"), "")
        if (s.startsWith("Bearer", ignoreCase = true)) s = s.substring(6)
        return s.trim()
    }

    /** 规范化 Base URL（遵循 fullUrl 语义），返回规范化结果。 */
    fun normalizeUrl(raw: String, fullUrl: Boolean): String {
        val cleaned = ZERO_WIDTH.replace(raw, "").trim()
        return if (fullUrl) ensureUrlScheme(cleaned) else normalizeBaseUrl(cleaned)
    }

    /** Base URL 校验：返回 null 表示可用，否则返回中文原因（已自动补全协议的只返回规范化结果）。 */
    fun validateUrl(raw: String, fullUrl: Boolean): String? {
        val cleaned = ZERO_WIDTH.replace(raw, "").trim()
        if (cleaned.isBlank()) return "请填写 Base URL（如 https://api.deepseek.com/v1）"
        if (cleaned.any { it.isWhitespace() }) return "Base URL 不能包含空格或换行，请检查是否复制了多余内容"
        val normalized = normalizeUrl(cleaned, fullUrl)
        val schemeOk = normalized.startsWith("http://", ignoreCase = true) || normalized.startsWith("https://", ignoreCase = true)
        if (!schemeOk) return "Base URL 必须以 http:// 或 https:// 开头"
        val uri = runCatching { URI(normalized) }.getOrNull() ?: return "Base URL 格式不正确，请检查（如 https://api.deepseek.com/v1）"
        val host = uri.host.orEmpty()
        if (host.isBlank()) return "Base URL 缺少域名（如 https://api.deepseek.com/v1）"
        if (!host.contains('.') && !host.equals("localhost", true) && !host.matches(Regex("\\d+\\.\\d+\\.\\d+\\.\\d+"))) {
            return "Base URL 域名「$host」看起来不完整，请检查是否漏了后缀（如 .com / .cn）"
        }
        return null
    }

    /** 清洗并校验模型 ID：返回 规范化结果 to 错误原因（null 表示可用）。 */
    fun checkModelId(raw: String): Pair<String, String?> {
        val id = normalizeModelId(raw)
        if (id.isBlank()) return "" to "模型 ID 不能为空"
        if (id.length > 128) return id to "模型 ID 过长（最多 128 个字符）"
        if (id.any { it.isWhitespace() }) {
            return id to "模型 ID 不能包含空格（例如填写 deepseek-chat 而不是「DeepSeek 对话」）"
        }
        if (Regex("[\\u4e00-\\u9fff]").containsMatchIn(id)) {
            return id to "模型 ID 不能包含中文：请填写服务商提供的真实模型名（如 deepseek-chat、gpt-4o）"
        }
        if (!Regex("^[A-Za-z0-9._:/@+\\-\\[\\]]+$").matches(id)) {
            return id to "模型 ID 含有不支持的字符（仅支持字母、数字与 . _ - / : @ + [ ]）"
        }
        return id to null
    }

    /** 校验代理 host:port：空表示不使用；格式错误返回原因。 */
    fun validateProxy(raw: String): String? {
        val s = raw.trim()
        if (s.isBlank()) return null
        val idx = s.lastIndexOf(':')
        if (idx <= 0 || idx >= s.length - 1) return "代理格式应为 host:port（如 127.0.0.1:7890）"
        val host = s.substring(0, idx).trim()
        val port = s.substring(idx + 1).trim().toIntOrNull() ?: return "代理端口不是数字：${s.substring(idx + 1)}"
        if (port !in 1..65535) return "代理端口需在 1~65535 之间"
        if (host.isBlank() || host.any { it.isWhitespace() }) return "代理主机格式不正确（如 127.0.0.1:7890）"
        return null
    }

    /** 供应商保存前的完整校验：返回去重后的中文错误列表（空 = 可以保存）。 */
    fun validateProvider(provider: AiProvider): List<String> {
        val issues = mutableListOf<String>()
        if (provider.name.isBlank()) issues += "请填写供应商名称"
        validateUrl(provider.baseUrl, provider.fullUrl)?.let { issues += it }
        if (provider.apiKey.isBlank()) issues += "请填写 API Key"
        validateProxy(provider.proxy)?.let { issues += it }
        val models = (provider.models + provider.model).map { normalizeModelId(it) }.filter { it.isNotBlank() }.distinct()
        if (models.isEmpty()) issues += "请至少添加或拉取一个模型"
        else {
            val bad = models.firstOrNull { checkModelId(it).second != null }
            if (bad != null) issues += checkModelId(bad).second.orEmpty()
        }
        return issues
    }
}

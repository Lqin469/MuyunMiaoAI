// SPDX-License-Identifier: GPL-3.0
// Source: Aiqyll / AiCode V2.22 (https://github.com/jieapi/aicode, GPL-3.0)
//    参考 feature/settings/presentation/component/ProviderEditorScreen.kt 的添加/编辑供应商设计
//    （DeepSeek 一键预设、基本信息、上游格式、选项开关、模型列表、拉取模型底部弹层）
// Modified by MuyunMiaoAI 2026-12-15: 适配本项目 Compose 主题与状态管理，独立重写；v0.1.6 去除自定义面板。
package com.muyun.miao.ui.settings

import com.muyun.miao.ui.common.AppBackHandler

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ai.CloudChatService
import com.muyun.miao.core.model.CloudProvider
import com.muyun.miao.core.ai.ModelCatalog
import com.muyun.miao.core.ai.ModelFetchDebug
import com.muyun.miao.core.ai.ModelFetchException
import com.muyun.miao.core.ai.ModelMetadataCatalog
import com.muyun.miao.core.ai.ModelSpec
import com.muyun.miao.core.ai.ProviderGuard
import com.muyun.miao.core.ai.normalizeModelId
import com.muyun.miao.core.model.AiConfig
import com.muyun.miao.core.model.AiProvider
import com.muyun.miao.core.model.AiModelConfig
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoMotion
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.pressable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun parseHeaderText(text: String): Map<String, String> =
    text.lines().mapNotNull { line ->
        val idx = line.indexOf(':')
        if (idx <= 0) null else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
    }.filter { it.first.isNotBlank() }.toMap()

/**
 * 添加/编辑供应商页（参考 Aiqyll ProviderEditorScreen）：
 * 一键 DeepSeek 预设、基本信息、自定义请求头、上游格式、选项开关、模型列表与拉取模型弹层。
 */
@Composable
fun SettingsProviderEditScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    providerId: Long?,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val appContext = LocalContext.current
    // 模型元数据目录（models.dev 风格）：首屏同步加载内置目录，随后后台按镜像刷新（带重试/缓存，失败自动回退）
    remember { ModelMetadataCatalog.ensureLoaded(appContext) }
    var catalogVersion by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { ModelMetadataCatalog.ensureLoaded(appContext) }
            runCatching { ModelMetadataCatalog.refreshIfStale(appContext) }
        }
        catalogVersion++
    }
    val existing = remember(providerId) {
        providerId?.let { id -> state.providers.firstOrNull { it.id == id } }
    }
    var form by remember(providerId) {
        mutableStateOf(
            existing ?: AiProvider(
                id = 0L,
                name = "",
                protocol = CloudProvider.OPENAI,
                baseUrl = "",
                apiKey = "",
                model = "",
                models = emptyList(),
                enabled = true,
            ),
        )
    }
    // 内联模型参数弹层（初次配置供应商时即可编辑上下文/输出/思考等参数）
    var editingModel by remember { mutableStateOf<String?>(null) }
    // 拉取模型时接口附带的规格（上下文/输出/识图/思考）
    var remoteSpecs by remember { mutableStateOf<Map<String, ModelSpec>>(emptyMap()) }
    var presetApplied by remember { mutableStateOf(false) }
    var apiKeyVisible by remember { mutableStateOf(false) }
    var showHeaders by remember { mutableStateOf(false) }
    var showFormat by remember { mutableStateOf(false) }
    var showMultiKeys by remember { mutableStateOf(false) }
    var showProxy by remember { mutableStateOf(false) }
    var showManualModel by remember { mutableStateOf(false) }
    var manualModel by remember { mutableStateOf("") }
    var makeActive by remember { mutableStateOf(false) }

    // 拉取模型弹层状态
    var sheetOpen by remember { mutableStateOf(false) }
    var fetching by remember { mutableStateOf(false) }
    var fetched by remember { mutableStateOf(emptyList<String>()) }
    var fetchError by remember { mutableStateOf("") }
    var fetchDebug by remember { mutableStateOf<ModelFetchDebug?>(null) }
    var showFetchDebug by remember { mutableStateOf(false) }
    var fetchAttempt by remember { mutableStateOf(0) }
    var sheetQuery by remember { mutableStateOf("") }
    // v0.1.55：新建供应商在点击「拉取模型」前不展示任何模型（不再用预设/默认模型占位）
    var fetchClicked by remember(providerId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    /** 添加模型并自动预填参数配置（接口元数据 > 内置识别），已配置过的模型参数保持不变。 */
    fun addModel(raw: String) {
        val (m, error) = ProviderGuard.checkModelId(raw)
        if (error != null) {
            if (raw.isNotBlank()) vm.notify(error)
            return
        }
        val merged = (form.models + m).distinct()
        val cfg = ModelCatalog.mergeConfig(
            m,
            form.protocol,
            form.modelConfigs.firstOrNull { it.id == m },
            remoteSpecs[m],
        )
        val configs = form.modelConfigs.filterNot { it.id == m } + cfg
        form = form.copy(
            models = merged,
            model = form.model.ifBlank { m },
            modelConfigs = configs,
        )
    }

    fun openFetch() {
        fetchClicked = true
        sheetQuery = ""
        fetchError = ""
        fetched = emptyList()
        fetching = false
        sheetOpen = true
        val key = ProviderGuard.cleanApiKey(form.apiKey)
        val urlError = ProviderGuard.validateUrl(form.baseUrl, form.fullUrl)
        if (key.isBlank()) {
            fetchError = "请先填写 API Key（已自动去除空格与 Bearer 前缀）"
            return
        }
        if (urlError != null) {
            fetchError = urlError
            return
        }
        val base = ProviderGuard.normalizeUrl(form.baseUrl, form.fullUrl)
        if (form.apiKey != key) form = form.copy(apiKey = key)
        if (form.baseUrl != base) form = form.copy(baseUrl = base)
        fetching = true
        val cfg = AiConfig(
            provider = form.protocol,
            baseUrl = base,
            apiKey = key,
            model = form.model,
            temperature = state.temperature,
            maxTokens = state.maxTokens,
            customPrompt = state.customPrompt,
            fullUrl = form.fullUrl,
            responseApi = form.responseApi,
            cacheKey = form.cacheKey,
            fallbackKeys = if (form.multiKey) {
                form.multiKeys.lines().map { it.trim() }.filter { it.isNotBlank() }.distinct()
            } else {
                emptyList()
            },
            customHeaders = parseHeaderText(form.customHeaders),
            proxy = form.proxy.trim(),
        )
        scope.launch {
            fetchAttempt++
            val result = CloudChatService.fetchModelInfosWithDebug(cfg)
            fetching = false
            result.onSuccess { outcome ->
                val infos = outcome.models
                fetchDebug = outcome.debug
                fetched = infos.map { it.id }
                remoteSpecs = remoteSpecs + infos.mapNotNull { info -> info.spec?.let { info.id to it } }
                // 拉取模型后自动移除无效模型（不在最新清单中的已保存模型与模型配置）
                if (state.features.autoPruneModels) {
                    val list = infos.map { it.id }
                    val valid = list.toSet()
                    val removedModels = form.models.filter { it !in valid }
                    val removedConfigs = form.modelConfigs.filter { it.id !in valid }
                    if (removedModels.isNotEmpty() || removedConfigs.isNotEmpty()) {
                        val remain = form.models.filter { it in valid }
                        form = form.copy(
                            models = remain,
                            modelConfigs = form.modelConfigs.filter { it.id in valid },
                            model = form.model.takeIf { it in valid } ?: remain.firstOrNull().orEmpty(),
                        )
                        vm.notify("已自动移除 ${removedModels.size} 个无效模型")
                    }
                }
            }.onFailure { e ->
                val raw = e.message ?: "拉取模型失败"
                // v0.1.53 防呆：把常见鉴权失败翻译成可操作的说明
                fetchError = when {
                    raw.contains("401") || raw.contains("403") ||
                        raw.contains("Unauthorized", true) || raw.contains("invalid_api_key", true) ||
                        raw.contains("incorrect api key", true) ->
                        "API Key 无效或无权限：请确认 Key 复制完整、与当前服务商匹配且未过期。\n$raw"
                    else -> raw
                }
                fetchDebug = (e as? ModelFetchException)?.debug ?: ModelFetchDebug(errorDetail = raw)
            }
        }
    }

    fun saveAndBack() {
        if (form.name.isBlank() && form.baseUrl.isBlank() && form.apiKey.isBlank()) {
            onBack()
            return
        }
        // v0.1.53 防呆：保存前统一清洗并校验名称 / Base URL / API Key / 代理 / 模型列表
        val cleaned = form.copy(
            name = form.name.trim(),
            apiKey = ProviderGuard.cleanApiKey(form.apiKey),
            baseUrl = ProviderGuard.normalizeUrl(form.baseUrl, form.fullUrl),
            proxy = form.proxy.trim(),
            multiKeys = form.multiKeys.lines()
                .map { ProviderGuard.cleanApiKey(it) }
                .filter { it.isNotBlank() }
                .joinToString("\n"),
        )
        form = cleaned
        val issues = ProviderGuard.validateProvider(cleaned)
        if (issues.isNotEmpty()) {
            vm.notify(issues.first())
            return
        }
        val activate = makeActive || (providerId == null && cleaned.enabled)
        vm.saveProvider(cleaned, activate = activate)
        onBack()
    }

    AppBackHandler {
        when {
            sheetOpen -> sheetOpen = false
            editingModel != null -> editingModel = null
            else -> saveAndBack()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            // 顶栏：返回 + 标题 + 保存
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(
                    icon = Icons.Rounded.KeyboardArrowLeft,
                    contentDescription = "返回",
                    onClick = { saveAndBack() },
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (providerId == null) "添加供应商" else "编辑供应商",
                    color = palette.text,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                GlassIconButton(
                    icon = Icons.Rounded.Check,
                    contentDescription = "保存供应商",
                    onClick = { saveAndBack() },
                    tint = palette.primary,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 36.dp),
            ) {
                Spacer(Modifier.height(8.dp))

                // ---------------- 快速配置（仅新建）：DeepSeek 一键填入 ----------------
                if (providerId == null) {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressable(
                                onClick = {
                                    val defaultBase = CloudProvider.OPENAI.defaultBaseUrl
                                    form = form.copy(
                                        name = "DeepSeek",
                                        protocol = CloudProvider.OPENAI,
                                        baseUrl = defaultBase,
                                    )
                                    presetApplied = true
                                    vm.notify("已填入 DeepSeek 官方地址，填 API Key 后点「拉取模型」获取可用模型")
                                },
                                shape = RoundedCornerShape(22.dp),
                                scaleDown = 0.98f,
                            ),
                        shape = RoundedCornerShape(22.dp),
                        elevation = 4.dp,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.primary.copy(alpha = 0.09f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = MiaoIcons.Spark,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "DeepSeek",
                                    color = palette.text,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "一键填入官方地址，填 API Key 后点「拉取模型」获取可用模型",
                                    color = palette.textSub,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = if (presetApplied) Icons.Rounded.Check else Icons.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = if (presetApplied) palette.primary else palette.textSub,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                // ---------------- 基本信息 ----------------
                SettingsGroupLabel("基本信息")
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    elevation = 4.dp,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MiaoInput(
                            value = form.name,
                            onValueChange = { form = form.copy(name = it) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = "名称",
                            minHeight = 50.dp,
                            shape = RoundedCornerShape(14.dp),
                            containerColor = palette.surface.copy(alpha = 0.72f),
                        )
                        MiaoInput(
                            value = form.apiKey,
                            onValueChange = { form = form.copy(apiKey = ProviderGuard.cleanApiKey(it)) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = "API Key",
                            minHeight = 50.dp,
                            shape = RoundedCornerShape(14.dp),
                            containerColor = palette.surface.copy(alpha = 0.72f),
                            password = !apiKeyVisible,
                            trailing = {
                                Text(
                                    text = if (apiKeyVisible) "隐藏" else "显示",
                                    color = palette.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .pressable(
                                            onClick = { apiKeyVisible = !apiKeyVisible },
                                            shape = RoundedCornerShape(8.dp),
                                        )
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                )
                            },
                        )
                        Text(
                            text = "已自动去除空格、换行、引号与 Bearer 前缀，直接粘贴完整 Key 即可",
                            color = palette.textFaint,
                            fontSize = 10.5.sp,
                            lineHeight = 15.sp,
                        )
                        MiaoInput(
                            value = form.baseUrl,
                            onValueChange = { form = form.copy(baseUrl = it.replace("\n", "").replace("\r", "")) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = "Base URL",
                            minHeight = 50.dp,
                            shape = RoundedCornerShape(14.dp),
                            containerColor = palette.surface.copy(alpha = 0.72f),
                        )
                        run {
                            val urlError = if (form.baseUrl.isNotBlank()) ProviderGuard.validateUrl(form.baseUrl, form.fullUrl) else null
                            val urlPreview = ProviderGuard.normalizeUrl(form.baseUrl, form.fullUrl)
                            when {
                                urlError != null -> Text(
                                    text = "⚠ $urlError",
                                    color = palette.danger,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                )
                                form.baseUrl.isNotBlank() && urlPreview != form.baseUrl.trim() -> Text(
                                    text = "实际请求地址：$urlPreview（已自动补全协议或去除端点后缀）",
                                    color = palette.textFaint,
                                    fontSize = 10.5.sp,
                                    lineHeight = 15.sp,
                                )
                                form.baseUrl.isBlank() -> Text(
                                    text = "例如 https://api.deepseek.com/v1（缺少协议会自动补 https://）",
                                    color = palette.textFaint,
                                    fontSize = 10.5.sp,
                                    lineHeight = 15.sp,
                                )
                            }
                        }
                        if (form.multiKey) {
                            MiaoInput(
                                value = form.multiKeys,
                                onValueChange = { form = form.copy(multiKeys = it) },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = "多 Key 列表（每行一个附加 Key，主 Key 填在上方）",
                                singleLine = false,
                                minHeight = 76.dp,
                                shape = RoundedCornerShape(14.dp),
                                containerColor = palette.surface.copy(alpha = 0.72f),
                                textStyle = TextStyle(fontSize = 13.sp, lineHeight = 20.sp),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    EditDivider()
                    OptionRow(
                        title = "自定义请求头",
                        subtitle = if (form.customHeaders.isBlank()) {
                            "完全覆盖该供应商请求的同名默认添加请求头"
                        } else {
                            "已配置 ${parseHeaderText(form.customHeaders).size} 条，点击修改"
                        },
                        trailingText = if (form.customHeaders.isBlank()) "" else "管理",
                        onClick = { showHeaders = !showHeaders },
                    )
                    if (showHeaders) {
                        MiaoInput(
                            value = form.customHeaders,
                            onValueChange = { form = form.copy(customHeaders = it) },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            placeholder = "每行 Header: Value，支持 {{API_KEY}} / {{SESSION_ID}}",
                            singleLine = false,
                            minHeight = 78.dp,
                            shape = RoundedCornerShape(14.dp),
                            containerColor = palette.surface.copy(alpha = 0.72f),
                            textStyle = TextStyle(fontSize = 13.sp, lineHeight = 20.sp),
                        )
                    }
                    EditDivider()
                    OptionRow(
                        title = "上游格式",
                        trailingText = form.protocol.label,
                        onClick = { showFormat = !showFormat },
                    )
                    if (showFormat) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CloudProvider.entries.forEach { p ->
                                PillChip(
                                    text = p.label,
                                    selected = form.protocol == p,
                                    onClick = {
                                        if (form.protocol != p) {
                                            val oldDefault = form.protocol.defaultBaseUrl
                                            val newBase = if (form.baseUrl.isBlank() || form.baseUrl.trimEnd('/') == oldDefault) p.defaultBaseUrl else form.baseUrl
                                            form = form.copy(protocol = p, baseUrl = newBase)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))

                // ---------------- 选项 ----------------
                SettingsGroupLabel("选项")
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    elevation = 4.dp,
                    contentPadding = PaddingValues(14.dp),
                ) {
                    OptionSwitchRow(
                        title = "已启用",
                        checked = form.enabled,
                        onCheckedChange = { form = form.copy(enabled = it) },
                    )
                    EditDivider()
                    OptionSwitchRow(
                        title = "完整 URL",
                        subtitle = "Base URL 即完整请求地址，不自动拼接默认路径",
                        checked = form.fullUrl,
                        onCheckedChange = { form = form.copy(fullUrl = it) },
                    )
                    if (form.protocol == CloudProvider.OPENAI) {
                        EditDivider()
                        OptionSwitchRow(
                            title = "Response API（新版）",
                            subtitle = "OpenAI 使用 Responses API（/responses）",
                            checked = form.responseApi,
                            onCheckedChange = { form = form.copy(responseApi = it) },
                        )
                    }
                    if (form.protocol == CloudProvider.OPENAI) {
                        EditDivider()
                        OptionSwitchRow(
                            title = "OpenAI 兼容缓存键",
                            subtitle = "为请求携带 prompt_cache_key 缓存键",
                            checked = form.cacheKey,
                            onCheckedChange = { form = form.copy(cacheKey = it) },
                        )
                    }
                    EditDivider()
                    OptionSwitchRow(
                        title = "多 Key 模式",
                        subtitle = "同一供应商下配多个 Key，密钥不可用时自动切换并重发",
                        checked = form.multiKey,
                        onCheckedChange = { form = form.copy(multiKey = it) },
                    )
                    EditDivider()
                    OptionRow(
                        title = "网络代理",
                        trailingText = if (form.proxy.isBlank()) "未启用" else form.proxy,
                        onClick = { showProxy = !showProxy },
                    )
                    if (showProxy) {
                        MiaoInput(
                            value = form.proxy,
                            onValueChange = { form = form.copy(proxy = it) },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            placeholder = "host:port 或 http://host:port（留空关闭）",
                            minHeight = 46.dp,
                            shape = RoundedCornerShape(14.dp),
                            containerColor = palette.surface.copy(alpha = 0.72f),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))

                // ---------------- 模型（N） + 拉取模型 ----------------
                val showModelList = providerId != null || fetchClicked || form.models.isNotEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (showModelList) "模型（${form.models.size}）" else "模型配置",
                        color = palette.textSub,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        modifier = Modifier
                            .pressable(onClick = { openFetch() }, shape = RoundedCornerShape(10.dp), scaleDown = 0.93f)
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = palette.textSub,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = "拉取模型",
                            color = palette.textSub,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                if (showModelList && form.models.isNotEmpty()) {
                    Text(
                        text = "点模型行配置名称、上下文/输出上限与思考强度；右侧「使用」切换当前模型",
                        color = palette.textFaint,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))

                if (!showModelList) {
                    // 点击「拉取模型」之前不显示任何模型（连模型数量与列表都不展示）
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        elevation = 3.dp,
                        contentPadding = PaddingValues(20.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "尚未拉取模型",
                                color = palette.textSub,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "填写 API Key 后点右上角「拉取模型」获取可用模型",
                                color = palette.textFaint,
                                fontSize = 12.sp,
                            )
                        }
                    }
                } else if (form.models.isEmpty()) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        elevation = 3.dp,
                        contentPadding = PaddingValues(20.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "没有可用模型",
                                color = palette.textSub,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "服务商返回列表为空或均未添加，可重新拉取或手动添加模型名",
                                color = palette.textFaint,
                                fontSize = 12.sp,
                            )
                        }
                    }
                } else {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        elevation = 4.dp,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        form.models.forEachIndexed { index, m ->
                            val selected = form.model == m
                            val cfg = remember(m, form.protocol, form.modelConfigs, remoteSpecs, catalogVersion) {
                                ModelCatalog.mergeConfig(
                                    m,
                                    form.protocol,
                                    form.modelConfigs.firstOrNull { it.id == m },
                                    remoteSpecs[m],
                                )
                            }
                            val cfgInfo = buildList {
                                add("上下文 ${formatTokensShort(cfg.contextTokens).ifBlank { "—" }}")
                                if (cfg.inputTokens > 0) add("输入 ${formatTokensShort(cfg.inputTokens)}")
                                add("输出 ${formatTokensShort(cfg.maxOutputTokens).ifBlank { "—" }}")
                                add(if (cfg.supportsImage) "识图" else "文本")
                                if (cfg.thinking) add("思考")
                            }.joinToString(" · ")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressable(
                                        onClick = { editingModel = m },
                                        shape = RoundedCornerShape(14.dp),
                                        scaleDown = 0.99f,
                                    )
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (selected) Icons.Rounded.CheckCircle else MiaoIcons.CircleOutline,
                                    contentDescription = if (selected) "当前模型" else "选择模型",
                                    tint = if (selected) palette.primary else palette.textFaint,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                // v0.1.45：长模型名/参数摘要不再截断，文本区可左右滑动查看完整内容
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                ) {
                                    Text(
                                        text = cfg.displayName,
                                        color = if (selected) palette.primary else palette.text,
                                        fontSize = 14.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                    if (cfg.name.isNotBlank() && cfg.name != m) {
                                        Spacer(Modifier.height(1.dp))
                                        Text(
                                            text = m,
                                            color = palette.textFaint,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                    Spacer(Modifier.height(1.dp))
                                    Text(
                                        text = cfgInfo,
                                        color = palette.textSub,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                                // 右侧小胶囊负责设为当前模型；整行点击打开参数弹层
                                Box(
                                    modifier = Modifier
                                        .pressable(
                                            onClick = {
                                                form = form.copy(model = m)
                                                makeActive = true
                                            },
                                            shape = RoundedCornerShape(999.dp),
                                            scaleDown = 0.92f,
                                        )
                                        .background(
                                            if (selected) palette.primary.copy(alpha = 0.12f)
                                            else palette.text.copy(alpha = 0.05f),
                                            RoundedCornerShape(999.dp),
                                        )
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (selected) "当前" else "使用",
                                        color = if (selected) palette.primary else palette.textSub,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .pressable(
                                            onClick = {
                                                val remain = form.models - m
                                                form = form.copy(
                                                    models = remain,
                                                    modelConfigs = form.modelConfigs.filterNot { it.id == m },
                                                    model = if (form.model == m) remain.firstOrNull().orEmpty() else form.model,
                                                )
                                            },
                                            shape = CircleShape,
                                            scaleDown = 0.85f,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "移除模型",
                                        tint = palette.textFaint,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            if (index < form.models.lastIndex) EditDivider()
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressable(onClick = { showManualModel = !showManualModel }, shape = RoundedCornerShape(12.dp), scaleDown = 0.98f)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "手动添加模型",
                        color = palette.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                if (showManualModel) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiaoInput(
                            value = manualModel,
                            onValueChange = { manualModel = it },
                            modifier = Modifier.weight(1f),
                            placeholder = "输入模型名，多个用逗号/空格/换行分隔（如 deepseek-chat, deepseek-reasoner）",
                            minHeight = 46.dp,
                            shape = RoundedCornerShape(14.dp),
                            containerColor = palette.surface.copy(alpha = 0.72f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .height(46.dp)
                                .pressable(
                                    onClick = {
                                        // v0.3.12：同一 API 配置支持一次手动添加多个子模型（逗号/顿号/空格/换行分隔）
                                        val names = manualModel
                                            .split(',', '，', '、', ';', '；', '\n', ' ')
                                            .map { it.trim() }
                                            .filter { it.isNotBlank() }
                                            .distinct()
                                        if (names.isNotEmpty()) {
                                            names.forEach { addModel(it) }
                                            manualModel = ""
                                            if (names.size > 1) vm.notify("已添加 ${names.size} 个子模型到同一 API 配置")
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    scaleDown = 0.94f,
                                )
                                .background(palette.primary.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                                .border(1.dp, palette.primary.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "添加",
                                color = palette.primary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                PrimaryButton(
                    text = if (providerId == null) "添加供应商" else "保存供应商",
                    icon = Icons.Rounded.Check,
                    onClick = { saveAndBack() },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (providerId != null) {
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressable(
                                onClick = {
                                    vm.deleteProvider(providerId)
                                    onBack()
                                },
                                shape = RoundedCornerShape(14.dp),
                                scaleDown = 0.97f,
                            )
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "删除供应商",
                            color = palette.danger,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        // ---------------- 拉取模型底部弹层（参考截图 4） ----------------
        val newAvailable = fetched.filter { it !in form.models }
        AnimatedVisibility(
            visible = sheetOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(MiaoMotion.QUICK_MS)),
            exit = fadeOut(tween(MiaoMotion.QUICK_MS)),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x66101420))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { sheetOpen = false },
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(palette.surface)
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(bottom = 18.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .size(width = 38.dp, height = 4.dp)
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.text.copy(alpha = 0.22f)),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(top = 14.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "拉取模型",
                            color = palette.text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        if (!fetching && fetchError.isBlank() && newAvailable.isNotEmpty()) {
                            Text(
                                text = "全部添加",
                                color = palette.primary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .pressable(
                                        onClick = {
                                            newAvailable.forEach { addModel(it) }
                                            vm.notify("已添加 ${newAvailable.size} 个模型，并已自动识别模型参数")
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        scaleDown = 0.93f,
                                    )
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                    MiaoInput(
                        value = sheetQuery,
                        onValueChange = { sheetQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        placeholder = "输入模型名称筛选",
                        minHeight = 42.dp,
                        shape = RoundedCornerShape(999.dp),
                        containerColor = palette.text.copy(alpha = 0.05f),
                        textStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
                        leading = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = palette.textFaint,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        trailing = if (sheetQuery.isNotEmpty()) {
                            {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .pressable(onClick = { sheetQuery = "" }, shape = CircleShape, scaleDown = 0.86f),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "清空筛选",
                                        tint = palette.textFaint,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(palette.surface.copy(alpha = 0.72f))
                            .border(1.dp, palette.hairline, RoundedCornerShape(20.dp))
                            .heightIn(min = 330.dp)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        when {
                            fetching -> Column(
                                modifier = Modifier.fillMaxWidth().height(310.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = palette.primary,
                                    strokeWidth = 2.5.dp,
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(text = "正在拉取模型…", color = palette.textSub, fontSize = 13.sp)
                            }
                            fetchError.isNotBlank() -> Column(
                                modifier = Modifier.fillMaxWidth().height(310.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .pressable(
                                            onClick = {
                                                if (fetchDebug != null) showFetchDebug = true else vm.notify(fetchError)
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            scaleDown = 0.96f,
                                        )
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = palette.danger,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = fetchError.take(180),
                                        color = palette.danger,
                                        fontSize = 13.5.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f, fill = false),
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (fetchDebug != null) {
                                        Spacer(Modifier.width(3.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowRight,
                                            contentDescription = "查看拉取调试信息",
                                            tint = palette.textFaint.copy(alpha = 0.6f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .pressable(
                                            onClick = { openFetch() },
                                            shape = RoundedCornerShape(999.dp),
                                            scaleDown = 0.94f,
                                        )
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(palette.primary.copy(alpha = 0.12f))
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = palette.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("重试拉取", color = palette.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                if (fetchDebug != null) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "点错误信息查看调试详情（地址/状态码/耗时/响应）",
                                        color = palette.textFaint,
                                        fontSize = 10.5.sp,
                                    )
                                }
                            }
                            fetched.isEmpty() -> Box(
                                modifier = Modifier.fillMaxWidth().height(310.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(text = "服务商没有返回可用模型", color = palette.textSub, fontSize = 13.sp)
                            }
                            else -> {
                                val filtered = fetched.filter { it.contains(sheetQuery.trim(), ignoreCase = true) }
                                if (filtered.isEmpty()) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().height(310.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(text = "没有匹配的模型", color = palette.textSub, fontSize = 13.sp)
                                    }
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                                    ) {
                                        items(filtered, key = { it }) { m ->
                                            val added = m in form.models
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .pressable(
                                                        enabled = !added,
                                                        onClick = { addModel(m) },
                                                        shape = RoundedCornerShape(12.dp),
                                                        scaleDown = 0.98f,
                                                    )
                                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = m,
                                                    color = if (added) palette.textFaint else palette.text,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                if (added) {
                                                    Text(
                                                        text = "已添加",
                                                        color = palette.primary,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Medium,
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Add,
                                                        contentDescription = "添加模型",
                                                        tint = palette.primary,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---------------- 拉取模型调试信息（参考 Aiqyll 调试信息：地址/状态码/耗时/请求头/响应预览） ----------------
        val debug = fetchDebug
        if (showFetchDebug && debug != null) {
            val clipboard = LocalClipboardManager.current
            val detailText = buildString {
                appendLine("请求地址：${debug.requestUrl.ifBlank { "（未发出请求）" }}")
                appendLine("HTTP 状态：${if (debug.responseCode > 0) debug.responseCode else "无响应（网络异常）"}")
                appendLine("耗时：${debug.latencyMs} ms")
                appendLine("请求次数：${debug.attempts}")
                if (debug.requestHeaders.isNotEmpty()) {
                    appendLine("请求头：")
                    debug.requestHeaders.forEach { (k, v) -> appendLine("  $k: $v") }
                }
                if (debug.errorDetail.isNotBlank()) appendLine("错误详情：\n${debug.errorDetail}")
                if (debug.responsePreview.isNotBlank()) appendLine("响应预览：\n${debug.responsePreview}")
            }
            AlertDialog(
                onDismissRequest = { showFetchDebug = false },
                containerColor = palette.surface,
                shape = RoundedCornerShape(24.dp),
                title = { Text("拉取模型调试信息", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            text = detailText.take(4000),
                            color = palette.textSub,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(detailText))
                        vm.notify("已复制拉取调试信息")
                    }) {
                        Text("复制详情", color = palette.primary, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showFetchDebug = false
                        openFetch()
                    }) {
                        Text("重试", color = palette.primary)
                    }
                },
            )
        }

        // ---------------- 模型参数内联弹层（初次配置供应商时即可设置上下文/输出/思考强度等） ----------------
        val editing = editingModel
        if (editing != null) {
            ModelConfigSheet(
                modelId = editing,
                protocol = form.protocol,
                initial = form.modelConfigs.firstOrNull { it.id == editing },
                onDismiss = { editingModel = null },
                onMessage = { vm.notify(it) },
                onSave = { cfg ->
                    val clean = vm.normalizeModelConfig(form.protocol, cfg)
                    form = form.copy(
                        modelConfigs = form.modelConfigs.filterNot { it.id == editing } + clean,
                        model = if (form.model.isBlank()) editing else form.model,
                    )
                    editingModel = null
                    vm.notify("已保存「$editing」的模型参数")
                },
            )
        }
    }
}

@Composable
private fun EditDivider() {
    val palette = MiaoColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .height(1.dp)
            .background(palette.hairline),
    )
}

@Composable
private fun OptionSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = palette.textFaint,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        MiaoSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun OptionRow(
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    trailingText: String? = null,
    showChevron: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick, shape = RoundedCornerShape(12.dp), scaleDown = 0.99f)
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = palette.textFaint,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
        }
        if (!trailingText.isNullOrEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailingText,
                color = palette.textSub,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(6.dp))
            trailing()
        } else if (showChevron) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.textFaint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

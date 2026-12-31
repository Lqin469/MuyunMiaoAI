// 参考 dsh-Go 渠道详情页设计（provider_detail_page）：标题 + 编辑铅笔、连接卡、测试连接、
// 模型列表（点击编辑模型）与删除渠道；Compose 代码独立实现。
package com.muyun.miao.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ai.CloudChatService
import com.muyun.miao.core.model.CloudProvider
import com.muyun.miao.core.ai.ModelCatalog
import com.muyun.miao.core.model.AiConfig
import com.muyun.miao.core.model.AiProvider
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.GlassIconButton
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoIcons
import com.muyun.miao.core.ui.SectionLabel
import com.muyun.miao.core.ui.pressable
import kotlinx.coroutines.launch

private fun detailHostOf(baseUrl: String): String {
    val raw = baseUrl.trim()
    if (raw.isEmpty()) return "未填写地址"
    val host = runCatching { java.net.URI(raw).host }.getOrNull()
    return host?.takeIf { it.isNotBlank() }
        ?: raw.removePrefix("https://").removePrefix("http://").substringBefore("/").ifBlank { raw }
}

private fun detailProtocolShort(protocol: CloudProvider): String = when (protocol) {
    CloudProvider.OPENAI -> "OpenAI"
    CloudProvider.ANTHROPIC -> "Anthropic"
    CloudProvider.GEMINI -> "Gemini"
}

private fun detailParseKeys(text: String): List<String> =
    text.split('\n', ',', '，', ';').map { it.trim() }.filter { it.isNotBlank() }.distinct()

private fun detailParseHeaders(text: String): Map<String, String> =
    text.lines().mapNotNull { line ->
        val idx = line.indexOf(':')
        if (idx <= 0) null else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
    }.filter { it.first.isNotBlank() }.toMap()

@Composable
fun SettingsProviderDetailScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    providerId: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onEditModel: (String) -> Unit,
) {
    val palette = MiaoColors.current
    val provider = state.providers.firstOrNull { it.id == providerId }
    if (provider == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            GlassIconButton(
                icon = Icons.Rounded.KeyboardArrowLeft,
                contentDescription = "返回",
                onClick = onBack,
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = "供应商不存在或已被删除",
                color = palette.textSub,
                fontSize = 14.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
        return
    }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf("") }
    var testOk by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun runTest() {
        if (testing) return
        if (provider.baseUrl.isBlank() || provider.apiKey.isBlank()) {
            testOk = false
            testResult = "请先填写 Base URL 与 API Key"
            return
        }
        testing = true
        testResult = ""
        val cfg = AiConfig(
            provider = provider.protocol,
            baseUrl = provider.baseUrl,
            apiKey = provider.apiKey,
            model = provider.model.ifBlank { provider.models.firstOrNull().orEmpty() },
            temperature = state.temperature,
            maxTokens = state.maxTokens,
            customPrompt = state.customPrompt,
            fullUrl = provider.fullUrl,
            responseApi = provider.responseApi,
            cacheKey = provider.cacheKey,
            fallbackKeys = if (provider.multiKey) detailParseKeys(provider.multiKeys) else emptyList(),
            customHeaders = detailParseHeaders(provider.customHeaders),
            proxy = provider.proxy,
        )
        scope.launch {
            val result = CloudChatService.fetchModels(cfg)
            testing = false
            result.onSuccess { list ->
                testOk = true
                testResult = "连接成功 · 发现 ${list.size} 个模型"
                val removed = vm.pruneProviderModels(provider.id, list)
                if (removed > 0) testResult += " · 已自动移除 $removed 个无效模型"
            }.onFailure { e ->
                testOk = false
                testResult = "连接失败：${e.message ?: "未知错误"}"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        // 顶栏：返回 + 编辑
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(
                icon = Icons.Rounded.KeyboardArrowLeft,
                contentDescription = "返回",
                onClick = onBack,
            )
            Spacer(Modifier.weight(1f))
            GlassIconButton(
                icon = Icons.Rounded.Edit,
                contentDescription = "编辑供应商",
                onClick = onEdit,
            )
        }
        Spacer(Modifier.height(8.dp))

        // Hero：图标 + 名称 + 状态
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.primary.copy(alpha = 0.09f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiaoIcons.Spark,
                    contentDescription = null,
                    tint = palette.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = provider.name.ifBlank { "未命名供应商" },
                    color = palette.text,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (provider.isConfigured) palette.success else palette.warning),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${if (provider.isConfigured) "可用" else "未配置"} · ${detailHostOf(provider.baseUrl)}",
                        color = palette.textSub,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // 统计：模型数 / 协议
        Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            Column {
                Text(
                    text = provider.models.size.toString(),
                    color = palette.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(text = "模型", color = palette.textFaint, fontSize = 11.sp)
            }
            Column {
                Text(
                    text = detailProtocolShort(provider.protocol),
                    color = palette.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(text = "协议", color = palette.textFaint, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(20.dp))

        // ---------------- 连接 ----------------
        SectionLabel("连接")
        Spacer(Modifier.height(8.dp))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            elevation = 4.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Text(text = "Base URL", color = palette.textSub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                text = provider.baseUrl.ifBlank { "未填写" },
                color = palette.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            DetailDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressable(onClick = onEdit, shape = RoundedCornerShape(10.dp), scaleDown = 0.99f)
                    .padding(vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "API Key",
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (provider.apiKey.isBlank()) "未配置" else "已保存",
                    color = if (provider.apiKey.isBlank()) palette.warning else palette.textSub,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = palette.textFaint,
                    modifier = Modifier.size(18.dp),
                )
            }
            DetailDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressable(onClick = { runTest() }, shape = RoundedCornerShape(10.dp), scaleDown = 0.99f)
                    .padding(vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "测试连接",
                        color = palette.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    if (testResult.isNotBlank() && !testing) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = testResult,
                            color = if (testOk) palette.success else palette.danger,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                        )
                    } else if (testing) {
                        Spacer(Modifier.height(3.dp))
                        Text(text = "正在检测模型列表…", color = palette.textFaint, fontSize = 11.sp)
                    }
                }
                if (testing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = palette.primary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "测试连接",
                        tint = palette.textSub,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))

        // ---------------- 模型列表 ----------------
        SectionLabel("模型 · ${provider.models.size}")
        Spacer(Modifier.height(8.dp))
        if (provider.models.isEmpty()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                elevation = 3.dp,
                contentPadding = PaddingValues(18.dp),
            ) {
                Text(
                    text = "还没有模型。点右上角编辑供应商，拉取模型或手动添加。",
                    color = palette.textSub,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
        } else {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                elevation = 4.dp,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                provider.models.forEachIndexed { index, modelId ->
                    val config = ModelCatalog.mergeConfig(
                        modelId,
                        provider.protocol,
                        provider.modelConfigs.firstOrNull { it.id == modelId },
                    )
                    val parts = buildList {
                        if (config.name.isNotBlank() && config.name != modelId) add(modelId)
                        if (config.contextTokens > 0) add("上下文 ${formatTokensShort(config.contextTokens)}")
                        add(if (config.supportsImage) "识图" else "文本")
                        if (config.thinking) add("思考")
                        if (config.maxOutputTokens > 0) add("输出 ${formatTokensShort(config.maxOutputTokens)}")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressable(
                                onClick = { onEditModel(modelId) },
                                shape = RoundedCornerShape(14.dp),
                                scaleDown = 0.98f,
                            )
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.primary.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = MiaoIcons.Spark,
                                contentDescription = null,
                                tint = palette.primary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = config.displayName,
                                color = palette.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = parts.joinToString(" · ").ifBlank { "点击编辑模型参数" },
                                color = palette.textFaint,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowRight,
                            contentDescription = "编辑模型",
                            tint = palette.textFaint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (index < provider.models.lastIndex) DetailDivider()
                }
            }
        }
        Spacer(Modifier.height(22.dp))

        // 删除渠道
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(onClick = { showDeleteConfirm = true }, shape = RoundedCornerShape(14.dp), scaleDown = 0.97f)
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = null,
                tint = palette.danger,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "删除渠道",
                color = palette.danger,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.height(28.dp))
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(text = "删除供应商") },
            text = {
                Text(
                    text = "将删除「${provider.name.ifBlank { "未命名供应商" }}」及其 ${provider.models.size} 个模型配置，此操作不可撤销。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        vm.deleteProvider(provider.id)
                        onBack()
                    },
                ) {
                    Text(text = "删除", color = palette.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(text = "取消")
                }
            },
        )
    }
}

@Composable
private fun DetailDivider() {
    val palette = MiaoColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(palette.hairline),
    )
}

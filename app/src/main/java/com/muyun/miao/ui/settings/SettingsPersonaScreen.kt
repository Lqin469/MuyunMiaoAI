package com.muyun.miao.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ai.ReplyTextSanitizer
import com.muyun.miao.core.device.MiaoSpeech
import com.muyun.miao.core.device.MiaoVoice
import com.muyun.miao.core.model.DEFAULT_PERSONA_PROMPT
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.pressable

/**
 * v0.1.91「个性」设置页：
 * - 自定义 AI 回复时对用户的称呼（保存后写入用户记忆并在系统提示中按配置注入，留空不添加固定称呼）；
 * v0.1.92 扩展：
 * - 设置语音播报声音（系统 TTS 声音列表）、导入自定义播报声音文件（替换系统合成播放）；
 * - 修改内置默认提示词，进行更细致的角色/语气/回答规则配置。
 */
@Composable
fun SettingsPersonaScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val savedAlias = ReplyTextSanitizer.sanitizeNickname(state.userMemory.nickname)
    // 以已保存称呼为 key：保存成功或其它页面修改后同步输入框
    var alias by remember(savedAlias) { mutableStateOf(savedAlias) }
    val pending = ReplyTextSanitizer.sanitizeNickname(alias)
    val dirty = pending != savedAlias

    val persona = state.persona
    var showVoices by remember { mutableStateOf(false) }
    var voices by remember { mutableStateOf<List<MiaoVoice.VoiceOption>>(emptyList()) }
    var loadingVoices by remember { mutableStateOf(false) }
    val voiceFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "导入声音"
            vm.importPersonaVoice(uri, name)
        }
    }

    val defaultPrompt = DEFAULT_PERSONA_PROMPT
    val savedPrompt = persona.basePrompt.ifBlank { defaultPrompt }
    var promptDraft by remember(persona.basePrompt) { mutableStateOf(savedPrompt) }
    val promptDirty = promptDraft.trim() != savedPrompt.trim()

    // v0.1.94：内置语音识别配置（系统优先失败自动切换录音转写 / 始终内置 / 仅系统）
    var speechEngine by remember(state.features.speechEngine) {
        mutableStateOf(state.features.speechEngine.ifBlank { MiaoSpeech.ENGINE_AUTO })
    }
    var asrBase by remember(state.features.asrBaseUrl) { mutableStateOf(state.features.asrBaseUrl) }
    var asrKey by remember(state.features.asrApiKey) { mutableStateOf(state.features.asrApiKey) }
    var asrModel by remember(state.features.asrModel) { mutableStateOf(state.features.asrModel) }
    val draftResolved = MiaoSpeech.resolveConfig(
        state.features.copy(
            speechEngine = speechEngine,
            asrBaseUrl = asrBase,
            asrApiKey = asrKey,
            asrModel = asrModel,
        ),
        state.config,
    )

    SettingsPage(
        title = "个性与语音",
        subtitle = "称呼 · 语音识别 · 语音播报 · 默认提示词",
        onBack = onBack,
    ) {
        // —— 称呼 ——
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Text(
                text = "AI 对你的称呼",
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "设置后 AI 会在回复中按该称呼与你交流；留空则不添加固定称呼。",
                color = palette.textFaint,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            Spacer(Modifier.height(12.dp))
            MiaoInput(
                value = alias,
                onValueChange = { if (it.length <= 32) alias = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "例如：小林、老板（留空 = 不添加固定称呼）",
                singleLine = true,
                minHeight = 46.dp,
                shape = RoundedCornerShape(16.dp),
                containerColor = palette.surface.copy(alpha = 0.72f),
                leading = {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = palette.textFaint,
                        modifier = Modifier.size(18.dp),
                    )
                },
                trailing = if (alias.isNotEmpty()) {
                    {
                        Text(
                            text = "清空",
                            color = palette.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .pressable(
                                    onClick = { alias = "" },
                                    shape = RoundedCornerShape(8.dp),
                                    scaleDown = 0.92f,
                                )
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                } else null,
            )
            Spacer(Modifier.height(12.dp))
            val previewShape = RoundedCornerShape(14.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(previewShape)
                    .background(palette.primary.copy(alpha = 0.08f))
                    .border(1.dp, palette.primary.copy(alpha = 0.18f), previewShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "效果预览", color = palette.textFaint, fontSize = 11.sp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (pending.isBlank()) {
                        "未设置称呼：AI 回复不会添加固定称呼"
                    } else {
                        "AI 会称呼你为「$pending」"
                    },
                    color = if (pending.isBlank()) palette.textSub else palette.primary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
            }
            if (savedAlias.isNotBlank() && dirty) {
                Spacer(Modifier.height(8.dp))
                Text(text = "当前已保存：$savedAlias", color = palette.textFaint, fontSize = 11.sp)
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(
                text = if (pending.isBlank()) "保存（不设置称呼）" else "保存个性",
                icon = Icons.Rounded.Check,
                onClick = { vm.setPersonaAlias(alias) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(14.dp))

        // —— 语音识别（内置） ——
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Text(
                text = "语音识别（内置）",
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "系统语音服务不可用（如错误码 5）时，使用应用内录音并调用兼容 OpenAI 的 /audio/transcriptions 转写接口（SiliconFlow SenseVoice、OpenAI whisper、Groq 等），不依赖系统语音服务。",
                color = palette.textFaint,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PillChip(
                    text = "自动",
                    selected = speechEngine == MiaoSpeech.ENGINE_AUTO,
                    onClick = { speechEngine = MiaoSpeech.ENGINE_AUTO },
                )
                PillChip(
                    text = "仅内置转写",
                    selected = speechEngine == MiaoSpeech.ENGINE_BUILTIN,
                    onClick = { speechEngine = MiaoSpeech.ENGINE_BUILTIN },
                )
                PillChip(
                    text = "仅系统",
                    selected = speechEngine == MiaoSpeech.ENGINE_SYSTEM,
                    onClick = { speechEngine = MiaoSpeech.ENGINE_SYSTEM },
                )
            }
            Spacer(Modifier.height(10.dp))
            MiaoInput(
                value = asrBase,
                onValueChange = { if (it.length <= 240) asrBase = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "转写接口地址，如 https://api.siliconflow.cn/v1（留空复用当前 AI 配置）",
                singleLine = true,
                minHeight = 44.dp,
                shape = RoundedCornerShape(14.dp),
                containerColor = palette.surface.copy(alpha = 0.72f),
            )
            Spacer(Modifier.height(8.dp))
            MiaoInput(
                value = asrKey,
                onValueChange = { if (it.length <= 240) asrKey = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "转写接口 API Key（留空复用当前 AI Key）",
                singleLine = true,
                minHeight = 44.dp,
                shape = RoundedCornerShape(14.dp),
                containerColor = palette.surface.copy(alpha = 0.72f),
            )
            Spacer(Modifier.height(8.dp))
            MiaoInput(
                value = asrModel,
                onValueChange = { if (it.length <= 80) asrModel = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "转写模型（留空自动：SiliconFlow=FunAudioLLM/SenseVoiceSmall，其它=whisper-1）",
                singleLine = true,
                minHeight = 44.dp,
                shape = RoundedCornerShape(14.dp),
                containerColor = palette.surface.copy(alpha = 0.72f),
            )
            Spacer(Modifier.height(8.dp))
            val statusShape = RoundedCornerShape(14.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(statusShape)
                    .background(palette.primary.copy(alpha = 0.07f))
                    .border(1.dp, palette.primary.copy(alpha = 0.16f), statusShape)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Text(
                    text = when (speechEngine) {
                        MiaoSpeech.ENGINE_BUILTIN -> "当前：始终使用内置录音转写"
                        MiaoSpeech.ENGINE_SYSTEM -> "当前：仅使用系统语音识别"
                        else -> "当前：系统优先，系统不可用时自动切换内置录音转写"
                    },
                    color = palette.primary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (draftResolved.builtInReady) {
                        "内置转写已就绪：${MiaoSpeech.asrEndpoint(draftResolved.baseUrl)} · 模型 ${draftResolved.model}"
                    } else {
                        "内置转写未就绪：请填写支持 /audio/transcriptions 的接口地址与 Key（DeepSeek 文本接口不支持语音转写）"
                    },
                    color = if (draftResolved.builtInReady) palette.textSub else palette.danger,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                )
            }
            Spacer(Modifier.height(10.dp))
            PrimaryButton(
                text = "保存语音识别设置",
                icon = Icons.Rounded.Check,
                onClick = { vm.setSpeechConfig(speechEngine, asrBase, asrKey, asrModel) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(14.dp))

        // —— 语音播报声音 ——
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Text(
                text = "语音播报声音",
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "选择系统播报声音，或导入一段音频作为自定义播报声音（导入后优先播放该音频，替代系统 TTS 合成）。",
                color = palette.textFaint,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            Spacer(Modifier.height(10.dp))
            val voiceShape = RoundedCornerShape(14.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(voiceShape)
                    .background(palette.primary.copy(alpha = 0.07f))
                    .border(1.dp, palette.primary.copy(alpha = 0.16f), voiceShape)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Text(
                    text = when {
                        persona.importedVoicePath.isNotBlank() -> "已导入：${persona.importedVoiceName.ifBlank { "自定义声音" }}"
                        persona.voiceName.isNotBlank() -> "系统声音：${persona.voiceName}"
                        else -> "跟随系统（简体中文优先）"
                    },
                    color = palette.primary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                )
                if (persona.importedVoicePath.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "当前已启用导入声音；清除后恢复系统 TTS。",
                        color = palette.textFaint,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillChip(
                    text = if (loadingVoices) "读取声音中…" else if (showVoices) "收起声音列表" else "选择系统声音",
                    selected = showVoices,
                    onClick = {
                        if (showVoices) {
                            showVoices = false
                        } else if (loadingVoices) {
                            Unit
                        } else {
                            loadingVoices = true
                            // 查询系统 TTS 声音（中文优先），结果回到主线程更新
                            MiaoVoice.queryVoices(context) { list ->
                                loadingVoices = false
                                voices = list
                                showVoices = list.isNotEmpty()
                                if (list.isEmpty()) {
                                    Toast.makeText(context, "未读取到系统语音声音，请确认系统 TTS 引擎可用", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                )
                PillChip(
                    text = "导入声音文件",
                    selected = false,
                    onClick = {
                        runCatching { voiceFilePicker.launch(arrayOf("audio/*")) }
                            .onFailure { Toast.makeText(context, "无法打开文件选择器", Toast.LENGTH_SHORT).show() }
                    },
                )
                if (persona.importedVoicePath.isNotBlank()) {
                    PillChip(
                        text = "清除导入",
                        selected = false,
                        onClick = { vm.clearImportedPersonaVoice() },
                    )
                }
            }
            if (showVoices && voices.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                val listShape = RoundedCornerShape(14.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(listShape)
                        .background(palette.surface.copy(alpha = 0.72f))
                        .border(1.dp, palette.hairline, listShape),
                ) {
                    VoiceRow(
                        title = "跟随系统（默认）",
                        subtitle = "优先简体中文，自动选择系统声音",
                        selected = persona.voiceName.isBlank(),
                        onClick = {
                            vm.setPersonaVoice("")
                            showVoices = false
                        },
                    )
                    voices.take(24).forEach { option ->
                        VoiceRow(
                            title = option.label,
                            subtitle = option.name,
                            selected = persona.voiceName == option.name,
                            onClick = {
                                vm.setPersonaVoice(option.name)
                                showVoices = false
                            },
                        )
                    }
                }
                Text(
                    text = "共 ${voices.size} 个系统声音（显示前 24 个）；如设备未安装中文语音包，请先在系统设置中安装/下载语音数据。",
                    color = palette.textFaint,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        // —— 默认提示词 ——
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Text(
                text = "默认提示词",
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "修改 AI 的内置默认提示词（角色定位、语气与回答规则），进行更细致的个性化配置；恢复默认会清除自定义内容。",
                color = palette.textFaint,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            Spacer(Modifier.height(10.dp))
            MiaoInput(
                value = promptDraft,
                onValueChange = { if (it.length <= 6000) promptDraft = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = defaultPrompt,
                singleLine = false,
                minHeight = 128.dp,
                shape = RoundedCornerShape(16.dp),
                containerColor = palette.surface.copy(alpha = 0.72f),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillChip(
                    text = if (promptDirty) "保存默认提示词" else "已保存",
                    selected = promptDirty,
                    onClick = { if (promptDirty) vm.setPersonaPrompt(promptDraft) },
                )
                PillChip(
                    text = "恢复内置默认",
                    selected = state.persona.basePrompt.isBlank(),
                    onClick = {
                        promptDraft = defaultPrompt
                        vm.setPersonaPrompt("")
                    },
                )
                Text(
                    text = "${promptDraft.length}/6000",
                    color = palette.textFaint,
                    fontSize = 10.5.sp,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (state.persona.basePrompt.isBlank()) "当前：使用内置默认提示词" else "当前：已使用自定义默认提示词",
                color = palette.textFaint,
                fontSize = 10.5.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "称呼独立于「记忆功能」开关生效；语音声音、默认提示词与语音识别配置仅保存在本机（转写时才会把录音发送到你配置的转写接口）。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun VoiceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = MiaoColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (selected) palette.primary else palette.text,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                color = palette.textFaint,
                fontSize = 10.sp,
                lineHeight = 14.sp,
                maxLines = 1,
            )
        }
        if (selected) {
            Text(text = "已选", color = palette.primary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

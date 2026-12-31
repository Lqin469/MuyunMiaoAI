package com.muyun.miao.ui.settings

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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.muyun.miao.core.util.ReplyTextSanitizer
import com.muyun.miao.core.device.MiaoSpeech
import com.muyun.miao.core.device.MiaoVoice
import com.muyun.miao.core.model.DEFAULT_PERSONA_PROMPT
import com.muyun.miao.core.ui.GlassCard
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.MiaoSwitch
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.PrimaryButton
import com.muyun.miao.core.ui.pressable
import com.muyun.miao.ui.common.MemoryContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * v0.1.91「个性」设置页；v0.1.95 整合为三个分类模块：
 * - 个性：AI 对你的称呼、默认提示词、思考过程显示；
 * - 记忆：原「记忆库」全部内容（开关、画像、微调字段、保存）；
 * - 语音：本地语音识别（Vosk 离线模型，不联网、不接入云端）+ 语音播报声音/导入。
 */
@Composable
fun SettingsPersonaScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    var tab by remember { mutableStateOf("个性") }
    val tabs = listOf("个性" to "称呼与提示词", "记忆" to "记忆库", "语音" to "识别与播报")

    SettingsPage(
        title = "个性",
        subtitle = "个性 · 记忆 · 语音",
        onBack = onBack,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { (key, label) ->
                PillChip(
                    text = key,
                    selected = tab == key,
                    onClick = { tab = key },
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = tabs.firstOrNull { it.first == tab }?.second.orEmpty(),
            color = palette.textFaint,
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 4.dp),
        )
        Spacer(Modifier.height(14.dp))

        when (tab) {
            "个性" -> PersonaModule(state, vm)
            "记忆" -> MemoryContent(state = state, vm = vm)
            else -> VoiceModule(state, vm)
        }
    }
}

@Composable
private fun PersonaModule(
    state: MiaoUiState,
    vm: MiaoViewModel,
) {
    val palette = MiaoColors.current
    val savedAlias = ReplyTextSanitizer.sanitizeNickname(state.userMemory.nickname)
    var alias by remember(savedAlias) { mutableStateOf(savedAlias) }
    val pending = ReplyTextSanitizer.sanitizeNickname(alias)
    val dirty = pending != savedAlias

    val persona = state.persona
    val defaultPrompt = DEFAULT_PERSONA_PROMPT
    val savedPrompt = persona.basePrompt.ifBlank { defaultPrompt }
    var promptDraft by remember(persona.basePrompt) { mutableStateOf(savedPrompt) }
    val promptDirty = promptDraft.trim() != savedPrompt.trim()

    // —— 称呼 ——
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = 5.dp,
        contentPadding = PaddingValues(18.dp),
    ) {
        Text(text = "AI 对你的称呼", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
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
                            .pressable(onClick = { alias = "" }, shape = RoundedCornerShape(8.dp), scaleDown = 0.92f)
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
                text = if (pending.isBlank()) "未设置称呼：AI 回复不会添加固定称呼" else "AI 会称呼你为「$pending」",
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

    // —— 默认提示词 ——
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = 5.dp,
        contentPadding = PaddingValues(18.dp),
    ) {
        Text(text = "默认提示词", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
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
    Spacer(Modifier.height(14.dp))

    // —— 对话显示（原「对话与记忆」页的思考过程开关并入个性模块） ——
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = 5.dp,
        contentPadding = PaddingValues(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "显示思考过程", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "在 AI 回复上方以可折叠区域展示模型推理内容",
                    color = palette.textFaint,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
            Spacer(Modifier.width(12.dp))
            MiaoSwitch(checked = state.showReasoning, onCheckedChange = { vm.setShowReasoning(it) })
        }
    }
    Spacer(Modifier.height(10.dp))
    Text(
        text = "称呼与提示词仅保存在本机，不会上传。",
        color = palette.textFaint,
        fontSize = 11.sp,
        lineHeight = 17.sp,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun VoiceModule(
    state: MiaoUiState,
    vm: MiaoViewModel,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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

    // 本地语音识别模型状态（Vosk 离线中文小模型）
    var modelReady by remember { mutableStateOf(MiaoSpeech.isLocalModelReady(context)) }
    var modelSizeMb by remember { mutableStateOf((MiaoSpeech.localModelSizeBytes(context) / (1024 * 1024)).toInt()) }
    var preparing by remember { mutableStateOf(false) }

    // —— 本地语音识别（完全离线） ——
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = 5.dp,
        contentPadding = PaddingValues(18.dp),
    ) {
        Text(text = "本地语音识别", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text(
            text = "内置 Vosk 中文小模型（约 42MB 压缩 / 约 68MB 解压），在应用内离线识别，不联网、不上传录音，不接入任何云端语音识别服务。长按聊天输入框即可说话。",
            color = palette.textFaint,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )
        Spacer(Modifier.height(10.dp))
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
                text = if (modelReady) "本地模型已解压就绪（约 ${modelSizeMb}MB）" else "本地模型未解压：首次使用语音输入时会自动解压",
                color = palette.primary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "模型随应用内置，不需要填写接口地址或 API Key；解压后后续使用无需再次解压。",
                color = palette.textFaint,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillChip(
                text = if (preparing) "处理中…" else if (modelReady) "检查模型" else "立即解压模型",
                selected = modelReady,
                onClick = {
                    if (preparing) return@PillChip
                    preparing = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { MiaoSpeech.prepareLocalModel(context) }
                        modelReady = MiaoSpeech.isLocalModelReady(context)
                        modelSizeMb = (MiaoSpeech.localModelSizeBytes(context) / (1024 * 1024)).toInt()
                        preparing = false
                        Toast.makeText(
                            context,
                            if (ok) "本地语音模型已就绪" else "模型解压失败，请检查存储空间后重试",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
            )
            if (modelReady) {
                PillChip(
                    text = "清除模型缓存",
                    selected = false,
                    onClick = {
                        if (preparing) return@PillChip
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                MiaoSpeech.clearLocalModel(context)
                                true
                            }
                            modelReady = MiaoSpeech.isLocalModelReady(context)
                            modelSizeMb = (MiaoSpeech.localModelSizeBytes(context) / (1024 * 1024)).toInt()
                            if (ok) Toast.makeText(context, "已清除本地模型缓存（下次使用会自动重新解压）", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }
    }
    Spacer(Modifier.height(14.dp))

    // —— 语音播报声音 ——
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = 5.dp,
        contentPadding = PaddingValues(18.dp),
    ) {
        Text(text = "语音播报声音", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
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
    Spacer(Modifier.height(10.dp))
    Text(
        text = "本地语音识别离线运行，不会把录音发送到网络；语音播报声音仅保存在本机。",
        color = palette.textFaint,
        fontSize = 11.sp,
        lineHeight = 17.sp,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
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

package com.muyun.miao.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.device.MiaoServices
import com.muyun.miao.core.device.antburnin.AntiBurnInSettingsRepository
import com.muyun.miao.core.ui.ScreenTitle
import kotlinx.coroutines.launch

/**
 * 防烧屏设置页：整页展示 [AntiBurnInSection]（Aiqyll 防烧屏分区移植）。
 * 状态直接订阅 [AntiBurnInSettingsRepository] 的 DataStore Flow（对应 Aiqyll SettingsViewModel 中的镜像 StateFlow）。
 */
@Composable
fun SettingsAntiBurnScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val repo = remember { MiaoServices.antiBurnInSettings }
    val scope = rememberCoroutineScope()
    val mode by repo.modeFlow.collectAsState(initial = AntiBurnInSettingsRepository.MODE_OFF)
    val lineHeight by repo.lineHeightFlow.collectAsState(initial = AntiBurnInSettingsRepository.DEFAULT_LINE_HEIGHT)
    val interval by repo.intervalFlow.collectAsState(initial = AntiBurnInSettingsRepository.DEFAULT_INTERVAL)
    val speed by repo.speedFlow.collectAsState(initial = AntiBurnInSettingsRepository.DEFAULT_SPEED)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(
            title = "防烧屏",
            subtitle = "扫描线定时刷新像素，防止屏幕烧屏",
            onBack = onBack,
        )
        Spacer(Modifier.height(10.dp))
        AntiBurnInSection(
            mode = mode,
            onSelectMode = { scope.launch { repo.setMode(it) } },
            lineHeight = lineHeight,
            onLineHeightChange = { scope.launch { repo.setLineHeight(it) } },
            interval = interval,
            onIntervalChange = { scope.launch { repo.setInterval(it) } },
            speed = speed,
            onSpeedChange = { scope.launch { repo.setSpeed(it) } },
            onRestoreDefaults = { scope.launch { repo.restoreDefaults() } },
        )
        Spacer(Modifier.height(28.dp))
    }
}

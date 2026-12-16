package com.muyun.miao.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.ui.ScreenTitle

/**
 * 悬浮窗助手设置页：整页展示 [OverlaySettingsSection]（Aiqyll 悬浮窗设置分区移植）。
 * 入口：设置中心 / 全部功能 / 后台任务。
 */
@Composable
fun SettingsOverlayScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as android.app.Application
    val overlayVm: OverlaySettingsViewModel = viewModel(factory = OverlaySettingsViewModel.factory(app))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(
            title = "悬浮窗助手",
            subtitle = "任务在后台时显示小鲸鱼，实时播报进度",
            onBack = onBack,
        )
        Spacer(Modifier.height(10.dp))
        OverlaySettingsSection(viewModel = overlayVm)
        Spacer(Modifier.height(28.dp))
    }
}

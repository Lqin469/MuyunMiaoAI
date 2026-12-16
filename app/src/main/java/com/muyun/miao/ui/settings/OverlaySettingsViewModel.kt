package com.muyun.miao.ui.settings

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.muyun.miao.core.device.MiaoServices
import com.muyun.miao.core.device.overlay.OverlayController
import com.muyun.miao.core.device.overlay.OverlayDisplaySettings
import com.muyun.miao.core.device.overlay.OverlaySettingsRepository
import com.muyun.miao.core.device.overlay.hasOverlayPermission
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 设置页里可切换的显示项；用枚举避免六个几乎相同的回调把签名撑爆。 */
enum class OverlayToggle {
    PROGRESS, THINKING, REPLY, BALANCE, MODEL, ELAPSED, TOKENS
}

/**
 * 悬浮窗设置的状态与动作。
 *
 * 单独一个 ViewModel 而不是塞进 MiaoViewModel：后者已经很大，
 * 且悬浮窗设置的生命周期与设置页其它分区无关（进分区才需要）。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 feature/overlay/presentation/OverlaySettingsViewModel.kt
 * Modified: 去 Hilt（改为 AndroidViewModel + 工厂），依赖从 MiaoServices 取单例；其余动作照搬。
 */
class OverlaySettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val context: Context get() = getApplication()
    private val settings: OverlaySettingsRepository get() = MiaoServices.overlaySettings
    private val controller: OverlayController get() = MiaoServices.overlayController

    val enabled: StateFlow<Boolean> = settings.enabledFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val display: StateFlow<OverlayDisplaySettings> = settings.displayFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, OverlayDisplaySettings())

    /** 形象导入结果（null=成功或无操作）；用于 UI 提示"读取失败"。 */
    private val _avatarError = MutableStateFlow(false)
    val avatarError: StateFlow<Boolean> = _avatarError.asStateFlow()

    fun setEnabled(value: Boolean) {
        viewModelScope.launch {
            settings.setEnabled(value)
            // 服务启停交给 OverlayController 收口，设置页不直接拼 Intent
            controller.syncFromSettings(value)
        }
    }

    fun setToggle(toggle: OverlayToggle, value: Boolean) {
        viewModelScope.launch {
            when (toggle) {
                OverlayToggle.PROGRESS -> settings.setShowProgress(value)
                OverlayToggle.THINKING -> settings.setShowThinking(value)
                OverlayToggle.REPLY -> settings.setShowReply(value)
                OverlayToggle.BALANCE -> settings.setShowBalance(value)
                OverlayToggle.MODEL -> settings.setShowModel(value)
                OverlayToggle.ELAPSED -> settings.setShowElapsed(value)
                OverlayToggle.TOKENS -> settings.setShowTokens(value)
            }
        }
    }

    fun setIdleHideSeconds(seconds: Int) {
        viewModelScope.launch { settings.setIdleHideSeconds(seconds) }
    }

    fun setBubbleScale(scale: Float) {
        viewModelScope.launch { settings.setBubbleScale(scale) }
    }

    fun setBallScale(scale: Float) {
        viewModelScope.launch { settings.setBallScale(scale) }
    }

    fun setBubbleAlpha(alpha: Float) {
        viewModelScope.launch { settings.setBubbleAlpha(alpha) }
    }

    fun importAvatar(uri: Uri) {
        viewModelScope.launch {
            val path = settings.copyAvatarFromUri(uri)
            if (path == null) {
                _avatarError.value = true
            } else {
                settings.setAvatarPath(path)
                _avatarError.value = false
            }
        }
    }

    fun resetAvatar() {
        viewModelScope.launch { settings.setAvatarPath(null) }
    }

    fun clearAvatarError() {
        _avatarError.value = false
    }

    /** 当前是否已获得悬浮窗权限（设置页进入时判定一次即可）。 */
    fun canDrawOverlays(): Boolean = hasOverlayPermission(context)

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory = viewModelFactory {
            initializer { OverlaySettingsViewModel(application) }
        }
    }
}

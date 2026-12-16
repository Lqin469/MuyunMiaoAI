package com.muyun.miao.core.device.antburnin

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.antiBurnInDataStore by preferencesDataStore(
    name = "anti_burn_in_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

/**
 * 持久化「防烧屏」模式与参数。默认关闭。
 *
 * 模式：[MODE_OFF] 关闭；[MODE_ALWAYS] 进 App 即显示扫描线；[MODE_TASK] 仅 AI 任务运行时
 * 显示；[MODE_TASK_BLACK] 任务运行时全屏黑屏（点击一下屏幕临时点亮，任务结束自动退出）。
 * 由 [AntiBurnInService] 根据模式与任务运行状态控制悬浮窗；参数（线宽 / 间隔 / 速度）运行中实时生效。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 feature/settings/data/repository/AntiBurnInSettingsRepository.kt
 * Modified: 去掉 Hilt 注解与 @Serializable（沐云杪AI 无备份快照模块），DataStore 损坏处理改为 ReplaceFileCorruptionHandler。
 */
class AntiBurnInSettingsRepository(
    private val context: Context
) {
    companion object {
        const val MODE_OFF = 0
        const val MODE_ALWAYS = 1
        const val MODE_TASK = 2
        const val MODE_TASK_BLACK = 3

        const val DEFAULT_LINE_HEIGHT = 5
        const val DEFAULT_INTERVAL = 60
        const val DEFAULT_SPEED = 1.0f

        private val MODE_KEY = intPreferencesKey("anti_burn_in_mode")
        private val LEGACY_ENABLED_KEY = booleanPreferencesKey("anti_burn_in_enabled")
        private val LINE_HEIGHT_KEY = intPreferencesKey("anti_burn_in_line_height")
        private val INTERVAL_KEY = intPreferencesKey("anti_burn_in_interval")
        private val SPEED_KEY = floatPreferencesKey("anti_burn_in_speed")
    }

    /** 当前持久化的模式流；未设置时回退到 [MODE_OFF]。旧布尔值映射为 MODE_ALWAYS/OFF。 */
    val modeFlow: Flow<Int> = context.antiBurnInDataStore.data.map { prefs ->
        prefs[MODE_KEY] ?: (if (prefs[LEGACY_ENABLED_KEY] == true) MODE_ALWAYS else MODE_OFF)
    }

    /** 线条高度（px）。 */
    val lineHeightFlow: Flow<Int> =
        context.antiBurnInDataStore.data.map { it[LINE_HEIGHT_KEY] ?: DEFAULT_LINE_HEIGHT }

    /** 两次扫描之间的间隔（秒）。 */
    val intervalFlow: Flow<Int> =
        context.antiBurnInDataStore.data.map { it[INTERVAL_KEY] ?: DEFAULT_INTERVAL }

    /** 每屏扫描耗时（秒），越小扫得越快。 */
    val speedFlow: Flow<Float> =
        context.antiBurnInDataStore.data.map { it[SPEED_KEY] ?: DEFAULT_SPEED }

    suspend fun setMode(mode: Int) {
        context.antiBurnInDataStore.edit {
            it[MODE_KEY] = mode
            it.remove(LEGACY_ENABLED_KEY)
        }
    }

    suspend fun setLineHeight(lineHeight: Int) {
        context.antiBurnInDataStore.edit { it[LINE_HEIGHT_KEY] = lineHeight }
    }

    suspend fun setInterval(interval: Int) {
        context.antiBurnInDataStore.edit { it[INTERVAL_KEY] = interval }
    }

    suspend fun setSpeed(speed: Float) {
        context.antiBurnInDataStore.edit { it[SPEED_KEY] = speed }
    }

    /** 恢复默认参数（5px / 60s / 1.0s），不改开关状态。 */
    suspend fun restoreDefaults() {
        context.antiBurnInDataStore.edit {
            it[LINE_HEIGHT_KEY] = DEFAULT_LINE_HEIGHT
            it[INTERVAL_KEY] = DEFAULT_INTERVAL
            it[SPEED_KEY] = DEFAULT_SPEED
        }
    }

    /** 备份快照：模式与全部参数。 */
    suspend fun snapshot(): AntiBurnInSnapshot = AntiBurnInSnapshot(
        mode = modeFlow.first(),
        lineHeight = lineHeightFlow.first(),
        interval = intervalFlow.first(),
        speed = speedFlow.first()
    )

    /** 从备份还原模式与参数。 */
    suspend fun restore(snapshot: AntiBurnInSnapshot) {
        context.antiBurnInDataStore.edit {
            it[MODE_KEY] = snapshot.mode
            it[LINE_HEIGHT_KEY] = snapshot.lineHeight
            it[INTERVAL_KEY] = snapshot.interval
            it[SPEED_KEY] = snapshot.speed
        }
    }
}

/** 防烧屏设置的备份快照，字段与 [AntiBurnInSettingsRepository] 一一对应。 */
data class AntiBurnInSnapshot(
    val mode: Int = AntiBurnInSettingsRepository.MODE_OFF,
    val lineHeight: Int = AntiBurnInSettingsRepository.DEFAULT_LINE_HEIGHT,
    val interval: Int = AntiBurnInSettingsRepository.DEFAULT_INTERVAL,
    val speed: Float = AntiBurnInSettingsRepository.DEFAULT_SPEED
)

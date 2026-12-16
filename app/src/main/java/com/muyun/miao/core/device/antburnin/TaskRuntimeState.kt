package com.muyun.miao.core.device.antburnin

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 全局「是否有 AI 任务正在运行」状态。
 *
 * 由 MiaoViewModel 根据 streaming 状态流聚合写入；防烧屏（仅任务运行时 / 任务运行时黑屏）
 * 依赖它判断启停，Service 侧只读不写。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 core/state/TaskRuntimeState.kt
 * Modified: 去掉 Hilt 注解，由 MiaoServices 持有单例。
 */
class TaskRuntimeState {

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    fun setRunning(running: Boolean) {
        _running.value = running
    }
}

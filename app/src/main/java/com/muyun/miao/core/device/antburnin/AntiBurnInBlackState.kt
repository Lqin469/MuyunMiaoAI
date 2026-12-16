package com.muyun.miao.core.device.antburnin

/**
 * 任务黑屏模式的一次性状态：用户点屏后本任务内不再自动恢复黑屏。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 feature/settings/domain/service/AntiBurnInBlackState.kt
 * Modified: 去掉 Hilt 注解，由 MiaoServices 持有单例。
 */
class AntiBurnInBlackState {
    @Volatile
    var dismissedForTask: Boolean = false
}

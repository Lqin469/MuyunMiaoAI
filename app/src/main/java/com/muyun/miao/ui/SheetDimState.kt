package com.muyun.miao.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 底部弹层遮罩联动状态（v0.1.28）：
 * ChatScreen 打开附件 / Skills / 项目等底部弹层时置 true，主界面顶部栏据此叠加同色遮罩，
 * 使顶部栏与页面背后内容一起变暗；点击顶部暗区关闭弹层。
 *
 * v0.3.11：由 MutableStateFlow 改为 Compose Snapshot 状态，弹层打开/关闭与顶栏遮罩在同一帧生效，
 * 不再因 Flow 收集异步导致整屏变暗不同步/延迟。
 */
object SheetDimState {
    var visible by mutableStateOf(false)
    @Volatile
    var onDismiss: (() -> Unit)? = null
}

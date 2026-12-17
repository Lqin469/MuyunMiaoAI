package com.muyun.miao.ui

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 底部弹层遮罩联动状态（v0.1.28）：
 * ChatScreen 打开附件 / Skills / 项目等底部弹层时置 true，主界面顶部栏据此叠加同色遮罩，
 * 使顶部栏与页面背后内容一起变暗；点击顶部暗区关闭弹层。
 */
object SheetDimState {
    val visible = MutableStateFlow(false)
    @Volatile
    var onDismiss: (() -> Unit)? = null
}

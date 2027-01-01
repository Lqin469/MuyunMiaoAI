package com.muyun.miao.ui.common

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView

/**
 * v0.3.14：返回键统一守卫。
 *
 * 规则：
 * 1. 软键盘（IME）可见时，返回键只关闭键盘，不触发任何页面返回、弹层关闭或内容清空；
 * 2. 应用内所有页面/弹层的返回处理都通过本 [AppBackHandler] 注册，键盘可见时自动禁用，
 *    确保 IME 优先消费返回事件；键盘关闭后再次按返回才执行页面/弹层自身的返回逻辑；
 * 3. 编辑态（输入框、技能/插件编辑器）在关闭键盘期间保持原状态与草稿不丢失，键盘关闭后可继续编辑。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppBackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val imeVisible = WindowInsets.isImeVisible
    BackHandler(enabled = enabled && !imeVisible, onBack = onBack)
}

/**
 * 根级键盘返回守卫：键盘可见时拦截返回并仅隐藏输入法。
 * 各页面使用 [AppBackHandler] 在键盘可见时禁用自身回调，因此无论页面/弹层注册顺序如何，
 * 该守卫都是唯一生效的返回处理；页面、弹层、编辑内容与草稿均保持原样。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImeBackGuard() {
    val imeVisible = WindowInsets.isImeVisible
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    BackHandler(enabled = imeVisible) {
        val hidden = keyboard?.let { runCatching { it.hide() }.isSuccess } == true
        if (!hidden) {
            runCatching {
                val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.hideSoftInputFromWindow(view.windowToken, 0)
            }
        }
    }
}

package com.muyun.miao.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.muyun.miao.core.net.WebcatDialog
import com.muyun.miao.core.net.WebcatManager
import com.muyun.miao.core.ui.MiaoColors

/**
 * webcat 云控弹窗宿主（v0.1.69）：更新 / 公告 / 时间通知串行展示，样式沿用项目 AlertDialog 规范。
 * 当界面不可见（后台）时挂起不弹，回到前台再显示。
 */
@Composable
fun WebcatDialogHost() {
    val dialog by WebcatManager.dialog.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val current = dialog ?: return
    if (!resumed) return

    val palette = MiaoColors.current
    when (current) {
        is WebcatDialog.Update -> {
            AlertDialog(
                onDismissRequest = { if (!current.force) WebcatManager.dismissCurrent() },
                containerColor = palette.surface,
                shape = RoundedCornerShape(24.dp),
                title = {
                    Text("发现新版本", color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                },
                text = {
                    Column {
                        Text(
                            text = "检测到新版本 v${current.versionName}",
                            color = palette.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (current.content.isNotBlank()) {
                            Text(
                                text = "\n${current.content}",
                                color = palette.textSub,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            )
                        }
                        Text(
                            text = if (current.force) "\n\n本次更新为强制更新，请完成后继续使用。" else "\n\n是否立即更新？",
                            color = palette.textSub,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val err = WebcatManager.performUpdate(context, current)
                        if (err != null) {
                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                        }
                        WebcatManager.dismissCurrent()
                    }) {
                        Text("去更新", color = palette.primary, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = if (current.force) {
                    null
                } else {
                    {
                        TextButton(onClick = { WebcatManager.dismissCurrent() }) {
                            Text("稍后", color = palette.textSub)
                        }
                    }
                },
            )
        }

        is WebcatDialog.Announce -> InfoDialog(
            title = current.title.ifBlank { "公告" },
            content = current.content,
            url = current.url,
        )

        is WebcatDialog.Notify -> InfoDialog(
            title = current.title.ifBlank { "通知" },
            content = current.content,
            url = current.url,
        )
    }
}

@Composable
private fun InfoDialog(title: String, content: String, url: String) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { WebcatManager.dismissCurrent() },
        containerColor = palette.surface,
        shape = RoundedCornerShape(24.dp),
        title = { Text(title, color = palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                text = content.ifBlank { "（无正文）" },
                color = palette.textSub,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                maxLines = 12,
                overflow = TextOverflow.Ellipsis,
            )
        },
        confirmButton = {
            if (url.isNotBlank()) {
                TextButton(onClick = {
                    val ok = WebcatManager.openUrl(context, url)
                    if (!ok) Toast.makeText(context, "无法打开链接", Toast.LENGTH_SHORT).show()
                    WebcatManager.dismissCurrent()
                }) {
                    Text("查看", color = palette.primary, fontWeight = FontWeight.SemiBold)
                }
            } else {
                TextButton(onClick = { WebcatManager.dismissCurrent() }) {
                    Text("知道了", color = palette.primary, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = if (url.isNotBlank()) {
            {
                TextButton(onClick = { WebcatManager.dismissCurrent() }) {
                    Text("关闭", color = palette.textSub)
                }
            }
        } else {
            null
        },
    )
}

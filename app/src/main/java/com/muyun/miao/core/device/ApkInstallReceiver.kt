package com.muyun.miao.core.device

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast

/**
 * v0.1.88：接收 PackageInstaller 会话结果。
 * - STATUS_PENDING_USER_ACTION：拉起系统确认安装页；
 * - STATUS_SUCCESS：提示安装成功；
 * - 其它状态：把系统错误码/原因用可读文案提示（不再只显示「安装包已损坏」）。
 */
class ApkInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ApkInstaller.ACTION_INSTALL_RESULT) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent
                }
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirm) }.onFailure {
                        Toast.makeText(context, "无法打开系统安装确认页：${it.message ?: "未知错误"}", Toast.LENGTH_LONG).show()
                    }
                } else {
                    Toast.makeText(context, "系统未返回安装确认页", Toast.LENGTH_LONG).show()
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Toast.makeText(context, "应用安装成功", Toast.LENGTH_SHORT).show()
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                // 用户主动取消系统确认页：不当作安装失败弹窗打扰
            }
            else -> {
                val raw = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty().trim()
                val reason = friendlyInstallError(status, raw)
                // v0.1.89：失败原因写入全局 issue，由聊天页交付卡片用可复制弹窗展示（不再只弹 Toast）
                ApkInstaller.reportIssue("无法安装 APK", buildString {
                    appendLine("原因：$reason")
                    if (raw.isNotBlank() && !reason.contains(raw)) appendLine("系统原始信息：$raw")
                    append("可在「应用信息 / apk_info」查看 APK 的 Manifest 与签名诊断；若为解析失败，请让 AI 重新用 apk_build 构建。")
                })
            }
        }
    }

    private fun friendlyInstallError(status: Int, raw: String): String {
        val base = when (status) {
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "系统或安全策略阻止安装"
            PackageInstaller.STATUS_FAILURE_ABORTED -> "安装被取消"
            PackageInstaller.STATUS_FAILURE_INVALID -> "APK 无效（文件损坏或签名不正确）"
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "与已安装应用冲突（签名不一致或版本更低）"
            PackageInstaller.STATUS_FAILURE_STORAGE -> "存储空间不足"
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "与当前系统版本不兼容"
            else -> "系统拒绝安装"
        }
        val detail = when {
            raw.contains("INSTALL_FAILED_UPDATE_INCOMPATIBLE") -> "签名与已安装版本不一致，请先卸载旧版本"
            raw.contains("INSTALL_FAILED_VERSION_DOWNGRADE") -> "版本号低于已安装版本"
            raw.contains("INSTALL_FAILED_INSUFFICIENT_STORAGE") -> "存储空间不足"
            raw.contains("INSTALL_PARSE_FAILED") -> "Manifest/资源解析失败，请重新构建 APK"
            raw.contains("INSTALL_FAILED_INVALID_APK") -> "APK 结构损坏，请重新构建 APK"
            raw.isNotBlank() -> raw.take(160)
            else -> ""
        }
        return if (detail.isBlank() || detail == base) base else "$base（$detail）"
    }
}

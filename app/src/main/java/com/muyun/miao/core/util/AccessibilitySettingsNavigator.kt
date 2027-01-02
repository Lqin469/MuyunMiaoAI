package com.muyun.miao.core.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * v0.6.0：系统无障碍设置安全跳转。
 *
 * 根因：此前两个入口各自直接 startActivity(ACTION_ACCESSIBILITY_SETTINGS / 详情页) 且 runCatching 吞掉异常，
 * 在部分 ROM / 非 Activity Context 下会静默失败（点击无响应或停留当前页）。
 * 修复：统一按「应用无障碍详情页 → 无障碍列表页 → 系统设置首页」逐级回退，带 NEW_TASK 兼容任意 Context，
 * 每次尝试单独捕获异常；全部失败返回 false 由界面给出明确手动路径，不再静默无响应。
 */
object AccessibilitySettingsNavigator {

    data class SettingsTarget(val action: String, val dataUri: String? = null)

    const val ACTION_ACCESSIBILITY_DETAILS = "android.settings.ACCESSIBILITY_DETAILS_SETTINGS"
    const val ACTION_ACCESSIBILITY_SETTINGS = "android.settings.ACCESSIBILITY_SETTINGS"
    const val ACTION_SETTINGS = "android.settings.SETTINGS"

    /**
     * 纯函数：候选跳转目标（按优先级），便于单测验证顺序与参数。
     * 首选各版本通用的系统「无障碍」设置页（Settings.ACTION_ACCESSIBILITY_SETTINGS），
     * 失败再尝试应用无障碍详情页（部分 ROM 不支持/被限制），最后回退系统设置首页。
     */
    fun targets(packageName: String): List<SettingsTarget> {
        val pkg = packageName.trim()
        return buildList {
            add(SettingsTarget(ACTION_ACCESSIBILITY_SETTINGS))
            if (pkg.isNotEmpty()) add(SettingsTarget(ACTION_ACCESSIBILITY_DETAILS, "package:$pkg"))
            add(SettingsTarget(ACTION_SETTINGS))
        }
    }

    /** 尝试打开系统无障碍设置页；任一候选成功即返回 true，全部失败返回 false（调用方需提示手动路径）。 */
    fun open(context: Context): Boolean {
        val targets = targets(context.packageName)
        for (t in targets) {
            val intent = Intent(t.action).apply {
                t.dataUri?.let { data = Uri.parse(it) }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
                // 继续尝试下一级候选
            } catch (_: SecurityException) {
                // 厂商限制该入口，继续下一级
            } catch (_: Exception) {
                // 极端 ROM 抛出的其它异常：不中断回退链
            }
        }
        return false
    }
}

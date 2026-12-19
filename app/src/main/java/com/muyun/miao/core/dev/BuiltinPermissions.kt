package com.muyun.miao.core.dev

import android.content.Context
import com.muyun.miao.core.device.PhoneControl

/** 设备权限快照：用于内置逆向/系统能力的分组可用性校验与设置页展示。 */
data class BuiltinPermissionSnapshot(
    val allFiles: Boolean = false,
    val accessibility: Boolean = false,
    val root: Boolean = false,
    val shizuku: Boolean = false,
)

/**
 * 内置能力分组对应的权限要求：
 * - required：面向用户的权限说明（展示在设置页与提示词中）；
 * - missingHint：权限不足时给出的清晰原因；
 * - grantTarget：设置页「去授权」的跳转目标（files / accessibility / system / none）。
 */
data class BuiltinCategoryAccess(
    val category: String,
    val granted: Boolean,
    val required: String,
    val missingHint: String,
    val grantTarget: String,
)

/**
 * 内置能力权限校验（v0.1.34）：
 * 逆向分析/文件系统 → 所有文件访问权限；系统控制 → Root 或 Shizuku；
 * 屏幕输入 → 无障碍服务或 Root；网络与部署/其他 → 无需额外权限（网络为基础能力）。
 * 没有对应权限时，分组不可开启；运行时调用也会返回明确的权限不足说明。
 */
object BuiltinPermissions {
    fun snapshot(context: Context, detectRoot: Boolean = false): BuiltinPermissionSnapshot {
        val app = context.applicationContext
        return BuiltinPermissionSnapshot(
            allFiles = runCatching { PhoneControl.hasAllFilesAccess(app) }.getOrDefault(false),
            accessibility = runCatching { PhoneControl.accessibilityEnabled(app) }.getOrDefault(false),
            shizuku = runCatching { PhoneControl.hasShizukuAccess() }.getOrDefault(false),
            root = if (detectRoot) runCatching { PhoneControl.hasRoot() }.getOrDefault(false) else false,
        )
    }

    /** 该分组是否需要探测 Root（避免无关分组反复触发 su 检测）。 */
    fun needsRootProbe(category: String): Boolean =
        category == LocAmcpCatalog.SYSTEM || category == LocAmcpCatalog.INPUT

    fun accessFor(category: String, snap: BuiltinPermissionSnapshot): BuiltinCategoryAccess = when (category) {
        LocAmcpCatalog.REVERSE -> BuiltinCategoryAccess(
            category = category,
            granted = snap.allFiles,
            required = "所有文件访问权限（读取并分析公共目录里的 APK / DEX / ELF / SO）",
            missingHint = "权限不足：开启「逆向分析」需要「所有文件访问权限」，请先完成授权",
            grantTarget = "files",
        )
        LocAmcpCatalog.FILES -> BuiltinCategoryAccess(
            category = category,
            granted = snap.allFiles,
            required = "所有文件访问权限（读写 / 复制 / 删除公共目录文件）",
            missingHint = "权限不足：开启「文件系统」需要「所有文件访问权限」，请先完成授权",
            grantTarget = "files",
        )
        LocAmcpCatalog.SYSTEM -> BuiltinCategoryAccess(
            category = category,
            granted = snap.root || snap.shizuku,
            required = "Root 权限或 Shizuku 已授权（Shell 脚本、进程与系统设置）",
            missingHint = "权限不足：开启「系统控制」需要 Root 授权或 Shizuku 授权，请在「设备控制与权限」点「授权」并在弹窗中允许",
            grantTarget = "system",
        )
        LocAmcpCatalog.INPUT -> BuiltinCategoryAccess(
            category = category,
            granted = snap.accessibility || snap.root,
            required = "无障碍服务或 Root 权限（UI 树、点击输入、截图录屏）",
            missingHint = "权限不足：开启「屏幕输入」需要开启无障碍服务或获得 Root 权限",
            grantTarget = "accessibility",
        )
        LocAmcpCatalog.NETDEPLOY -> BuiltinCategoryAccess(
            category = category,
            granted = true,
            required = "无需额外权限（网络为基础能力；远程发布 / SSH 需自备凭据）",
            missingHint = "",
            grantTarget = "none",
        )
        else -> BuiltinCategoryAccess(
            category = category,
            granted = true,
            required = "无需额外权限",
            missingHint = "",
            grantTarget = "none",
        )
    }

    /** 返回 null 表示权限满足；否则返回面向用户的权限不足提示。 */
    fun missingReason(category: String, snap: BuiltinPermissionSnapshot): String? {
        val access = accessFor(category, snap)
        if (access.granted) return null
        return access.missingHint.ifBlank { "权限不足：「$category」需要 ${access.required}" }
    }

    /** 供工具运行时返回给 AI 的权限不足说明（明确告知缺什么、去哪里授权）。 */
    fun denialForTool(toolName: String, snap: BuiltinPermissionSnapshot): String? {
        // v0.1.53：这些工具已由原生实现接管（PhoneAgent），不再依赖 Root/Shizuku：
        // 应用查询/启动无需额外权限；屏幕与输入类只需开启无障碍服务。
        when (toolName.lowercase()) {
            "app_info", "app_list", "app_launch" -> return null
            "screen_foreground", "screen_screenshot", "screen_read", "input_tap", "input_swipe", "input_text", "input_key" -> {
                return if (snap.accessibility) null
                else "权限不足：工具 $toolName 已改为原生无障碍实现，需要开启「沐云杪AI 无障碍服务」（设置 → 设备控制与权限 → 屏幕输入），无需 Root。"
            }
        }
        val category = LocAmcpCatalog.categoryOf(toolName)
        val access = accessFor(category, snap)
        if (access.granted) return null
        return "权限不足：工具 $toolName 属于「$category」，需要 ${access.required}。请提示用户到「设置 → 设备控制与权限」完成授权后再试。"
    }
}

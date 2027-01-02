package com.muyun.miao.core.device.link

import java.io.File

/**
 * v0.3.00（11 设备直连）：通道层 + 路径闸门纯逻辑。
 * 默认关闭（localFileAccess=false, sharedStorageMode=NONE, deviceShellEnabled=false）；
 * 所有文件/路径参数以「解析后的真实路径」判定，拒绝区任何模式一律 DENY。
 */
enum class DeviceLinkMode { OFF, READ_ONLY, READ_WRITE }
enum class DeviceAction { READ, CREATE, EDIT, RENAME, DELETE, EXECUTE, CONTROL }

data class FolderGrant(
    val id: String,
    val displayPath: String,
    val canonicalPath: String,
    val mode: DeviceLinkMode,
    val source: String = "USER_PICKER",
    val createdAt: Long = 0L,
    val expiresAt: Long? = null,
)

sealed interface PathDecision {
    data class Allow(val normalized: String) : PathDecision
    data class Ask(val code: String, val reason: String, val memorable: Boolean) : PathDecision
    data class Deny(val code: String, val reason: String) : PathDecision
}

data class DeviceLinkContext(
    val linkMode: DeviceLinkMode = DeviceLinkMode.OFF,
    val hasAllFilesAccess: Boolean = false,
    val workspaceRoot: String? = null,
    val grants: List<FolderGrant> = emptyList(),
    /** builtin:<tool> 或 module:<pkg> */
    val caller: String = "builtin",
    val planMode: Boolean = false,
)

object DeviceLinkCodes {
    const val DEVICE_LINK_DISABLED = "DEVICE_LINK_DISABLED"
    const val FORBIDDEN_ZONE = "FORBIDDEN_ZONE"
    const val PATH_ESCAPE = "PATH_ESCAPE"
    const val SYMLINK_ESCAPE = "SYMLINK_ESCAPE"
    const val PLAN_MODE_REJECTED = "PLAN_MODE_REJECTED"
    const val WRITE_CONFIRM = "WRITE_DEVICE_FILES_ASK"
    const val DELETE_CONFIRM = "DELETE_DEVICE_FILES_ASK"
    const val CONTROL_CONFIRM = "CONTROL_DEVICE_ASK"
    const val EXEC_CONFIRM = "EXEC_DEVICE_BINARY_ASK"
    const val DEVICE_SHELL_DISABLED = "DEVICE_SHELL_DISABLED"
    const val PATH_ESCAPE_GRANT = "PATH_OUTSIDE_GRANT"
}

class DevicePathGate(
    private val workspaceRootProvider: () -> String? = { null },
) {
    fun evaluate(rawPath: String, action: DeviceAction, ctx: DeviceLinkContext): PathDecision {
        if (rawPath.contains('\u0000')) return PathDecision.Deny(DeviceLinkCodes.PATH_ESCAPE, "路径包含非法字符")
        val raw = rawPath.trim()
        if (raw.isEmpty()) return PathDecision.Deny(DeviceLinkCodes.PATH_ESCAPE, "路径为空")
        val normalized = normalize(raw)
        val workspace = (ctx.workspaceRoot ?: workspaceRootProvider())?.let { normalize(it) }

        // 1) 拒绝区：任何模式一律 DENY
        if (isForbidden(normalized)) {
            return PathDecision.Deny(DeviceLinkCodes.FORBIDDEN_ZONE, "路径位于系统/应用禁止访问区：$normalized")
        }
        // 2) 计划模式：写/删/控制一律 DENY
        if (ctx.planMode && action != DeviceAction.READ) {
            return PathDecision.Deny(DeviceLinkCodes.PLAN_MODE_REJECTED, "计划模式禁止写/删/控制操作")
        }
        // 3) 当前项目工作区始终放行（工具层另有项目根约束）
        val inWorkspace = workspace != null && (normalized == workspace || normalized.startsWith("$workspace/"))
        if (inWorkspace) return PathDecision.Allow(normalized)
        // 4) 总开关关闭：工作区外一律拒绝
        if (ctx.linkMode == DeviceLinkMode.OFF) {
            return PathDecision.Deny(DeviceLinkCodes.DEVICE_LINK_DISABLED, "本地文件访问总开关未开启，仅可访问当前项目工作区")
        }
        val grant = matchGrant(normalized, ctx.grants)
        // 5) 共享存储权限：有授权单时仅授权目录可用（越出授权根一律 DENY）；无授权单读需要全盘权限
        if (action == DeviceAction.READ && ctx.grants.isNotEmpty() && grant == null) {
            return PathDecision.Deny(DeviceLinkCodes.PATH_ESCAPE_GRANT, "路径不在任何文件夹授权单范围内")
        }
        if (!ctx.hasAllFilesAccess && grant == null) {
            return PathDecision.Deny(DeviceLinkCodes.DEVICE_LINK_DISABLED, "未授予所有文件访问权限且无匹配授权单")
        }
        // 6) 写/删/控制：非模块可记忆到文件夹前缀；删除/模块/硬动作不可记忆
        val isModule = ctx.caller.startsWith("module:")
        return when (action) {
            DeviceAction.READ -> {
                if (grant != null && grant.mode == DeviceLinkMode.OFF) {
                    PathDecision.Deny(DeviceLinkCodes.PATH_ESCAPE_GRANT, "授权单未开放读取")
                } else PathDecision.Allow(normalized)
            }
            DeviceAction.CREATE, DeviceAction.EDIT, DeviceAction.RENAME -> {
                if (grant != null && grant.mode == DeviceLinkMode.READ_ONLY) {
                    return PathDecision.Deny(DeviceLinkCodes.PATH_ESCAPE_GRANT, "授权单为只读，禁止写入")
                }
                if (ctx.linkMode == DeviceLinkMode.READ_ONLY && grant == null) {
                    return PathDecision.Deny(DeviceLinkCodes.DEVICE_LINK_DISABLED, "共享存储为只读模式，禁止写入")
                }
                PathDecision.Ask(
                    DeviceLinkCodes.WRITE_CONFIRM,
                    "写入手机文件：$normalized",
                    memorable = !isModule,
                )
            }
            DeviceAction.DELETE -> {
                // v0.5.6（Bug B6）：只读授权单同样禁止删除（之前仅写操作校验，删除会落成待确认）
                if (grant != null && grant.mode == DeviceLinkMode.READ_ONLY) {
                    return PathDecision.Deny(DeviceLinkCodes.PATH_ESCAPE_GRANT, "授权单为只读，禁止删除")
                }
                if (ctx.linkMode == DeviceLinkMode.READ_ONLY && grant == null) {
                    return PathDecision.Deny(DeviceLinkCodes.DEVICE_LINK_DISABLED, "共享存储为只读模式，禁止删除")
                }
                PathDecision.Ask(DeviceLinkCodes.DELETE_CONFIRM, "删除手机文件/目录：$normalized", memorable = false)
            }
            DeviceAction.EXECUTE -> PathDecision.Ask(DeviceLinkCodes.EXEC_CONFIRM, "执行外部内容：$normalized", memorable = false)
            DeviceAction.CONTROL -> PathDecision.Ask(DeviceLinkCodes.CONTROL_CONFIRM, "控制设备操作", memorable = false)
        }
    }

    fun normalize(raw: String): String {
        var p = raw.replace('\\', '/')
        when {
            p == "/sdcard" -> p = "/storage/emulated/0"
            p.startsWith("/sdcard/") -> p = "/storage/emulated/0" + p.removePrefix("/sdcard")
            p.startsWith("sdcard/", true) -> p = "/storage/emulated/0/" + p.substringAfter('/')
            p.startsWith("storage/", true) -> p = "/$p"
        }
        val absolute = p.startsWith("/")
        val out = ArrayDeque<String>()
        for (part in p.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (out.isNotEmpty() && out.last() != "..") out.removeLast() else if (!absolute) out.addLast("..")
                else -> out.addLast(part)
            }
        }
        return (if (absolute) "/" else "") + out.joinToString("/")
    }

    fun isForbidden(normalized: String): Boolean {
        val p = normalized
        return p == "/data" || p.startsWith("/data/") ||
            p == "/system" || p.startsWith("/system/") ||
            p == "/proc" || p.startsWith("/proc/") ||
            p == "/sys" || p.startsWith("/sys/") ||
            p == "/dev" || p.startsWith("/dev/") ||
            p.contains("/Android/data") || p.contains("/Android/obb") ||
            p.startsWith("/data/data/com.muyun.miao") ||
            p.startsWith("/sdcard/Android") || p.startsWith("/storage/emulated/0/Android")
    }

    private fun matchGrant(normalized: String, grants: List<FolderGrant>): FolderGrant? {
        val active = grants.filter { it.expiresAt == null || it.expiresAt > System.currentTimeMillis() }
        return active
            .map { it to normalize(it.canonicalPath) }
            .filter { (_, base) -> normalized == base || normalized.startsWith("$base/") }
            .maxByOrNull { (_, base) -> base.length }
            ?.first
    }

    /**
     * 解析符号链接后的真实路径，越出授权根/拒绝区时 DENY。
     * v0.5.6（Bug B6）：按真实动作复评（默认 READ 兼容旧调用方），写/删/执行不再借 READ 口径绕过
     * 「计划模式 / 只读授权单 / 只读共享存储」等限制。
     */
    fun realPathOrDeny(file: File, ctx: DeviceLinkContext, action: DeviceAction = DeviceAction.READ): PathDecision {
        val real = runCatching { file.canonicalFile.path }.getOrNull()
            ?: return PathDecision.Deny(DeviceLinkCodes.PATH_ESCAPE, "无法解析真实路径")
        return evaluate(real, action, ctx)
    }
}

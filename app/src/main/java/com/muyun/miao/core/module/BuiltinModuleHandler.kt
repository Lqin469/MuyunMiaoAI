package com.muyun.miao.core.module

import com.muyun.miao.core.model.DevToolResult
import org.json.JSONObject

/**
 * 契约 #7：官方内置 Handler 映射表（ApkInspector 8 迁移工具 + re_* 8 子命令）。
 * 对应设计文档 §7.6 / §8.2 / §15.2 #7。
 *
 * 宿主集成点：
 * - BUILTIN_HANDLER 仅允许 OFFICIAL_BUILTIN 使用；宿主侧 `ApkInspector` 位于
 *   core/dev/ApkInspector.kt，调用由 DevSandbox.kt:1669-1675 分派。
 * - 本文件只定义「handler key → 宿主能力 + 参数契约 + 执行约束」的确定性映射；
 *   实际执行由宿主调用 ApkInspector 纯解析或 LinuxEnv.run(entry, subcommand, MOD_ARGS_JSON)。
 * - re.sh 源自 13-Qyaill（GPL-3.0），保留来源与许可标注，不复制 dsh-Go AGPL 代码。
 */

interface BuiltinModuleHandler {
    val key: String
    suspend fun invoke(tool: String, args: JSONObject, ctx: ExecutionContext): DevToolResult
}

data class HandlerRoute(
    val key: String,
    val kind: RouteKind,
    val hostMethod: String,
    val requiredCapabilities: Set<String>,
    val legacyAliases: List<String>,
)

enum class RouteKind { APK_INSPECTOR, CONTAINER_SUBCOMMAND }

object OfficialReverseHandlers {
    /** 16 个 route 与 official_reverse.manifest.json 中 tools[].handler 一一对应。 */
    val ROUTES: List<HandlerRoute> = listOf(
        HandlerRoute("ApkInspector.apkInfo", RouteKind.APK_INSPECTOR, "ApkInspector.apkInfo", setOf(ToolCapability.READ_WORKSPACE), listOf("apk_info")),
        HandlerRoute("ApkInspector.apkAnalyze", RouteKind.APK_INSPECTOR, "ApkInspector.apkAnalyze", setOf(ToolCapability.READ_WORKSPACE), listOf("apk_analyze")),
        HandlerRoute("ApkInspector.apkVerify", RouteKind.APK_INSPECTOR, "ApkInspector.apkVerify", setOf(ToolCapability.READ_WORKSPACE), listOf("apk_verify", "apk_verify_v2")),
        HandlerRoute("ApkInspector.axmlDump", RouteKind.APK_INSPECTOR, "ApkInspector.axmlDump", setOf(ToolCapability.READ_WORKSPACE), listOf("axml_dump")),
        HandlerRoute("ApkInspector.dexInfo", RouteKind.APK_INSPECTOR, "ApkInspector.dexInfo", setOf(ToolCapability.READ_WORKSPACE), listOf("dex_info")),
        HandlerRoute("ApkInspector.dexStrings", RouteKind.APK_INSPECTOR, "ApkInspector.dexStrings", setOf(ToolCapability.READ_WORKSPACE), listOf("dex_strings")),
        HandlerRoute("ApkInspector.dexSearch", RouteKind.APK_INSPECTOR, "ApkInspector.dexSearch", setOf(ToolCapability.READ_WORKSPACE), listOf("dex_search")),
        HandlerRoute("re_check", RouteKind.CONTAINER_SUBCOMMAND, "scripts/re.sh check", setOf(ToolCapability.EXECUTE_CONTAINER_COMMAND), emptyList()),
        HandlerRoute("re_info", RouteKind.CONTAINER_SUBCOMMAND, "scripts/re.sh info", setOf(ToolCapability.READ_WORKSPACE, ToolCapability.EXECUTE_CONTAINER_COMMAND), emptyList()),
        HandlerRoute("re_entry", RouteKind.CONTAINER_SUBCOMMAND, "scripts/re.sh entry", setOf(ToolCapability.READ_WORKSPACE, ToolCapability.EXECUTE_CONTAINER_COMMAND), emptyList()),
        HandlerRoute("re_manifest", RouteKind.CONTAINER_SUBCOMMAND, "scripts/re.sh manifest", setOf(ToolCapability.READ_WORKSPACE, ToolCapability.EXECUTE_CONTAINER_COMMAND), emptyList()),
        HandlerRoute("unpack", RouteKind.CONTAINER_SUBCOMMAND, "scripts/re.sh unpack", setOf(ToolCapability.READ_WORKSPACE, ToolCapability.WRITE_WORKSPACE, ToolCapability.EXECUTE_CONTAINER_COMMAND), emptyList()),
        HandlerRoute("java", RouteKind.CONTAINER_SUBCOMMAND, "scripts/re.sh java", setOf(ToolCapability.READ_WORKSPACE, ToolCapability.WRITE_WORKSPACE, ToolCapability.EXECUTE_CONTAINER_COMMAND), emptyList()),
        HandlerRoute("build", RouteKind.CONTAINER_SUBCOMMAND, "scripts/re.sh build", setOf(ToolCapability.READ_WORKSPACE, ToolCapability.WRITE_WORKSPACE, ToolCapability.EXECUTE_CONTAINER_COMMAND), emptyList()),
        HandlerRoute("sign", RouteKind.CONTAINER_SUBCOMMAND, "scripts/re.sh sign", setOf(ToolCapability.READ_WORKSPACE, ToolCapability.WRITE_WORKSPACE, ToolCapability.EXECUTE_CONTAINER_COMMAND), emptyList()),
        HandlerRoute("verify", RouteKind.CONTAINER_SUBCOMMAND, "scripts/re.sh verify", setOf(ToolCapability.READ_WORKSPACE, ToolCapability.EXECUTE_CONTAINER_COMMAND), emptyList()),
    )

    private val byKey: Map<String, HandlerRoute> = ROUTES.associateBy { it.key }
    private val legacy: Map<String, String> = mapOf(
        "apk_info" to "mod__official_reverse__apk_info",
        "apk_analyze" to "mod__official_reverse__apk_analyze",
        "apk_verify" to "mod__official_reverse__apk_verify",
        "apk_verify_v2" to "mod__official_reverse__apk_verify",
        "axml_dump" to "mod__official_reverse__axml_dump",
        "dex_info" to "mod__official_reverse__dex_info",
        "dex_strings" to "mod__official_reverse__dex_strings",
        "dex_search" to "mod__official_reverse__dex_search",
    )

    fun routeOf(handler: String): HandlerRoute? = byKey[handler]

    /** 旧名 alias 归一：返回新全名；调用方须附加弃用提示（保留 2 个版本，D7）。 */
    fun canonicalLegacyName(name: String): String? = legacy[name]

    /** 执行前二次校验：handler 必须已登记且工具声明能力覆盖 route 所需能力。 */
    fun assertRouteAllowed(handler: String, declared: Set<String>): HandlerRoute {
        val route = routeOf(handler)
            ?: throw IllegalStateException("UNKNOWN_HANDLER:$handler")
        val missing = route.requiredCapabilities - declared
        if (missing.isNotEmpty()) {
            throw IllegalStateException("HANDLER_CAPABILITY_MISSING:$handler:${missing.joinToString(",")}")
        }
        return route
    }

    /** 容器脚本执行契约：仅传 entry + subcommand，参数经 MOD_ARGS_JSON，禁止拼接进 sh -c。 */
    fun containerArgv(entry: String, route: HandlerRoute): List<String> =
        listOf("/bin/sh", entry, route.key)
}

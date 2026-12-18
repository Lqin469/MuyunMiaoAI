package com.muyun.miao.core.dev

import java.util.concurrent.ConcurrentHashMap

/**
 * LOCAmcp 内置工具的本软件适配分组（用于设置页分类开关与系统提示优先展示）：
 * 逆向分析 / 文件系统 / 系统控制 / 屏幕输入 / 网络与部署 / 其他。
 * 只做名称归类与提示排序，不修改 LOCAmcp 原始工具行为。
 */
object LocAmcpCatalog {
    const val REVERSE = "逆向分析"
    const val FILES = "文件系统"
    const val SYSTEM = "系统控制"
    const val INPUT = "屏幕输入"
    const val NETDEPLOY = "网络与部署"
    const val OTHER = "其他"
    val CATEGORIES = listOf(REVERSE, FILES, SYSTEM, INPUT, NETDEPLOY, OTHER)

    /** 系统提示中优先展示（带完整参数 Schema）的常用工具，按顺序排在前面。 */
    val PRIORITY: List<String> = listOf(
        // 系统与文件
        "system_info", "shell_exec", "script_run", "process_list",
        "fs_list", "fs_read", "fs_write", "fs_append", "fs_manage", "fs_search", "fs_stat", "fs_hash", "file_type",
        // 逆向分析
        "apk_info", "apk_list", "apk_analyze", "apk_export", "apk_unzip", "apk_sign_v1", "apk_sign_v2",
        "apk_verify_v1", "apk_verify_v2", "apk_zipalign", "dex_info", "dex_strings", "dex_methods",
        "dex_search", "dex_to_smali", "axml_dump", "axml_decode", "arsc_dump",
        "elf_info", "elf_symbols", "elf_imports", "elf_disasm", "elf_dynamic", "bin_info", "bin_strings",
        "so_info", "so_search", "jni_table", "const_search", "sig_check_locate",
        // 应用与屏幕
        "app_list", "app_info", "app_launch", "app_stop", "screen_screenshot", "screen_foreground",
        "input_tap", "input_swipe", "input_text", "input_key",
        // 网络与部署
        "network_info", "network_ping", "http_request", "web_serve", "web_serve_stop", "web_preview",
        "site_add", "site_list", "site_test", "site_init", "web_deploy", "site_status", "download",
    )

    private val priorityMap: Map<String, Int> by lazy {
        PRIORITY.withIndex().associate { it.value to it.index }
    }
    private val categoryCache = ConcurrentHashMap<String, String>()

    fun categoryOf(name: String): String = categoryCache.getOrPut(name) { classify(name) }

    private fun classify(name: String): String {
        val n = name.lowercase()
        return when {
            n.startsWith("apk_") || n.startsWith("dex_") || n.startsWith("axml_") || n.startsWith("arsc_") ||
                n.startsWith("smali_") || n.startsWith("jadx_") || n.startsWith("apktool_") ||
                n.startsWith("javac_") || n.startsWith("java_to_") || n.startsWith("elf_") ||
                n.startsWith("bin_") || n.startsWith("so_") || n.startsWith("jni_") || n.startsWith("asm_") ||
                n == "file_type" || n == "const_search" || n == "sig_check_locate" ||
                n == "str_deobfuscate" || n.startsWith("unpack_") || n.startsWith("toolchain_") ||
                n.startsWith("frida_") || n.startsWith("r2_") || n.startsWith("il2cpp_") -> REVERSE
            n.startsWith("fs_") -> FILES
            n.startsWith("screen_") || n.startsWith("input_") || n.startsWith("ui_") ||
                n.startsWith("ime_") || n.startsWith("display_") || n.startsWith("audio_") -> INPUT
            n == "network_info" || n == "network_ping" || n == "http_request" || n == "net_capture" ||
                n == "download" || n.startsWith("web_") || n.startsWith("site_") ||
                n.startsWith("cloud_") || n.startsWith("capture_") || n.startsWith("mkt_") ||
                n.startsWith("mitm_") || n.startsWith("plugin_") -> NETDEPLOY
            n.startsWith("shell_") || n.startsWith("script_") || n.startsWith("system_") ||
                n.startsWith("process_") || n.startsWith("app_") || n.startsWith("property_") ||
                n.startsWith("setting_") || n.startsWith("device_") || n.startsWith("job_") ||
                n.startsWith("svc_") || n.startsWith("schedule_") || n.startsWith("macro_") ||
                n.startsWith("trigger_") || n.startsWith("events_") || n == "diagnostics" ||
                n.startsWith("mem_") || n.startsWith("power_") || n.startsWith("connectivity_") ||
                n.startsWith("notification_") || n.startsWith("accessibility_") || n.startsWith("locale_") ||
                n.startsWith("default_app") || n.startsWith("developer_") || n.startsWith("update_") ||
                n.startsWith("version_") || n.startsWith("usage_") || n.startsWith("report_") ||
                n == "self_heal" -> SYSTEM
            else -> OTHER
        }
    }

    fun priorityIndex(name: String): Int = priorityMap[name] ?: (PRIORITY.size + 100)
}

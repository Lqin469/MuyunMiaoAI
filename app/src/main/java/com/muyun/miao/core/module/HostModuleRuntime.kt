package com.muyun.miao.core.module

import android.content.Context
import com.muyun.miao.core.dev.ApkInspector
import com.muyun.miao.core.dev.DevEnvironment
import com.muyun.miao.core.model.DevToolResult
import com.muyun.miao.core.dev.LinuxEnv
import org.json.JSONObject
import java.io.File

/**
 * v0.3.00：宿主侧模块运行时（Android 接入层）。
 * - 官方逆向模块 BUILTIN_HANDLER 路由到 ApkInspector 纯解析与 re.sh 容器子命令；
 * - CONTAINER_SCRIPT 模块在 PRoot 容器内执行 scripts/entry，参数只经环境变量传递；
 * - 模块目录只读绑定 /root/modules/<pkg>，默认不绑定 /sdcard。
 */
class HostModuleProbeRunner(
    private val context: Context,
    private val workspaceRoot: () -> File,
) : ModuleProbeRunner {
    override suspend fun runProbe(manifest: ModuleManifest): Result<Unit> {
        val env = manifest.runtime.containerEnv
        if (manifest.runtime.kind == RuntimeKind.BUILTIN_HANDLER && manifest.pkg == "official_reverse") {
            if (!DevEnvironment.isBuiltinReady(context, env)) {
                return Result.failure(IllegalStateException("逆向环境（$env）未安装：请先在「设置 → 内置环境」安装 reverse，或让 AI 执行 env_install env=reverse"))
            }
        }
        if (env == "lite") {
            runCatching { DevEnvironment.ensureLiteInstalled(context, workspaceRoot()) }
        }
        val cmd = manifest.healthProbe?.command ?: return Result.success(Unit)
        val installed = runCatching { LinuxEnv.isInstalled(context) }.getOrDefault(false)
        if (!installed) {
            if (manifest.runtime.kind == RuntimeKind.BUILTIN_HANDLER) return Result.success(Unit)
            return Result.failure(IllegalStateException("Alpine 容器尚未初始化：请先初始化内置环境"))
        }
        val timeout = (manifest.healthProbe?.timeoutSec ?: 15).toLong().coerceIn(5L, 30L)
        val r = LinuxEnv.run(context, workspaceRoot(), cmd, timeoutSec = timeout, workdir = "/")
        return if (r.ok) Result.success(Unit)
        else Result.failure(IllegalStateException("healthProbe 失败：${r.output.take(300)}"))
    }
}

class HostModuleToolExecutor(
    private val context: Context,
    private val hostAppVersionCode: Int,
    private val workspaceRoot: () -> File,
) : ModuleToolExecutor {
    override suspend fun execute(
        binding: ToolBinding,
        args: JSONObject,
        ctx: ExecutionContext,
        onOutput: (String) -> Unit,
    ): DevToolResult {
        val moduleDir = ctx.moduleBinds.firstOrNull { it.hostDir.name == binding.pkg }?.hostDir
            ?: File(File(context.filesDir, "modules"), binding.pkg)
        return when (binding.pkg) {
            "official_reverse" -> executeReverse(binding, args, ctx, moduleDir, onOutput)
            else -> executeContainer(binding, args, ctx, moduleDir, onOutput)
        }
    }

    private fun projectRoot(ctx: ExecutionContext): File = ctx.projectRoot ?: workspaceRoot()

    private fun resolveFile(ctx: ExecutionContext, raw: String): File {
        val cleaned = raw.trim()
        val f = if (cleaned.startsWith("/root/workspace/")) {
            File(projectRoot(ctx), cleaned.removePrefix("/root/workspace/"))
        } else if (cleaned.startsWith("/")) File(cleaned)
        else File(projectRoot(ctx), cleaned)
        return f
    }

    private fun safeJsonOutput(text: String, limit: Int): String =
        if (text.length <= limit) text else text.take(limit - 48) + "\n...[输出已截断]"

    private suspend fun executeReverse(
        binding: ToolBinding, args: JSONObject, ctx: ExecutionContext, moduleDir: File, onOutput: (String) -> Unit,
    ): DevToolResult {
        val handler = binding.descriptor.handler
        if (handler.startsWith("ApkInspector.")) {
            val file = resolveFile(ctx, args.optString("path"))
            if (!file.isFile) return fail(binding, "APK_NOT_FOUND: ${file.absolutePath}")
            val out = when (handler) {
                "ApkInspector.apkInfo" -> ApkInspector.apkInfo(context, file)
                "ApkInspector.apkAnalyze" -> ApkInspector.apkAnalyze(context, file)
                "ApkInspector.apkVerify" -> ApkInspector.apkVerify(context, file)
                "ApkInspector.axmlDump" -> ApkInspector.axmlDump(file)
                "ApkInspector.dexInfo" -> ApkInspector.dexInfo(file)
                "ApkInspector.dexStrings" -> ApkInspector.dexStrings(file, args.optString("query"), args.optInt("limit", 80))
                "ApkInspector.dexSearch" -> ApkInspector.dexSearch(file, args.optString("query"), args.optInt("limit", 60))
                else -> return fail(binding, "UNKNOWN_HANDLER: $handler")
            }
            onOutput(out.take(2000))
            return DevToolResult(ok = true, tool = binding.fullName, title = binding.descriptor.title, detail = file.name, output = out)
        }
        // 容器脚本子命令：manifest handler 名 → re.sh 子命令名
        val sub = when (handler) {
            "unpack" -> "re_unpack"; "java" -> "re_java"; "build" -> "re_build"; "sign" -> "re_sign"; "verify" -> "re_verify"
            "info" -> "re_info"; "entry" -> "re_entry"; "manifest" -> "re_manifest"; else -> handler
        }
        return runContainer(binding, args, ctx, moduleDir, "re.sh", sub, onOutput)
    }

    private suspend fun executeContainer(
        binding: ToolBinding, args: JSONObject, ctx: ExecutionContext, moduleDir: File, onOutput: (String) -> Unit,
    ): DevToolResult {
        val manifest = runCatching {
            ModuleManifestParser(hostAppVersionCode).parse(File(moduleDir, "manifest.json").readText(Charsets.UTF_8)).getOrThrow()
        }.getOrNull() ?: return fail(binding, "MODULE_MANIFEST_MISSING")
        val entryRel = manifest.runtime.entry ?: return fail(binding, "MODULE_ENTRY_MISSING")
        return runContainer(binding, args, ctx, moduleDir, File(entryRel).name, binding.descriptor.handler, onOutput)
    }

    private suspend fun runContainer(
        binding: ToolBinding, args: JSONObject, ctx: ExecutionContext, moduleDir: File,
        scriptName: String, subcommand: String, onOutput: (String) -> Unit,
    ): DevToolResult {
        val manifest = runCatching {
            ModuleManifestParser(hostAppVersionCode).parse(File(moduleDir, "manifest.json").readText(Charsets.UTF_8)).getOrThrow()
        }.getOrNull() ?: return fail(binding, "MODULE_MANIFEST_MISSING")
        if (manifest.runtime.containerEnv == "lite") {
            runCatching { DevEnvironment.ensureLiteInstalled(context, workspaceRoot()) }
        } else if (!DevEnvironment.isBuiltinReady(context, manifest.runtime.containerEnv)) {
            return fail(binding, "环境 ${manifest.runtime.containerEnv} 未安装：请先在「设置 → 内置环境」安装或 env_install env=${manifest.runtime.containerEnv}")
        }
        if (!LinuxEnv.isInstalled(context)) return fail(binding, "Alpine 容器尚未初始化")
        val env = ModuleToolResults.buildModuleEnv(binding, args, ctx).toMutableMap()
        env["MOD_TOOL"] = subcommand
        val guestDir = "/root/modules/${binding.pkg}"
        val cmd = "/bin/sh $guestDir/scripts/$scriptName"
        val bind = ModuleBind(moduleDir, guestDir)
        val timeout = manifest.runtime.timeoutSec.coerceIn(30, 600).toLong()
        val r = LinuxEnv.run(
            context = context,
            workspaceRoot = workspaceRoot(),
            command = cmd,
            timeoutSec = timeout,
            workdir = "/",
            extraEnv = env,
            onOutput = onOutput,
            sharedStorageMode = SharedStorageMode.NONE,
            moduleBinds = listOf(bind),
        )
        val output = r.output.take(binding.descriptor.outputLimitChars)
        return DevToolResult(
            ok = r.ok,
            tool = binding.fullName,
            title = binding.descriptor.title,
            detail = subcommand,
            output = output,
        )
    }

    private fun fail(binding: ToolBinding, msg: String): DevToolResult =
        DevToolResult(ok = false, tool = binding.fullName, title = binding.descriptor.title, detail = binding.descriptor.handler, output = msg)
}

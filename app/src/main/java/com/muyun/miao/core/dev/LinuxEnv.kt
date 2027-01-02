package com.muyun.miao.core.dev

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.file.Files
import java.nio.file.Paths
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import com.muyun.miao.core.module.ModuleBind
import com.muyun.miao.core.module.SharedStorageMode

/**
 * 内置真实 Linux 开发环境（v0.1.22，自有实现；PRoot 二进制与 Alpine rootfs 资产移植自 Aiqyll，GPL-3.0）：
 * - APK 内置 Alpine 3.21 minirootfs 与 PRoot（arm64-v8a / x86_64），首次使用解压到应用私有目录；
 * - 通过 PRoot（nativeLibraryDir 中的 libproot.so + loader）运行真实 Alpine Linux 用户态，
 *   可执行 apk add / sh / java / node / python 等真实命令，不再只是宿主机自检脚本；
 * - 工作区 Mychangwu 绑定到容器内 /root/workspace，AI 与工具调用直接操作同一批文件。
 */
object LinuxEnv {
    private const val ROOTFS_VERSION = "alpine-3.21.3-muyun-v1"
    private const val ALPINE_BRANCH = "v3.21"
    private const val ALPINE_VERSION = "3.21.3"
    private const val ASSET_ARM = "container/alpine-rootfs-arm64.bin"
    private const val ASSET_X86 = "container/alpine-rootfs-x86_64.bin"

    data class Result(val ok: Boolean, val output: String, val exitCode: Int = -1, val cancelled: Boolean = false)

    /** 状态查询短缓存：isEnvInstalled / isInstalled 会被列表刷新与工具调用频繁访问，避免反复遍历 rootfs。v0.1.65：1.5s → 30s 降低每次 env_call 的重复磁盘校验开销。 */
    private const val CACHE_MS = 30_000L
    @Volatile private var installedAt = 0L
    @Volatile private var installedValue = false
    private val envReadyCache = ConcurrentHashMap<String, LongArray>()

    fun invalidateCache() {
        installedAt = 0L
        installedValue = false
        envReadyCache.clear()
    }

    /** 删除某个环境的安装标记并让缓存立即失效。 */
    fun clearEnvMarker(context: Context, key: String) {
        runCatching { envMarker(context, key).delete() }
        invalidateCache()
    }

    private fun linuxDir(context: Context): File = File(context.filesDir, "linux").apply { mkdirs() }

    fun rootfsDir(context: Context): File = File(linuxDir(context), "rootfs")

    fun envMarker(context: Context, key: String): File = File(linuxDir(context), "envs/$key.done")

    /** 内置环境是否真正安装完成：基础 rootfs 就绪 + 标记文件存在 + rootfs 内关键可执行文件真实存在（短缓存）。 */
    fun isEnvInstalled(context: Context, key: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        val cached = envReadyCache[key]
        if (cached != null && now - cached[0] in 0..CACHE_MS) return cached[1] == 1L
        val v = runCatching {
            isInstalled(context) && envMarker(context, key).isFile && verifyInstalledFiles(context, key)
        }.getOrDefault(false)
        envReadyCache[key] = longArrayOf(now, if (v) 1L else 0L)
        return v
    }

    /**
     * 按环境检查 rootfs 内真实工具是否存在（宿主机文件系统直接判断，毫秒级）：
     * 防止旧版本只写了记录/标记但实际下载或 apk 安装失败时被误判为「已安装」。
     * rootfs 里的绝对/相对符号链接是 Linux 视角，宿主机 File.exists 会把绝对链接解析到宿主机根，
     * 这里逐级在 rootfs 内解析链接，避免 python3/java 等符号链接被误判为缺失。
     */
    /** v0.1.92：读取 ELF e_machine（小端序）用于判断容器内二进制是否匹配手机 CPU 架构。 */
    private fun elfMachine(file: File): Int? = runCatching {
        if (!file.isFile) return null
        val head = ByteArray(20)
        file.inputStream().use { ins ->
            var off = 0
            while (off < head.size) {
                val n = ins.read(head, off, head.size - off)
                if (n <= 0) break
                off += n
            }
            if (off < head.size) return null
        }
        if (head[0] != 0x7f.toByte() || head[1] != 'E'.code.toByte() || head[2] != 'L'.code.toByte() || head[3] != 'F'.code.toByte()) return null
        (head[18].toInt() and 0xFF) or ((head[19].toInt() and 0xFF) shl 8)
    }.getOrNull()

    /** 当前设备 ABI 对应的 ELF 机器码（未知架构返回 null，不拦截）。 */
    private fun expectedElfMachine(): Int? {
        val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull().orEmpty().lowercase()
        return when {
            abi.contains("arm64") || abi.contains("aarch64") -> 0xB7
            abi.startsWith("armeabi") -> 0x28
            abi.contains("x86_64") || abi.contains("amd64") -> 0x3E
            abi.contains("x86") -> 0x03
            else -> null
        }
    }

    private fun verifyInstalledFiles(context: Context, key: String): Boolean {
        val r = rootfsDir(context)
        fun normalize(rel: String): String {
            val out = ArrayList<String>()
            rel.replace('\\', '/').split('/').forEach { seg ->
                when {
                    seg.isBlank() || seg == "." -> Unit
                    seg == ".." -> if (out.isNotEmpty()) out.removeAt(out.lastIndex)
                    else -> out += seg
                }
            }
            return out.joinToString("/")
        }
        fun resolve(rel: String): File? {
            var current = normalize(rel)
            var hops = 0
            while (hops++ < 10) {
                val f = File(r, current)
                val isLink = runCatching { Files.isSymbolicLink(f.toPath()) }.getOrDefault(false)
                if (!isLink) return f.takeIf { it.exists() }
                val target = runCatching { Files.readSymbolicLink(f.toPath()).toString() }.getOrNull() ?: return null
                current = if (target.startsWith("/")) normalize(target) else {
                    val parent = current.substringBeforeLast('/', "")
                    normalize(if (parent.isBlank()) target else "$parent/$target")
                }
            }
            return null
        }
        fun exists(rel: String) = resolve(rel)?.exists() == true
        fun dir(rel: String) = resolve(rel)?.isDirectory == true
        fun anyJvm(vararg names: String): Boolean {
            if (names.any { exists("usr/bin/$it") }) return true
            return runCatching {
                val jvm = File(r, "usr/lib/jvm")
                jvm.isDirectory && jvm.walkTopDown().maxDepth(4).any { it.isFile && it.name in names }
            }.getOrDefault(false)
        }
        return when (key) {
            "quick" -> exists("usr/bin/node") && exists("usr/bin/npm") && exists("usr/bin/python3") && exists("usr/bin/git")
            "compile" -> anyJvm("javac", "java") && exists("usr/local/bin/kotlinc")
            "reverse" -> anyJvm("java") && exists("usr/local/bin/apktool") && resolve("opt/jadx/bin/jadx")?.isFile == true
            "android" -> {
                // v0.1.92（修复截图 aapt2 架构不匹配反复失败）：旧版只检查 build-tools 目录存在，
                // 导致 x86_64 aapt2 残留时也判定「已安装」，env_install 直接复用不重装；
                // 这里校验 aapt2 真实存在且 ELF 架构与当前手机一致（arm64 需 AArch64 版）。
                val aapt2 = resolve("root/android/sdk/build-tools/36.0.0/aapt2")
                val expected = expectedElfMachine()
                val aapt2Ok = aapt2?.isFile == true && (expected == null || elfMachine(aapt2) == expected)
                // v0.5.4：手机容器不再安装 platform-tools/adb（无法自连调试），不再以 adb 作为就绪条件
                dir("root/android/sdk/platforms/android-36") &&
                    dir("root/android/sdk/platforms/android-35") &&
                    dir("root/android/sdk/platforms/android-34") &&
                    dir("root/android/sdk/build-tools/36.0.0") &&
                    dir("root/android/sdk/build-tools/35.0.0") &&
                    dir("root/android/sdk/build-tools/34.0.0") &&
                    aapt2Ok &&
                    exists("usr/local/bin/gradle") &&
                    anyJvm("javac")
            }
            else -> true
        }
    }

    fun markEnvInstalled(context: Context, key: String) {
        envMarker(context, key).apply { parentFile?.mkdirs() }.writeText("${System.currentTimeMillis()}", Charsets.UTF_8)
        invalidateCache()
    }

    /** 导入环境压缩包后恢复基础 rootfs 安装标记（v0.1.74：真实环境导出/导入用）。 */
    fun markBaseInstalled(context: Context) {
        runCatching {
            marker(context).apply { parentFile?.mkdirs() }.writeText(ROOTFS_VERSION, Charsets.UTF_8)
        }
        invalidateCache()
    }

    fun rootfsVersion(): String = ROOTFS_VERSION

    /**
     * 环境缺失诊断：返回 null 表示基础环境可用；否则返回面向用户的清晰原因与修复建议。
     * 供工具调用前检测（ToolRegistry）与界面状态提示复用，避免运行到一半才报错。
     */
    /** 仅检查内置资产与原生库是否齐全（未初始化 rootfs 不算缺失，因为安装流程会负责释放）。 */
    fun diagnosePrereqs(context: Context): String? {
        if (!archSupported(context)) {
            return "当前设备架构 ${Build.SUPPORTED_ABIS.joinToString("/")} 暂不支持内置 Linux（需要 arm64-v8a 或 x86_64）"
        }
        val asset = if (isX86(context)) ASSET_X86 else ASSET_ARM
        val assetOk = runCatching { context.assets.open(asset).use { it.read(); true } }.getOrDefault(false)
        if (!assetOk) {
            return "内置 Alpine rootfs 资源缺失（assets/$asset）：请重新安装完整 APK，或在仓库运行 scripts/bootstrap.sh --verify-assets"
        }
        val prootDir = prootDir(context)
        if (!File(prootDir, "libproot.so").isFile || !File(prootDir, "libproot-loader.so").isFile) {
            return "PRoot 运行库缺失（${prootDir.absolutePath}）：请安装包含 arm64-v8a / x86_64 原生库的完整 APK"
        }
        return null
    }

    fun diagnose(context: Context): String? {
        diagnosePrereqs(context)?.let { return it }
        if (!isInstalled(context)) {
            return "内置 Alpine Linux 基础环境尚未初始化：首次 env_install 会自动释放，也可到「设置 → 内置环境」点初始化（离线，无需联网）"
        }
        return null
    }

    private fun archSupported(context: Context): Boolean =
        Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "x86_64" }

    private fun isX86(context: Context): Boolean = Build.SUPPORTED_ABIS.firstOrNull()?.startsWith("x86") == true

    fun isInstalled(context: Context): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (installedAt > 0L && now - installedAt in 0..CACHE_MS && installedValue) return true
        val v = runCatching {
            val marker = File(linuxDir(context), ".installed")
            marker.isFile && marker.readText(Charsets.UTF_8).trim() == ROOTFS_VERSION &&
                File(rootfsDir(context), "bin/busybox").exists() &&
                (File(rootfsDir(context), "sbin/apk").exists() || File(rootfsDir(context), "usr/bin/apk").exists())
        }.getOrDefault(false)
        installedValue = v
        installedAt = now
        return v
    }

    /** 写入指定 Alpine 镜像源（DevEnvironment 测速后调用，安装时直接用最快源）。 */
    fun updateApkRepositories(context: Context, mirrorBase: String) {
        runCatching {
            val base = mirrorBase.trim().trimEnd('/')
            if (base.isEmpty()) return@runCatching
            val rootfs = rootfsDir(context)
            File(rootfs, "etc").mkdirs()
            File(rootfs, "etc/apk/repositories").writeText(
                "$base/alpine/$ALPINE_BRANCH/main\n" +
                    "$base/alpine/$ALPINE_BRANCH/community\n",
                Charsets.UTF_8,
            )
        }
    }

    /** 通用 tar.gz 解包（本地一键导入环境压缩包用）：复用校验过的 rootfs 解包器，跳过越界路径。 */
    fun extractTarGz(input: InputStream, destDir: File): Int {
        destDir.mkdirs()
        return GZIPInputStream(input).use { gz -> extractTar(gz, destDir, { false }, {}) }
    }

    /** 清理容器内 /tmp 残留（取消安装/下载失败时调用），只删除 rootfs/tmp 下的临时文件。 */
    fun cleanupTemp(context: Context) {
        runCatching {
            val tmp = File(rootfsDir(context), "tmp")
            if (!tmp.isDirectory) return@runCatching
            val rootPath = rootfsDir(context).canonicalFile.path
            tmp.listFiles()?.forEach { f ->
                val p = runCatching { f.canonicalFile.path }.getOrDefault("")
                if (p.startsWith(rootPath + File.separator)) runCatching { f.deleteRecursively() }
            }
        }
    }

    fun prootDir(context: Context): File = File(context.applicationInfo.nativeLibraryDir)

    private fun prootBin(context: Context): File = File(prootDir(context), "libproot.so")

    private fun marker(context: Context): File = File(linuxDir(context), ".installed")

    /**
     * 从 APK 资产解压内置 Alpine rootfs 到私有目录（离线、无需下载；失败返回错误信息）。
     * 仅首次使用或版本升级时需要；解压后即可通过 PRoot 运行真实 Linux 命令。
     */
    @Synchronized
    fun ensureInstalled(
        context: Context,
        cancel: () -> Boolean = { false },
        onProgress: (String, Float) -> Unit = { _, _ -> },
    ): Result {
        if (isInstalled(context)) return Result(true, "Alpine Linux 环境已就绪")
        if (!archSupported(context)) {
            return Result(false, "当前设备架构 ${Build.SUPPORTED_ABIS.joinToString("/")} 暂不支持内置 Linux（需要 arm64-v8a 或 x86_64）")
        }
        val proot = prootBin(context)
        if (!proot.isFile) {
            return Result(false, "PRoot 二进制缺失：${proot.absolutePath}（需要 jniLibs useLegacyPackaging=true）")
        }
        if (cancel()) return Result(false, "已取消释放内置 Alpine Linux 环境", -1, cancelled = true)
        val rootfs = rootfsDir(context)
        return try {
            onProgress("正在释放内置 Alpine Linux 基础环境…", 0.01f)
            runCatching { rootfs.deleteRecursively() }
            rootfs.mkdirs()
            val entries = extractRootfs(context, rootfs, cancel) { entriesSoFar ->
                val frac = 0.02f + 0.28f * (1f - kotlin.math.exp(-entriesSoFar / 300.0)).toFloat()
                if (entriesSoFar % 50 == 0) onProgress("解压 Alpine 基础系统（$entriesSoFar 项）…", frac.coerceAtMost(0.30f))
            }
            if (cancel()) {
                runCatching { rootfs.deleteRecursively() }
                runCatching { marker(context).delete() }
                invalidateCache()
                return Result(false, "已取消释放内置 Alpine Linux 环境", -1, cancelled = true)
            }
            // DNS 与 apk 源（阿里云镜像国内更稳）
            File(rootfs, "etc").mkdirs()
            File(rootfs, "etc/resolv.conf").writeText(
                "nameserver 223.5.5.5\nnameserver 119.29.29.29\nnameserver 8.8.8.8\n",
                Charsets.UTF_8,
            )
            File(rootfs, "etc/apk/repositories").writeText(
                "https://mirrors.aliyun.com/alpine/$ALPINE_BRANCH/main\n" +
                    "https://mirrors.aliyun.com/alpine/$ALPINE_BRANCH/community\n",
                Charsets.UTF_8,
            )
            File(rootfs, "root/workspace").mkdirs()
            File(rootfs, "tmp").mkdirs()
            File(rootfs, "root/.muyun").mkdirs()
            marker(context).writeText(ROOTFS_VERSION, Charsets.UTF_8)
            invalidateCache()
            onProgress("Alpine Linux 基础环境就绪（$entries 个文件）", 1f)
            Result(true, "Alpine Linux $ALPINE_VERSION 基础环境已释放到 ${rootfs.absolutePath}（$entries 个条目）")
        } catch (e: Exception) {
            runCatching { rootfs.deleteRecursively() }
            runCatching { marker(context).delete() }
            invalidateCache()
            if (cancel() || e is InterruptedException) {
                Result(false, "已取消释放内置 Alpine Linux 环境，已清理临时文件", -1, cancelled = true)
            } else {
                Result(false, "解压 Alpine Linux 失败：${e.message ?: "未知错误"}")
            }
        }
    }

    /**
     * 在真实 Alpine Linux 容器内执行一条命令（PRoot 伪 root，工作区挂载到 /root/workspace）。
     * @param workspaceRoot Mychangwu 根目录；绑定为容器内 /root/workspace
     * @param timeoutSec 超时时间（秒），超时会强制结束 PRoot 进程
     */
    /** v0.1.79：读取子进程 pid（兼容各 Android/JDK 组合：优先 Process.pid() 方法，再回退私有 pid 字段）。 */
    private fun processPidOf(process: Process): Long? {
        val byMethod = runCatching {
            val method = process.javaClass.methods.firstOrNull { it.name == "pid" && it.parameterCount == 0 }
                ?: return@runCatching null
            when (val v = method.invoke(process)) {
                is Long -> v
                is Int -> v.toLong()
                else -> null
            }
        }.getOrNull()
        if (byMethod != null && byMethod > 0L) return byMethod
        return runCatching {
            val field = process.javaClass.getDeclaredField("pid")
            field.isAccessible = true
            (field.get(process) as? Number)?.toLong()
        }.getOrNull()
    }

    /** v0.1.84：容器内存在 bash 时优先 bash（更贴近 Aiqyll 终端体验），否则回退 BusyBox sh。 */
    private fun shellFor(rootfs: File): String = if (File(rootfs, "bin/bash").exists()) "/bin/bash" else "/bin/sh"

    /** v0.1.84（借鉴 Aiqyll）：注入跟随手机时区的 TZ；精简镜像缺 zoneinfo 时退化为 POSIX 偏移写法。 */
    private fun containerTimeZone(rootfs: File): String {
        val tz = TimeZone.getDefault()
        if (File(rootfs, "usr/share/zoneinfo/${tz.id}").isFile) return tz.id
        val minutes = tz.getOffset(System.currentTimeMillis()) / 60_000
        return posixTimeZoneFor(minutes)
    }

    /**
     * v0.3.00（A3）：抽出 PRoot argv 构建，默认 SharedStorageMode.NONE 不绑定 /sdcard；
     * moduleBinds 仅把模块受管目录挂到 /root/modules/<pkg>（宿主侧已 chmod 只读）。
     */
    fun buildProotArgv(
        context: Context,
        rootfs: File,
        prootDir: File,
        workspaceRoot: File?,
        workdir: String = "/root/workspace",
        sharedStorageMode: SharedStorageMode = SharedStorageMode.NONE,
        moduleBinds: List<ModuleBind> = emptyList(),
        /** v0.5.1：预检自动映射的额外绑定（hostPath -> guestPath），如候选根 projects 目录挂到 /root/workspace/projects。 */
        extraBinds: List<Pair<String, String>> = emptyList(),
        shellCommand: String,
    ): List<String> {
        val proot = File(prootDir, "libproot.so")
        val argv = mutableListOf(
            proot.absolutePath,
            "-r", rootfs.absolutePath,
            "-b", "/dev", "-b", "/proc", "-b", "/sys", "-b", "/system", "-0",
            "--link2symlink", "--kill-on-exit",
        )
        if (sharedStorageMode != SharedStorageMode.NONE) {
            val sharedStorage = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
            if (sharedStorage != null && sharedStorage.isDirectory) {
                File(rootfs, "sdcard").mkdirs()
                argv.add("-b")
                argv.add("${sharedStorage.absolutePath}:/sdcard")
            }
        }
        File(rootfs, "root/workspace").mkdirs()
        File(rootfs, "root/env").mkdirs()
        if (workspaceRoot != null && workspaceRoot.exists()) {
            argv.add("-b")
            argv.add("${workspaceRoot.absolutePath}:/root/workspace")
            val envDir = runCatching { DataWorkspace.envRootFor(workspaceRoot) }.getOrNull()
            if (envDir != null && (envDir.exists() || envDir.mkdirs())) {
                argv.add("-b")
                argv.add("${envDir.absolutePath}:/root/env")
            }
        }
        for (bind in moduleBinds) {
            val guest = if (bind.guestPath.startsWith("/root/modules/")) bind.guestPath
            else "/root/modules/" + bind.guestPath.substringAfterLast('/')
            argv.add("-b")
            argv.add("${bind.hostDir.absolutePath}:$guest")
        }
        // v0.5.1：自动映射绑定（工作区 projects 缺失时把真实项目目录挂到容器内）
        for ((host, guest) in extraBinds) {
            if (host.isBlank() || guest.isBlank() || !guest.startsWith("/root/workspace")) continue
            runCatching { File(rootfs, guest.trimStart('/')).mkdirs() }
            argv.add("-b")
            argv.add("$host:$guest")
        }
        argv.add("-w")
        argv.add(workdir)
        argv.add(shellFor(rootfs))
        argv.add("-c")
        argv.add(shellCommand)
        return argv
    }

    fun run(
        context: Context,
        workspaceRoot: File?,
        command: String,
        timeoutSec: Long = 60L,
        workdir: String = "/root/workspace",
        extraEnv: Map<String, String> = emptyMap(),
        cancel: () -> Boolean = { false },
        onOutput: (String) -> Unit = {},
        sharedStorageMode: SharedStorageMode = com.muyun.miao.core.module.RuntimePolicy.sharedStorageMode,
        moduleBinds: List<ModuleBind> = emptyList(),
    ): Result {
        if (!isInstalled(context)) {
            return Result(false, "Linux 环境尚未初始化：请先初始化内置 Alpine 环境（设置会保留本地，不联网下载）")
        }
        val rootfs = rootfsDir(context)
        val prootDir = prootDir(context)
        val proot = File(prootDir, "libproot.so")
        val loader = File(prootDir, "libproot-loader.so")
        val loader32 = File(prootDir, "libproot-loader32.so")
        if (!proot.isFile || !loader.isFile) {
            return Result(false, "PRoot 运行库缺失：${prootDir.absolutePath}")
        }
        val tmpDir = File(rootfs, "tmp").apply { mkdirs() }
        // v0.3.00：PRoot 参数统一由 buildProotArgv 生成（默认不绑定 /sdcard，模块目录只读绑定）
        // v0.5.1（修复 /root/workspace/projects 不存在导致 ls/wc/cd 失败）：
        // 执行前预检项目目录是否存在：缺失时自动绑定候选根（公共 Mychangwu / 应用专属 Mychangwu）里的真实项目目录；
        // 真的没有该目录则直接返回结构化可操作错误，不把空路径交给 shell 报一堆 No such file or directory。
        // 同时完成宿主路径 → /root/workspace 的归一改写（兼容 / 与 \）。
        val candidateRoots = ArrayList<File>(3)
        runCatching { candidateRoots += File(Environment.getExternalStorageDirectory(), DevWorkspace.ROOT_NAME) }
        runCatching { context.getExternalFilesDir(null)?.let { candidateRoots += File(it, DevWorkspace.ROOT_NAME) } }
        val preflight = WorkspacePreflight.prepare(workspaceRoot, command, candidateRoots)
        if (!preflight.ok) return Result(false, preflight.error, -1)
        val containerCommand = preflight.command
        val argv = buildProotArgv(
            context = context,
            rootfs = rootfs,
            prootDir = prootDir,
            workspaceRoot = workspaceRoot,
            workdir = workdir,
            sharedStorageMode = sharedStorageMode,
            moduleBinds = moduleBinds,
            extraBinds = preflight.binds,
            shellCommand = containerCommand,
        )

        val pb = ProcessBuilder(argv)
        pb.directory(workspaceRoot?.takeIf { it.isDirectory } ?: linuxDir(context))
        pb.redirectErrorStream(true)
        // v0.1.64：非交互命令统一把 stdin 接到 /dev/null，避免 cat/python/node 等等待输入导致误报「命令执行超时」
        runCatching { pb.redirectInput(ProcessBuilder.Redirect.from(File("/dev/null"))) }
        pb.environment().apply {
            put("PROOT_TMP_DIR", tmpDir.absolutePath)
            put("PROOT_LOADER", loader.absolutePath)
            put("PROOT_LOADER_32", loader32.absolutePath)
            put("LD_LIBRARY_PATH", "$prootDir:/system/lib64:/system/lib")
            put("HOME", "/root")
            put("PATH", "/root/android/sdk/cmdline-tools/latest/bin:/root/android/sdk/platform-tools:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin")
            put("TMPDIR", "/tmp")
            put("TERM", "dumb")
            put("LANG", "C.UTF-8")
            // v0.1.84（借鉴 Aiqyll）：容器时间跟随手机；共享存储仓库属主与容器 euid 不同时避免 git dubious ownership
            put("TZ", containerTimeZone(rootfs))
            put("GIT_CONFIG_COUNT", "1")
            put("GIT_CONFIG_KEY_0", "safe.directory")
            put("GIT_CONFIG_VALUE_0", "*")
            extraEnv.forEach { (k, v) -> put(k, v) }
        }
        val process = try {
            pb.start()
        } catch (e: Exception) {
            return Result(false, "启动 Linux 环境失败：${e.message ?: "未知错误"}")
        }
        // 实时逐行读取输出（供进度条/日志/取消响应），同时保留头尾避免超大输出占满内存
        // v0.1.79：超时/取消时回收整棵 PRoot 后代进程树（参考 Aiqyll LinuxContainerEngine.terminateProcessTree）：
        // 仅 destroyForcibly() proot 主进程时，--kill-on-exit 不会执行，sleep/jadx/java/curl 等子进程变孤儿继续
        // 抢占 CPU/IO/网络，导致后续 env_call 越来越慢、更容易超时。改为 TERM 宽限 → /proc children 递归 SIGKILL。
        val descendants = LinkedHashSet<Long>()
        fun collectTree(pid: Long) {
            val taskDir = File("/proc/$pid/task")
            val tids = runCatching { taskDir.list()?.toList() }.getOrNull().orEmpty()
            for (tid in tids) {
                val txt = runCatching { File(taskDir, "$tid/children").readText().trim() }.getOrNull().orEmpty()
                if (txt.isEmpty()) continue
                txt.split(Regex("\\s+")).forEach { part ->
                    val child = part.toLongOrNull() ?: return@forEach
                    if (child > 0 && descendants.add(child)) collectTree(child)
                }
            }
        }
        // v0.1.84（低功耗）：直接 Os.kill 系统调用发信号，不再为每个后代节点 fork /system/bin/kill 进程
        fun signalPid(pid: Long, signal: Int) {
            if (pid in 1..Int.MAX_VALUE.toLong()) runCatching { Os.kill(pid.toInt(), signal) }
        }
        fun killProcessTree() {
            val rootPid = processPidOf(process)
            if (rootPid != null) {
                collectTree(rootPid)
                // 1) 优雅终止：先让 proot 正常收到 TERM 执行 --kill-on-exit，后代一并 TERM
                signalPid(rootPid, OsConstants.SIGTERM)
                descendants.toList().asReversed().forEach { signalPid(it, OsConstants.SIGTERM) }
                runCatching { process.destroy() }
                runCatching { process.waitFor(250, TimeUnit.MILLISECONDS) }
                // 2) 宽限期后重新收集（期间可能新派生后代），整棵树 SIGKILL，最后强杀 proot 主进程
                collectTree(rootPid)
                descendants.toList().asReversed().forEach { signalPid(it, OsConstants.SIGKILL) }
                signalPid(rootPid, OsConstants.SIGKILL)
            }
            runCatching { process.destroyForcibly() }
            runCatching { process.outputStream.close() }
            runCatching { process.errorStream.close() }
            runCatching { process.inputStream.close() }
        }
        // 有界队列形成背压：进程狂刷输出（如 yes）时不会无限堆积字符串撑爆内存；读取线程按行限幅防超长单行 OOM
        val queue = LinkedBlockingQueue<String>(512)
        val reader = Thread({
            runCatching {
                BoundedLineReader(InputStreamReader(process.inputStream, Charsets.UTF_8)).use { br ->
                    while (true) {
                        val line = br.readLine() ?: break
                        val text = if (line.truncated) "${line.text}\n$STREAM_LINE_TRUNCATED_NOTE" else line.text
                        queue.put(text)
                    }
                }
            }
        }, "linux-run-out").apply { isDaemon = true; start() }

        // v0.1.84（低功耗）：头尾限幅累积，替代反复 delete 中段的 StringBuilder，降低长命令 CPU/GC
        val out = BoundedOutput(headLimit = 16_000, tailLimit = 24_000)
        fun appendLine(line: String) {
            out.append(line)
            out.append("\n")
        }
        var cancelled = false
        var timedOut = false
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSec.coerceAtLeast(1L))
        try {
            while (true) {
                if (cancel()) {
                    cancelled = true
                    killProcessTree()
                    break
                }
                // 100ms 轮询（原 20ms）：长命令期间减少 5 倍无效唤醒，取消响应仍 <0.1s，更省电
                val line = queue.poll(100, TimeUnit.MILLISECONDS)
                if (line != null) {
                    appendLine(line)
                    runCatching { onOutput(line) }
                    continue
                }
                if (!process.isAlive) break
                if (System.nanoTime() > deadline) {
                    timedOut = true
                    killProcessTree()
                    break
                }
            }
        } finally {
            if (!process.isAlive) runCatching { process.waitFor(200, TimeUnit.MILLISECONDS) }
            // 边排空边等读取线程结束（有界队列下线程可能阻塞在 put，直接 join 会超时丢尾部输出）
            val drainDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            while (true) {
                val tail = queue.poll(50, TimeUnit.MILLISECONDS)
                if (tail != null) {
                    appendLine(tail)
                    runCatching { onOutput(tail) }
                    continue
                }
                if (!reader.isAlive && queue.isEmpty()) break
                if (System.nanoTime() > drainDeadline) break
            }
        }
        val code = runCatching { process.exitValue() }.getOrDefault(-1)
        val rawText = out.build().trimEnd()
        // v0.5.1：自动映射提示只加一行（精简，不把长模板反复注入上下文）
        val text = if (preflight.note.isBlank()) rawText else (preflight.note + if (rawText.isBlank()) "" else "\n" + rawText)
        return when {
            cancelled -> Result(
                false,
                "已取消执行（已终止进程）" + if (text.isNotBlank()) "\n${clipOutputTail(text, 2000)}" else "",
                -1,
                cancelled = true,
            )
            timedOut -> Result(
                false,
                "命令执行超时（${timeoutSec}s）已终止" + if (text.isNotBlank()) "\n${clipOutputTail(text, 6000)}" else "",
                -1,
            )
            code == 0 -> Result(true, clipOutputTail(text, 40_000).ifBlank { "（无输出）" }, code)
            else -> Result(false, clipOutputTail(text, 40_000), code)
        }
    }

    /** 当前沙箱挂载映射摘要（供 env_list / 诊断快速展示，不启动进程）。 */
    fun mountSummary(workspaceRoot: File): String {
        val shared = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
        val envDir = runCatching { DataWorkspace.envRootFor(workspaceRoot) }.getOrNull()
        return "/root/workspace ← ${workspaceRoot.absolutePath}；" +
            "/root/env ← ${envDir?.absolutePath ?: "未设置"}；" +
            "/sdcard ← ${shared?.absolutePath ?: "未检测到"}（安卓共享存储）"
    }

    /**
     * 沙箱自检（v0.1.51）：容器内实测目录挂载与文件读写，确认 /root/workspace、/root/env、/sdcard 是否可读写。
     * 宿主侧先检查真实目录与权限；容器侧创建/读回/清理测试文件；必需目录失败返回 ok=false，/sdcard 不可用仅提示。
     */
    fun checkSandbox(context: Context, workspaceRoot: File): Result {
        if (!isInstalled(context)) {
            return Result(false, "内置 Alpine Linux 基础环境尚未初始化：请先初始化（设置 → 内置环境）或调用 env_install env=quick")
        }
        val shared = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
        val envDir = runCatching { DataWorkspace.envRootFor(workspaceRoot) }.getOrNull()
        val host = buildString {
            appendLine("== 宿主侧（Android） ==")
            appendLine("- 工作区：${workspaceRoot.absolutePath}（存在=${workspaceRoot.isDirectory} 可读=${workspaceRoot.canRead()} 可写=${workspaceRoot.canWrite()}）")
            if (envDir != null) appendLine("- 工具环境目录：${envDir.absolutePath}（存在=${envDir.isDirectory} 可读=${envDir.canRead()} 可写=${envDir.canWrite()}）")
            if (shared != null) appendLine("- 安卓共享存储：${shared.absolutePath}（存在=${shared.isDirectory} 可读=${shared.canRead()} 可写=${shared.canWrite()}）")
        }
        val script = """
echo "== 容器侧（Alpine PRoot） =="
uname -a 2>&1
cat /etc/alpine-release 2>/dev/null || echo "（未找到 /etc/alpine-release）"
echo "== 挂载映射（宿主 → 容器） =="
echo "/root/workspace ← ${workspaceRoot.absolutePath}"
echo "/root/env ← ${envDir?.absolutePath ?: "未设置"}"
echo "/sdcard ← ${shared?.absolutePath ?: "未检测到共享存储"}"
echo "== 目录可见性 =="
for d in /root/workspace /root/env /sdcard /tmp; do
  if [ -d "${'$'}d" ]; then echo "存在: ${'$'}d"; else echo "缺失: ${'$'}d"; fi
done
echo "== 文件读写测试（写入→读回→删除） =="
fail=0
for d in /root/workspace /root/env /tmp /sdcard; do
  f="${'$'}d/.muyun_rw_test_${'$'}${'$'}"
  if [ ! -d "${'$'}d" ]; then
    echo "跳过（未挂载）: ${'$'}d"
    [ "${'$'}d" = "/sdcard" ] || fail=1
    continue
  fi
  if echo "muyun-ok" > "${'$'}f" 2>/dev/null && [ "${'$'}(cat "${'$'}f" 2>/dev/null)" = "muyun-ok" ]; then
    echo "可读写: ${'$'}d"
  else
    echo "不可写（只读或无权限）: ${'$'}d"
    [ "${'$'}d" = "/sdcard" ] || fail=1
  fi
  rm -f "${'$'}f" 2>/dev/null || true
done
echo "== 安卓目录读取示例 =="
if [ -d /sdcard ]; then
  ls /sdcard 2>&1 | head -n 8
  if [ -d /sdcard/Mychangwu ]; then
    echo "ls /sdcard/Mychangwu:"
    ls /sdcard/Mychangwu 2>&1 | head -n 8
  fi
else
  echo "/sdcard 未挂载（无共享存储或未授权）"
fi
echo "== 工作区读取示例 =="
ls /root/workspace 2>&1 | head -n 8
exit ${'$'}fail
""".trimIndent()
        val r = run(context, workspaceRoot, script, timeoutSec = 45L)
        val verdict = if (r.ok) "沙箱必需目录（/root/workspace、/root/env、/tmp）读写正常" else "沙箱检测失败：必需目录不可读/写，详见日志"
        return Result(r.ok, host + verdict + "\n" + r.output, r.exitCode, r.cancelled)
    }

    private fun clipOutputTail(raw: String, max: Int): String {
        val text = raw.trimEnd()
        if (text.length <= max) return text
        val tail = max * 3 / 4
        val head = max - tail
        return text.take(head) + "\n…（中间 ${text.length - head - tail} 字符已省略）…\n" + text.takeLast(tail)
    }

    // ---------------- tar.gz 解压（纯 Kotlin，无额外依赖；支持目录/文件/符号链接/硬链接/GNU 长文件名/PAX） ----------------

    private fun extractRootfs(
        context: Context,
        destDir: File,
        cancel: () -> Boolean,
        onProgress: (Int) -> Unit,
    ): Int {
        val asset = if (isX86(context)) ASSET_X86 else ASSET_ARM
        context.assets.open(asset).use { raw ->
            GZIPInputStream(raw).use { gz ->
                return extractTar(gz, destDir, cancel, onProgress)
            }
        }
    }

    private fun readFully(input: InputStream, buf: ByteArray): Boolean {
        var off = 0
        while (off < buf.size) {
            val n = input.read(buf, off, buf.size - off)
            if (n < 0) return off > 0
            off += n
        }
        return true
    }

    private fun cString(buf: ByteArray, offset: Int, length: Int): String {
        var end = offset
        val limit = minOf(buf.size, offset + length)
        while (end < limit && buf[end].toInt() != 0) end++
        return String(buf, offset, end - offset, Charsets.UTF_8).trim()
    }

    private fun parseOctal(buf: ByteArray, offset: Int, length: Int): Long {
        val first = buf[offset].toInt() and 0xFF
        if (first and 0x80 != 0) {
            // base-256（大文件）
            var value = 0L
            for (i in 1 until length) {
                value = (value shl 8) or (buf[offset + i].toLong() and 0xFF)
            }
            return value
        }
        var value = 0L
        for (i in 0 until length) {
            val c = buf[offset + i].toInt().toChar()
            if (c == '\u0000' || c == ' ') continue
            if (c !in '0'..'7') break
            value = value * 8 + (c - '0')
        }
        return value
    }

    private fun skipFully(input: InputStream, count: Long) {
        var left = count
        val buf = ByteArray(8192)
        while (left > 0) {
            val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (n < 0) break
            left -= n
        }
    }

    private fun readStringData(input: InputStream, size: Long): String {
        if (size <= 0 || size > 64 * 1024) {
            skipFully(input, size)
            return ""
        }
        val data = ByteArray(size.toInt())
        var off = 0
        while (off < data.size) {
            val n = input.read(data, off, data.size - off)
            if (n < 0) break
            off += n
        }
        val pad = ((512 - (size % 512)) % 512).toInt()
        if (pad > 0) skipFully(input, pad.toLong())
        return String(data, 0, off, Charsets.UTF_8).trim('\u0000')
    }

    private fun parsePax(text: String): Pair<String?, String?> {
        var path: String? = null
        var link: String? = null
        var i = 0
        while (i < text.length) {
            val sp = text.indexOf(' ', i)
            if (sp <= i) break
            val len = text.substring(i, sp).toIntOrNull() ?: break
            if (len <= 0) break
            val end = minOf(text.length, i + len)
            val rec = text.substring(sp + 1, end).trimEnd('\n')
            val eq = rec.indexOf('=')
            if (eq > 0) {
                val k = rec.substring(0, eq)
                val v = rec.substring(eq + 1)
                if (k == "path") path = v
                if (k == "linkpath") link = v
            }
            i = end
        }
        return path to link
    }

    private fun applyMode(file: File, mode: Int) {
        val ownerExec = (mode and 0b001_000_000) != 0
        if (ownerExec) file.setExecutable(true, false)
        file.setReadable(true, false)
        if ((mode and 0b010_000_000) != 0) file.setWritable(true, false)
    }

    private fun extractTar(
        input: InputStream,
        destDir: File,
        cancel: () -> Boolean,
        onProgress: (Int) -> Unit,
    ): Int {
        val destCanon = destDir.canonicalPath
        val header = ByteArray(512)
        var count = 0
        var pendingLongName: String? = null
        var pendingLongLink: String? = null
        while (true) {
            if (cancel()) throw InterruptedException("cancelled")
            if (!readFully(input, header)) break
            if (header.all { it.toInt() == 0 }) break
            val type = header[156].toInt().toChar()
            val size = parseOctal(header, 124, 12)
            if (type == 'L') {
                pendingLongName = readStringData(input, size).trimEnd('\u0000')
                continue
            }
            if (type == 'K') {
                pendingLongLink = readStringData(input, size).trimEnd('\u0000')
                continue
            }
            if (type == 'x' || type == 'g') {
                val pax = readStringData(input, size)
                val (p, l) = parsePax(pax)
                if (p != null) pendingLongName = p
                if (l != null) pendingLongLink = l
                continue
            }
            val rawName = cString(header, 0, 100)
            val prefix = cString(header, 345, 155)
            var name = if (prefix.isNotEmpty()) "$prefix/$rawName" else rawName
            if (pendingLongName != null) {
                name = pendingLongName
                pendingLongName = null
            }
            var linkName = cString(header, 157, 100)
            if (pendingLongLink != null) {
                linkName = pendingLongLink
                pendingLongLink = null
            }
            val mode = parseOctal(header, 100, 8).toInt()
            val rel = name.removePrefix("./").trimStart('/')
            if (rel.isEmpty() || rel.contains("..")) {
                skipFully(input, size)
                val pad0 = ((512 - (size % 512)) % 512).toLong()
                if (pad0 > 0) skipFully(input, pad0)
                continue
            }
            val out = File(destDir, rel)
            if (!out.canonicalPath.startsWith(destCanon + File.separator) && out.canonicalPath != destCanon) {
                skipFully(input, size)
                val pad0 = ((512 - (size % 512)) % 512).toLong()
                if (pad0 > 0) skipFully(input, pad0)
                continue
            }
            when (type) {
                '5' -> {
                    out.mkdirs()
                    skipFully(input, size)
                }
                '2' -> {
                    out.parentFile?.mkdirs()
                    runCatching {
                        if (Files.isSymbolicLink(out.toPath()) || out.exists()) out.delete()
                        Files.createSymbolicLink(out.toPath(), Paths.get(linkName))
                    }
                    skipFully(input, size)
                }
                '1' -> {
                    out.parentFile?.mkdirs()
                    val targetRel = linkName.removePrefix("./").trimStart('/')
                    val target = File(destDir, targetRel)
                    runCatching {
                        if (out.exists()) out.delete()
                        Files.createLink(out.toPath(), target.toPath())
                    }.onFailure {
                        runCatching { if (target.isFile) target.copyTo(out, overwrite = true) }
                    }
                    skipFully(input, size)
                }
                '0', '\u0000', '7' -> {
                    out.parentFile?.mkdirs()
                    runCatching {
                        out.outputStream().buffered().use { output ->
                            var left = size
                            val buf = ByteArray(8192)
                            while (left > 0) {
                                val want = minOf(buf.size.toLong(), left).toInt()
                                val n = input.read(buf, 0, want)
                                if (n < 0) break
                                output.write(buf, 0, n)
                                left -= n
                            }
                        }
                        applyMode(out, mode)
                    }
                    val pad = ((512 - (size % 512)) % 512).toLong()
                    if (pad > 0) skipFully(input, pad)
                    count++
                    if (count % 50 == 0) onProgress(count)
                }
                else -> {
                    skipFully(input, size)
                    val pad = ((512 - (size % 512)) % 512).toLong()
                    if (pad > 0) skipFully(input, pad)
                }
            }
            if (type == '5' || type == '2' || type == '1') {
                // 这些条目通常 size=0，无数据块需要跳过
            }
        }
        onProgress(count)
        return count
    }
}

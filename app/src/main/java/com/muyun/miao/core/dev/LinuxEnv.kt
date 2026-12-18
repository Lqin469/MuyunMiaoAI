package com.muyun.miao.core.dev

import android.content.Context
import android.os.Build
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Paths
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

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

    data class Result(val ok: Boolean, val output: String, val exitCode: Int = -1)

    private fun linuxDir(context: Context): File = File(context.filesDir, "linux").apply { mkdirs() }

    fun rootfsDir(context: Context): File = File(linuxDir(context), "rootfs")

    fun envMarker(context: Context, key: String): File = File(linuxDir(context), "envs/$key.done")

    /** 内置环境是否真正安装完成：基础 rootfs 就绪 + 标记文件存在 + rootfs 内关键可执行文件真实存在。 */
    fun isEnvInstalled(context: Context, key: String): Boolean = runCatching {
        isInstalled(context) && envMarker(context, key).isFile && verifyInstalledFiles(context, key)
    }.getOrDefault(false)

    /**
     * 按环境检查 rootfs 内真实工具是否存在（宿主机文件系统直接判断，毫秒级）：
     * 防止旧版本只写了记录/标记但实际下载或 apk 安装失败时被误判为「已安装」。
     * rootfs 里的绝对/相对符号链接是 Linux 视角，宿主机 File.exists 会把绝对链接解析到宿主机根，
     * 这里逐级在 rootfs 内解析链接，避免 python3/java 等符号链接被误判为缺失。
     */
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
            "android" -> exists("root/android/sdk/platform-tools/adb") &&
                dir("root/android/sdk/platforms/android-36") &&
                dir("root/android/sdk/platforms/android-35") &&
                dir("root/android/sdk/platforms/android-34") &&
                dir("root/android/sdk/build-tools/36.0.0") &&
                dir("root/android/sdk/build-tools/35.0.0") &&
                dir("root/android/sdk/build-tools/34.0.0") &&
                exists("usr/local/bin/gradle") &&
                anyJvm("javac")
            else -> true
        }
    }

    fun markEnvInstalled(context: Context, key: String) {
        envMarker(context, key).apply { parentFile?.mkdirs() }.writeText("${System.currentTimeMillis()}", Charsets.UTF_8)
    }

    private fun archSupported(context: Context): Boolean =
        Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "x86_64" }

    private fun isX86(context: Context): Boolean = Build.SUPPORTED_ABIS.firstOrNull()?.startsWith("x86") == true

    fun isInstalled(context: Context): Boolean = runCatching {
        val marker = File(linuxDir(context), ".installed")
        marker.isFile && marker.readText(Charsets.UTF_8).trim() == ROOTFS_VERSION &&
            File(rootfsDir(context), "bin/busybox").exists() &&
            (File(rootfsDir(context), "sbin/apk").exists() || File(rootfsDir(context), "usr/bin/apk").exists())
    }.getOrDefault(false)

    fun prootDir(context: Context): File = File(context.applicationInfo.nativeLibraryDir)

    private fun prootBin(context: Context): File = File(prootDir(context), "libproot.so")

    private fun marker(context: Context): File = File(linuxDir(context), ".installed")

    /**
     * 从 APK 资产解压内置 Alpine rootfs 到私有目录（离线、无需下载；失败返回错误信息）。
     * 仅首次使用或版本升级时需要；解压后即可通过 PRoot 运行真实 Linux 命令。
     */
    @Synchronized
    fun ensureInstalled(context: Context, onProgress: (String) -> Unit = {}): Result {
        if (isInstalled(context)) return Result(true, "Alpine Linux 环境已就绪")
        if (!archSupported(context)) {
            return Result(false, "当前设备架构 ${Build.SUPPORTED_ABIS.joinToString("/")} 暂不支持内置 Linux（需要 arm64-v8a 或 x86_64）")
        }
        val proot = prootBin(context)
        if (!proot.isFile) {
            return Result(false, "PRoot 二进制缺失：${proot.absolutePath}（需要 jniLibs useLegacyPackaging=true）")
        }
        val rootfs = rootfsDir(context)
        return try {
            onProgress("正在释放内置 Alpine Linux 基础环境…")
            runCatching { rootfs.deleteRecursively() }
            rootfs.mkdirs()
            val entries = extractRootfs(context, rootfs) { entriesSoFar ->
                if (entriesSoFar % 100 == 0) onProgress("解压 Alpine 基础系统（$entriesSoFar 项）…")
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
            onProgress("Alpine Linux 基础环境就绪（$entries 个文件）")
            Result(true, "Alpine Linux $ALPINE_VERSION 基础环境已释放到 ${rootfs.absolutePath}（$entries 个条目）")
        } catch (e: Exception) {
            runCatching { rootfs.deleteRecursively() }
            runCatching { marker(context).delete() }
            Result(false, "解压 Alpine Linux 失败：${e.message ?: "未知错误"}")
        }
    }

    /**
     * 在真实 Alpine Linux 容器内执行一条命令（PRoot 伪 root，工作区挂载到 /root/workspace）。
     * @param workspaceRoot Mychangwu 根目录；绑定为容器内 /root/workspace
     * @param timeoutSec 超时时间（秒），超时会强制结束 PRoot 进程
     */
    fun run(
        context: Context,
        workspaceRoot: File?,
        command: String,
        timeoutSec: Long = 60L,
        workdir: String = "/root/workspace",
        extraEnv: Map<String, String> = emptyMap(),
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
        val argv = mutableListOf(
            proot.absolutePath,
            "-r", rootfs.absolutePath,
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "-b", "/system",
            "-0",
            "--kill-on-exit",
        )
        File(rootfs, "root/workspace").mkdirs()
        if (workspaceRoot != null && workspaceRoot.exists()) {
            argv.add("-b")
            argv.add("${workspaceRoot.absolutePath}:/root/workspace")
            argv.add("-w")
            argv.add(workdir)
        } else {
            argv.add("-w")
            argv.add(workdir)
        }
        argv.add("/bin/sh")
        argv.add("-c")
        argv.add(command)

        val outFile = runCatching { File.createTempFile("linux_run_", ".out", linuxDir(context)) }.getOrNull()
            ?: return Result(false, "无法创建输出临时文件")
        return try {
            val pb = ProcessBuilder(argv)
            pb.directory(workspaceRoot?.takeIf { it.isDirectory } ?: linuxDir(context))
            pb.redirectErrorStream(true)
            pb.redirectOutput(outFile)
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
                extraEnv.forEach { (k, v) -> put(k, v) }
            }
            val process = pb.start()
            val finished = process.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                runCatching { process.destroyForcibly() }
                val partial = runCatching { clipOutputTail(outFile.readText(Charsets.UTF_8), 6000) }.getOrDefault("")
                Result(false, "命令执行超时（${timeoutSec}s）已终止\n$partial", -1)
            } else {
                val output = runCatching { clipOutputTail(outFile.readText(Charsets.UTF_8), 16_000) }.getOrDefault("")
                val code = process.exitValue()
                Result(code == 0, output.ifBlank { "（无输出）" }.trimEnd(), code)
            }
        } catch (e: Exception) {
            Result(false, "启动 Linux 环境失败：${e.message ?: "未知错误"}")
        } finally {
            runCatching { outFile.delete() }
        }
    }

    private fun clipOutputTail(raw: String, max: Int): String {
        val text = raw.trimEnd()
        if (text.length <= max) return text
        val tail = max * 3 / 4
        val head = max - tail
        return text.take(head) + "\n…（中间 ${text.length - head - tail} 字符已省略）…\n" + text.takeLast(tail)
    }

    // ---------------- tar.gz 解压（纯 Kotlin，无额外依赖；支持目录/文件/符号链接/硬链接/GNU 长文件名/PAX） ----------------

    private fun extractRootfs(context: Context, destDir: File, onProgress: (Int) -> Unit): Int {
        val asset = if (isX86(context)) ASSET_X86 else ASSET_ARM
        context.assets.open(asset).use { raw ->
            GZIPInputStream(raw).use { gz ->
                return extractTar(gz, destDir, onProgress)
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

    private fun extractTar(input: InputStream, destDir: File, onProgress: (Int) -> Unit): Int {
        val destCanon = destDir.canonicalPath
        val header = ByteArray(512)
        var count = 0
        var pendingLongName: String? = null
        var pendingLongLink: String? = null
        while (true) {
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

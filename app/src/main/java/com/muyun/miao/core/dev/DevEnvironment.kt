package com.muyun.miao.core.dev

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.DocumentsContract
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.Paths
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 内置真实开发环境 + AI 统一工具目录（v0.1.22）：
 * - 基础是内置的 Alpine Linux（PRoot，见 [LinuxEnv]），离线释放、可运行真实 apk / shell / java / node / python 命令；
 * - 四套环境（android / quick / reverse / compile）的安装 = 在真实 Linux 容器内执行 apk add 与工具下载，
 *   安装状态以容器内标记文件为准，不再生成宿主机自检脚本；
 * - 所有 AI 下载/登记的工具仍统一存放在 MuyunData/环境/ 并记录到 manifest.json 与 工具清单.md，
 *   已存在直接复用不重复下载；空间管理与开发环境页可逐项自定义删除。
 */
data class BuiltinEnv(
    val key: String,
    val name: String,
    val subtitle: String,
    val desc: String,
    val tools: List<String>,
    /** 在真实 Alpine Linux 容器内执行的安装命令（apk add / 下载 SDK 等）。 */
    val installCommand: String,
    /** env_call 不传 command 时在容器内执行的默认命令。 */
    val defaultCommand: String,
    /** 调用环境前的 PATH/环境变量前缀。 */
    val prelude: String = "",
    /** 安装完成后在容器内二次校验的工具存在性命令（失败不算安装完成）。 */
    val verifyCommand: String = "",
    val approxSize: String = "",
)

data class EnvRecord(
    val id: String,
    val name: String,
    val envKey: String,
    /** environment = 内置环境本体；tool = 登记 / 下载的工具。 */
    val kind: String,
    val version: String = "1.0",
    /** 环境为 linux:alpine；工具为相对 环境/ 目录的入口文件。 */
    val entry: String,
    /** built-in-linux / download:<url> / workspace:<相对路径> / custom。 */
    val source: String,
    val sizeBytes: Long = 0L,
    val installedAt: Long = System.currentTimeMillis(),
    val lastUsedAt: Long = 0L,
    val note: String = "",
    val sha256: String = "",
) {
    val kindLabel: String get() = when {
        kind == "environment" && source.startsWith("local:") -> "本地环境"
        kind == "environment" -> "内置环境"
        else -> "工具"
    }
}

data class EnvOpResult(
    val ok: Boolean,
    val message: String,
    val record: EnvRecord? = null,
    val cancelled: Boolean = false,
    /** 完整输出日志（含报错详情），供「报错日志详情」一键复制排查。 */
    val log: String = "",
)

/** 环境安装/下载实时进度（内置环境容器安装、rootfs 释放、工具 URL 下载共用）。 */
data class EnvInstallProgress(
    val active: Boolean = false,
    val envKey: String = "",
    val title: String = "",
    val stage: String = "",
    /** 0f..1f；容器安装为按输出行平滑估算，URL 下载按真实字节。 */
    val progress: Float = 0f,
    val bytesDone: Long = 0L,
    /** -1 表示服务端未给 Content-Length。 */
    val bytesTotal: Long = 0L,
    val logTail: String = "",
    val canCancel: Boolean = false,
)

/** 单次安装/下载任务的取消令牌（UI 取消按钮置位，安装线程轮询后终止进程并清理临时资源）。 */
class EnvCancelToken internal constructor() {
    @Volatile
    internal var cancelled: Boolean = false
    fun cancel() {
        cancelled = true
    }
}

object DevEnvironment {
    const val ENV_DIR_NAME = "环境"
    const val MANIFEST_NAME = "manifest.json"
    const val INDEX_NAME = "工具清单.md"

    private const val MAX_DOWNLOAD_BYTES = 150L * 1024 * 1024

    private fun sh(template: String): String = template.replace("§", "$")

    /**
     * v0.1.61：Gradle 加速配置（幂等）。写入容器内 ~/.gradle：
     * - init 脚本：阿里云镜像优先，官方源保留兜底（国内网络下解析依赖更快）；
     * - gradle.properties：关闭守护进程与文件监听（手机内存有限，PRoot 下 inotify 不可靠）。
     * 内容不含需要转义的字符，安装脚本与 env_call 前置命令共用。删除 ~/.gradle/init.d/muyun-mirrors.gradle 可恢复。
     */
    private fun gradleAccelerateStep(): String = """
if [ ! -f "§HOME/.gradle/init.d/muyun-mirrors.gradle" ] || [ ! -f "§HOME/.gradle/gradle.properties" ]; then
  mkdir -p "§HOME/.gradle/init.d"
  cat > "§HOME/.gradle/init.d/muyun-mirrors.gradle" <<'MUYUN_EOF'
// MuyunMiaoAI builtin acceleration: Aliyun mirrors first, official repositories kept as fallback.
// Delete this file to restore default repository order.
def muyunGoogleMirror = 'https://maven.aliyun.com/repository/google'
def muyunCentralMirror = 'https://maven.aliyun.com/repository/central'
def muyunPluginMirror = 'https://maven.aliyun.com/repository/gradle-plugin'
beforeSettings { settings ->
    settings.pluginManagement.repositories.maven { url muyunPluginMirror }
    settings.dependencyResolutionManagement.repositories.maven { url muyunGoogleMirror }
    settings.dependencyResolutionManagement.repositories.maven { url muyunCentralMirror }
}
MUYUN_EOF
  cat > "§HOME/.gradle/gradle.properties" <<'MUYUN_EOF'
# MuyunMiaoAI builtin env: limited phone memory, keep builds single-process and without file watching.
org.gradle.daemon=false
org.gradle.vfs.watch=false
org.gradle.parallel=false
MUYUN_EOF
fi
# v0.1.87（参考 Aiqyll android-sdk.sh）：手机 arm64 上 AGP 默认拉取的 aapt2 为 x86_64 无法执行，
# 强制指向 SDK build-tools 内已替换好的 ARM 版 aapt2（存在才写入，幂等更新）。
AAPT2_OV="§(ls /root/android/sdk/build-tools/*/aapt2 2>/dev/null | sort -V | tail -n 1)"
if [ -n "§AAPT2_OV" ] && [ -x "§AAPT2_OV" ]; then
  CUR_AAPT2="§(grep '^android.aapt2FromMavenOverride=' "§HOME/.gradle/gradle.properties" 2>/dev/null | head -n 1 | cut -d= -f2-)"
  if [ "§CUR_AAPT2" != "§AAPT2_OV" ]; then
    mkdir -p "§HOME/.gradle"
    { grep -v '^android.aapt2FromMavenOverride=' "§HOME/.gradle/gradle.properties" 2>/dev/null || true; echo "android.aapt2FromMavenOverride=§AAPT2_OV"; } > "§HOME/.gradle/gradle.properties.tmp"
    mv -f "§HOME/.gradle/gradle.properties.tmp" "§HOME/.gradle/gradle.properties"
  fi
fi
""".trimIndent()

    // ---------------- 进度与取消（v0.1.46） ----------------
    private val progressLock = Any()
    private val _progress = MutableStateFlow(EnvInstallProgress())
    val progress: StateFlow<EnvInstallProgress> = _progress.asStateFlow()

    private val installLock = ReentrantLock()
    private val activeCancel = AtomicReference<EnvCancelToken?>(null)

    @Volatile
    private var activeConn: HttpURLConnection? = null

    private fun publishProgress(state: EnvInstallProgress) {
        synchronized(progressLock) { _progress.value = state }
    }

    /** 取消正在进行的安装/下载：终止容器进程或断开连接，清理临时文件后恢复界面状态。 */
    fun cancelActiveTask(): Boolean {
        val token = activeCancel.get() ?: return false
        token.cancel()
        runCatching { activeConn?.disconnect() }
        val cur = _progress.value
        if (cur.active) {
            publishProgress(cur.copy(stage = "正在取消并清理临时资源…", canCancel = false))
        }
        return true
    }

    private fun cleanupEnvTemp(workspaceRoot: File) {
        runCatching {
            val root = envRoot(workspaceRoot)
            if (!root.isDirectory) return@runCatching
            root.walkTopDown().maxDepth(4).filter { it.isFile && (it.name.endsWith(".part") || it.name.endsWith(".tmp")) }
                .forEach { runCatching { it.delete() } }
        }
    }

    private fun stageForLine(envKey: String, line: String, current: String): String {
        val l = line.lowercase()
        return when {
            l.contains("资源检查") || l.startsWith("df ") || l.contains("free -m") -> "检查资源与磁盘空间（df -h / free -m）…"
            l.contains("apk fix") -> "修复系统依赖（apk fix）…"
            l.contains("apk update") -> "刷新 Alpine 软件源索引…"
            l.contains("apk add 失败") -> "抓取 apk 详细错误输出（-v）…"
            l.contains("apk add") -> "安装系统依赖（apk add）…"
            envKey == "compile" && (l.contains("kotlinc") || l.contains("kotlin.zip") || l.contains("kotlinc 2")) -> "安装 Kotlin 编译器（kotlinc）…"
            envKey == "reverse" && l.contains("apktool") -> "下载 apktool 2.11.1…"
            envKey == "reverse" && l.contains("jadx") -> "下载 jadx 1.5.1…"
            l.contains("sdkmanager") || l.contains("platform-tools") || l.contains("build-tools") || l.contains("platforms;android") -> "安装 Android SDK 组件…"
            l.contains("gradle") -> "下载安装 Gradle 8.11.1…"
            l.contains("arm64") || l.contains("armtools") -> "适配 ARM 构建工具…"
            l.contains("安装结果") -> "整理安装结果…"
            l.contains("unzip") || l.contains("解压") -> "解压安装包…"
            l.contains("下载") || l.contains("download") || l.contains("curl ") -> "下载软件包…"
            else -> current
        }
    }

    // ---------------- 软件源测速（修复 Alpine 镜像下载慢） ----------------
    // 参考 Aiqyll：多候选镜像先测速再写入 /etc/apk/repositories；容器内使用 --no-check-certificate 走 HTTPS。
    private val ALPINE_MIRRORS = listOf(
        "https://mirrors.huaweicloud.com",
        "https://mirrors.tuna.tsinghua.edu.cn",
        "https://mirrors.ustc.edu.cn",
        "https://mirrors.cloud.tencent.com",
        "https://mirrors.aliyun.com",
        "https://dl-cdn.alpinelinux.org",
    )
    @Volatile private var mirrorCacheAt = 0L
    @Volatile private var mirrorCacheBase = ""
    private const val MIRROR_CACHE_MS = 15 * 60_000L

    /** v0.5.4（手机端适配）：Alpine 仓库索引架构随手机 CPU 选择（arm64 手机用 aarch64，不再写死 x86_64）。 */
    private fun alpineArch(): String = when {
        Build.SUPPORTED_ABIS.any { it.contains("arm64", true) || it.contains("aarch64", true) } -> "aarch64"
        else -> "x86_64"
    }

    private fun probeMirror(base: String): Long? {
        val primary = alpineArch()
        return probeMirrorArch(base, primary) ?: probeMirrorArch(base, if (primary == "aarch64") "x86_64" else "aarch64")
    }

    private fun probeMirrorArch(base: String, arch: String): Long? = runCatching {
        val t0 = System.nanoTime()
        val conn = (URL("$base/alpine/v3.21/main/$arch/APKINDEX.tar.gz").openConnection() as HttpURLConnection).apply {
            connectTimeout = 1800
            readTimeout = 2600
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "MuyunMiaoAI/${com.muyun.miao.BuildConfig.VERSION_NAME}")
            setRequestProperty("Range", "bytes=0-32767")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) return@runCatching null
            var total = 0
            conn.inputStream.use { input ->
                val buf = ByteArray(8192)
                while (total < 32768) {
                    val n = input.read(buf, 0, minOf(buf.size, 32768 - total))
                    if (n <= 0) break
                    total += n
                }
            }
            if (total < 4096) null else ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
        } finally {
            runCatching { conn.disconnect() }
        }
    }.getOrNull()

    /** 并行测速候选 Alpine 镜像（3 秒窗口），选择最快可达源；15 分钟内复用结果。 */
    fun fastestAlpineMirror(exclude: String = ""): String {
        val now = System.currentTimeMillis()
        val cached = mirrorCacheBase
        if (exclude.isBlank() && cached.isNotBlank() && now - mirrorCacheAt in 0..MIRROR_CACHE_MS) return cached
        val candidates = ALPINE_MIRRORS.filter { !it.equals(exclude.trim().trimEnd('/'), ignoreCase = true) }
            .ifEmpty { ALPINE_MIRRORS }
        val results = ConcurrentHashMap<String, Long>()
        val threads = candidates.map { base ->
            Thread({
                probeMirror(base)?.let { ms -> results[base] = ms }
            }, "muyun-mirror-probe").apply { isDaemon = true; start() }
        }
        threads.forEach { runCatching { it.join(3200L) } }
        val best = results.minByOrNull { it.value }?.key ?: candidates.first()
        if (exclude.isBlank()) {
            mirrorCacheBase = best
            mirrorCacheAt = now
        }
        return best
    }

    // ---------------- manifest 读写（带文件级短缓存） ----------------
    private data class ManifestSnapshot(
        val path: String,
        val mtime: Long,
        val length: Long,
        val items: List<EnvRecord>,
    )

    @Volatile
    private var manifestCache: ManifestSnapshot? = null

    /**
     * 容器内 apk 安装（v0.1.51，参考 Aiqyll 的快速配置方式）：
     * 清理残留 → apk update → apk fix（仅修复上次中断的半安装包）→ apk add --no-cache；
     * 首次失败时输出 df -h / free -m 资源信息并 apk fix 后用 -v 重试，抓取真正的 ERROR 行便于一键复制排查。
     * 容器执行时已启用 PRoot --link2symlink（Android targetSdk 29+ 禁止硬链接，unzip 的 zipinfo 硬链接改用符号链接）。
     */
    private fun apkInstallScript(packages: String): String = """
rm -f /usr/bin/.apk.* /usr/lib/.apk.* /etc/.apk.* 2>/dev/null || true
mkdir -p /etc/apk/cache
echo "== apk update =="
apk update --no-check-certificate 2>&1 || (sleep 2; apk update --no-check-certificate 2>&1)
echo "== apk fix =="
apk fix 2>&1 || true
echo "== apk add $packages（保留缓存，可断点续装） =="
if ! apk add --no-check-certificate $packages 2>&1; then
  echo "== apk add 失败：资源检查（df -h / free -m）+ apk fix 后使用 -v 重试 =="
  df -h / /tmp 2>&1 || true
  free -m 2>&1 || true
  apk fix 2>&1 || true
  apk add --no-check-certificate -v $packages 2>&1
fi
""".trimIndent()

    /** 从安装输出中提取一行报错摘要（优先 ERROR / 空间 / 无法选择包 / 下载失败等关键行）。 */
    private fun extractErrorSummary(output: String): String {
        val lines = output.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val key = lines.lastOrNull { l ->
            val low = l.lowercase()
            low.contains("error") || low.contains("no space") || low.contains("unable to") ||
                low.contains("failed") || low.contains("not found") || low.contains("denied") ||
                low.contains("no such") || low.contains("tmpfs") || low.contains("killed")
        }
        return (key ?: lines.lastOrNull { !it.startsWith("(") } ?: lines.lastOrNull() ?: "未知错误").take(300)
    }

    /**
     * v0.1.58：开发环境（lite）默认随应用自动就绪，不在「内置环境」页面作为可安装条目展示（无需手动安装）。
     * 其余四套（quick / compile / reverse / android）仍在真实 Alpine Linux 容器中通过 apk / 官方源安装。
     */
    private val liteEnv: BuiltinEnv = BuiltinEnv(
            key = "lite",
            name = "开发环境（离线内置）",
            subtitle = "BusyBox Shell · awk/sed/grep · tar/gzip · 内置 JS 引擎 · 文件工具 · 原生 APK 分析",
            desc = "随 APK 离线就绪、全程零下载：直接复用内置 Alpine rootfs 的 busybox 命令（sh/awk/sed/grep/find/tar/gzip），" +
                "加上应用内置 JavaScript 引擎（js_run，Rhino）、沙盒文件写入/编辑/搜索/预览与原生 APK/DEX/AXML 解析；" +
                "网络不可用或 apk 源安装失败时依然可以开发脚本、网页与应用，不会卡在下载环境。",
            tools = listOf(
                "BusyBox Shell（sh / awk / sed / grep / find / tar / gzip）",
                "内置 JavaScript 引擎（js_run 工具，离线 Rhino）",
                "沙盒文件工具（write/edit/read/search/preview）",
                "原生 APK 逆向分析（apk_info / apk_analyze / apk_verify / axml_dump / dex_*）",
            ),
            installCommand = sh(
                """set -e
export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
echo "== 开发环境（离线内置，无需联网下载） =="
for c in sh awk sed grep find tar gzip wget; do
  if command -v "§c" >/dev/null 2>&1; then echo "可用: §c"; else echo "缺少: §c"; fi
done
echo "内置 JS 引擎：直接调用 js_run 工具（Rhino，离线）"
uname -a 2>/dev/null || true
""",
            ),
            defaultCommand = "uname -a; for c in sh awk sed grep find tar gzip; do command -v §c; done",
            verifyCommand = "command -v sh >/dev/null 2>&1 && command -v awk >/dev/null 2>&1 && command -v sed >/dev/null 2>&1 && command -v grep >/dev/null 2>&1 && command -v tar >/dev/null 2>&1 && command -v gzip >/dev/null 2>&1",
            approxSize = "约 8 MB（随包内置，零下载）",
        )

    /** 默认自动就绪、无需安装的内置环境（仅开发环境 lite）。 */
    val defaultEnvs: List<BuiltinEnv> get() = listOf(liteEnv)

    const val LITE_KEY = "lite"

    fun isLiteKey(raw: String): Boolean = raw.trim().equals(LITE_KEY, true)

    val builtinEnvs: List<BuiltinEnv> = listOf(
        BuiltinEnv(
            key = "quick",
            name = "快速开发工具环境",
            subtitle = "Node.js · npm · Python 3 · Git · curl",
            desc = "在 Alpine Linux 容器内真实安装 Node.js / npm / Python 3 / pip / Git / curl / zip，可直接运行 node、python3、git、npm 等真实命令，用于快速开发网页、脚本与工具。",
            tools = listOf("Node.js / npm", "Python 3 / pip", "Git", "curl", "unzip / zip", "bash"),
            installCommand = sh(
                """set -e
export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
${apkInstallScript("bash nodejs npm python3 py3-pip git curl unzip zip")}
echo "--- 已安装的真实运行环境 ---"
node -v
npm -v
python3 --version
git --version
curl --version | head -n 1
""",
            ),
            defaultCommand = "node -v; npm -v; python3 --version; git --version",
            verifyCommand = "command -v node >/dev/null 2>&1 && command -v npm >/dev/null 2>&1 && command -v python3 >/dev/null 2>&1 && command -v git >/dev/null 2>&1",
            approxSize = "约 80–120 MB",
        ),
        BuiltinEnv(
            key = "compile",
            name = "编译 APK 与其他内容环境",
            subtitle = "OpenJDK 17 · javac · kotlinc · zip / unzip · shell",
            desc = "在 Alpine Linux 容器内真实安装 OpenJDK 17（java / javac / jar）、Kotlin 编译器（kotlinc / kotlin 2.0.21）与 zip/unzip/bash，可编译 Java/Kotlin 等源码、打包内容；配合 Android 环境可完成 APK 编译链。",
            tools = listOf("OpenJDK 17（java / javac / jar）", "Kotlin 编译器（kotlinc / kotlin 2.0.21）", "bash", "zip / unzip", "curl"),
            installCommand = sh(
                """set -e
export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
${apkInstallScript("bash openjdk17-jdk curl unzip zip")}
echo "== 安装 Kotlin 编译器 kotlinc 2.0.21 =="
if [ ! -x /opt/kotlinc/kotlinc/bin/kotlinc ]; then
  echo "下载 Kotlin 编译器（断点续传，已下载内容保留）…"
  mkdir -p /opt/kotlinc
  KURL="https://github.com/JetBrains/kotlin/releases/download/v2.0.21/kotlin-compiler-2.0.21.zip"
  curl -fL -C - --retry 5 --retry-delay 2 --connect-timeout 20 -o /tmp/kotlin.zip "§KURL" \
    || curl -fL -C - --retry 4 --retry-delay 2 --connect-timeout 20 -o /tmp/kotlin.zip "https://gh-proxy.com/§KURL" || true
  if ! unzip -tq /tmp/kotlin.zip >/dev/null 2>&1; then
    echo "Kotlin 压缩包不完整，重新下载…"
    rm -f /tmp/kotlin.zip
    curl -fL --retry 3 --connect-timeout 20 -o /tmp/kotlin.zip "§KURL" \
      || curl -fL --retry 3 --connect-timeout 20 -o /tmp/kotlin.zip "https://gh-proxy.com/§KURL" || true
  fi
  if unzip -tq /tmp/kotlin.zip >/dev/null 2>&1; then
    unzip -q -o /tmp/kotlin.zip -d /opt/kotlinc
  else
    echo "Kotlin 压缩包未下载完整，已保留 /tmp/kotlin.zip，稍后重试 env_install env=compile 将断点续传"; exit 1
  fi
fi
if [ -x /opt/kotlinc/kotlinc/bin/kotlinc ]; then
  # 手机内存有限：默认限制 Kotlin 编译器堆上限（不设时 JVM 可能按物理内存吃满导致被系统杀）
  printf '#!/bin/sh\nexport JAVA_OPTS="§{JAVA_OPTS:--Xmx512m}"\nexec /opt/kotlinc/kotlinc/bin/kotlinc "§@"\n' > /usr/local/bin/kotlinc
  printf '#!/bin/sh\nexport JAVA_OPTS="§{JAVA_OPTS:--Xmx512m}"\nexec /opt/kotlinc/kotlinc/bin/kotlin "§@"\n' > /usr/local/bin/kotlin
  chmod +x /usr/local/bin/kotlinc /usr/local/bin/kotlin
else
  echo "Kotlin 编译器下载或解压失败"; exit 1
fi
javac -version
kotlinc -version 2>&1 | head -n 1
java -version 2>&1 | head -n 2
""",
            ),
            defaultCommand = "javac -version; kotlinc -version 2>&1 | head -n 1; java -version 2>&1 | head -n 1; command -v zip unzip jar kotlinc",
            prelude = "export JAVA_HOME=\$(dirname \$(dirname \$(readlink -f \$(command -v java)))); export PATH=\"\$JAVA_HOME/bin:\$PATH\"; ",
            verifyCommand = "command -v javac >/dev/null 2>&1 && command -v java >/dev/null 2>&1 && command -v kotlinc >/dev/null 2>&1",
            approxSize = "约 260–360 MB",
        ),
        BuiltinEnv(
            key = "reverse",
            name = "逆向开发环境",
            subtitle = "apktool · jadx · OpenJDK · Python · unzip",
            desc = "在 Alpine Linux 容器内真实安装 OpenJDK / Python / unzip，并下载 apktool 与 jadx；可用 apktool d、jadx、unzip、python3 分析 APK。下载失败时会保留已装依赖并在输出中提示，可重试。",
            tools = listOf("apktool（jar + 可执行包装）", "jadx", "OpenJDK 17 JRE", "Python 3", "unzip / curl"),
            installCommand = sh(
                """set -e
export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
${apkInstallScript("bash openjdk17-jre-headless python3 curl unzip")}
if [ ! -x /usr/local/bin/apktool ] || ! unzip -tq /opt/apktool.jar >/dev/null 2>&1; then
  echo "== 下载 apktool 2.11.1（断点续传，已下载内容保留） =="
  APKTOOL_URL="https://github.com/iBotPeaches/Apktool/releases/download/v2.11.1/apktool_2.11.1.jar"
  curl -fL -C - --retry 5 --retry-delay 2 --connect-timeout 20 -o /opt/apktool.jar "§APKTOOL_URL" \
    || curl -fL -C - --retry 4 --retry-delay 2 --connect-timeout 20 -o /opt/apktool.jar "https://gh-proxy.com/§APKTOOL_URL" || true
fi
if [ -s /opt/apktool.jar ] && unzip -tq /opt/apktool.jar >/dev/null 2>&1; then
  printf '#!/bin/sh\nexec java -jar /opt/apktool.jar "§@"\n' > /usr/local/bin/apktool
  chmod +x /usr/local/bin/apktool
else
  echo "apktool 尚未下载完整，已保留 /opt/apktool.jar，请重试 env_install env=reverse 续传（或点清理未完成下载后重装）"
  exit 1
fi
if [ ! -x /opt/jadx/bin/jadx ]; then
  echo "== 下载 jadx 1.5.1（断点续传，已下载内容保留） =="
  JADX_URL="https://github.com/skylot/jadx/releases/download/v1.5.1/jadx-1.5.1.zip"
  curl -fL -C - --retry 5 --retry-delay 2 --connect-timeout 20 -o /tmp/jadx.zip "§JADX_URL" \
    || curl -fL -C - --retry 4 --retry-delay 2 --connect-timeout 20 -o /tmp/jadx.zip "https://gh-proxy.com/§JADX_URL" || true
  if unzip -tq /tmp/jadx.zip >/dev/null 2>&1; then
    rm -rf /opt/jadx && mkdir -p /opt/jadx
    unzip -q -o /tmp/jadx.zip -d /opt/jadx
    chmod +x /opt/jadx/bin/* 2>/dev/null || true
  else
    echo "jadx 压缩包尚未下载完整，已保留 /tmp/jadx.zip，请重试 env_install env=reverse 续传"
    exit 1
  fi
fi
if [ -x /opt/jadx/bin/jadx ]; then ln -sf /opt/jadx/bin/jadx /usr/local/bin/jadx; else echo "jadx 下载失败"; exit 1; fi
echo "--- 安装结果 ---"
echo "apktool: §(command -v apktool || echo 未安装)"
echo "jadx: §(command -v jadx || echo 未安装)"
python3 --version
java -version 2>&1 | head -n 1
""",
            ),
            defaultCommand = "echo apktool: \$(command -v apktool || echo 未安装); echo jadx: \$(command -v jadx || echo 未安装); java -version 2>&1 | head -n 1; python3 --version",
            prelude = "export PATH=\"/opt/jadx/bin:\$PATH\"; ",
            verifyCommand = "command -v java >/dev/null 2>&1 && command -v apktool >/dev/null 2>&1 && test -x /opt/jadx/bin/jadx",
            approxSize = "约 120–180 MB（另加 apktool / jadx 下载）",
        ),
        BuiltinEnv(
            key = "android",
            name = "Android 应用开发环境",
            subtitle = "OpenJDK 17 · Android SDK 36/35/34 · build-tools · Gradle",
            desc = "在 Alpine Linux 容器内安装 OpenJDK 17（JDK，含 javac）、Android commandline-tools，安装 platforms;android-36/35/34 与 build-tools 36/35/34 的 jar/脚本；arm64 手机自动用 ARM 版静态 build-tools（aapt2/zipalign/aapt/aidl，参考 Aiqyll 的 android-sdk.sh 方案）替换无法在手机执行的 x86_64 工具，并写入 android.aapt2FromMavenOverride 让 Gradle 构建可用；同时安装 Gradle 8.11.1。体积较大，首次安装需要较长时间。",
            tools = listOf("OpenJDK 17 JDK（java / javac）", "Android cmdline-tools（sdkmanager）", "platforms;android-36 / 35 / 34", "build-tools;36.0.0 / 35.0.0 / 34.0.0（aapt2 / d8 / zipalign / apksigner）", "Gradle 8.11.1（容器内 gradle 命令）"),
            installCommand = sh(
                """set -e
export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
${apkInstallScript("bash openjdk17-jdk curl unzip")}
SDK=/root/android/sdk
mkdir -p "§SDK/cmdline-tools"
if [ ! -x "§SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  echo "== 下载 Android cmdline-tools（断点续传，已下载内容保留） =="
  (curl -fL -C - --retry 5 --retry-delay 2 --connect-timeout 20 -o /tmp/clt.zip https://mirrors.cloud.tencent.com/AndroidSDK/commandlinetools-linux-13114758_latest.zip \
    || curl -fL -C - --retry 5 --retry-delay 2 --connect-timeout 20 -o /tmp/clt.zip https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip) || true
  if unzip -tq /tmp/clt.zip >/dev/null 2>&1; then
    rm -rf /tmp/clt && mkdir -p /tmp/clt
    unzip -q -o /tmp/clt.zip -d /tmp/clt
    mkdir -p "§SDK/cmdline-tools/latest"
    mv /tmp/clt/cmdline-tools/* "§SDK/cmdline-tools/latest/"
    rm -rf /tmp/clt
  else
    echo "cmdline-tools 压缩包尚未下载完整，已保留 /tmp/clt.zip，请重试 env_install env=android 续传"
    exit 1
  fi
  test -x "§SDK/cmdline-tools/latest/bin/sdkmanager"
fi
export ANDROID_HOME="§SDK" ANDROID_SDK_ROOT="§SDK"
JAVA_BIN="§(command -v java)"
JAVA_REAL="§(readlink -f "§JAVA_BIN")"
export JAVA_HOME="§(dirname "§(dirname "§JAVA_REAL")")"
export PATH="§JAVA_HOME/bin:§SDK/cmdline-tools/latest/bin:§PATH"
echo "== sdkmanager 安装 platforms 36·35·34 / build-tools 36·35·34（腾讯云镜像优先，失败回退官方源） =="
(yes || true) | sdkmanager --sdk_root="§SDK" --licenses >/dev/null 2>&1 || true
sdk_install() {
  for i in 1 2 3; do
    if (yes || true) | SDK_TEST_BASE_URL="https://mirrors.cloud.tencent.com/AndroidSDK/" sdkmanager --sdk_root="§SDK" --install "§@"; then return 0; fi
    echo "sdkmanager 镜像源失败（第 §i 次），回退官方源重试…"
    if (yes || true) | sdkmanager --sdk_root="§SDK" --install "§@"; then return 0; fi
    sleep 2
  done
  return 0
}
sdk_install "platforms;android-36" "platforms;android-35" "platforms;android-34"
sdk_install "build-tools;36.0.0" "build-tools;35.0.0" "build-tools;34.0.0"
if [ "§(uname -m)" = "aarch64" ] || [ "§(uname -m)" = "arm64" ]; then
  echo "== arm64：安装 ARM 版 build-tools（替换 x86_64 导致 Exec format error 的 aapt2/zipalign/aapt/aidl） =="
  ARM_DIR=/opt/android-arm-tools
  mkdir -p "§ARM_DIR"
  ARM_TAG=""
  ARM_BIN=""
  for tag in 36.0.0 35.0.2 34.0.3; do
    if [ -x "§ARM_DIR/§tag/aapt2" ] && "§ARM_DIR/§tag/aapt2" version >/dev/null 2>&1; then ARM_TAG="§tag"; ARM_BIN="§ARM_DIR/§tag"; break; fi
    echo "== 下载 ARM Android SDK 工具包 §tag（静态编译，断点续传） =="
    ARM_URL="https://github.com/lzhiyong/android-sdk-tools/releases/download/§tag/android-sdk-tools-static-aarch64.zip"
    if ! curl -fL -C - --retry 4 --retry-delay 2 --connect-timeout 20 -o /tmp/armtools.zip "§ARM_URL"; then
      echo "直连 GitHub 失败，改用镜像代理重试…"
      curl -fL -C - --retry 4 --retry-delay 2 --connect-timeout 20 -o /tmp/armtools.zip "https://gh-proxy.com/§ARM_URL" || true
    fi
    if unzip -tq /tmp/armtools.zip >/dev/null 2>&1; then
      rm -rf /tmp/armtools && mkdir -p /tmp/armtools
      unzip -q -o /tmp/armtools.zip -d /tmp/armtools || true
      mkdir -p "§ARM_DIR/§tag"
      ARM_AAPT2="§(find /tmp/armtools -type f -name aapt2 2>/dev/null | head -n 1)"
      ARM_SRC=""
      if [ -n "§ARM_AAPT2" ]; then ARM_SRC="§(dirname "§ARM_AAPT2")"; fi
      if [ -n "§ARM_SRC" ] && [ -d "§ARM_SRC" ]; then
        for f in "§ARM_SRC"/*; do
          [ -f "§f" ] || continue
          bn="§(basename "§f")"
          cp -f "§f" "§ARM_DIR/§tag/§bn" 2>/dev/null || true
          chmod +x "§ARM_DIR/§tag/§bn" 2>/dev/null || true
        done
      fi
      if [ -x "§ARM_DIR/§tag/aapt2" ] && "§ARM_DIR/§tag/aapt2" version >/dev/null 2>&1; then
        ARM_TAG="§tag"; ARM_BIN="§ARM_DIR/§tag"; break
      fi
      rm -f /tmp/armtools.zip
    else
      echo "ARM 工具包尚未下载完整（已保留 /tmp/armtools.zip，可重试 env_install env=android 续传）"
      break
    fi
  done
  if [ -n "§ARM_BIN" ]; then
    echo "ARM 工具包已就绪：§ARM_TAG（§("§ARM_BIN/aapt2" version 2>/dev/null | head -n 1)）"
    # 参考 Aiqyll android-sdk.sh：用 ARM 静态工具整体替换各 build-tools 版本目录中的原生二进制，保留 Google 的 d8/apksigner（Java 脚本/jar 与架构无关）
    for dir in "§SDK"/build-tools/*; do
      [ -d "§dir" ] || continue
      for f in "§ARM_BIN"/*; do
        [ -f "§f" ] || continue
        bn="§(basename "§f")"
        case "§bn" in
          aapt2|zipalign|aapt|aidl|dexdump|split-select|etc1tool|applypatch)
            cp -f "§f" "§dir/§bn" 2>/dev/null && chmod +x "§dir/§bn" 2>/dev/null || true
            ;;
        esac
      done
    done
    rm -rf /tmp/armtools
  else
    echo "ARM 版 build-tools 安装失败：arm64 设备无法执行 x86_64 版 aapt2/zipalign，请检查网络后重试 env_install env=android（/tmp/armtools.zip 可续传）"
    exit 1
  fi
fi
echo "== 安装 Gradle 8.11.1 =="
if [ ! -x /opt/gradle/bin/gradle ] && ! command -v gradle >/dev/null 2>&1; then
  mkdir -p /opt/gradle
  echo "== 下载 Gradle 8.11.1（断点续传，已下载内容保留） =="
  (curl -fL -C - --retry 5 --retry-delay 2 --connect-timeout 20 -o /tmp/gradle.zip https://mirrors.cloud.tencent.com/gradle/gradle-8.11.1-bin.zip \
    || curl -fL -C - --retry 5 --retry-delay 2 --connect-timeout 20 -o /tmp/gradle.zip https://services.gradle.org/distributions/gradle-8.11.1-bin.zip) || true
  if unzip -tq /tmp/gradle.zip >/dev/null 2>&1; then
    unzip -q -o /tmp/gradle.zip -d /opt/gradle
    GDIR="§(find /opt/gradle -maxdepth 2 -type d -name 'gradle-8.11.1' | head -n 1)"
    if [ -n "§GDIR" ] && [ -x "§GDIR/bin/gradle" ]; then
      ln -sf "§GDIR/bin/gradle" /usr/local/bin/gradle
    else
      echo "Gradle 解压失败"; exit 1
    fi
  else
    echo "Gradle 压缩包尚未下载完整，已保留 /tmp/gradle.zip，请重试 env_install env=android 续传"
    exit 1
  fi
fi
if [ -x /opt/gradle/bin/gradle ]; then ln -sf /opt/gradle/bin/gradle /usr/local/bin/gradle; fi
if [ ! -f "§SDK/platforms/android-36/android.jar" ]; then
  echo "Android platforms 未安装完整（缺少 platforms/android-36/android.jar）：请检查网络后重试 env_install env=android（已下载内容保留可续传）"
  exit 1
fi
test -d "§SDK/platforms/android-36"
test -d "§SDK/platforms/android-35"
test -d "§SDK/platforms/android-34"
test -d "§SDK/build-tools/36.0.0"
test -d "§SDK/build-tools/35.0.0"
test -d "§SDK/build-tools/34.0.0"
if ! "§SDK/build-tools/36.0.0/aapt2" version >/dev/null 2>&1; then
  echo "Android build-tools aapt2 无法在当前 CPU 架构执行（arm64 需要 ARM 版工具包）：请重试 env_install env=android 或检查 /opt/android-arm-tools"
  exit 1
fi
${gradleAccelerateStep()}
command -v gradle >/dev/null 2>&1
command -v javac >/dev/null 2>&1
echo "--- 安装结果 ---"
ls "§SDK"
command -v sdkmanager gradle javac || true
gradle --version 2>/dev/null | head -n 3 || true
java -version 2>&1 | head -n 1
""",
            ),
            defaultCommand = "echo ANDROID_HOME=/root/android/sdk; ls /root/android/sdk; command -v sdkmanager gradle javac java; gradle --version 2>/dev/null | head -n 3; java -version 2>&1 | head -n 1",
            prelude = "export ANDROID_HOME=/root/android/sdk ANDROID_SDK_ROOT=/root/android/sdk; export JAVA_HOME=\$(dirname \$(dirname \$(readlink -f \$(command -v java)))); export PATH=\"\$JAVA_HOME/bin:/root/android/sdk/cmdline-tools/latest/bin:/opt/gradle/bin:\$PATH\"; export GRADLE_OPTS=\"-Xmx1024m -Dorg.gradle.daemon=false\"; ${gradleAccelerateStep().replace('§', '$')} ", // 末尾换行由 joinPrelude 统一补齐
            verifyCommand = "test -d /root/android/sdk/platforms/android-36 && test -d /root/android/sdk/platforms/android-35 && test -d /root/android/sdk/platforms/android-34 && test -d /root/android/sdk/build-tools/36.0.0 && test -d /root/android/sdk/build-tools/35.0.0 && test -d /root/android/sdk/build-tools/34.0.0 && test -x /root/android/sdk/build-tools/36.0.0/aapt2 && /root/android/sdk/build-tools/36.0.0/aapt2 version >/dev/null 2>&1 && command -v gradle >/dev/null 2>&1 && command -v javac >/dev/null 2>&1",
            approxSize = "约 1–1.6 GB（首次安装较慢，可重复执行 env_install 续装）",
        ),
    )

    fun builtin(key: String): BuiltinEnv? =
        builtinEnvs.firstOrNull { it.key.equals(key, true) } ?: liteEnv.takeIf { it.key.equals(key, true) }

    /** v0.1.32：环境统一目录迁出 Mychangwu，改为 MuyunData/环境（Mychangwu 仅存开发产物）。 */
    fun envRoot(workspaceRoot: File): File = DataWorkspace.envRootFor(workspaceRoot)

    fun manifestFile(workspaceRoot: File): File = File(envRoot(workspaceRoot), MANIFEST_NAME)

    fun indexFile(workspaceRoot: File): File = File(envRoot(workspaceRoot), INDEX_NAME)

    private fun sanitize(raw: String): String =
        raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f\\s]+"), "_")
            .trim('.', '_')
            .ifBlank { "item" }
            .take(60)

    fun dirSize(dir: File): Long = DevWorkspace.dirSize(dir)

    private fun sha256(file: File): String = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")

    private fun nowLabel(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date())

    // ---------------- manifest 读写 ----------------

    fun list(workspaceRoot: File): List<EnvRecord> {
        val file = manifestFile(workspaceRoot)
        if (!file.isFile) {
            manifestCache = null
            return emptyList()
        }
        val path = file.absolutePath
        val mtime = file.lastModified()
        val length = file.length()
        manifestCache?.let { c ->
            if (c.path == path && c.mtime == mtime && c.length == length) return c.items
        }
        val items = runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val arr = root.optJSONArray("items") ?: JSONArray()
            val parsed = ArrayList<EnvRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank()) continue
                parsed += EnvRecord(
                    id = id,
                    name = o.optString("name", id),
                    envKey = o.optString("envKey", "custom"),
                    kind = o.optString("kind", "tool"),
                    version = o.optString("version", "1.0"),
                    entry = o.optString("entry"),
                    source = o.optString("source"),
                    sizeBytes = o.optLong("sizeBytes", 0L),
                    installedAt = o.optLong("installedAt", 0L),
                    lastUsedAt = o.optLong("lastUsedAt", 0L),
                    note = o.optString("note"),
                    sha256 = o.optString("sha256"),
                )
            }
            parsed.sortedByDescending { it.installedAt }
        }.getOrDefault(emptyList())
        manifestCache = ManifestSnapshot(path, mtime, length, items)
        return items
    }

    /** 重新计算占用并写入 manifest.json 与 工具清单.md；返回 items。 */
    fun refreshSizes(context: Context?, workspaceRoot: File): List<EnvRecord> {
        val root = envRoot(workspaceRoot)
        val source = list(workspaceRoot)
        // 内置环境记录必须在真实 rootfs 内校验通过才保留（清掉旧版误记为已安装的失效记录）；
        // 内置环境共享同一 Alpine 基础环境，单条大小记 0（rootfs 在空间分析里单独计一次）
        val valid = if (context != null) {
            source.filter { rec ->
                if (rec.kind != "environment") return@filter true
                if (builtin(rec.envKey) != null) LinuxEnv.isEnvInstalled(context, rec.envKey)
                else File(root, rec.entry).exists()
            }
        } else source
        val updated = valid.map { rec ->
            val bytes = if (rec.kind == "environment") 0L else maxOf(dirSize(File(root, rec.entry)), 0L)
            rec.copy(sizeBytes = bytes)
        }
        if (updated.size != source.size || updated != source) save(context, workspaceRoot, updated)
        return updated
    }

    private fun save(context: Context?, workspaceRoot: File, items: List<EnvRecord>) {
        runCatching {
            val root = envRoot(workspaceRoot).apply { mkdirs() }
            val arr = JSONArray()
            items.forEach { r ->
                arr.put(
                    JSONObject()
                        .put("id", r.id)
                        .put("name", r.name)
                        .put("envKey", r.envKey)
                        .put("kind", r.kind)
                        .put("version", r.version)
                        .put("entry", r.entry)
                        .put("source", r.source)
                        .put("sizeBytes", r.sizeBytes)
                        .put("installedAt", r.installedAt)
                        .put("lastUsedAt", r.lastUsedAt)
                        .put("note", r.note)
                        .put("sha256", r.sha256),
                )
            }
            val json = JSONObject()
                .put("schema", 1)
                .put("root", "${DataWorkspace.ROOT_NAME}/$ENV_DIR_NAME")
                .put("realEnvironment", "Alpine Linux (PRoot) @ ${context?.let { LinuxEnv.rootfsDir(it).absolutePath } ?: "filesDir/linux/rootfs"}")
                .put("updatedAt", System.currentTimeMillis())
                .put("items", arr)
            val tmp = File(root, "$MANIFEST_NAME.tmp")
            tmp.writeText(json.toString(2), Charsets.UTF_8)
            val target = File(root, MANIFEST_NAME)
            if (!tmp.renameTo(target)) {
                target.writeText(json.toString(2), Charsets.UTF_8)
                tmp.delete()
            }
            val sorted = items.sortedByDescending { it.installedAt }
            manifestCache = ManifestSnapshot(target.absolutePath, target.lastModified(), target.length(), sorted)
            indexFile(workspaceRoot).writeText(buildIndexMarkdown(context, workspaceRoot, items), Charsets.UTF_8)
        }
    }

    private fun buildIndexMarkdown(context: Context?, workspaceRoot: File, items: List<EnvRecord>): String = buildString {
        appendLine("# 内置环境与工具清单（AI 统一目录）")
        appendLine()
        appendLine("- 统一目录：`${envRoot(workspaceRoot).absolutePath}`（即 `${DataWorkspace.ROOT_NAME}/$ENV_DIR_NAME`）")
        if (context != null) {
            appendLine("- 真实 Linux 基础环境：内置 Alpine Linux（PRoot），rootfs：`${LinuxEnv.rootfsDir(context).absolutePath}`，状态：${if (LinuxEnv.isInstalled(context)) "已就绪" else "未初始化"}")
        }
        appendLine("- 记录文件：`$MANIFEST_NAME`（JSON，机器读取）与 `$INDEX_NAME`（本文件，人工查看）")
        appendLine("- 更新时间：${nowLabel()}")
        appendLine("- AI 约定：先用 `env_list` 查记录；内置环境直接 `env_call` 在真实 Linux 容器内执行；工具已存在则复用，不重复下载。")
        appendLine("- 统一数据根：`${DataWorkspace.rootNear(workspaceRoot).absolutePath}`（环境/ 软件/ 数据/ 模型/ 配置/；数据清单见 数据清单.md，AI 可用 data_list 查看）")
        appendLine()
        if (items.isEmpty()) {
            appendLine("（尚未安装任何环境或工具）")
        } else {
            appendLine("| 名称 | 类型 | 环境 | 入口 | 来源 | 大小 | 最近调用 |")
            appendLine("|---|---|---|---|---|---|---|")
            items.forEach { r ->
                val used = if (r.lastUsedAt > 0) SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(r.lastUsedAt)) else "—"
                appendLine(
                    "| ${r.name} | ${r.kindLabel} | ${r.envKey} | `${r.entry}` | ${r.source} | ${DevWorkspace.sizeLabel(r.sizeBytes)} | $used |",
                )
            }
        }
        appendLine()
        appendLine("## 内置环境（真实 Alpine Linux 内安装）")
        (defaultEnvs + builtinEnvs).forEach { e ->
            val rec = items.firstOrNull { it.kind == "environment" && it.envKey == e.key }
            appendLine("- **${e.name}**（`${e.key}`）· ${e.subtitle} · ${if (rec != null) "已安装" else "未安装"}：${e.desc}")
        }
    }

    private fun upsert(context: Context?, workspaceRoot: File, record: EnvRecord) {
        val items = list(workspaceRoot).filterNot { it.id == record.id } + record
        save(context, workspaceRoot, items)
    }

    // ---------------- 安装 / 下载 / 登记 ----------------

    /** 检查内置环境是否已在真实 Linux 容器中安装完成。 */
    fun isBuiltinReady(context: Context, key: String): Boolean = LinuxEnv.isEnvInstalled(context, key)

    /** 在真实 Linux 容器内释放内置 Alpine 基础环境（带实时进度与取消；独立初始化按钮使用）。 */
    fun ensureLinuxBase(context: Context): EnvOpResult {
        if (LinuxEnv.isInstalled(context)) return EnvOpResult(true, "Alpine Linux 基础环境已就绪")
        if (!installLock.tryLock()) return EnvOpResult(false, "已有环境安装/下载任务进行中，请等待完成或先取消")
        val token = EnvCancelToken()
        activeCancel.set(token)
        try {
            publishProgress(
                EnvInstallProgress(
                    active = true, envKey = "__linux__", title = "真实 Linux 基础环境",
                    stage = "正在释放内置 Alpine Linux 3.21…", progress = 0.01f, canCancel = true,
                ),
            )
            val base = LinuxEnv.ensureInstalled(context, cancel = { token.cancelled }) { msg, frac ->
                val cur = _progress.value
                publishProgress(
                    cur.copy(
                        active = true, envKey = "__linux__", title = "真实 Linux 基础环境",
                        stage = msg, progress = (0.01f + 0.98f * frac).coerceIn(0.01f, 0.99f),
                        logTail = msg, canCancel = !token.cancelled,
                    ),
                )
            }
            if (base.cancelled || token.cancelled) {
                LinuxEnv.cleanupTemp(context)
                publishProgress(EnvInstallProgress(active = true, envKey = "__linux__", title = "真实 Linux 基础环境", stage = "已取消，已清理临时文件", progress = 0f))
                return EnvOpResult(false, "已取消释放内置 Linux 环境，已清理临时文件，状态已恢复", cancelled = true)
            }
            publishProgress(
                EnvInstallProgress(
                    active = true, envKey = "__linux__", title = "真实 Linux 基础环境",
                    stage = if (base.ok) "已就绪" else "释放失败", progress = 1f,
                    logTail = base.output.takeLast(600),
                ),
            )
            return EnvOpResult(base.ok, base.output)
        } finally {
            activeCancel.compareAndSet(token, null)
            publishProgress(EnvInstallProgress(active = false))
            installLock.unlock()
        }
    }

    // ---------------- v0.1.59：WiFi / 流量检测（决定是否后台自动安装） ----------------

    private fun cm(context: Context): ConnectivityManager? =
        runCatching { context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }.getOrNull()

    fun hasActiveNetwork(context: Context): Boolean = runCatching {
        val c = cm(context) ?: return false
        val n = c.activeNetwork ?: return false
        val caps = c.getNetworkCapabilities(n) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)

    /** 当前是否为非计费 WiFi（以太网也视为 WiFi）；是则可静默后台自动安装内置环境。 */
    fun isOnUnmeteredWifi(context: Context): Boolean = runCatching {
        val c = cm(context) ?: return false
        val n = c.activeNetwork ?: return false
        val caps = c.getNetworkCapabilities(n) ?: return false
        val wifiLike = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        wifiLike && !c.isActiveNetworkMetered
    }.getOrDefault(false)

    /** 当前是否为移动数据（计费网络）。 */
    fun isMeteredNetwork(context: Context): Boolean {
        if (!hasActiveNetwork(context)) return false
        if (isOnUnmeteredWifi(context)) return false
        return runCatching { cm(context)?.isActiveNetworkMetered == true }.getOrDefault(true)
    }

    /** 是否还有未就绪的可选内置环境（reverse / compile / quick / android）。 */
    fun hasPendingBuiltinInstalls(context: Context): Boolean =
        builtinEnvs.any { !isBuiltinReady(context, it.key) }

    /**
     * v0.1.84（低功耗，借鉴 Aiqyll 不自动装包的初始化策略）：
     * 设备是否正在充电/已充满（读取系统粘性电池广播，无需权限）。
     * 未充电时启动阶段不自动下载/解压大体积内置环境，避免 WiFi 待机持续耗电；
     * 用户手动安装或 AI 调用 env_call 按需补齐仍照常进行。
     */
    fun isCharging(context: Context): Boolean = runCatching {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val prop = runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS) ?: -1 }.getOrDefault(-1)
        if (prop == BatteryManager.BATTERY_STATUS_CHARGING || prop == BatteryManager.BATTERY_STATUS_FULL) return true
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val intent = if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(null, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(null, filter)
        } ?: return false
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged != 0
    }.getOrDefault(false)

    @Volatile
    private var autoInstallingKey: String? = null

    /** 指定内置环境是否正在后台默认自动安装中。 */
    fun isAutoInstalling(key: String): Boolean = autoInstallingKey.equals(key.trim(), ignoreCase = true)

    /**
     * v0.1.58：默认环境后台自动加载（无需手动安装）——
     * lite 离线即时就绪；逆向分析 / 编译 APK / 快速开发 / Android 构建环境按顺序在后台自动安装，已就绪则跳过。
     * 启动时由 ViewModel 调用；进度在同一进度卡显示，失败时保留可手动重试。
     */
    fun autoInstallDefaults(context: Context, workspaceRoot: File, allowMetered: Boolean = false): List<String> {
        val installed = ArrayList<String>()
        // lite 为离线随包环境，始终立即确保就绪（不耗流量）
        runCatching { ensureLiteInstalled(context, workspaceRoot) }
        if (!hasActiveNetwork(context)) return installed
        // WiFi 自动安装；移动数据只有在用户明确允许（allowMetered=true）时才安装
        if (!allowMetered && isMeteredNetwork(context)) return installed
        // 低功耗门控：未充电时不做大体积后台自动安装（reverse/compile/quick/android），避免待机持续下载与 CPU 占用；
        // 用户明确允许移动数据安装（allowMetered=true）视为手动授权，或手动安装/ env_call 按需补齐不受此限。
        if (!allowMetered && !isCharging(context)) return installed
        // 先装体积较小、最常用的逆向与编译环境，再装快速开发，最后装体积最大的 Android 构建环境
        val order = listOf("reverse", "compile", "quick", "android")
        for (key in order) {
            if (isBuiltinReady(context, key)) continue
            if (!allowMetered && isMeteredNetwork(context)) break
            if (!LinuxEnv.isInstalled(context)) {
                val base = LinuxEnv.ensureInstalled(context)
                if (!base.ok) break
            }
            autoInstallingKey = key
            try {
                val r = runCatching { installBuiltin(context, workspaceRoot, key) }.getOrNull()
                if (r?.ok == true) installed += key
            } finally {
                autoInstallingKey = null
            }
        }
        return installed
    }

    // ---------------- v0.1.59：未完成下载统计 / 清理（仅用户点击清理按钮才删除断点） ----------------

    private fun partialTargets(context: Context, workspaceRoot: File): List<File> {
        val list = ArrayList<File>()
        val rootfs = LinuxEnv.rootfsDir(context)
        // 临时压缩包（断点续传文件）
        list += File(rootfs, "tmp")
        // 各环境半成品目录（仅在对应环境未就绪时才视为未完成内容）
        val ready = builtinEnvs.associate { it.key to isBuiltinReady(context, it.key) }
        if (!ready["compile"].orFalse()) list += File(rootfs, "opt/kotlinc")
        if (!ready["reverse"].orFalse()) { list += File(rootfs, "opt/jadx"); list += File(rootfs, "opt/apktool.jar") }
        if (!ready["android"].orFalse()) {
            list += File(rootfs, "opt/gradle")
            list += File(rootfs, "root/android/sdk")
        }
        // apk 包缓存目录
        list += File(rootfs, "etc/apk/cache")
        // 统一环境目录的 .part / .tmp
        val envDir = envRoot(workspaceRoot)
        if (envDir.isDirectory) {
            runCatching {
                envDir.walkTopDown().maxDepth(4).filter { it.isFile && (it.name.endsWith(".part") || it.name.endsWith(".tmp")) }
                    .forEach { list += it }
            }
        }
        return list
    }

    private fun Boolean?.orFalse(): Boolean = this == true

    fun incompleteDownloadsSize(context: Context, workspaceRoot: File): Long = runCatching {
        partialTargets(context, workspaceRoot).distinctBy { it.absolutePath }.filter { it.exists() }
            .sumOf { f -> if (f.isDirectory) dirSize(f) else f.length() }
    }.getOrDefault(0L)

    /** 仅在用户点击「清理未完成下载」时调用：删除保留的未完成压缩包、SDK 半成品与 .part 断点。 */
    fun clearIncompleteDownloads(context: Context, workspaceRoot: File): EnvOpResult {
        val targets = runCatching { partialTargets(context, workspaceRoot) }.getOrDefault(emptyList())
        val before = runCatching { targets.distinctBy { it.absolutePath }.filter { it.exists() }.sumOf { f -> if (f.isDirectory) dirSize(f) else f.length() } }.getOrDefault(0L)
        var failed = 0
        val rootfsCanon = runCatching { LinuxEnv.rootfsDir(context).canonicalPath + File.separator }.getOrDefault("")
        val rootCanon = runCatching { context.filesDir.canonicalPath + File.separator }.getOrDefault("")
        targets.distinctBy { it.absolutePath }.forEach { f ->
            runCatching {
                if (!f.exists()) return@runCatching
                val p = f.canonicalPath
                val allowed = if (p.startsWith(rootfsCanon)) true else p.startsWith(envRoot(workspaceRoot).canonicalPath + File.separator)
                if (!allowed) return@runCatching
                if (f.name.endsWith(".part") || f.name.endsWith(".tmp")) f.delete() else f.deleteRecursively()
            }.onFailure { failed++ }
        }
        cleanupEnvTemp(workspaceRoot)
        val after = incompleteDownloadsSize(context, workspaceRoot)
        val freed = (before - after).coerceAtLeast(0L)
        return EnvOpResult(
            freed > 0 || failed == 0,
            "已清理未完成下载内容：释放 ${DevWorkspace.sizeLabel(freed)}（剩余 ${DevWorkspace.sizeLabel(after)}）" + if (failed > 0) "，有 $failed 项未能删除" else "",
        )
    }

    /**
     * v0.1.58：开发环境（lite）默认自动安装并保持就绪（离线、零下载，不需要用户手动安装）。
     * 仅在 rootfs 可用时执行轻量校验脚本并写入标记与清单；已就绪直接返回。
     */
    fun ensureLiteInstalled(context: Context, workspaceRoot: File): EnvOpResult {
        if (!LinuxEnv.isInstalled(context)) {
            val base = LinuxEnv.ensureInstalled(context)
            if (!base.ok) return EnvOpResult(false, "开发环境默认初始化失败：${base.output}")
        }
        if (isBuiltinReady(context, LITE_KEY)) {
            return EnvOpResult(true, "开发环境（离线内置）已就绪，无需安装", list(workspaceRoot).firstOrNull { it.kind == "environment" && it.envKey == LITE_KEY })
        }
        return installBuiltin(context, workspaceRoot, LITE_KEY)
    }

    /**
     * 在真实 Alpine Linux 容器内安装内置环境（env=quick/compile/reverse/android）。
     * 会自动先释放内置 Alpine rootfs；安装过程实时上报进度（可取消），取消后终止进程、清理临时资源并恢复未安装状态。
     */
    fun installBuiltin(context: Context, workspaceRoot: File, key: String, force: Boolean = false): EnvOpResult {
        val env = builtin(key) ?: return EnvOpResult(false, "未知内置环境：$key（可用：${builtinEnvs.joinToString("/") { it.key }}）")
        val wasReady = isBuiltinReady(context, key)
        if (!force && wasReady) {
            return EnvOpResult(
                true,
                "内置环境「${env.name}」已验证安装完成，直接复用无需重复安装；可 env_call name=${env.key} 直接调用",
                list(workspaceRoot).firstOrNull { it.kind == "environment" && it.envKey == env.key },
            )
        }
        if (!installLock.tryLock()) {
            val autoKey = autoInstallingKey
            return EnvOpResult(
                false,
                if (autoKey != null) "默认环境正在后台自动安装中（当前：$autoKey），完成后会自动就绪，无需手动安装，请稍候"
                else "已有环境安装/下载任务进行中，请等待完成或先取消后再试",
            )
        }
        val token = EnvCancelToken()
        activeCancel.set(token)
        fun cancelledNow() = token.cancelled
        fun update(stageText: String, frac: Float, log: String? = null) {
            val cur = _progress.value
            publishProgress(
                cur.copy(
                    active = true, envKey = key, title = env.name, stage = stageText,
                    progress = cur.progress.coerceAtLeast(frac).coerceIn(0f, 1f),
                    logTail = log ?: cur.logTail, canCancel = !token.cancelled,
                ),
            )
        }
        fun cleanupCancelled(): EnvOpResult {
            // v0.1.59：中断不再清理已下载内容（apk 缓存 / 压缩包 / SDK 半成品全部保留），下次应安装断点续传；
            // 仅清除安装完成标记避免误判已安装，用户点「清理未完成下载」时才真正清除。
            if (!wasReady) LinuxEnv.clearEnvMarker(context, env.key)
            val keptBytes = runCatching { incompleteDownloadsSize(context, workspaceRoot) }.getOrDefault(0L)
            publishProgress(
                EnvInstallProgress(
                    active = true, envKey = key, title = env.name, stage = "已取消，已保留已下载内容（下次续传）",
                    progress = _progress.value.progress, logTail = _progress.value.logTail,
                ),
            )
            return EnvOpResult(
                false,
                "已取消安装「${env.name}」：已终止进程并保留已下载内容（${DevWorkspace.sizeLabel(keptBytes)}），下次 env_install 会断点续传；如需清除请点击「清理未完成下载」",
                null,
                cancelled = true,
            )
        }
        try {
            publishProgress(
                EnvInstallProgress(
                    active = true, envKey = key, title = env.name,
                    stage = "准备内置 Linux 基础环境…", progress = 0.01f, canCancel = true,
                ),
            )
            val base = LinuxEnv.ensureInstalled(context, cancel = { cancelledNow() }) { msg, frac ->
                update(msg, 0.01f + 0.09f * frac, msg)
            }
            if (base.cancelled || cancelledNow()) return cleanupCancelled()
            if (!base.ok) return EnvOpResult(false, base.output)
            val offline = env.key == "lite"
            val mirror = if (offline) "" else fastestAlpineMirror()
            if (cancelledNow()) return cleanupCancelled()
            if (mirror.isNotBlank()) LinuxEnv.updateApkRepositories(context, mirror)
            val mirrorHost = if (mirror.isNotBlank()) mirror.substringAfter("://").substringBefore("/") else "离线内置（无需网络）"
            if (offline) update("正在启用离线开发环境（零下载）…", 0.11f, "离线内置环境，不访问任何软件源")
            else update("正在容器内安装「${env.name}」（软件源 $mirrorHost，可随时取消）…", 0.11f, "已选择最快软件源：$mirrorHost")
            var lineCount = 0
            val tail = StringBuilder()
            var lastEmit = 0L
            var lastStage = "安装中…"
            fun runInstall(command: String): LinuxEnv.Result = LinuxEnv.run(
                context = context,
                workspaceRoot = workspaceRoot,
                command = command,
                timeoutSec = 1800L,
                cancel = { cancelledNow() },
                onOutput = { line ->
                    lineCount++
                    val trimmed = line.trim()
                    if (trimmed.isNotEmpty()) {
                        if (tail.isNotEmpty()) tail.append('\n')
                        tail.append(trimmed)
                        if (tail.length > 1200) tail.delete(0, tail.length - 1200)
                        val newStage = stageForLine(env.key, trimmed, lastStage)
                        val now = System.currentTimeMillis()
                        val frac = (0.10f + 0.80f * (1f - kotlin.math.exp(-lineCount / 90.0)).toFloat()).coerceIn(0.11f, 0.90f)
                        if (newStage != lastStage || now - lastEmit >= 100L) {
                            lastStage = newStage
                            lastEmit = now
                            update(newStage, maxOf(_progress.value.progress, frac), tail.toString())
                        }
                    }
                },
            )
            var result = runInstall(env.installCommand)
            // 失败回退：疑似镜像/网络导致失败时，自动切换备用 Alpine 软件源重试一次（已下载的包缓存/SDK 复用到新容器状态）
            val netFail = !result.ok && !result.cancelled && !cancelledNow() && runCatching {
                val low = result.output.lowercase()
                // 仅匹配真实网络/镜像故障，避免硬链接/权限类失败误触发整轮重装（原 "fetch" 会命中正常的 apk 输出）
                listOf(
                    "unable to select packages", "network unreachable", "temporary failure", "timed out",
                    "timeout", "tls", "ssl", "connection refused", "connection reset", "no such host",
                    "http 5", "http 429", "too many requests", "bad gateway", "service unavailable",
                    "could not connect", "failed to download", "download failed", "fetch failed",
                ).any { low.contains(it) }
            }.getOrDefault(false)
            if (netFail) {
                val fallback = fastestAlpineMirror(exclude = mirror)
                if (fallback.isNotBlank() && fallback != mirror) {
                    val host = fallback.substringAfter("://").substringBefore("/")
                    update("首次安装失败（网络/镜像异常），切换备用软件源 $host 重试…", 0.12f, "备用软件源：$host")
                    runCatching { LinuxEnv.updateApkRepositories(context, fallback) }
                    if (!cancelledNow()) {
                        result = runInstall(env.installCommand)
                    }
                }
            }
            if (result.cancelled || cancelledNow()) return cleanupCancelled()
            if (!result.ok) {
                if (!wasReady) LinuxEnv.clearEnvMarker(context, env.key)
                val log = result.output.ifBlank { "（无输出）" }
                val summary = extractErrorSummary(log)
                val keptBytes = runCatching { incompleteDownloadsSize(context, workspaceRoot) }.getOrDefault(0L)
                val msg = "安装「${env.name}」失败（退出码 ${result.exitCode}）：$summary\n\n${log.takeLast(4000)}\n\n已保留已下载内容（${DevWorkspace.sizeLabel(keptBytes)}），下次 env_install 会断点续传；如需清除请点击「清理未完成下载」。"
                return EnvOpResult(false, msg, null, false, log)
            }
            // 二次校验：容器内真实工具存在才算安装完成（部分步骤失败但退出码 0 时不会误标已安装）
            if (env.verifyCommand.isNotBlank()) {
                update("正在校验已安装工具…", 0.94f)
                val verifyTimeout = if (env.key == LITE_KEY) 300L else 150L
                val verify = LinuxEnv.run(context, workspaceRoot, env.verifyCommand, timeoutSec = verifyTimeout, cancel = { cancelledNow() })
                if (verify.cancelled || cancelledNow()) return cleanupCancelled()
                if (!verify.ok) {
                    if (!wasReady) LinuxEnv.clearEnvMarker(context, env.key)
                    val log = (result.output.takeLast(1200) + "\n" + verify.output).trim()
                    val summary = extractErrorSummary(verify.output.ifBlank { log })
                    return EnvOpResult(
                        false,
                        "「${env.name}」安装未完成：关键工具校验失败（退出码 ${verify.exitCode}）：$summary\n\n${log.takeLast(3000)}\n\n已保留已下载内容，下次 env_install 会继续补齐或断点续传；如需清除请点击「清理未完成下载」。",
                        null,
                        false,
                        log,
                    )
                }
            }
            LinuxEnv.markEnvInstalled(context, env.key)
            // 清理 v0.1.21 旧版宿主机自检脚本目录（如果存在），真实环境不再使用
            runCatching { File(envRoot(workspaceRoot), env.key).deleteRecursively() }
            val existing = list(workspaceRoot).firstOrNull { it.kind == "environment" && it.envKey == env.key }
            val record = EnvRecord(
                id = existing?.id ?: "env-${env.key}",
                name = env.name,
                envKey = env.key,
                kind = "environment",
                version = "linux-alpine-3.21",
                entry = "linux:alpine",
                source = "built-in-linux",
                sizeBytes = dirSize(LinuxEnv.rootfsDir(context)),
                installedAt = existing?.installedAt ?: System.currentTimeMillis(),
                lastUsedAt = existing?.lastUsedAt ?: 0L,
                note = env.tools.joinToString("、"),
            )
            upsert(context, workspaceRoot, record)
            update("「${env.name}」安装完成", 1f, tail.toString())
            return EnvOpResult(
                ok = true,
                message = "已在真实 Alpine Linux 容器中安装「${env.name}」并记录到清单（后续 env_call name=${env.key} 直接调用，无需重新安装）。\n${result.output.takeLast(800)}",
                record = record,
            )
        } finally {
            activeCancel.compareAndSet(token, null)
            val cur = _progress.value
            if (cur.active) publishProgress(EnvInstallProgress(active = false, envKey = key, title = env.name, stage = cur.stage))
            installLock.unlock()
        }
    }

    /**
     * v0.1.93：仅修复 Android ARM build-tools（不重装整套环境）。
     * 用于 apk_build 检测到 aapt2/zipalign 架构不匹配时自动替换 /root/android/sdk/build-tools 下各版本二进制。
     */
    fun repairAndroidArmTools(context: Context, workspaceRoot: File): EnvOpResult {
        val base = LinuxEnv.ensureInstalled(context)
        if (!base.ok) return EnvOpResult(false, "修复 ARM build-tools 失败：基础 Alpine 环境不可用：${base.output.take(400)}")
        val cmd = sh(
            """set -e
SDK=/root/android/sdk
[ -d "${'§'}SDK/build-tools" ] || { echo "REPAIR_ERROR: 未找到 android build-tools（请先 env_install env=android）"; exit 2; }
ARM_DIR=/opt/android-arm-tools
mkdir -p "${'§'}ARM_DIR"
ARM_BIN=""
for tag in 36.0.0 35.0.2 34.0.3; do
  if [ -x "${'§'}ARM_DIR/${'§'}tag/aapt2" ] && "${'§'}ARM_DIR/${'§'}tag/aapt2" version >/dev/null 2>&1; then ARM_BIN="${'§'}ARM_DIR/${'§'}tag"; break; fi
  echo "== 下载 ARM build-tools ${'§'}tag =="
  ARM_URL="https://github.com/lzhiyong/android-sdk-tools/releases/download/${'§'}tag/android-sdk-tools-static-aarch64.zip"
  rm -f /tmp/armtools.zip
  (curl -fL -C - --retry 3 --connect-timeout 20 -o /tmp/armtools.zip "${'§'}ARM_URL" || curl -fL -C - --retry 3 --connect-timeout 20 -o /tmp/armtools.zip "https://gh-proxy.com/${'§'}ARM_URL") || true
  if unzip -tq /tmp/armtools.zip >/dev/null 2>&1; then
    rm -rf /tmp/armtools && mkdir -p /tmp/armtools && unzip -q -o /tmp/armtools.zip -d /tmp/armtools
    A2=${'§'}(find /tmp/armtools -type f -name aapt2 2>/dev/null | head -n 1)
    if [ -n "${'§'}A2" ]; then
      SRC=${'§'}(dirname "${'§'}A2"); mkdir -p "${'§'}ARM_DIR/${'§'}tag"
      cp -f "${'§'}SRC"/* "${'§'}ARM_DIR/${'§'}tag"/ 2>/dev/null || true
      chmod +x "${'§'}ARM_DIR/${'§'}tag"/* 2>/dev/null || true
    fi
    if [ -x "${'§'}ARM_DIR/${'§'}tag/aapt2" ] && "${'§'}ARM_DIR/${'§'}tag/aapt2" version >/dev/null 2>&1; then ARM_BIN="${'§'}ARM_DIR/${'§'}tag"; break; fi
  fi
done
[ -n "${'§'}ARM_BIN" ] || { echo "REPAIR_ERROR: ARM build-tools 下载失败（请检查网络后重试 env_install env=android）"; exit 3; }
for dir in "${'§'}SDK"/build-tools/*; do
  [ -d "${'§'}dir" ] || continue
  for f in "${'§'}ARM_BIN"/*; do
    [ -f "${'§'}f" ] || continue
    bn=${'§'}(basename "${'§'}f")
    case "${'§'}bn" in
      aapt2|zipalign|aapt|aidl|dexdump|split-select|etc1tool|applypatch)
        cp -f "${'§'}f" "${'§'}dir/${'§'}bn" 2>/dev/null && chmod +x "${'§'}dir/${'§'}bn" 2>/dev/null || true ;;
    esac
  done
done
# 同步 Gradle aapt2 覆盖项（保留项目其它属性）
if [ -x "${'§'}SDK/build-tools/36.0.0/aapt2" ]; then
  A2PATH=${'§'}SDK/build-tools/36.0.0/aapt2
  mkdir -p /root/.gradle
  if [ ! -f /root/.gradle/gradle.properties ]; then touch /root/.gradle/gradle.properties; fi
  grep -v '^android.aapt2FromMavenOverride=' /root/.gradle/gradle.properties > /tmp/gp.tmp 2>/dev/null || true
  echo "android.aapt2FromMavenOverride=${'§'}A2PATH" >> /tmp/gp.tmp
  mv -f /tmp/gp.tmp /root/.gradle/gradle.properties
fi
"${'§'}SDK/build-tools/36.0.0/aapt2" version
"${'§'}SDK/build-tools/36.0.0/zipalign" 2>&1 | head -n 1 || true
echo "ARM_BUILD_TOOLS_READY"
""",
        )
        val res = LinuxEnv.run(context, workspaceRoot, cmd, timeoutSec = 600L)
        val ok = res.ok && res.output.contains("ARM_BUILD_TOOLS_READY")
        return EnvOpResult(
            ok = ok,
            message = if (ok) "已自动替换为 ARM 版 aapt2/zipalign（${res.output.lines().lastOrNull { it.isNotBlank() }.orEmpty().take(120)}）" else
                "自动修复 ARM build-tools 失败：${extractErrorSummary(res.output)}\n${res.output.takeLast(1200)}",
            log = res.output,
        )
    }

    /**
     * 下载工具到统一目录并登记；已存在同来源/同名记录时跳过下载直接复用。
     * v0.1.50：网络异常/5xx/429 自动重试（最多 3 次，指数退避），保留 `.part` 断点并支持 Range 续传；
     * v0.1.59：取消/失败时保留 .part 断点（不删除），点击「清理未完成下载」才清除。
     */
    fun installFromUrl(
        context: Context?,
        workspaceRoot: File,
        name: String,
        url: String,
        envKey: String = "custom",
        note: String = "",
        expectedSha256: String = "",
    ): EnvOpResult {
        val cleanName = name.trim().ifBlank { url.substringAfterLast('/').substringBefore('?') }
        if (cleanName.isBlank()) return EnvOpResult(false, "env_install 需要 name（工具名）")
        if (url.isBlank()) return EnvOpResult(false, "env_install 需要 url（下载地址）或 path（已有文件）")
        // v0.1.60（安全审计问题 6）：只允许 HTTPS，防止明文链路被篡改后下载执行任意程序
        if (!url.startsWith("https://")) {
            return EnvOpResult(false, "仅支持 https 下载地址（不支持明文 http）：$url")
        }
        val key = sanitize(envKey.ifBlank { "custom" })
        val root = envRoot(workspaceRoot)
        val fileName = sanitize(url.substringAfterLast('/').substringBefore('?').ifBlank { cleanName })
        val dest = File(root, "$key/$fileName")
        val existing = list(workspaceRoot).firstOrNull {
            it.kind == "tool" && it.source == "download:$url" && File(root, it.entry).exists()
        } ?: list(workspaceRoot).firstOrNull {
            it.kind == "tool" && it.envKey == key && it.name.equals(cleanName, ignoreCase = true) && File(root, it.entry).exists()
        }
        if (existing != null) {
            return EnvOpResult(true, "已存在「${existing.name}」（${existing.source}），直接复用无需重复下载；入口：环境/${existing.entry}", existing)
        }
        if (!installLock.tryLock()) return EnvOpResult(false, "已有环境安装/下载任务进行中，请等待完成或先取消后再试")
        val token = EnvCancelToken()
        activeCancel.set(token)
        dest.parentFile?.mkdirs()
        val tmp = File(dest.parentFile, "${dest.name}.part")
        var conn: HttpURLConnection? = null
        val maxAttempts = 3
        var lastError = ""
        try {
            if (tmp.exists() && tmp.length() > MAX_DOWNLOAD_BYTES) tmp.delete()
            for (attempt in 1..maxAttempts) {
                if (token.cancelled) {
                    return EnvOpResult(
                        false,
                        "已取消下载「$cleanName」：已保留 .part 断点（${DevWorkspace.sizeLabel(if (tmp.isFile) tmp.length() else 0L)}），下次 env_install 会自动续传；如需清除请点击「清理未完成下载」",
                        cancelled = true,
                    )
                }
                val resumeFrom = if (tmp.isFile) tmp.length() else 0L
                publishProgress(
                    EnvInstallProgress(
                        active = true, envKey = key, title = cleanName,
                        stage = if (resumeFrom > 0) "正在续传连接（第 $attempt/$maxAttempts 次，已有 ${DevWorkspace.sizeLabel(resumeFrom)}）…"
                        else "正在连接下载源（第 $attempt/$maxAttempts 次）…",
                        progress = 0f, bytesDone = resumeFrom, bytesTotal = -1L, canCancel = true,
                    ),
                )
                var current = url
                var redirects = 0
                var finalConn: HttpURLConnection? = null
                try {
                    while (true) {
                        if (token.cancelled) throw java.io.InterruptedIOException("cancelled")
                        val c = (URL(current).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 15_000
                            readTimeout = 30_000
                            instanceFollowRedirects = false
                            setRequestProperty("User-Agent", "MuyunMiaoAI/${com.muyun.miao.BuildConfig.VERSION_NAME}")
                            if (resumeFrom > 0) setRequestProperty("Range", "bytes=$resumeFrom-")
                        }
                        activeConn = c
                        val code = c.responseCode
                        if (code in 300..399 && redirects < 5) {
                            val loc = c.getHeaderField("Location")
                            c.disconnect()
                            if (loc.isNullOrBlank()) throw java.io.IOException("重定向缺少 Location")
                            current = URL(URL(current), loc).toString()
                            redirects++
                            continue
                        }
                        if (code == 416 && resumeFrom > 0) {
                            c.disconnect()
                            tmp.delete()
                            throw java.io.IOException("续传位置无效，重新下载")
                        }
                        if (code !in 200..299) {
                            c.disconnect()
                            val retryable = code == 408 || code == 429 || code in 500..599
                            val err = java.io.IOException("HTTP $code")
                            if (retryable) throw err
                            tmp.delete()
                            return EnvOpResult(false, "下载失败：HTTP $code（$url）")
                        }
                        finalConn = c
                        break
                    }
                    val fc = finalConn ?: throw java.io.IOException("下载连接失败")
                    conn = fc
                    activeConn = fc
                    // 206 说明服务端接受 Range 续传；200 则从 0 覆盖重写
                    val appendMode = resumeFrom > 0 && fc.responseCode == 206
                    val baseBytes = if (appendMode) resumeFrom else 0L
                    if (!appendMode && tmp.exists()) tmp.delete()
                    val contentLen = fc.contentLengthLong
                    val total = when {
                        contentLen <= 0L -> -1L
                        appendMode -> resumeFrom + contentLen
                        else -> contentLen
                    }
                    if (total > MAX_DOWNLOAD_BYTES) {
                        fc.disconnect()
                        tmp.delete()
                        return EnvOpResult(false, "下载中止：文件过大（${DevWorkspace.sizeLabel(total)}，上限 ${DevWorkspace.sizeLabel(MAX_DOWNLOAD_BYTES)}）")
                    }
                    publishProgress(
                        EnvInstallProgress(
                            active = true, envKey = key, title = cleanName,
                            stage = if (appendMode) "正在续传 $fileName…" else "正在下载 $fileName…",
                            progress = if (total > 0) (baseBytes.toFloat() / total).coerceIn(0f, 1f) else 0f,
                            bytesDone = baseBytes, bytesTotal = total, canCancel = true,
                        ),
                    )
                    var written = baseBytes
                    var lastEmit = 0L
                    fc.inputStream.use { input ->
                        val outStream = if (appendMode) java.io.FileOutputStream(tmp, true).buffered()
                        else tmp.outputStream().buffered()
                        outStream.use { output ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                if (token.cancelled) throw java.io.InterruptedIOException("cancelled")
                                val n = input.read(buf)
                                if (n <= 0) break
                                written += n
                                if (written > MAX_DOWNLOAD_BYTES) {
                                    throw java.io.IOException("超过大小上限 ${DevWorkspace.sizeLabel(MAX_DOWNLOAD_BYTES)}")
                                }
                                output.write(buf, 0, n)
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 120L) {
                                    lastEmit = now
                                    publishProgress(
                                        EnvInstallProgress(
                                            active = true, envKey = key, title = cleanName,
                                            stage = if (appendMode) "正在续传 $fileName…" else "正在下载 $fileName…",
                                            progress = if (total > 0) (written.toFloat() / total).coerceIn(0f, 1f) else 0f,
                                            bytesDone = written, bytesTotal = total, canCancel = true,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    if (token.cancelled) throw java.io.InterruptedIOException("cancelled")
                    if (tmp.length() <= 0L) throw java.io.IOException("下载内容为空")
                    publishProgress(
                        EnvInstallProgress(
                            active = true, envKey = key, title = cleanName, stage = "正在校验并写入工具目录…",
                            progress = 1f, bytesDone = written, bytesTotal = if (total > 0) total else written, canCancel = false,
                        ),
                    )
                    if (dest.exists()) dest.delete()
                    if (!tmp.renameTo(dest)) {
                        tmp.copyTo(dest, overwrite = true)
                        tmp.delete()
                    }
                    // v0.1.60（安全审计问题 6）：必须提供并校验期望 SHA-256，校验通过才赋予可执行权限
                    val digest = sha256(dest)
                    val want = expectedSha256.trim().lowercase().removePrefix("sha256:").removePrefix("sha256=")
                    if (want.isBlank()) {
                        runCatching { dest.delete() }
                        return EnvOpResult(
                            false,
                            "下载完成但缺少校验：请提供 sha256 参数（工具发布页给出的 SHA-256）后重新 env_install，未校验的文件已删除且不会被执行。",
                        )
                    }
                    if (!digest.equals(want, ignoreCase = true)) {
                        runCatching { dest.delete() }
                        return EnvOpResult(
                            false,
                            "校验失败：文件 SHA-256 为 ${digest.take(16)}…，与提供的 sha256 不符，已删除下载文件，未执行。",
                        )
                    }
                    runCatching { dest.setExecutable(true, false) }
                    val id = nextToolId(workspaceRoot, key, cleanName)
                    val record = EnvRecord(
                        id = id,
                        name = cleanName,
                        envKey = key,
                        kind = "tool",
                        entry = "$key/$fileName",
                        source = "download:$url",
                        sizeBytes = dest.length(),
                        note = note.ifBlank { "AI 下载工具，统一存放于 环境/$key/" },
                        sha256 = digest.take(16),
                    )
                    upsert(context, workspaceRoot, record)
                    publishProgress(
                        EnvInstallProgress(
                            active = true, envKey = key, title = cleanName, stage = "下载完成",
                            progress = 1f, bytesDone = written, bytesTotal = if (total > 0) total else written,
                        ),
                    )
                    return EnvOpResult(
                        ok = true,
                        message = "已下载「$cleanName」到 环境/${record.entry}（${DevWorkspace.sizeLabel(record.sizeBytes)}，sha256 ${digest.take(12)}…）并写入清单；后续 env_call name=$cleanName 直接调用，无需重复下载",
                        record = record,
                    )
                } catch (e: java.io.InterruptedIOException) {
                    if (token.cancelled || e.message == "cancelled") {
                        return EnvOpResult(
                            false,
                            "已取消下载「$cleanName」：已保留 .part 断点（${DevWorkspace.sizeLabel(if (tmp.isFile) tmp.length() else 0L)}），下次 env_install 会自动续传；如需清除请点击「清理未完成下载」",
                            cancelled = true,
                        )
                    }
                    lastError = e.message ?: "读取中断"
                } catch (e: java.io.IOException) {
                    if (token.cancelled) {
                        return EnvOpResult(
                            false,
                            "已取消下载「$cleanName」：已保留 .part 断点（${DevWorkspace.sizeLabel(if (tmp.isFile) tmp.length() else 0L)}），下次 env_install 会自动续传；如需清除请点击「清理未完成下载」",
                            cancelled = true,
                        )
                    }
                    lastError = e.message ?: "网络错误"
                } finally {
                    val old = activeConn
                    if (old != null && old === conn) activeConn = null
                    runCatching { conn?.disconnect() }
                    conn = null
                }
                if (attempt < maxAttempts) {
                    val keep = if (tmp.isFile) tmp.length() else 0L
                    publishProgress(
                        EnvInstallProgress(
                            active = true, envKey = key, title = cleanName,
                            stage = "下载失败（$lastError），${600 * attempt}ms 后重试（$attempt/$maxAttempts）…已保留断点 ${DevWorkspace.sizeLabel(keep)}",
                            progress = 0f, bytesDone = keep, bytesTotal = -1L, canCancel = true,
                        ),
                    )
                    runCatching { Thread.sleep(600L * attempt) }
                }
            }
            return EnvOpResult(
                false,
                "下载失败「$cleanName」（已重试 $maxAttempts 次）：$lastError。已保留 .part 断点，可再次执行 env_install name=$cleanName url=$url 续传；或检查网络/换镜像地址后重试。",
            )
        } finally {
            runCatching { activeConn = null }
            runCatching { conn?.disconnect() }
            activeCancel.compareAndSet(token, null)
            val cur = _progress.value
            if (cur.active) publishProgress(EnvInstallProgress(active = false, envKey = key, title = cleanName, stage = cur.stage))
            installLock.unlock()
        }
    }

    /** 把工作区内已有文件/目录复制进统一目录并登记为工具（避免重复下载）。 */
    fun registerLocal(
        context: Context?,
        workspaceRoot: File,
        name: String,
        relPath: String,
        envKey: String = "custom",
        note: String = "",
    ): EnvOpResult {
        val raw = relPath.trim().replace('\\', '/').removePrefix("/")
            .removePrefix("${DevWorkspace.ROOT_NAME}/")
        if (raw.isBlank() || raw.split('/').any { it == ".." || it == "." }) {
            return EnvOpResult(false, "path 不合法：$relPath")
        }
        val src = File(workspaceRoot, raw)
        val wsCanon = runCatching { workspaceRoot.canonicalFile }.getOrNull()
            ?: return EnvOpResult(false, "工作区不可用")
        val srcCanon = runCatching { src.canonicalFile }.getOrNull() ?: return EnvOpResult(false, "文件不可用：$raw")
        if (!srcCanon.path.startsWith(wsCanon.path.trimEnd(File.separatorChar) + File.separator) || !srcCanon.exists()) {
            return EnvOpResult(false, "工作区内不存在该路径：$raw")
        }
        if (srcCanon.path.startsWith(envRoot(workspaceRoot).canonicalPath)) {
            return EnvOpResult(false, "该文件已在统一环境目录内，直接 env_call 即可")
        }
        val cleanName = name.trim().ifBlank { srcCanon.name }
        val key = sanitize(envKey.ifBlank { "custom" })
        val root = envRoot(workspaceRoot)
        val dest = File(root, "$key/${sanitize(srcCanon.name)}")
        dest.parentFile?.mkdirs()
        val existing = list(workspaceRoot).firstOrNull {
            it.kind == "tool" && it.source == "workspace:$raw" && File(root, it.entry).exists()
        }
        if (existing != null) {
            return EnvOpResult(true, "已登记过「${existing.name}」并存在于统一目录，无需重复复制；入口：环境/${existing.entry}", existing)
        }
        runCatching {
            if (srcCanon.isDirectory) {
                dest.mkdirs()
                srcCanon.copyRecursively(dest, overwrite = true)
            } else {
                dest.delete()
                srcCanon.copyTo(dest, overwrite = true)
            }
            runCatching { dest.setExecutable(true, false) }
        }.onFailure { return EnvOpResult(false, "复制到统一目录失败：${it.message ?: "未知错误"}") }
        val id = nextToolId(workspaceRoot, key, cleanName)
        val record = EnvRecord(
            id = id,
            name = cleanName,
            envKey = key,
            kind = "tool",
            entry = "$key/${dest.name}",
            source = "workspace:$raw",
            sizeBytes = dirSize(dest),
            note = note.ifBlank { "来自工作区 $raw 的工具文件，统一存放于 环境/$key/" },
            sha256 = if (dest.isFile) sha256(dest).take(16) else "",
        )
        upsert(context, workspaceRoot, record)
        return EnvOpResult(
            ok = true,
            message = "已将 $raw 复制到 环境/${record.entry} 并登记清单；后续 env_call name=$cleanName 直接调用，无需重复准备",
            record = record,
        )
    }

    private fun nextToolId(workspaceRoot: File, envKey: String, name: String): String {
        val base = "tool-$envKey-${sanitize(name).lowercase()}"
        val ids = list(workspaceRoot).map { it.id }.toSet()
        if (base !in ids) return base
        var i = 2
        while ("$base-$i" in ids) i++
        return "$base-$i"
    }

    // ---------------- v0.1.63：环境自动补齐 / 快捷脚本工具兜底 ----------------

    /** 程序名/常用别名 → 内置环境 key：env_call 直接写 python3/node/java/gradle/jadx 也能命中并自动补齐环境。 */
    private val TARGET_ENV_ALIASES: Map<String, String> = mapOf(
        "python" to "quick", "python3" to "quick", "py" to "quick", "pip" to "quick", "pip3" to "quick",
        "pytest" to "quick", "node" to "quick", "nodejs" to "quick", "npm" to "quick", "npx" to "quick", "git" to "quick",
        "java" to "compile", "javac" to "compile", "jar" to "compile", "kotlin" to "compile", "kotlinc" to "compile",
        "gradle" to "android", "gradlew" to "android", "sdkmanager" to "android",
        "jadx" to "reverse", "jadx-gui" to "reverse", "apktool" to "reverse",
    )

    fun aliasEnvKey(target: String): String? = TARGET_ENV_ALIASES[target.trim().lowercase()]

    private fun aliasDefaultCommand(target: String): String = when (target.trim().lowercase()) {
        "python", "python3", "py" -> "python3 --version"
        "pip", "pip3" -> "pip3 --version"
        "node", "nodejs" -> "node -v"
        "npm" -> "npm -v"
        "git" -> "git --version"
        "java" -> "java -version"
        "javac" -> "javac -version"
        "kotlin", "kotlinc" -> "kotlinc -version"
        "gradle", "gradlew" -> "gradle -v"
        "jadx", "jadx-gui" -> "jadx --version"
        "apktool" -> "apktool --version"
        else -> "${target.trim()} --version"
    }

    /**
     * v0.1.63：从失败的工具/环境调用中推断需要补齐的缺失内置环境（按匹配顺序返回，含 lite 兜底）。
     * 仅在结果中给出候选 key，实际是否缺失由 [autoRepair] 再判断。
     */
    fun inferEnvKeys(tool: String, args: JSONObject, errorOutput: String = ""): List<String> {
        val out = LinkedHashSet<String>()
        val target = args.optString("name").ifBlank { args.optString("env") }
            .ifBlank { args.optString("environment") }.ifBlank { args.optString("tool_name") }.trim()
        if (target.isNotBlank()) {
            aliasEnvKey(target)?.let { out += it }
            builtin(target)?.let { out += it.key }
            builtinEnvs.firstOrNull { it.name.equals(target, true) || it.name.contains(target) }?.let { out += it.key }
            if (isLiteKey(target) || target.contains("简易") || target.contains("离线")) out += LITE_KEY
        }
        val rawEnv = args.optString("env").ifBlank { args.optString("environment") }.trim()
        if (rawEnv.isNotBlank()) builtin(rawEnv)?.let { out += it.key }

        val path = args.optString("path").ifBlank { args.optString("file") }.trim().lowercase()
        val command = args.optString("command").ifBlank { args.optString("cmd") }
            .ifBlank { args.optString("args") }.ifBlank { args.optString("script") }
        val low = (command + "\n" + errorOutput).lowercase()
        if (Regex("""\b(node|nodejs|npm|npx|python3?|pip3?|pytest|git)\b""").containsMatchIn(low) ||
            path.endsWith(".py") || path.endsWith(".js")
        ) out += "quick"
        if (Regex("""\b(java|javac|kotlinc|kotlin|jar)\b""").containsMatchIn(low) ||
            path.endsWith(".java") || path.endsWith(".kt") || path.endsWith(".kts")
        ) out += "compile"
        if (Regex("""\b(gradle|gradlew|sdkmanager|android)\b""").containsMatchIn(low) ||
            low.contains("assembleDebug".lowercase())
        ) out += "android"
        if (Regex("""\b(jadx|apktool)\b""").containsMatchIn(low) || path.endsWith(".apk")) out += "reverse"
        // 非环境类工具反复失败时优先补最常见的运行环境 quick（Python/Node/Git），仍不可用再走快捷脚本兜底
        if (out.isEmpty() && tool != "env_call" && tool != "env_install") out += "quick"
        return out.filter { it == LITE_KEY || builtinEnvs.any { e -> e.key == it } }.distinct()
    }

    /**
     * v0.1.63：自动创建可复用的离线快捷脚本工具（登记在统一目录 环境/auto/，并写入 manifest/工具清单）。
     * 不依赖额外软件：通过 lite（BusyBox sh/awk/sed/grep）转发 command，供 AI 在外部环境下载失败或不可用时继续开发。
     */
    fun ensureQuickFallbackTool(
        context: Context?,
        workspaceRoot: File,
        hint: String = "",
        note: String = "",
    ): EnvRecord? = runCatching {
        val root = envRoot(workspaceRoot)
        val slug = sanitize(hint.ifBlank { "helper" }).lowercase(Locale.ROOT).take(24).ifBlank { "helper" }
        // v0.1.80（自检报告 P2-3）：不再生成重名「quick-quick」类兜底脚本
        if (slug == "quick" || slug.startsWith("quick-")) return@runCatching null
        // v0.1.79（报告 B3）：目标内置环境已就绪或后台安装中时绝不创建 quick-* 兜底——
        // 之前只要失败累计 4 次就生成误导脚本，模型转而调用它继续失败，轮次与耗时暴涨。
        val builtinKey = builtinEnvs.firstOrNull { it.key.equals(slug, true) }?.key
        if (builtinKey != null) {
            if (isAutoInstalling(builtinKey)) return@runCatching null
            if (context != null && isBuiltinReady(context, builtinKey)) return@runCatching null
        }
        val cleanName = "quick-$slug"
        val existing = list(workspaceRoot).firstOrNull {
            it.kind == "tool" && it.source == "quick-generated" && it.name == cleanName
        }
        val existingFile = existing?.let { File(root, it.entry) }
        if (existing != null && existingFile != null && existingFile.isFile) return@runCatching existing
        val dir = File(root, "auto")
        if (!dir.exists() && !dir.mkdirs()) return@runCatching null
        val file = File(dir, "$cleanName.sh")
        val noteLine = note.lineSequence().firstOrNull().orEmpty().replace('\n', ' ').take(160)
        val script = buildString {
            appendLine("#!/bin/sh")
            appendLine("# 沐云杪AI 自动创建的快捷脚本工具（离线兜底，不依赖未安装软件）")
            if (noteLine.isNotBlank()) appendLine("# $noteLine")
            appendLine("# 用法：env_call name=$cleanName command=\"<基础 sh 命令或工作区脚本；lite 兼容 sh/awk/sed/grep/cat/ls/cp/mv/mkdir/rm>\"")
            // v0.1.79：按目标环境补齐基础 PATH/HOME 变量，避免兜底脚本不带 prelude 时 jadx/gradle/javac 找不到
            when (slug) {
                "android" -> appendLine("export ANDROID_HOME=/root/android/sdk ANDROID_SDK_ROOT=/root/android/sdk; export PATH=\"/opt/gradle/bin:/root/android/sdk/cmdline-tools/latest/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:\$PATH\"")
                "reverse" -> appendLine("export PATH=\"/opt/jadx/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:\$PATH\"")
                "compile" -> appendLine("IF_JAVA=\$(command -v java); [ -n \"\$IF_JAVA\" ] && export JAVA_HOME=\$(dirname \$(dirname \$(readlink -f \"\$IF_JAVA\"))) && export PATH=\"\$JAVA_HOME/bin:\$PATH\"")
                "quick" -> appendLine("export PATH=\"/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:\$PATH\"")
            }
            appendLine("set -u")
            appendLine("if [ -z \"${'$'}{1:-}\" ]; then")
            appendLine("  echo \"快捷脚本工具「$cleanName」已就绪：请在 command 中传入基础 sh 命令或工作区脚本路径。\"")
            appendLine("  exit 0")
            appendLine("fi")
            appendLine("exec sh -c \"${'$'}*\"")
        }
        file.writeText(script, Charsets.UTF_8)
        runCatching { file.setExecutable(true, false) }
        val record = EnvRecord(
            id = nextToolId(workspaceRoot, "auto", cleanName),
            name = cleanName,
            envKey = "auto",
            kind = "tool",
            version = "1.0",
            entry = "auto/${file.name}",
            source = "quick-generated",
            sizeBytes = file.length(),
            note = note.ifBlank { "自动创建的快捷脚本工具（lite 离线兜底）" },
            sha256 = sha256(file).take(16),
        )
        upsert(context, workspaceRoot, record)
        // 确保基础容器就绪（若失败，call 仍有宿主 sh 兜底可运行脚本本身）
        runCatching { ensureLiteInstalled(context ?: return@runCatching record, workspaceRoot) }
        record
    }.getOrNull()

    /**
     * v0.1.63：工具/环境失败达到阈值（3-6 次，本工程取 4）后的自动补齐：
     * 1) 根据失败调用/报错推断缺失内置环境，自动后台下载安装（env_install 同一套断点续传流程）；
     * 2) 无缺失环境可补、安装失败或正在安装时，自动创建/复用离线快捷脚本工具（quick-*），并返回下一步建议。
     */
    fun autoRepair(
        context: Context,
        workspaceRoot: File,
        tool: String,
        args: JSONObject,
        errorOutput: String = "",
        maxEnvs: Int = 2,
    ): EnvOpResult {
        runCatching { ensureLiteInstalled(context, workspaceRoot) }
        val inferred = inferEnvKeys(tool, args, errorOutput)
        val installable = inferred.filter { key ->
            builtinEnvs.any { it.key == key } && !isBuiltinReady(context, key)
        }.take(maxEnvs.coerceIn(1, 3))
        val messages = mutableListOf<String>()
        val installed = mutableListOf<String>()
        installable.forEach { key ->
            if (isAutoInstalling(key)) {
                messages += "「${builtin(key)?.name ?: key}」正在后台自动安装补齐中，请稍后重试。"
                return@forEach
            }
            val r = runCatching { installBuiltin(context, workspaceRoot, key) }
                .getOrElse { EnvOpResult(false, "自动安装异常：${it.message ?: "未知错误"}") }
            if (r.ok) {
                installed += key
                messages += "已自动下载并补齐缺失环境「${builtin(key)?.name ?: key}」（$key）。"
            } else {
                messages += "自动补齐「${builtin(key)?.name ?: key}」未成功：${r.message.take(500)}"
            }
        }
        if (installed.isNotEmpty()) {
            return EnvOpResult(
                ok = true,
                message = messages.joinToString("\n") + "\n环境已就绪，可直接重试原工具/环境调用；若仍失败，请改用 lite / js_run 或快捷脚本工具。",
                record = recordOrNull(workspaceRoot, installed.first()),
            )
        }
        // v0.1.79（报告 B3）：失败来自「命令超时/参数错误」而对应内置环境本就已就绪（或后台安装中）时，
        // 不要再创建 quick-* 兜底脚本误导模型绕路；应让它按原报错修正命令或在原环境重试。
        val inferredBuiltin = inferred.filter { key -> builtinEnvs.any { it.key == key } }
        val readyOrInstalling = inferredBuiltin.filter { isBuiltinReady(context, it) || isAutoInstalling(it) }
        if (inferredBuiltin.isNotEmpty() && readyOrInstalling.size == inferredBuiltin.size) {
            val desc = readyOrInstalling.joinToString("、") { key ->
                val label = builtin(key)?.name ?: key
                if (isAutoInstalling(key)) "「$label」($key，后台安装中)" else "「$label」($key，已就绪)"
            }
            val reason = errorOutput.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().take(160)
            return EnvOpResult(
                ok = false,
                message = (messages + "无需创建快捷脚本兜底：$desc 已可用，本次失败不是缺少环境。原始报错：$reason\n" +
                    "请直接在该环境 env_call name=${readyOrInstalling.first()} 修正命令/参数后重试（长任务可传 timeout_sec，上限 1800；不要原样重复同一失败命令）。").joinToString("\n"),
                record = null,
            )
        }
        val hint = inferred.firstOrNull() ?: tool
        val fallback = ensureQuickFallbackTool(
            context = context,
            workspaceRoot = workspaceRoot,
            hint = hint,
            note = "自动兜底（$tool 调用失败）：${errorOutput.lineSequence().firstOrNull().orEmpty().take(120)}",
        )
        val fallbackMsg = if (fallback != null) {
            "已创建离线快捷脚本工具「${fallback.name}」：可改用 env_call name=${fallback.name} command=\"<基础 sh 命令>\"，或 env_call name=lite / js_run 继续开发。"
        } else {
            "离线快捷脚本工具创建失败，请改用 env_call name=lite 或 js_run 继续开发。"
        }
        return EnvOpResult(
            ok = false,
            message = (messages + fallbackMsg).joinToString("\n"),
            record = fallback,
        )
    }

    // ---------------- 调用 ----------------

    /**
     * v0.1.79（报告 B2）：超时提示附带可执行下一步（省时写法 / timeout_sec / 拆分命令），
     * 让模型有明确出路而不是原样重试同一慢命令。
     */
    internal fun timeoutAdvice(key: String, timeoutSec: Long): String = when (key) {
        "reverse" ->
            "（用时超过 ${timeoutSec}s 已终止）省时建议：jadx/apktool 先输出到容器 /tmp（如 jadx -d /tmp/out <apk> 完成后再 cp -r /tmp/out /root/workspace/…），" +
                "PRoot 下 /tmp 比挂载的 /root/workspace 快很多；大 APK 优先 apktool d -s（只取 smali）或分批反编译；也可 env_call 传 timeout_sec 提高超时（上限 1800）。不要原样重复超时的命令。"
        "android", "compile" ->
            "（用时超过 ${timeoutSec}s 已终止）省时建议：Gradle 构建把临时输出放 /tmp、优先增量/离线构建（--offline --no-daemon），" +
                "避免全量清理重建；可 env_call 传 timeout_sec（上限 1800）或拆分步骤后再继续。不要原样重复超时的命令。"
        "lite", "quick" ->
            "（用时超过 ${timeoutSec}s 已终止）省时建议：把长下载/批量脚本拆成小步并断点续传、中间文件放 /tmp；" +
                "可 env_call 传 timeout_sec（上限 1800）。不要原样重复超时的命令。"
        else ->
            "（用时超过 ${timeoutSec}s 已终止）可 env_call 传 timeout_sec（上限 1800）、改用省时写法（中间文件放 /tmp）或拆分命令；不要原样重复超时的命令。"
    }

    /** v0.1.79（报告 B3）：内置环境调用成功后清理同名 quick-* 兜底脚本，避免残留条目继续误导模型。 */
    private fun removeQuickFallback(context: Context?, workspaceRoot: File, envKey: String) {
        val slug = sanitize(envKey.ifBlank { "helper" }).lowercase(Locale.ROOT).take(24)
        val items = list(workspaceRoot)
        val hits = items.filter { it.kind == "tool" && it.source == "quick-generated" && it.name == "quick-$slug" }
        if (hits.isEmpty()) return
        val root = envRoot(workspaceRoot)
        hits.forEach { runCatching { File(root, it.entry).delete() } }
        val hitIds = hits.map { it.id }.toSet()
        save(context, workspaceRoot, items.filterNot { it.id in hitIds })
    }

    /**
     * v0.1.80（自检报告 P3-5）：清理对应内置环境已就绪的遗留 quick-* 兜底脚本（含历史 quick-android/quick-reverse/quick-quick）。
     * 返回清理条数；env_list 调用后不会再反复展示「已弃用」提示。
     */
    fun purgeLegacyQuickFallbacks(context: Context?, workspaceRoot: File): Int {
        if (context == null) return 0
        val items = list(workspaceRoot)
        val targets = items.filter { it.kind == "tool" && it.source == "quick-generated" }
        if (targets.isEmpty()) return 0
        val remove = targets.filter { rec ->
            val key = rec.name.removePrefix("quick-")
            val b = builtin(key) ?: return@filter false
            isBuiltinReady(context, b.key)
        }
        if (remove.isEmpty()) return 0
        val root = envRoot(workspaceRoot)
        remove.forEach { runCatching { File(root, it.entry).delete() } }
        val ids = remove.map { it.id }.toSet()
        save(context, workspaceRoot, items.filterNot { it.id in ids })
        return remove.size
    }

    data class CallResult(
        val ok: Boolean,
        val message: String,
        val record: EnvRecord? = null,
    )

    /**
     * v0.1.78：环境 prelude 与用户命令之间必须插入换行分隔。
     * android prelude 的加速脚本以 `fi` 结尾，原实现直接 `prelude + cmd` 会拼成 `fi echo ...`，
     * 触发 `/bin/sh: syntax error: unexpected word`，导致 Android 开发环境所有 env_call 失败、无法编译 APK。
     */
    internal fun joinPrelude(prelude: String, command: String): String =
        if (prelude.isBlank()) command else prelude.trimEnd() + "\n" + command

    /** 直接调用已安装的内置环境（真实 Linux 容器）或已登记工具；v0.1.63：缺失环境自动下载补齐，失败则给快捷脚本工具兜底。 */
    fun call(
        context: Context,
        workspaceRoot: File,
        nameOrId: String,
        command: String = "",
        onOutput: (String) -> Unit = {},
        /** v0.1.79：可选超时覆盖（秒）；未传按环境默认（android 1800 / reverse 1200 / 其他 900~1200），钳制 30..1800。 */
        timeoutSec: Long = 0L,
    ): CallResult {
        val q = nameOrId.trim().lowercase()
        if (q.isBlank()) {
            val avail = (defaultEnvs + builtinEnvs).filter { isBuiltinReady(context, it.key) }.joinToString("、") { it.name } +
                list(workspaceRoot).let { items ->
                    val tools = items.filter { it.kind == "tool" }.map { it.name }
                    if (tools.isEmpty()) "" else "、${tools.joinToString("、")}"
                }
            return CallResult(false, "env_call 需要 name（环境 key、程序名或工具名）。可用：${avail.ifBlank { "无，请先 env_install 安装/登记" }}")
        }
        // 1) 内置环境（lite 默认自动就绪；python/node/java/gradle/jadx 等程序名按别名映射到对应环境）
        val directBuiltin = builtinEnvs.firstOrNull { it.key.equals(q, true) || it.name.lowercase() == q || it.key.contains(q) || it.name.lowercase().contains(q) }
            ?: liteEnv.takeIf { isLiteKey(q) || q.contains("简易") || q.contains("离线") }
        val aliasKey = if (directBuiltin == null) aliasEnvKey(q) else null
        val builtin = directBuiltin ?: aliasKey?.let { key -> builtinEnvs.firstOrNull { it.key == key } }
        if (builtin != null) {
            val base = LinuxEnv.ensureInstalled(context)
            if (!base.ok) {
                val fb = ensureQuickFallbackTool(context, workspaceRoot, builtin.key, "基础容器释放失败：${base.output.take(120)}")
                return CallResult(false, base.output + (fb?.let { "\n已创建离线快捷脚本工具「${it.name}」，可改用 env_call name=${it.name} 或 js_run。" } ?: ""))
            }
            if (builtin.key == LITE_KEY && !LinuxEnv.isEnvInstalled(context, builtin.key)) {
                val auto = ensureLiteInstalled(context, workspaceRoot)
                if (!auto.ok) return CallResult(false, auto.message)
            }
            if (!LinuxEnv.isEnvInstalled(context, builtin.key)) {
                // v0.1.63：无法调用已有环境时不再只提示手动安装，自动下载补齐所需内置环境
                if (isAutoInstalling(builtin.key)) {
                    return CallResult(false, "内置环境「${builtin.name}」正在后台自动安装补齐中（无需手动安装）；请稍后重试 env_call，或先用 lite / js_run 继续开发。")
                }
                val auto = installBuiltin(context, workspaceRoot, builtin.key)
                if (!auto.ok) {
                    val fb = ensureQuickFallbackTool(context, workspaceRoot, builtin.key, "自动补齐失败：${auto.message.take(120)}")
                    return CallResult(
                        false,
                        "自动下载安装内置环境「${builtin.name}」未成功：${auto.message.take(700)}\n" +
                            (fb?.let { "已自动创建离线快捷脚本工具「${it.name}」：可 env_call name=${it.name} command=\"...\"，或 env_call name=lite / js_run 继续开发，无需反复重试下载。" }
                                ?: "可改用 env_call name=lite 或 js_run 继续开发。"),
                    )
                }
            }
            val autoAliasCmd = if (aliasKey != null && command.isBlank()) aliasDefaultCommand(q) else ""
            val cmd = if (command.isBlank()) autoAliasCmd.ifBlank { builtin.defaultCommand } else command
            val fullCmd = joinPrelude(builtin.prelude, cmd)
            // v0.1.79：PRoot 下 JVM（jadx/apktool/aapt2）逐 syscall 翻译耗时远高于原生（15MB APK 全量 jadx 约 3 分钟+），
            // 按环境设更贴近真实的默认超时，并允许 env_call 传 timeout_sec 覆盖（30..1800s）
            val defaultTimeout = when (builtin.key) {
                "android" -> 1800L
                "reverse" -> 1200L
                "compile" -> 900L
                "quick" -> 900L
                LITE_KEY -> 1200L
                else -> 900L
            }
            val timeout = (timeoutSec.takeIf { it > 0L } ?: defaultTimeout).coerceIn(30L, 1800L)
            val res = LinuxEnv.run(context, workspaceRoot, fullCmd, timeoutSec = timeout, onOutput = onOutput)
            // 更新最近调用时间：60 秒内重复调用不反复重写 manifest/工具清单，减少文件写入开销
            val now = System.currentTimeMillis()
            recordOrNull(workspaceRoot, builtin.key)?.let {
                if (now - it.lastUsedAt > 60_000L) upsert(context, workspaceRoot, it.copy(lastUsedAt = now))
            }
            // v0.1.79：内置环境调用成功 → 清掉此前失败时生成的误导性 quick-* 兜底脚本（报告 B3）
            if (res.ok) runCatching { removeQuickFallback(context, workspaceRoot, builtin.key) }
            val out = if (!res.ok && res.output.contains("命令执行超时")) {
                res.output + "\n" + timeoutAdvice(builtin.key, timeout)
            } else res.output
            return CallResult(res.ok, out, recordOrNull(workspaceRoot, builtin.key))
        }
        // 2) 自定义登记 / 下载的工具
        val items = list(workspaceRoot)
        val record = items.firstOrNull { it.id.equals(q, true) || it.name.equals(q, true) }
            ?: items.firstOrNull { it.kind == "tool" && (it.name.lowercase().contains(q) || it.id.lowercase().contains(q)) }
            ?: return CallResult(
                false,
                "未找到「$nameOrId」的环境/工具记录。已安装内置环境：${(defaultEnvs + builtinEnvs).filter { isBuiltinReady(context, it.key) }.joinToString("、") { it.name }.ifBlank { "无" }}；" +
                    "系统会在失败累计达阈值时自动补齐或创建快捷脚本工具；也可直接用 env_call name=lite / js_run 继续开发。",
            )
        val root = envRoot(workspaceRoot)
        val entryFile = File(root, record.entry)
        if (!entryFile.exists()) {
            return CallResult(false, "记录存在但入口文件缺失：环境/${record.entry}。可 env_remove 后重新 env_install（系统也会在失败达阈值时自动补齐）。", record)
        }
        val usedAt = System.currentTimeMillis()
        val touched = record.copy(lastUsedAt = usedAt)
        if (usedAt - record.lastUsedAt > 60_000L) upsert(context, workspaceRoot, touched)

        // 目录入口（本地导入的环境/工具）：自动寻找目录内启动脚本；无脚本时列出目录内容
        val actualFile: File = if (entryFile.isDirectory) {
            val files = entryFile.listFiles()?.filter { it.isFile }?.sortedBy { it.name }.orEmpty()
            files.firstOrNull { it.name in setOf("run.sh", "start.sh", "entry.sh", "main.sh", "${record.name}.sh") }
                ?: files.firstOrNull { it.name.endsWith(".sh") || it.name.endsWith(".py") || it.name.endsWith(".js") }
                ?: return CallResult(
                    true,
                    "「${touched.name}」是目录入口（环境/${touched.entry}），未找到启动脚本。目录内容：\n" +
                        (files.joinToString("\n") { "  - ${it.name}" }.ifBlank { "（空目录）" }),
                    touched,
                )
        } else entryFile
        val ext = actualFile.name.substringAfterLast('.', "").lowercase()
        val isScript = ext in setOf("sh", "bash", "ash") || runCatching {
            actualFile.isFile && actualFile.bufferedReader().use { it.readLine()?.startsWith("#!") == true }
        }.getOrDefault(false)
        if (!isScript) {
            if (ext in setOf("md", "txt", "json", "csv", "log", "js", "py", "kt", "java")) {
                val text = runCatching { actualFile.readText(Charsets.UTF_8).take(6000) }.getOrDefault("")
                return CallResult(true, "「${touched.name}」不是可执行脚本，返回文件内容（环境/${touched.entry}）：\n${text.ifBlank { "（空文件）" }}", touched)
            }
            return CallResult(
                false,
                "「${touched.name}」已登记为文件入口（环境/${touched.entry}），无脚本入口；若是二进制工具请在 Linux 终端 / env_call 中按完整路径调用。",
                touched,
            )
        }
        // v0.1.79：脚本类工具默认 600s（原 120s 对 jadx/python 下载过长任务会误超时），支持 timeout_sec 覆盖
        val scriptTimeout = (timeoutSec.takeIf { it > 0L } ?: 600L).coerceIn(30L, 1800L)
        // 优先在真实 Linux 容器中执行（统一目录绑定到容器 /root/env）
        if (LinuxEnv.isInstalled(context)) {
            val guestRel = runCatching { actualFile.canonicalFile.relativeTo(root.canonicalFile).path.replace('\\', '/') }
                .getOrElse { touched.entry }
            val guestPath = "/root/env/$guestRel"
            val runner = when (ext) { "py" -> "python3"; "js" -> "node"; else -> "sh" }
            val cmd = "$runner \"$guestPath\" ${command}"
            val res = LinuxEnv.run(context, workspaceRoot, cmd, timeoutSec = scriptTimeout, onOutput = onOutput)
            return CallResult(res.ok, res.output, touched)
        }
        // 未初始化 Linux 时回退宿主 sh（仅运行脚本本身）：先确保离线 lite 就绪再走容器，避免宿主缺 awk/sed 等能力
        val ensured = runCatching { ensureLiteInstalled(context, workspaceRoot) }.getOrNull()
        if (ensured?.ok == true && LinuxEnv.isInstalled(context)) {
            val guestRel = runCatching { actualFile.canonicalFile.relativeTo(root.canonicalFile).path.replace('\\', '/') }
                .getOrElse { touched.entry }
            val res = LinuxEnv.run(context, workspaceRoot, "sh \"/root/env/$guestRel\" $command", timeoutSec = scriptTimeout, onOutput = onOutput)
            return CallResult(res.ok, res.output, touched)
        }
        val outFile = runCatching { File.createTempFile("env_call_", ".out", root) }.getOrNull()
            ?: return CallResult(false, "无法创建临时输出文件")
        return try {
            val args = mutableListOf("sh", actualFile.absolutePath)
            if (command.isNotBlank()) args += splitArgs(command)
            val pb = ProcessBuilder(args)
            pb.directory(root)
            pb.redirectErrorStream(true)
            pb.redirectOutput(outFile)
            // v0.1.64：非交互脚本同样关闭 stdin，避免等待输入卡到超时
            runCatching { pb.redirectInput(ProcessBuilder.Redirect.from(File("/dev/null"))) }
            pb.environment()["ENV_ROOT"] = root.absolutePath
            pb.environment()["WORKSPACE"] = workspaceRoot.absolutePath
            val process = pb.start()
            val finished = process.waitFor(60, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                CallResult(false, "调用「${touched.name}」超时（60s）已终止", touched)
            } else {
                val output = runCatching { outFile.readText(Charsets.UTF_8).take(12000) }.getOrDefault("")
                CallResult(process.exitValue() == 0, output.ifBlank { "（无输出）" }.trimEnd(), touched)
            }
        } catch (e: Exception) {
            CallResult(false, "调用「${touched.name}」失败：${e.message ?: "未知错误"}", touched)
        } finally {
            runCatching { outFile.delete() }
        }
    }

    private fun recordOrNull(workspaceRoot: File, envKey: String): EnvRecord? =
        list(workspaceRoot).firstOrNull { it.kind == "environment" && it.envKey == envKey }

    private fun splitArgs(raw: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var quote: Char? = null
        for (c in raw) {
            when {
                quote != null && c == quote -> quote = null
                quote != null -> sb.append(c)
                c == '\'' || c == '"' -> quote = c
                c.isWhitespace() -> if (sb.isNotEmpty()) {
                    out += sb.toString()
                    sb.setLength(0)
                }
                else -> sb.append(c)
            }
        }
        if (sb.isNotEmpty()) out += sb.toString()
        return out
    }

    // ---------------- 本地一键添加/安装（离线导入） ----------------

    /**
     * 从本地文件一键添加环境/工具（离线）：
     * - zip / tar.gz / tgz 压缩包自动解压到 环境/<key>/<名称>/ 并探测启动脚本（run.sh / start.sh / main.py 等）；
     * - 单个脚本或二进制直接复制到 环境/<key>/ 并登记，自动加可执行权限；
     * - asEnvironment=true 记为「本地环境」，false 记为工具；取消时清理半成品目录。
     */
    fun installFromLocalFile(
        context: Context?,
        workspaceRoot: File,
        name: String,
        sourceFile: File,
        envKey: String = "local",
        asEnvironment: Boolean = true,
        extractArchive: Boolean = true,
        note: String = "",
    ): EnvOpResult {
        if (!sourceFile.isFile) return EnvOpResult(false, "本地文件不存在或不可读：${sourceFile.name}")
        if (sourceFile.length() <= 0L) return EnvOpResult(false, "本地文件为空：${sourceFile.name}")
        val cleanName = name.trim().ifBlank { sourceFile.nameWithoutExtension }.ifBlank { sourceFile.name }
        val key = sanitize(envKey.ifBlank { "local" })
        val root = envRoot(workspaceRoot)
        val rootCanon = runCatching { root.canonicalFile.path.trimEnd(File.separatorChar) }.getOrNull().orEmpty()
        val srcCanon = runCatching { sourceFile.canonicalFile }.getOrNull() ?: return EnvOpResult(false, "本地文件不可读")
        if (rootCanon.isNotBlank() && srcCanon.path.startsWith(rootCanon + File.separator)) {
            return EnvOpResult(false, "该文件已在统一环境目录内，无需重复导入")
        }
        if (!installLock.tryLock()) return EnvOpResult(false, "已有环境安装/下载任务进行中，请等待完成或先取消后再试")
        val token = EnvCancelToken()
        activeCancel.set(token)
        val lower = sourceFile.name.lowercase()
        val baseName = sanitize(cleanName)
        val isZip = extractArchive && lower.endsWith(".zip")
        val isTarGz = extractArchive && (lower.endsWith(".tar.gz") || lower.endsWith(".tgz"))
        var createdDir: File? = null
        var createdTmp: File? = null
        fun publish(stage: String, progress: Float, canCancel: Boolean = true) {
            publishProgress(
                EnvInstallProgress(
                    active = true, envKey = key, title = cleanName, stage = stage,
                    progress = progress.coerceIn(0f, 1f), logTail = stage, canCancel = canCancel && !token.cancelled,
                ),
            )
        }
        try {
            publish("正在导入本地文件 ${sourceFile.name}（${DevWorkspace.sizeLabel(sourceFile.length())}）…", 0.12f)
            val entry: String
            val size: Long
            var digest = ""
            if (isZip || isTarGz) {
                val destDir = File(root, "$key/$baseName")
                if (destDir.exists()) runCatching { destDir.deleteRecursively() }
                destDir.mkdirs()
                createdDir = destDir
                var count = 0
                if (isZip) {
                    ZipInputStream(sourceFile.inputStream().buffered()).use { zis ->
                        var ze = zis.nextEntry
                        while (ze != null) {
                            if (token.cancelled) throw InterruptedException("cancelled")
                            val rel = ze.name.replace('\\', '/').trimStart('/')
                            if (rel.isNotBlank() && rel.split('/').none { it == ".." || it == "." }) {
                                val out = File(destDir, rel)
                                val outCanon = runCatching { out.canonicalFile }.getOrNull()
                                val dirCanon = runCatching { destDir.canonicalFile.path }.getOrNull()
                                if (outCanon != null && dirCanon != null &&
                                    (outCanon.path == dirCanon || outCanon.path.startsWith(dirCanon + File.separator))
                                ) {
                                    if (ze.isDirectory) {
                                        outCanon.mkdirs()
                                    } else {
                                        outCanon.parentFile?.mkdirs()
                                        outCanon.outputStream().buffered().use { o ->
                                            val buf = ByteArray(64 * 1024)
                                            while (true) {
                                                if (token.cancelled) throw InterruptedException("cancelled")
                                                val n = zis.read(buf)
                                                if (n <= 0) break
                                                o.write(buf, 0, n)
                                            }
                                        }
                                        runCatching { outCanon.setExecutable(true, false) }
                                        count++
                                        if (count % 8 == 0) {
                                            val frac = 0.15f + 0.68f * (1f - kotlin.math.exp(-count / 30.0)).toFloat()
                                            publish("正在解压 ${ze.name.takeLast(36)}…", frac)
                                        }
                                    }
                                }
                            }
                            zis.closeEntry()
                            ze = zis.nextEntry
                        }
                    }
                } else {
                    sourceFile.inputStream().buffered().use { input ->
                        LinuxEnv.extractTarGz(input, destDir)
                    }
                }
                if (token.cancelled) {
                    runCatching { destDir.deleteRecursively() }
                    return EnvOpResult(false, "已取消导入「$cleanName」，已清理临时文件并恢复状态", cancelled = true)
                }
                val files = destDir.walkTopDown().filter { it.isFile }.toList()
                if (files.isEmpty()) {
                    runCatching { destDir.deleteRecursively() }
                    return EnvOpResult(false, "压缩包「${sourceFile.name}」解压后没有文件")
                }
                files.forEach { runCatching { if (it.name.endsWith(".sh") || it.canExecute()) it.setExecutable(true, false) } }
                val script = detectLocalEntry(destDir, files, baseName)
                entry = if (script != null) "$key/$baseName/${devRelPath(destDir, script)}" else "$key/$baseName"
                size = dirSize(destDir)
                publish("正在校验并写入环境清单…", 0.9f, canCancel = false)
            } else {
                val destDir = File(root, key).apply { mkdirs() }
                val dest = File(destDir, sanitize(sourceFile.name.ifBlank { cleanName }))
                val tmp = File(destDir, "${dest.name}.part")
                createdTmp = tmp
                sourceFile.inputStream().use { input ->
                    tmp.outputStream().buffered().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        val total = sourceFile.length().coerceAtLeast(1L)
                        while (true) {
                            if (token.cancelled) throw InterruptedException("cancelled")
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            done += n
                            publish("正在复制 ${sourceFile.name}…", 0.15f + 0.7f * (done.toFloat() / total))
                        }
                    }
                }
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
                runCatching { dest.setExecutable(true, false) }
                createdTmp = null
                entry = "$key/${dest.name}"
                size = dest.length()
                digest = sha256(dest).take(16)
                publish("正在校验并写入环境清单…", 0.9f, canCancel = false)
            }
            val id = nextToolId(workspaceRoot, key, cleanName)
            val record = EnvRecord(
                id = id,
                name = cleanName,
                envKey = key,
                kind = if (asEnvironment) "environment" else "tool",
                entry = entry,
                source = "local:${sourceFile.name}",
                sizeBytes = size,
                note = note.ifBlank { "本地一键导入（${sourceFile.name}），存放在 环境/$key/" },
                sha256 = digest,
            )
            upsert(context, workspaceRoot, record)
            publish("本地导入完成", 1f, canCancel = false)
            return EnvOpResult(
                true,
                "已在本地添加${if (asEnvironment) "环境" else "工具"}「$cleanName」→ 环境/$entry（${DevWorkspace.sizeLabel(size)}），无需联网下载；可在环境页直接调用或删除。",
                record,
            )
        } catch (e: Exception) {
            runCatching { createdDir?.takeIf { it.exists() }?.let { d -> if (d.isDirectory) d.deleteRecursively() else d.delete() } }
            runCatching { createdTmp?.takeIf { it.exists() && it.isFile }?.delete() }
            cleanupEnvTemp(workspaceRoot)
            if (token.cancelled || e is InterruptedException) {
                return EnvOpResult(false, "已取消导入「$cleanName」，已清理临时文件并恢复状态", cancelled = true)
            }
            return EnvOpResult(false, "本地导入失败：${e.message ?: "未知错误"}")
        } finally {
            activeCancel.compareAndSet(token, null)
            val cur = _progress.value
            if (cur.active) publishProgress(EnvInstallProgress(active = false, envKey = key, title = cleanName, stage = cur.stage))
            installLock.unlock()
        }
    }

    private fun devRelPath(base: File, file: File): String =
        runCatching { file.canonicalFile.relativeTo(base.canonicalFile).path.replace('\\', '/') }
            .getOrDefault(file.name)

    private fun detectLocalEntry(dir: File, files: List<File>, name: String): File? {
        val names = setOf("run.sh", "start.sh", "entry.sh", "main.sh", "${name.lowercase()}.sh")
        files.firstOrNull { it.name.lowercase() in names }?.let { return it }
        files.firstOrNull { it.canExecute() && it.name.substringAfterLast('.', "") !in setOf("md", "txt", "json", "png", "jpg", "webp") }
            ?.let { return it }
        files.firstOrNull { it.name.lowercase().endsWith(".sh") || it.name.lowercase().endsWith(".py") || it.name.lowercase().endsWith(".js") }
            ?.let { return it }
        return null
    }

    // ---------------- 删除 ----------------

    /** 删除一个已安装环境或工具（同时清理文件/标记与记录），返回释放的空间说明。 */
    fun remove(context: Context?, workspaceRoot: File, idOrName: String): EnvOpResult {
        val q = idOrName.trim().lowercase()
        val items = list(workspaceRoot)
        val record = items.firstOrNull { it.id.equals(q, true) || it.name.equals(q, true) }
            ?: items.firstOrNull { it.name.lowercase().contains(q) || it.id.lowercase().contains(q) }
            ?: run {
                val env = builtin(q) ?: return EnvOpResult(false, "未找到要删除的环境/工具：$idOrName")
                if (context != null) LinuxEnv.clearEnvMarker(context, env.key)
                return EnvOpResult(true, "已移除内置环境「${env.name}」的安装标记（共享 Linux 基础环境保留）")
            }
        val root = envRoot(workspaceRoot)
        var freed = 0L
        if (record.kind == "environment") {
            if (context != null) LinuxEnv.clearEnvMarker(context, record.envKey)
            // 清理旧版遗留的宿主机脚本目录（如有）
            val legacyDir = File(root, record.envKey)
            if (legacyDir.isDirectory) {
                freed = dirSize(legacyDir)
                runCatching { legacyDir.deleteRecursively() }
            }
            save(context, workspaceRoot, items.filterNot { it.id == record.id })
            return EnvOpResult(true, "已移除内置环境「${record.name}」的安装记录（共享 Linux 基础环境保留；重装可再次安装；释放 ${DevWorkspace.sizeLabel(freed)}）", record)
        }
        runCatching {
            val file = File(root, record.entry)
            freed = dirSize(file)
            if (file.exists()) {
                if (file.isDirectory) file.deleteRecursively() else file.delete()
            }
            var parent = file.parentFile
            while (parent != null && parent.path.length > root.path.length && parent.list()?.isEmpty() == true) {
                parent.delete()
                parent = parent.parentFile
            }
        }
        save(context, workspaceRoot, items.filterNot { it.id == record.id })
        return EnvOpResult(true, "已删除「${record.name}」并移除记录，释放 ${DevWorkspace.sizeLabel(freed)}", record)
    }

    /** 统一环境目录（不含共享 Linux rootfs）总占用。 */
    fun totalBytes(workspaceRoot: File): Long = dirSize(envRoot(workspaceRoot))

    // ---------------- v0.1.74：真实环境 / 工具导出与再次导入安装 ----------------

    /** 导出压缩包文件名（默认目录与自定义 SAF 目录统一命名）。 */
    fun exportZipName(record: EnvRecord): String {
        val safe = record.name.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").ifBlank { "env" }.take(24)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "环境_${safe}_${stamp}.zip"
    }

    private fun safeRel(rel: String): String? {
        val norm = rel.replace('\\', '/').trimStart('/')
        if (norm.isBlank()) return null
        if (norm.split('/').any { it.isBlank() || it == "." || it == ".." }) return null
        return norm
    }

    /**
     * 真实导出环境 / 工具（v0.1.74）：
     * - 内置环境：打包共享 Alpine rootfs 的实际文件（跳过 tmp/proc/sys/dev/run 与 apk 缓存，符号链接记录到清单）+
     *   基础/环境安装标记，可导出到自定义目录（SAF 树 URI）或默认 Mychangwu/导出；
     * - 本地环境 / 工具：打包 环境/ 下的真实文件目录与清单；
     * - 导出包带 `format=muyun-env-archive-v2` 与 `exportMode=rootfs|env`，可被 [importExportedArchive] 再次导入安装。
     */
    fun exportRecord(
        context: Context?,
        workspaceRoot: File,
        record: EnvRecord,
        destTreeUri: Uri? = null,
    ): EnvOpResult {
        val start = System.currentTimeMillis()
        return runCatching {
            if (record.kind == "environment" && builtin(record.envKey) != null && context == null) {
                return@runCatching EnvOpResult(false, "缺少上下文，无法导出内置环境的真实 rootfs")
            }
            val root = envRoot(workspaceRoot)
            val builtinEnv = record.kind == "environment" && builtin(record.envKey) != null
            val exportMode = if (builtinEnv) "rootfs" else "env"
            val zipName = exportZipName(record)
            val symlinks = JSONObject()
            val info = JSONObject().apply {
                put("format", "muyun-env-archive-v2")
                put("exportMode", exportMode)
                put("id", record.id)
                put("name", record.name)
                put("envKey", record.envKey)
                put("kind", record.kind)
                put("kindLabel", record.kindLabel)
                put("version", record.version)
                put("entry", record.entry)
                put("source", record.source)
                put("sizeBytes", record.sizeBytes)
                put("installedAt", record.installedAt)
                put("note", record.note)
                put("sha256", record.sha256)
                put("exportedAt", System.currentTimeMillis())
                put("rootfsVersion", LinuxEnv.rootfsVersion())
            }

            var files = 0
            var rawBytes = 0L
            var skipped = 0
            val countRef = intArrayOf(0)
            fun publishFileProgress(stage: String) {
                val n = countRef[0]
                if (n > 0 && n % 24 == 0) {
                    val cur = _progress.value
                    publishProgress(
                        cur.copy(
                            active = true, envKey = "__export__", title = record.name,
                            stage = "$stage（已打包 $n 个文件）", progress = (0.1f + 0.8f * (1f - kotlin.math.exp(-n / 400.0))).toFloat().coerceIn(0.1f, 0.9f),
                            canCancel = false,
                        ),
                    )
                }
            }
            fun zipFile(zos: ZipOutputStream, entryName: String, file: File) {
                val input = runCatching { file.inputStream().buffered() }.getOrNull()
                if (input == null) { skipped++; return }
                try {
                    zos.putNextEntry(ZipEntry(entryName))
                    input.use { it.copyTo(zos, 64 * 1024) }
                    zos.closeEntry()
                    files++
                    rawBytes += file.length()
                    countRef[0]++
                    publishFileProgress("正在打包真实环境文件")
                } catch (e: Exception) {
                    skipped++
                }
            }
            fun zipRootfs(zos: ZipOutputStream, dir: File, relBase: String) {
                val children = dir.listFiles() ?: return
                for (f in children) {
                    val rel = if (relBase.isEmpty()) f.name else "$relBase/${f.name}"
                    if (relBase.isEmpty() && f.name in setOf("tmp", "proc", "sys", "dev", "run")) continue
                    if (rel == "var/cache/apk" || rel == "root/workspace") continue
                    val path = f.toPath()
                    val isLink = runCatching { Files.isSymbolicLink(path) }.getOrDefault(false)
                    if (isLink) {
                        runCatching { symlinks.put(rel, Files.readSymbolicLink(path).toString()) }
                        continue
                    }
                    if (f.isDirectory) {
                        val entry = "rootfs/$rel/"
                        runCatching { zos.putNextEntry(ZipEntry(entry)); zos.closeEntry() }
                        zipRootfs(zos, f, rel)
                    } else if (f.isFile) {
                        zipFile(zos, "rootfs/$rel", f)
                    }
                }
            }
            fun zipEnvTree(zos: ZipOutputStream, file: File, rel: String) {
                if (file.isDirectory) {
                    val baseRel = rel.trimEnd('/')
                    if (baseRel.isNotBlank()) runCatching { zos.putNextEntry(ZipEntry("env/$baseRel/")); zos.closeEntry() }
                    file.listFiles()?.forEach { child ->
                        zipEnvTree(zos, child, "$baseRel/${child.name}")
                    }
                } else if (file.isFile) {
                    val safe = safeRel(rel) ?: return
                    zipFile(zos, "env/$safe", file)
                }
            }

            fun writeArchive(out: OutputStream) {
                val zos = ZipOutputStream(BufferedOutputStream(out, 128 * 1024))
                if (exportMode == "rootfs") {
                    val rootfs = LinuxEnv.rootfsDir(context!!)
                    if (!rootfs.isDirectory) error("内置 Alpine rootfs 尚未释放，无法导出真实环境；请先安装环境")
                    zipRootfs(zos, rootfs, "")
                    val markerFile = LinuxEnv.envMarker(context, record.envKey)
                    if (markerFile.isFile) {
                        val entry = "meta/env_${sanitize(record.envKey)}.done"
                        zos.putNextEntry(ZipEntry(entry))
                        zos.write(markerFile.readText(Charsets.UTF_8).toByteArray(Charsets.UTF_8))
                        zos.closeEntry()
                    }
                } else {
                    val target = File(root, record.entry)
                    if (!target.exists()) error("未找到环境文件：环境/${record.entry}")
                    zipEnvTree(zos, target, record.entry)
                }
                info.put("symlinks", symlinks)
                info.put("fileCount", files)
                info.put("rawBytes", rawBytes)
                zos.putNextEntry(ZipEntry("环境信息.json"))
                zos.write(info.toString(2).toByteArray(Charsets.UTF_8))
                zos.closeEntry()
                zos.finish()
                zos.flush()
            }

            // 输出目标：自定义目录（SAF）或默认 Mychangwu/导出
            if (destTreeUri != null && context != null) {
                val resolver = context.contentResolver
                val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(destTreeUri) }
                    .getOrElse { return@runCatching EnvOpResult(false, "无法解析所选导出目录") }
                val dirUri = DocumentsContract.buildDocumentUriUsingTree(destTreeUri, treeDocId)
                val dirName = runCatching {
                    resolver.query(dirUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull() ?: "所选目录"
                publishProgress(EnvInstallProgress(active = true, envKey = "__export__", title = record.name, stage = "正在导出真实环境到 $dirName…", progress = 0.05f))
                val outUri = runCatching {
                    DocumentsContract.createDocument(resolver, dirUri, "application/zip", zipName)
                }.getOrNull() ?: return@runCatching EnvOpResult(false, "无法在所选目录创建导出文件（请换一个可写目录）")
                val actualName = runCatching {
                    resolver.query(outUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull() ?: zipName
                val out = resolver.openOutputStream(outUri, "w") ?: return@runCatching EnvOpResult(false, "无法写入所选目录")
                out.use { writeArchive(it) }
                val cost = System.currentTimeMillis() - start
                return@runCatching EnvOpResult(
                    ok = true,
                    message = "已导出真实${if (record.kind == "environment") "环境" else "工具"}「${record.name}」到 $dirName/$actualName（${files} 个文件 / 原始 ${DevWorkspace.sizeLabel(rawBytes)}" +
                        (if (skipped > 0) " / 跳过 $skipped 个不可读文件" else "") + "，耗时 ${cost / 1000.0}s）；可再次导入安装",
                    record = record,
                )
            }

            val outDir = File(workspaceRoot, "导出").apply { mkdirs() }
            val zip = File(outDir, zipName)
            if (zip.exists()) zip.delete()
            publishProgress(EnvInstallProgress(active = true, envKey = "__export__", title = record.name, stage = "正在导出真实环境…", progress = 0.05f))
            java.io.FileOutputStream(zip).use { writeArchive(it) }
            val relPath = DevWorkspace.relPathOf(workspaceRoot, zip)
            val cost = System.currentTimeMillis() - start
            EnvOpResult(
                ok = true,
                message = "已导出真实${if (record.kind == "environment") "环境" else "工具"}「${record.name}」到 Mychangwu/$relPath（${files} 个文件 / 压缩包 ${DevWorkspace.sizeLabel(zip.length())} / 原始 ${DevWorkspace.sizeLabel(rawBytes)}" +
                    (if (skipped > 0) " / 跳过 $skipped 个不可读文件" else "") + "，耗时 ${cost / 1000.0}s）；可再次导入安装",
                record = record,
            )
        }.getOrElse { e ->
            EnvOpResult(false, "导出失败：${e.message ?: "未知错误"}")
        }.also {
            val cur = _progress.value
            if (cur.active) publishProgress(EnvInstallProgress(active = false, envKey = cur.envKey, title = cur.title, stage = cur.stage))
        }
    }

    /** 判断压缩包是否为 v0.1.74 真实环境导出包（含 format=muyun-env-archive-v2 的 环境信息.json）。 */
    fun isMuyunEnvArchive(sourceFile: File): Boolean = runCatching {
        if (!sourceFile.isFile || !sourceFile.name.lowercase().endsWith(".zip")) return false
        ZipInputStream(sourceFile.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "环境信息.json" || entry.name.endsWith("/环境信息.json")) {
                    val text = zis.readBytes().toString(Charsets.UTF_8)
                    return JSONObject(text).optString("format") == "muyun-env-archive-v2"
                }
                entry = zis.nextEntry
            }
        }
        false
    }.getOrDefault(false)

    /**
     * 导入真实环境导出包（v0.1.74）：
     * - exportMode=rootfs（内置环境）：把 rootfs/ 文件与原符号链接恢复到应用私有 Linux rootfs，重写安装标记并校验，
     *   登记为已安装环境，可立即 env_call 使用；
     * - exportMode=env（本地环境 / 工具）：解压 env/ 到 MuyunData/环境 并写回清单，可直接调用或删除。
     */
    fun importExportedArchive(
        context: Context?,
        workspaceRoot: File,
        archiveFile: File,
        displayName: String = archiveFile.name,
    ): EnvOpResult {
        if (!archiveFile.isFile) return EnvOpResult(false, "导入文件不存在：$displayName")
        if (archiveFile.length() <= 0L) return EnvOpResult(false, "导入文件为空：$displayName")
        if (!isMuyunEnvArchive(archiveFile)) {
            return EnvOpResult(false, "「$displayName」不是真实环境导出包（缺少 v2 清单）；旧版仅含信息的导出包无法安装环境")
        }
        if (!installLock.tryLock()) return EnvOpResult(false, "已有环境安装/导入任务进行中，请等待完成或先取消后再试")
        val token = EnvCancelToken()
        activeCancel.set(token)
        fun publish(stage: String, progress: Float) {
            publishProgress(
                EnvInstallProgress(
                    active = true, envKey = "__import__", title = displayName,
                    stage = stage, progress = progress.coerceIn(0f, 1f), canCancel = false,
                ),
            )
        }
        try {
            publish("读取导出包清单…", 0.05f)
            var mf: JSONObject? = null
            ZipInputStream(archiveFile.inputStream().buffered()).use { zis ->
                var e = zis.nextEntry
                while (e != null) {
                    if (e.name == "环境信息.json" || e.name.endsWith("/环境信息.json")) {
                        mf = runCatching { JSONObject(zis.readBytes().toString(Charsets.UTF_8)) }.getOrNull()
                        break
                    }
                    e = zis.nextEntry
                }
            }
            val manifest = mf ?: return EnvOpResult(false, "导出包缺少 环境信息.json，无法导入")
            val mode = manifest.optString("exportMode", "env")
            val envName = manifest.optString("name").ifBlank { displayName.substringBeforeLast('.') }
            val envKey = manifest.optString("envKey")
            if (mode == "rootfs") {
                val ctx = context ?: return EnvOpResult(false, "缺少上下文，无法恢复内置 Linux 环境")
                val destRoot = LinuxEnv.rootfsDir(ctx).apply { mkdirs() }
                var count = 0
                ZipInputStream(archiveFile.inputStream().buffered()).use { zis ->
                    var e = zis.nextEntry
                    while (e != null) {
                        val rawName = e.name.replace('\\', '/')
                        if (rawName.startsWith("rootfs/")) {
                            val rel = safeRel(rawName.removePrefix("rootfs/").trimEnd('/'))
                            if (rel != null) {
                                val out = File(destRoot, rel)
                                val outCanon = runCatching { out.canonicalFile }.getOrNull()
                                val rootCanon = runCatching { destRoot.canonicalFile.path }.getOrNull()
                                if (outCanon != null && rootCanon != null && (outCanon.path == rootCanon || outCanon.path.startsWith(rootCanon + File.separator))) {
                                    if (e.isDirectory || rawName.endsWith("/")) {
                                        outCanon.mkdirs()
                                    } else {
                                        outCanon.parentFile?.mkdirs()
                                        outCanon.outputStream().buffered().use { o ->
                                            val buf = ByteArray(64 * 1024)
                                            while (true) {
                                                val n = zis.read(buf)
                                                if (n <= 0) break
                                                o.write(buf, 0, n)
                                            }
                                        }
                                        runCatching { outCanon.setExecutable(true, false) }
                                        count++
                                        if (count % 40 == 0) {
                                            val frac = (0.1f + 0.7f * (1f - kotlin.math.exp(-count / 300.0))).toFloat().coerceIn(0.1f, 0.8f)
                                            publish("正在恢复真实环境文件（$count 个）…", frac)
                                        }
                                    }
                                }
                            }
                        }
                        zis.closeEntry()
                        e = zis.nextEntry
                    }
                }
                if (count == 0) return EnvOpResult(false, "导出包中没有 rootfs 环境文件，无法安装")
                // 恢复符号链接（绝对/相对目标按 Linux rootfs 视角写回）
                val links = manifest.optJSONObject("symlinks") ?: JSONObject()
                var linked = 0
                links.keys().forEach { rawKey ->
                    val rel = safeRel(rawKey) ?: return@forEach
                    val target = links.optString(rawKey, "")
                    if (target.isBlank()) return@forEach
                    val linkFile = File(destRoot, rel)
                    runCatching {
                        linkFile.parentFile?.mkdirs()
                        Files.deleteIfExists(linkFile.toPath())
                        Files.createSymbolicLink(linkFile.toPath(), Paths.get(target))
                        linked++
                    }
                }
                publish("写入安装标记并校验真实环境…", 0.88f)
                LinuxEnv.markBaseInstalled(ctx)
                if (envKey.isNotBlank()) LinuxEnv.markEnvInstalled(ctx, envKey)
                val verified = envKey.isBlank() || LinuxEnv.isEnvInstalled(ctx, envKey)
                val record = EnvRecord(
                    id = "env-${envKey.ifBlank { "imported" }}",
                    name = builtin(envKey)?.name ?: envName,
                    envKey = envKey.ifBlank { "imported" },
                    kind = "environment",
                    version = manifest.optString("version", "1.0"),
                    entry = "linux:alpine",
                    source = "import:${displayName}",
                    sizeBytes = 0L,
                    installedAt = System.currentTimeMillis(),
                    note = manifest.optString("note").ifBlank { "从导出包导入的真实环境：$displayName" },
                )
                if (envKey.isNotBlank()) upsert(ctx, workspaceRoot, record)
                refreshSizes(ctx, workspaceRoot)
                publish("导入完成", 1f)
                return EnvOpResult(
                    ok = verified,
                    message = if (verified) {
                        "已导入真实内置环境「${record.name}」（$count 个文件 + $linked 个链接），可直接 env_call name=$envKey 使用"
                    } else {
                        "已解压环境文件（$count 个）但校验未完全通过；可点「安装」补齐缺失组件或重试导入"
                    },
                    record = record,
                )
            } else {
                val root = envRoot(workspaceRoot).apply { mkdirs() }
                var count = 0
                var bytes = 0L
                ZipInputStream(archiveFile.inputStream().buffered()).use { zis ->
                    var e = zis.nextEntry
                    while (e != null) {
                        val rawName = e.name.replace('\\', '/')
                        if (rawName.startsWith("env/")) {
                            val rel = safeRel(rawName.removePrefix("env/").trimEnd('/'))
                            if (rel != null) {
                                val out = File(root, rel)
                                val outCanon = runCatching { out.canonicalFile }.getOrNull()
                                val rootCanon = runCatching { root.canonicalFile.path }.getOrNull()
                                if (outCanon != null && rootCanon != null && (outCanon.path == rootCanon || outCanon.path.startsWith(rootCanon + File.separator))) {
                                    if (e.isDirectory || rawName.endsWith("/")) {
                                        outCanon.mkdirs()
                                    } else {
                                        outCanon.parentFile?.mkdirs()
                                        outCanon.outputStream().buffered().use { o ->
                                            val buf = ByteArray(64 * 1024)
                                            while (true) {
                                                val n = zis.read(buf)
                                                if (n <= 0) break
                                                o.write(buf, 0, n); bytes += n
                                            }
                                        }
                                        runCatching { outCanon.setExecutable(true, false) }
                                        count++
                                    }
                                }
                            }
                        }
                        zis.closeEntry()
                        e = zis.nextEntry
                    }
                }
                if (count == 0) return EnvOpResult(false, "导出包中没有环境文件")
                val entry = manifest.optString("entry")
                val entryFile = File(root, entry)
                if (entry.isBlank() || !entryFile.exists()) return EnvOpResult(false, "导入后未找到入口 环境/$entry")
                val kind = manifest.optString("kind", "tool")
                val oldId = manifest.optString("id").ifBlank { nextToolId(workspaceRoot, envKey.ifBlank { "local" }, envName) }
                val record = EnvRecord(
                    id = oldId,
                    name = envName,
                    envKey = envKey.ifBlank { "local" },
                    kind = kind,
                    version = manifest.optString("version", "1.0"),
                    entry = entry,
                    source = "import:${displayName}",
                    sizeBytes = dirSize(entryFile),
                    installedAt = System.currentTimeMillis(),
                    note = manifest.optString("note").ifBlank { "从导出包导入：$displayName" },
                    sha256 = manifest.optString("sha256"),
                )
                upsert(context, workspaceRoot, record)
                refreshSizes(context, workspaceRoot)
                publish("导入完成", 1f)
                return EnvOpResult(true, "已导入「$envName」→ 环境/$entry（$count 个文件 / ${DevWorkspace.sizeLabel(bytes)}），可在环境页直接调用或删除", record)
            }
        } catch (e: Exception) {
            return EnvOpResult(false, "导入失败：${e.message ?: "未知错误"}")
        } finally {
            activeCancel.compareAndSet(token, null)
            val cur = _progress.value
            if (cur.active) publishProgress(EnvInstallProgress(active = false, envKey = cur.envKey, title = cur.title, stage = cur.stage))
            installLock.unlock()
        }
    }
}

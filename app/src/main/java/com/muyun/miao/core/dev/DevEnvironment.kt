package com.muyun.miao.core.dev

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 内置开发环境 + AI 统一工具目录（v0.1.21，自有实现）：
 * - 所有 AI 下载/登记的环境与工具统一存放在 Mychangwu/环境/ 下，按环境分目录；
 * - 每次安装/下载/登记/调用/删除都会同步写入 环境/manifest.json 与 环境/工具清单.md；
 * - AI 调用前先 env_list 查记录，已安装直接 env_call 复用，避免重复下载；
 * - 空间管理与「内置环境」页可查看占用并自定义逐项删除。
 */
data class BuiltinEnv(
    val key: String,
    val name: String,
    val subtitle: String,
    val desc: String,
    /** 该环境包含的工具清单（说明 / 自检脚本会逐项探测）。 */
    val tools: List<String>,
    val mainScript: String,
    val scriptBody: String,
    val readme: String,
)

data class EnvRecord(
    val id: String,
    val name: String,
    val envKey: String,
    /** environment = 内置环境本体；tool = 登记 / 下载的工具。 */
    val kind: String,
    val version: String = "1.0",
    /** 相对 环境/ 目录的入口文件（脚本 / 工具 / 文档）。 */
    val entry: String,
    /** built-in / download:<url> / workspace:<相对路径> / custom。 */
    val source: String,
    val sizeBytes: Long = 0L,
    val installedAt: Long = System.currentTimeMillis(),
    val lastUsedAt: Long = 0L,
    val note: String = "",
    val sha256: String = "",
) {
    val kindLabel: String get() = if (kind == "environment") "内置环境" else "工具"
}

data class EnvOpResult(
    val ok: Boolean,
    val message: String,
    val record: EnvRecord? = null,
)

object DevEnvironment {
    const val ENV_DIR_NAME = "环境"
    const val MANIFEST_NAME = "manifest.json"
    const val INDEX_NAME = "工具清单.md"

    private const val MAX_DOWNLOAD_BYTES = 150L * 1024 * 1024
    private const val CALL_TIMEOUT_SECONDS = 30L

    private const val ANDROID_SCRIPT = """#!/system/bin/sh
# 沐云杪AI 内置环境 · Android 应用开发（JDK 17 + Android SDK 36 + build-tools）
echo "[Android 应用开发环境] 工具链自检"
echo "工作区: ${'$'}WORKSPACE"
echo "环境目录: ${'$'}ENV_ROOT/android"
echo "建议组成: JDK 17（javac/kotlinc）、Android SDK platform 36、build-tools、platform-tools、Gradle"
ok=0
for t in java javac kotlinc gradle adb aapt2 d8 apksigner zipalign; do
  if command -v "${'$'}t" >/dev/null 2>&1; then
    echo "  [OK] ${'$'}t -> ${'$'}(command -v "${'$'}t")"
    ok=${'$'}((ok+1))
  else
    echo "  [缺少] ${'$'}t（安装 JDK/Android SDK，或用 env_install 把工具下载登记到统一目录）"
  fi
done
echo "检测完成：可用 ${'$'}ok 项 / 9 项"
if [ -n "${'$'}1" ]; then echo "附加参数: ${'$'}*"; fi
"""

    private const val QUICK_SCRIPT = """#!/system/bin/sh
# 沐云杪AI 内置环境 · 快速开发工具（Node.js / Python / Git / curl + 项目脚手架）
echo "[快速开发工具环境] 工具链自检"
echo "工作区: ${'$'}WORKSPACE"
echo "建议组成: node/npm、python3/pip、git、curl、unzip；配合 Mychangwu 沙盒直接写文件/预览"
ok=0
for t in node npm python3 pip3 git curl unzip; do
  if command -v "${'$'}t" >/dev/null 2>&1; then
    echo "  [OK] ${'$'}t -> ${'$'}(command -v "${'$'}t")"
    ok=${'$'}((ok+1))
  else
    echo "  [缺少] ${'$'}t（可用 env_install 下载登记，或直接用 Mychangwu 沙盒内置能力）"
  fi
done
echo "检测完成：可用 ${'$'}ok 项 / 7 项"
if [ -n "${'$'}1" ]; then echo "附加参数: ${'$'}*"; fi
"""

    private const val REVERSE_SCRIPT = """#!/system/bin/sh
# 沐云杪AI 内置环境 · 逆向开发（APK 分析：apktool / jadx / baksmali / smali / dex2jar）
echo "[逆向开发环境] 工具链自检"
echo "工作区: ${'$'}WORKSPACE"
echo "建议组成: apktool、jadx、baksmali/smali、dex2jar、unzip、aapt2"
ok=0
for t in apktool jadx baksmali smali d2j-dex2jar unzip aapt2; do
  if command -v "${'$'}t" >/dev/null 2>&1; then
    echo "  [OK] ${'$'}t -> ${'$'}(command -v "${'$'}t")"
    ok=${'$'}((ok+1))
  else
    echo "  [缺少] ${'$'}t（可用 env_install 下载并登记到 环境/reverse/）"
  fi
done
echo "检测完成：可用 ${'$'}ok 项 / 7 项"
if [ -n "${'$'}1" ] && [ -f "${'$'}1" ]; then
  echo "分析目标: ${'$'}1"
  if command -v unzip >/dev/null 2>&1; then
    echo "--- APK 内容（前 40 条）---"
    unzip -l "${'$'}1" | head -n 40
  fi
fi
"""

    private const val COMPILE_SCRIPT = """#!/system/bin/sh
# 沐云杪AI 内置环境 · 编译 APK 与其他内容（aapt2 / javac / d8 / zipalign / apksigner）
echo "[编译 APK 与内容环境] 工具链自检"
echo "工作区: ${'$'}WORKSPACE"
echo "标准流程: aapt2 compile/link -> javac -> d8 -> zipalign -> apksigner sign"
ok=0
for t in aapt2 javac d8 zipalign apksigner bundletool gradle; do
  if command -v "${'$'}t" >/dev/null 2>&1; then
    echo "  [OK] ${'$'}t -> ${'$'}(command -v "${'$'}t")"
    ok=${'$'}((ok+1))
  else
    echo "  [缺少] ${'$'}t（可用 env_install 下载并登记到 环境/compile/）"
  fi
done
echo "检测完成：可用 ${'$'}ok 项 / 7 项"
if [ -n "${'$'}1" ]; then echo "附加参数: ${'$'}*"; fi
"""

    /** 四套内置环境：Android 应用开发、快速开发工具、逆向开发、编译 APK 与其他内容。 */
    val builtinEnvs: List<BuiltinEnv> = listOf(
        BuiltinEnv(
            key = "android",
            name = "Android 应用开发环境",
            subtitle = "JDK 17 · Android SDK 36 · build-tools · Gradle",
            desc = "用于开发 Android 应用：目录内置环境说明与工具链自检脚本，检测 java/javac/kotlinc/gradle/adb/aapt2/d8/apksigner/zipalign，缺失工具可让 AI 用 env_install 下载登记到统一目录。",
            tools = listOf("JDK 17（java/javac）", "Kotlin（kotlinc）", "Android SDK platform 36", "build-tools", "platform-tools（adb）", "Gradle", "aapt2 / d8 / apksigner / zipalign"),
            mainScript = "check_android.sh",
            scriptBody = ANDROID_SCRIPT,
            readme = "Android 应用开发环境：统一目录 环境/android/。运行 env_call name=android 可自检本机工具链；缺失工具用 env_install 下载登记后即可复用，无需重复下载。",
        ),
        BuiltinEnv(
            key = "quick",
            name = "快速开发工具环境",
            subtitle = "Node.js · Python 3 · Git · curl · 脚手架",
            desc = "用于快速开发网页/脚本/小工具：检测 node/npm/python3/git/curl/unzip，并能与 Mychangwu 沙盒的 write_file / run 预览配合，直接生成可运行项目。",
            tools = listOf("Node.js / npm", "Python 3 / pip3", "Git", "curl", "unzip", "沙盒 HTML/JS 预览"),
            mainScript = "check_quick.sh",
            scriptBody = QUICK_SCRIPT,
            readme = "快速开发工具环境：统一目录 环境/quick/。运行 env_call name=quick 自检；配合沙盒 write_file 写入 应用/ 目录即可直接预览。",
        ),
        BuiltinEnv(
            key = "reverse",
            name = "逆向开发环境",
            subtitle = "apktool · jadx · baksmali / smali · dex2jar",
            desc = "用于 APK 分析与逆向：检测 apktool/jadx/baksmali/smali/dex2jar/unzip/aapt2；env_call name=reverse command=<apk 路径> 时会列出 APK 内容，便于进一步反编译与检查。",
            tools = listOf("apktool", "jadx", "baksmali / smali", "dex2jar", "unzip", "aapt2 dump"),
            mainScript = "check_reverse.sh",
            scriptBody = REVERSE_SCRIPT,
            readme = "逆向开发环境：统一目录 环境/reverse/。运行 env_call name=reverse command=应用/xxx.apk 可自检并列包内容；反编译工具用 env_install 下载登记到本目录。",
        ),
        BuiltinEnv(
            key = "compile",
            name = "编译 APK 与其他内容环境",
            subtitle = "aapt2 · javac · d8 · zipalign · apksigner",
            desc = "用于把源码/资源编译为 APK 或其他产物：提供标准编译链自检（aapt2 compile/link → javac → d8 → zipalign → apksigner）与 Gradle/bundletool 探测。",
            tools = listOf("aapt2", "javac", "d8", "zipalign", "apksigner", "bundletool", "Gradle"),
            mainScript = "check_compile.sh",
            scriptBody = COMPILE_SCRIPT,
            readme = "编译 APK 与其他内容环境：统一目录 环境/compile/。运行 env_call name=compile 自检编译链；所有下载的编译工具都登记在同一清单，可被 AI 直接调用。",
        ),
    )

    fun builtin(key: String): BuiltinEnv? = builtinEnvs.firstOrNull { it.key == key }

    fun envRoot(workspaceRoot: File): File = File(workspaceRoot, ENV_DIR_NAME)

    fun manifestFile(workspaceRoot: File): File = File(envRoot(workspaceRoot), MANIFEST_NAME)

    fun indexFile(workspaceRoot: File): File = File(envRoot(workspaceRoot), INDEX_NAME)

    private fun sanitize(raw: String): String =
        raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f\\s]+"), "_")
            .trim('.', '_')
            .ifBlank { "item" }
            .take(60)

    private fun dirSize(dir: File): Long = runCatching {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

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

    fun list(workspaceRoot: File): List<EnvRecord> = runCatching {
        val file = manifestFile(workspaceRoot)
        if (!file.isFile) return emptyList()
        val root = JSONObject(file.readText(Charsets.UTF_8))
        val arr = root.optJSONArray("items") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id")
            if (id.isBlank()) return@mapNotNull null
            EnvRecord(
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
    }.getOrDefault(emptyList()).sortedByDescending { it.installedAt }

    /** 重新计算目录占用后写入 manifest.json 与 工具清单.md；返回 items。 */
    fun refreshSizes(workspaceRoot: File): List<EnvRecord> {
        val root = envRoot(workspaceRoot)
        val updated = list(workspaceRoot).map { rec ->
            val entryFile = File(root, rec.entry)
            val bytes = if (rec.kind == "environment") dirSize(File(root, rec.envKey)) else maxOf(dirSize(entryFile), 0L)
            rec.copy(sizeBytes = bytes)
        }
        save(workspaceRoot, updated)
        return updated
    }

    private fun save(workspaceRoot: File, items: List<EnvRecord>) {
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
                .put("root", "Mychangwu/$ENV_DIR_NAME")
                .put("updatedAt", System.currentTimeMillis())
                .put("items", arr)
            val tmp = File(root, "$MANIFEST_NAME.tmp")
            tmp.writeText(json.toString(2), Charsets.UTF_8)
            val target = File(root, MANIFEST_NAME)
            if (!tmp.renameTo(target)) {
                target.writeText(json.toString(2), Charsets.UTF_8)
                tmp.delete()
            }
            indexFile(workspaceRoot).writeText(buildIndexMarkdown(workspaceRoot, items), Charsets.UTF_8)
        }
    }

    private fun buildIndexMarkdown(workspaceRoot: File, items: List<EnvRecord>): String = buildString {
        appendLine("# 内置环境与工具清单（AI 统一目录）")
        appendLine()
        appendLine("- 统一目录：`${envRoot(workspaceRoot).absolutePath}`（即 `Mychangwu/$ENV_DIR_NAME`）")
        appendLine("- 记录文件：`$MANIFEST_NAME`（JSON，机器读取）与 `$INDEX_NAME`（本文件，人工查看）")
        appendLine("- 更新时间：${nowLabel()}")
        appendLine("- AI 约定：先用 `env_list` 查记录；已安装直接用 `env_call` 调用，无需重复下载；未安装用 `env_install`。")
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
        appendLine("## 内置环境")
        builtinEnvs.forEach { e ->
            val rec = items.firstOrNull { it.kind == "environment" && it.envKey == e.key }
            appendLine("- **${e.name}**（`${e.key}`）· ${e.subtitle} · ${if (rec != null) "已安装" else "未安装"}：${e.desc}")
        }
    }

    private fun upsert(workspaceRoot: File, record: EnvRecord) {
        val items = list(workspaceRoot).filterNot { it.id == record.id } + record
        save(workspaceRoot, items)
    }

    // ---------------- 安装 / 下载 / 登记 ----------------

    /** 安装（本地初始化）一个内置环境：写脚本与说明到 环境/<key>/ 并登记清单，无需联网。 */
    fun installBuiltin(workspaceRoot: File, key: String): EnvOpResult {
        val env = builtin(key) ?: return EnvOpResult(false, "未知内置环境：$key（可用：${builtinEnvs.joinToString("/") { it.key }}）")
        val root = envRoot(workspaceRoot)
        val dir = File(root, env.key)
        val binDir = File(dir, "bin").apply { mkdirs() }
        val script = File(binDir, env.mainScript)
        val readme = File(dir, "README.md")
        runCatching {
            script.writeText(env.scriptBody, Charsets.UTF_8)
            script.setExecutable(true, false)
            readme.writeText(buildString {
                appendLine("# ${env.name}")
                appendLine()
                appendLine(env.desc)
                appendLine()
                appendLine("## 工具组成")
                env.tools.forEach { appendLine("- $it") }
                appendLine()
                appendLine("## 调用方式")
                appendLine("- AI：`env_call` 参数 `name=${env.key}`，可选 `command` 作为脚本参数；")
                appendLine("- 自检脚本：`环境/${env.key}/bin/${env.mainScript}`（`sh` 执行）；")
                appendLine("- 新增工具：`env_install` 传 `env=${env.key}`、`name`、`url` 或 `path`，下载/文件会存入本目录并登记清单，后续直接 `env_call` 复用。")
            }, Charsets.UTF_8)
        }.onFailure { return EnvOpResult(false, "写入内置环境失败：${it.message ?: "未知错误"}") }

        val existing = list(workspaceRoot).firstOrNull { it.kind == "environment" && it.envKey == env.key }
        val record = EnvRecord(
            id = existing?.id ?: "env-${env.key}",
            name = env.name,
            envKey = env.key,
            kind = "environment",
            version = existing?.version ?: "1.0",
            entry = "${env.key}/bin/${env.mainScript}",
            source = "built-in",
            sizeBytes = dirSize(dir),
            installedAt = existing?.installedAt ?: System.currentTimeMillis(),
            lastUsedAt = existing?.lastUsedAt ?: 0L,
            note = env.tools.joinToString("、"),
        )
        upsert(workspaceRoot, record)
        return EnvOpResult(
            ok = true,
            message = if (existing != null) {
                "${env.name} 已就绪（复用本地脚本，无需重复下载）；入口：环境/${record.entry}"
            } else {
                "已安装内置环境「${env.name}」到 环境/${env.key}/ 并记录到 $MANIFEST_NAME；入口：环境/${record.entry}"
            },
            record = record,
        )
    }

    /** 下载工具到统一目录并登记；已存在同来源/同名记录时跳过下载直接复用。 */
    fun installFromUrl(
        workspaceRoot: File,
        name: String,
        url: String,
        envKey: String = "custom",
        note: String = "",
    ): EnvOpResult {
        val cleanName = name.trim().ifBlank { url.substringAfterLast('/').substringBefore('?') }
        if (cleanName.isBlank()) return EnvOpResult(false, "env_install 需要 name（工具名）")
        if (url.isBlank()) return EnvOpResult(false, "env_install 需要 url（下载地址）或 path（已有文件）")
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return EnvOpResult(false, "仅支持 http/https 下载地址：$url")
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
        dest.parentFile?.mkdirs()
        val tmp = File(dest.parentFile, "${dest.name}.part")
        var conn: HttpURLConnection? = null
        try {
            var current = url
            var redirects = 0
            var finalConn: HttpURLConnection
            while (true) {
                val c = (URL(current).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "MuyunMiaoAI/0.1.21")
                }
                val code = c.responseCode
                if (code in 300..399 && redirects < 5) {
                    val loc = c.getHeaderField("Location")
                    c.disconnect()
                    if (loc.isNullOrBlank()) return EnvOpResult(false, "下载失败：重定向缺少 Location")
                    current = URL(URL(current), loc).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    c.disconnect()
                    return EnvOpResult(false, "下载失败：HTTP $code（$url）")
                }
                finalConn = c
                break
            }
            conn = finalConn
            val total = finalConn.contentLengthLong
            if (total > MAX_DOWNLOAD_BYTES) {
                finalConn.disconnect()
                return EnvOpResult(false, "下载中止：文件过大（${DevWorkspace.sizeLabel(total)}，上限 ${DevWorkspace.sizeLabel(MAX_DOWNLOAD_BYTES)}）")
            }
            var written = 0L
            finalConn.inputStream.use { input ->
                tmp.outputStream().buffered().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        written += n
                        if (written > MAX_DOWNLOAD_BYTES) {
                            return EnvOpResult(false, "下载中止：超过大小上限 ${DevWorkspace.sizeLabel(MAX_DOWNLOAD_BYTES)}")
                        }
                        output.write(buf, 0, n)
                    }
                }
            }
            if (tmp.length() <= 0L) {
                tmp.delete()
                return EnvOpResult(false, "下载失败：内容为空")
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            runCatching { dest.setExecutable(true, false) }
            val digest = sha256(dest)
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
            upsert(workspaceRoot, record)
            return EnvOpResult(
                ok = true,
                message = "已下载「$cleanName」到 环境/${record.entry}（${DevWorkspace.sizeLabel(record.sizeBytes)}，sha256 ${digest.take(12)}…）并写入清单；后续 env_call name=$cleanName 直接调用，无需重复下载",
                record = record,
            )
        } catch (e: Exception) {
            tmp.delete()
            return EnvOpResult(false, "下载失败：${e.message ?: "网络错误"}")
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    /** 把工作区内已有文件/目录复制进统一目录并登记为工具（避免重复下载）。 */
    fun registerLocal(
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
        upsert(workspaceRoot, record)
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

    // ---------------- 调用 ----------------

    data class CallResult(
        val ok: Boolean,
        val message: String,
        val record: EnvRecord? = null,
    )

    /** 直接调用已记录的环境 / 工具脚本（不重新下载）；command 作为脚本参数传入。 */
    fun call(workspaceRoot: File, nameOrId: String, command: String = ""): CallResult {
        val items = list(workspaceRoot)
        val q = nameOrId.trim().lowercase()
        if (q.isBlank()) {
            val avail = items.joinToString("、") { it.name }
            return CallResult(false, "env_call 需要 name（工具/环境名）。已安装：${avail.ifBlank { "无，请先 env_install" }}")
        }
        val record = items.firstOrNull { it.id.equals(q, ignoreCase = true) || it.envKey.equals(q, ignoreCase = true) }
            ?: items.firstOrNull { it.name.equals(q, ignoreCase = true) }
            ?: items.firstOrNull { it.name.lowercase().contains(q) || it.id.lowercase().contains(q) }
            ?: return CallResult(
                false,
                "未找到「$nameOrId」的记录。已安装：${items.joinToString("、") { it.name }.ifBlank { "无" }}。请先 env_install 安装/登记。",
            )
        val root = envRoot(workspaceRoot)
        val entryFile = File(root, record.entry)
        if (!entryFile.exists()) {
            return CallResult(false, "记录存在但入口文件缺失：环境/${record.entry}。可 env_remove 后重新 env_install。", record)
        }
        // 更新最近调用时间
        val touched = record.copy(lastUsedAt = System.currentTimeMillis())
        upsert(workspaceRoot, touched)

        val ext = entryFile.name.substringAfterLast('.', "").lowercase()
        val isScript = ext in setOf("sh", "bash", "ash") || runCatching {
            entryFile.isFile && entryFile.bufferedReader().use { it.readLine()?.startsWith("#!") == true }
        }.getOrDefault(false)
        if (!isScript) {
            if (ext in setOf("md", "txt", "json", "csv", "log", "js", "py", "kt", "java")) {
                val text = runCatching { entryFile.readText(Charsets.UTF_8).take(6000) }.getOrDefault("")
                return CallResult(true, "「${touched.name}」不是可执行脚本，返回文件内容（环境/${touched.entry}）：\n${text.ifBlank { "（空文件）" }}", touched)
            }
            return CallResult(
                false,
                "「${touched.name}」已登记为文件入口（环境/${touched.entry}），无脚本入口；若是二进制工具请在 Root/终端环境通过完整路径调用，或 env_install 时提供 .sh 包装脚本。",
                touched,
            )
        }
        val outFile = runCatching { File.createTempFile("env_call_", ".out", root) }.getOrNull()
            ?: return CallResult(false, "无法创建临时输出文件")
        return try {
            val args = mutableListOf("sh", entryFile.absolutePath)
            if (command.isNotBlank()) {
                // 简单按空白拆分参数；带引号的内容整体作为一个参数
                args += splitArgs(command)
            }
            val pb = ProcessBuilder(args)
            pb.directory(root)
            pb.redirectErrorStream(true)
            pb.redirectOutput(outFile)
            pb.environment()["ENV_ROOT"] = root.absolutePath
            pb.environment()["WORKSPACE"] = workspaceRoot.absolutePath
            pb.environment()["MIAO_ENV_NAME"] = touched.name
            val process = pb.start()
            val finished = process.waitFor(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                val partial = runCatching { outFile.readText(Charsets.UTF_8).take(4000) }.getOrDefault("")
                CallResult(false, "调用「${touched.name}」超时（${CALL_TIMEOUT_SECONDS}s）已终止\n$partial", touched)
            } else {
                val output = runCatching { outFile.readText(Charsets.UTF_8).take(12000) }.getOrDefault("")
                val code = process.exitValue()
                CallResult(
                    ok = code == 0,
                    message = (if (output.isBlank()) "（无输出）" else output.trimEnd()) + if (code != 0) "\n（退出码 $code）" else "",
                    record = touched,
                )
            }
        } catch (e: Exception) {
            CallResult(false, "调用「${touched.name}」失败：${e.message ?: "未知错误"}", touched)
        } finally {
            runCatching { outFile.delete() }
        }
    }

    private fun splitArgs(raw: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var quote: Char? = null
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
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
            i++
        }
        if (sb.isNotEmpty()) out += sb.toString()
        return out
    }

    // ---------------- 删除 ----------------

    /** 删除一个已安装环境或工具（同时清理文件与记录），返回释放的空间说明。 */
    fun remove(workspaceRoot: File, idOrName: String): EnvOpResult {
        val q = idOrName.trim().lowercase()
        val items = list(workspaceRoot)
        val record = items.firstOrNull { it.id.equals(q, true) || it.name.equals(q, true) }
            ?: items.firstOrNull { it.name.lowercase().contains(q) || it.id.lowercase().contains(q) }
            ?: return EnvOpResult(false, "未找到要删除的环境/工具：$idOrName")
        val root = envRoot(workspaceRoot)
        var freed = 0L
        runCatching {
            if (record.kind == "environment") {
                val dir = File(root, record.envKey)
                freed = dirSize(dir)
                if (dir.exists()) dir.deleteRecursively()
            } else {
                val file = File(root, record.entry)
                freed = dirSize(file)
                if (file.exists()) {
                    if (file.isDirectory) file.deleteRecursively() else file.delete()
                }
                // 清理可能变空的子目录（不删统一根目录）
                var parent = file.parentFile
                while (parent != null && parent.path.length > root.path.length && parent.list()?.isEmpty() == true) {
                    parent.delete()
                    parent = parent.parentFile
                }
            }
        }
        save(workspaceRoot, items.filterNot { it.id == record.id })
        return EnvOpResult(true, "已删除「${record.name}」并移除记录，释放 ${DevWorkspace.sizeLabel(freed)}", record)
    }

    /** 统一环境目录总占用。 */
    fun totalBytes(workspaceRoot: File): Long = dirSize(envRoot(workspaceRoot))
}

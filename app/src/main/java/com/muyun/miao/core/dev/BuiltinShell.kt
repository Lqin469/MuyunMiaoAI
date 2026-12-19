package com.muyun.miao.core.dev

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 内置即时终端 / 沙箱（v0.1.59，参考 Aiqyll 内置终端思路、纯 Kotlin 自写）：
 * - 下载安装 App 后立即可用，无需下载 rootfs、无需等待 Alpine 容器加载；
 * - 在 Mychangwu 工作区内提供常用 shell 命令（ls/cd/cat/echo>/>>/mkdir/touch/rm/cp/mv/grep/find/head/tail/wc/tree/df/date/js 等），
 *   支持引号、管道 `|`、输出重定向 `>` / `>>`；
 * - 需要完整 Linux 命令（apk add / node / python3 / gradle）时仍可切到 Alpine 容器（若已就绪）。
 */
object BuiltinShell {
    data class Result(val ok: Boolean, val output: String, val cwd: String)

    private const val MAX_OUT = 20_000

    fun run(root: File, cwdVirtual: String, input: String): Result {
        val raw = input.trim()
        if (raw.isEmpty()) return Result(true, "", normalizeVirtual(cwdVirtual))
        val state = State(root, normalizeVirtual(cwdVirtual))
        val stages = splitTopLevel(raw, '|').map { it.trim() }.filter { it.isNotEmpty() }
        if (stages.isEmpty()) return Result(true, "", state.cwdVirtual)
        // 最后一个阶段的输出重定向
        var redirect: Pair<String, Boolean>? = null
        val last = stages.last()
        val redir = findRedirect(last)
        val effectiveStages = stages.toMutableList()
        if (redir != null) {
            redirect = redir.target to redir.append
            effectiveStages[effectiveStages.lastIndex] = redir.command
        }
        var pipeInput: String? = null
        var lastOk = true
        for ((idx, stage) in effectiveStages.withIndex()) {
            val res = runStage(state, stage, pipeInput)
            lastOk = res.first
            val out = res.second
            if (idx == effectiveStages.lastIndex) {
                val target = redirect
                if (target != null) {
                    val file = state.resolve(target.first, allowRoot = true)
                    if (file == null) return Result(false, "路径不合法（不能超出工作区或删除根目录）：${target.first}", state.cwdVirtual)
                    runCatching {
                        file.parentFile?.mkdirs()
                        if (target.second) file.appendText(out + if (out.endsWith("\n") || out.isEmpty()) "" else "\n", Charsets.UTF_8)
                        else file.writeText(out + if (out.endsWith("\n") || out.isEmpty()) "" else "\n", Charsets.UTF_8)
                    }.onFailure { return Result(false, "写入失败：${it.message ?: "权限不足"}", state.cwdVirtual) }
                    return Result(true, "", state.cwdVirtual)
                }
                return Result(lastOk, clip(out), state.cwdVirtual)
            }
            pipeInput = out
        }
        return Result(lastOk, "", state.cwdVirtual)
    }

    private class State(val root: File, var cwdVirtual: String) {
        fun cwdDir(): File = if (cwdVirtual.isEmpty()) root else File(root, cwdVirtual)

        fun resolve(raw: String, allowRoot: Boolean = false): File? {
            val p = raw.trim().replace('\\', '/')
            if (p.isEmpty()) return null
            if (p == "/" || p == "~") return if (allowRoot) root else null
            val normalized = when {
                p.startsWith("/root/workspace") -> p.removePrefix("/root/workspace").trimStart('/')
                p.startsWith("/Mychangwu") -> p.removePrefix("/Mychangwu").trimStart('/')
                p.startsWith("/sdcard/Mychangwu") -> p.removePrefix("/sdcard/Mychangwu").trimStart('/')
                p.startsWith("/") -> p.trimStart('/')
                else -> {
                    val base = cwdVirtual
                    if (base.isEmpty()) p else "$base/$p"
                }
            }
            val segs = ArrayList<String>()
            for (seg in normalized.split('/')) {
                when (seg) {
                    "", "." -> Unit
                    ".." -> if (segs.isNotEmpty()) segs.removeAt(segs.lastIndex) else return null
                    else -> segs += seg
                }
            }
            if (segs.isEmpty()) return if (allowRoot) root else null
            val f = File(root, segs.joinToString("/"))
            val rootPath = runCatching { root.canonicalPath }.getOrNull() ?: return null
            val path = runCatching { f.canonicalPath }.getOrNull() ?: return null
            if (path != rootPath && !path.startsWith(rootPath.trimEnd(File.separatorChar) + File.separator)) return null
            return f
        }

        fun virtualOf(f: File): String {
            val rel = runCatching { f.relativeTo(root).path.replace('\\', '/') }.getOrDefault("")
            return rel.trim('/')
        }

        /**
         * v0.1.61：路径通配符展开（星号与问号），例如 rm *.log、列出 src 目录下的 .kt 文件、cat app/?ain.js。
         * 在模式所在目录内按文件名匹配，返回工作区绝对虚拟路径；无匹配时保留原样（与 shell 行为一致）。
         */
        fun expandGlob(raw: String): List<String> {
            if (!raw.contains('*') && !raw.contains('?')) return listOf(raw)
            val normalized = raw.replace('\\', '/')
            val slash = normalized.lastIndexOf('/')
            val dirPart = if (slash < 0) "." else normalized.substring(0, slash).ifEmpty { "/" }
            val namePart = normalized.substring(slash + 1)
            val dir = resolve(dirPart, allowRoot = true)?.takeIf { it.isDirectory } ?: return listOf(raw)
            val regex = runCatching { globToRegex(namePart) }.getOrNull() ?: return listOf(raw)
            val hits = dir.listFiles()?.filter { regex.matches(it.name) }
                ?.sortedBy { it.name.lowercase() }
                ?.map { "/" + virtualOf(it) }
                .orEmpty()
            return if (hits.isEmpty()) listOf(raw) else hits
        }
    }

    /** 接受路径通配符的命令；grep 的第一个参数是关键词，不在其中。 */
    private val GLOB_COMMANDS = setOf("ls", "dir", "cat", "type", "cp", "mv", "rm", "del", "head", "tail", "wc", "tree", "find")

    private fun normalizeVirtual(raw: String): String {
        val segs = ArrayList<String>()
        raw.replace('\\', '/').split('/').forEach { seg ->
            when (seg) {
                "", "." -> Unit
                ".." -> if (segs.isNotEmpty()) segs.removeAt(segs.lastIndex)
                else -> segs += seg
            }
        }
        return segs.joinToString("/")
    }

    /** 按顶层分隔符切分（忽略引号内与转义字符）。 */
    private fun splitTopLevel(s: String, sep: Char): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var quote: Char? = null
        var esc = false
        for (c in s) {
            if (esc) { cur.append(c); esc = false; continue }
            if (c == '\\' && quote != '\'') { cur.append(c); esc = true; continue }
            if (quote != null) {
                cur.append(c)
                if (c == quote) quote = null
                continue
            }
            when (c) {
                '\'', '"' -> { quote = c; cur.append(c) }
                sep -> { out += cur.toString(); cur.setLength(0) }
                else -> cur.append(c)
            }
        }
        out += cur.toString()
        return out
    }

    private fun tokenize(s: String): List<String> {
        val tokens = ArrayList<String>()
        val cur = StringBuilder()
        var quote: Char? = null
        var esc = false
        var has = false
        for (c in s) {
            if (esc) {
                cur.append(
                    when (c) {
                        'n' -> '\n'; 't' -> '\t'; 'r' -> '\r'; else -> c
                    },
                )
                esc = false
                has = true
                continue
            }
            if (c == '\\' && quote != '\'') { esc = true; continue }
            if (quote != null) {
                if (c == quote) quote = null else cur.append(c)
                has = true
                continue
            }
            when {
                c == '\'' || c == '"' -> { quote = c; has = true }
                c.isWhitespace() -> {
                    if (has) { tokens += cur.toString(); cur.setLength(0); has = false }
                }
                else -> { cur.append(c); has = true }
            }
        }
        if (has) tokens += cur.toString()
        return tokens
    }

    private data class Redirect(val command: String, val target: String, val append: Boolean)

    private fun findRedirect(stage: String): Redirect? {
        var quote: Char? = null
        var esc = false
        var i = 0
        while (i < stage.length) {
            val c = stage[i]
            if (esc) { esc = false; i++; continue }
            if (c == '\\' && quote != '\'') { esc = true; i++; continue }
            if (quote != null) { if (c == quote) quote = null; i++; continue }
            if (c == '\'' || c == '"') { quote = c; i++; continue }
            if (c == '>') {
                val append = i + 1 < stage.length && stage[i + 1] == '>'
                val before = stage.substring(0, i).trim()
                val rest = stage.substring(i + if (append) 2 else 1).trim()
                val target = tokenize(rest).firstOrNull() ?: return null
                return Redirect(before, target, append)
            }
            i++
        }
        return null
    }

    private fun clip(out: String): String {
        val t = out.trimEnd()
        return if (t.length <= MAX_OUT) t else t.take(MAX_OUT) + "\n…（输出过长已截断）"
    }

    private fun humanSize(bytes: Long): String = when {
        bytes >= 1024L * 1024 * 1024 -> "%.2f GB".format(bytes / 1024.0 / 1024 / 1024)
        bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024)
        bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }

    private fun runStage(state: State, stage: String, input: String?): Pair<Boolean, String> {
        val tokens = tokenize(stage)
        if (tokens.isEmpty()) return true to ""
        val cmd = tokens[0]
        // v0.1.61：对接受路径的命令展开 * 与 ? 通配符（引号内不含通配符的参数原样保留）
        val args = tokens.drop(1).let { rawArgs ->
            if (cmd in GLOB_COMMANDS) rawArgs.flatMap { if (it.startsWith("-")) listOf(it) else state.expandGlob(it) } else rawArgs
        }
        val out = StringBuilder()
        fun line(s: String = "") { out.append(s).append('\n') }
        val stdin = input ?: ""
        return when (cmd) {
            "help", "--help", "-h" -> {
                line("沐云杪AI 内置终端（免下载 · 免加载 · 工作区沙箱）")
                line("目录：ls [-l] [目录] · cd [目录] · pwd · tree [目录] · find [目录] [-name 模式]")
                line("文件：cat 文件 · head/tail [-n N] 文件 · wc 文件 · touch 文件 · mkdir [-p] 目录 · rm [-rf] 路径 · cp 源 目标 · mv 源 目标")
                line("文本：echo 文本 [> 文件 | >> 文件] · grep [-i] 关键词 [文件/目录] · wc · 支持管道 | 与重定向 > >>")
                line("运行：js <代码或 .js 文件>（内置 Rhino JS 引擎）· uname · whoami · id · date · df · env · ps · which 命令")
                line("提示：完整 Linux 命令（apk add / node / python3 / gradle）在 Linux 容器就绪后可切换「Linux 容器」使用；输入 clear 清屏")
                line("通配符：ls/cp/mv/rm/cat/head/tail/wc/tree/find 的路径支持 * 与 ?，例如 rm *.log、ls src/*.kt")
                true to out.toString()
            }
            "pwd" -> true to "/" + state.cwdVirtual
            "cd" -> {
                val target = args.firstOrNull() ?: "/"
                val dir = state.resolve(target, allowRoot = true)
                if (dir == null || !dir.isDirectory) false to "cd: 目录不存在或路径超出工作区：$target"
                else { state.cwdVirtual = state.virtualOf(dir); true to "" }
            }
            "ls", "dir" -> {
                val long = args.any { it == "-l" || it == "-la" || it == "-al" }
                val target = args.firstOrNull { !it.startsWith("-") }
                val dir = if (target == null) state.cwdDir() else state.resolve(target, allowRoot = true)
                if (dir == null) false to "ls: 路径不合法"
                else if (dir.isFile) true to (if (long) "${humanSize(dir.length()).padStart(9)} ${dir.name}" else dir.name)
                else if (!dir.exists()) false to "ls: 不存在：$target"
                else {
                    val children = dir.listFiles()?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() }).orEmpty()
                    if (children.isEmpty()) true to ""
                    else if (long) true to children.joinToString("\n") { f ->
                        val type = if (f.isDirectory) "d" else "-"
                        "$type ${humanSize(if (f.isDirectory) 0 else f.length()).padStart(9)} ${SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(f.lastModified()))} ${f.name}${if (f.isDirectory) "/" else ""}"
                    }
                    else true to children.joinToString("  ") { it.name + if (it.isDirectory) "/" else "" }
                }
            }
            "cat", "type" -> {
                val target = args.firstOrNull()
                if (target == null) false to (if (stdin.isNotEmpty()) stdin else "cat: 需要文件路径")
                else {
                    val f = state.resolve(target)
                    when {
                        f == null || !f.exists() -> false to "cat: 文件不存在：$target"
                        f.isDirectory -> false to "cat: $target 是目录"
                        f.length() > 1_000_000L -> false to "cat: 文件过大（${humanSize(f.length())}），请用 head/tail"
                        else -> true to runCatching { f.readText() }.getOrElse { "cat: 读取失败 ${it.message}" }
                    }
                }
            }
            "echo" -> {
                val text = args.joinToString(" ")
                val textWithInput = if (input != null && input.isNotEmpty() && text.isEmpty()) input.trimEnd() else text
                true to textWithInput
            }
            "printf" -> true to args.joinToString("").replace("\\n", "\n")
            "mkdir" -> {
                val dirs = args.filter { !it.startsWith("-") }
                if (dirs.isEmpty()) false to "mkdir: 需要目录名"
                else {
                    val bad = dirs.firstOrNull { state.resolve(it) == null || (!state.resolve(it)!!.exists() && !state.resolve(it)!!.mkdirs()) }
                    if (bad != null) false to "mkdir: 无法创建：$bad" else true to ""
                }
            }
            "touch" -> {
                if (args.isEmpty()) false to "touch: 需要文件名"
                else {
                    val bad = args.firstOrNull { f ->
                        val file = state.resolve(f) ?: return@firstOrNull true
                        runCatching { file.parentFile?.mkdirs(); if (!file.exists()) file.createNewFile(); file.setLastModified(System.currentTimeMillis()) }.isFailure
                    }
                    if (bad != null) false to "touch: 无法创建：$bad" else true to ""
                }
            }
            "rm", "del" -> {
                val force = args.any { it.contains('r') || it.contains('f') }
                val targets = args.filter { !it.startsWith("-") }
                if (targets.isEmpty()) false to "rm: 需要文件或目录路径"
                else {
                    val errs = ArrayList<String>()
                    for (t in targets) {
                        val f = state.resolve(t)
                        if (f == null || (f == state.root)) { errs += "rm: 拒绝删除根目录或非法路径：$t"; continue }
                        if (!f.exists()) { if (!force) errs += "rm: 不存在：$t"; continue }
                        val ok = if (f.isDirectory) { if (!force) { errs += "rm: $t 是目录，需要 -r"; false } else runCatching { f.deleteRecursively() }.getOrDefault(false) }
                        else runCatching { f.delete() }.getOrDefault(false)
                        if (!ok) errs += "rm: 删除失败：$t"
                    }
                    errs.isEmpty() to errs.joinToString("\n")
                }
            }
            "cp" -> {
                if (args.size < 2) false to "cp: 需要 源 目标"
                else {
                    val src = state.resolve(args[0])
                    var dst = state.resolve(args[1])
                    if (src == null || !src.exists()) false to "cp: 源不存在：${args[0]}"
                    else if (dst == null) false to "cp: 目标不合法：${args[1]}"
                    else {
                        if (dst.isDirectory) dst = File(dst, src.name)
                        runCatching {
                            dst.parentFile?.mkdirs()
                            if (src.isDirectory) src.copyRecursively(dst, overwrite = true) else src.copyTo(dst, overwrite = true)
                        }.fold({ true to "已复制到 /${state.virtualOf(dst)}" }, { false to "cp: 失败 ${it.message}" })
                    }
                }
            }
            "mv" -> {
                if (args.size < 2) false to "mv: 需要 源 目标"
                else {
                    val src = state.resolve(args[0])
                    val dst0 = state.resolve(args[1])
                    if (src == null || !src.exists()) false to "mv: 源不存在：${args[0]}"
                    else if (dst0 == null || (src == state.root)) false to "mv: 目标不合法"
                    else {
                        val dst = if (dst0.isDirectory) File(dst0, src.name) else dst0
                        runCatching { dst.parentFile?.mkdirs(); if (!src.renameTo(dst)) { src.copyRecursively(dst, overwrite = true); src.deleteRecursively() } }
                            .fold({ true to "已移动到 /${state.virtualOf(dst)}" }, { false to "mv: 失败 ${it.message}" })
                    }
                }
            }
            "head", "tail" -> {
                var n = 10
                val rest = ArrayList<String>()
                var i = 0
                while (i < args.size) {
                    val a = args[i]
                    if (a == "-n" && i + 1 < args.size) { n = args[i + 1].toIntOrNull() ?: 10; i += 2; continue }
                    if (a.startsWith("-") && a.drop(1).toIntOrNull() != null) { n = a.drop(1).toInt(); i++; continue }
                    rest += a; i++
                }
                n = n.coerceIn(1, 2000)
                val text = if (rest.isEmpty()) stdin else state.resolve(rest[0])?.takeIf { it.isFile }?.let { runCatching { it.readText() }.getOrNull() }
                if (text == null) false to "$cmd: 文件不存在"
                else {
                    val lines = text.split('\n')
                    val picked = if (cmd == "head") lines.take(n) else lines.takeLast(n)
                    true to picked.joinToString("\n").trimEnd('\n')
                }
            }
            "wc" -> {
                val text = if (args.isEmpty()) stdin else state.resolve(args[0])?.takeIf { it.isFile }?.let { runCatching { it.readText() }.getOrNull() }
                if (text == null) false to "wc: 文件不存在"
                else {
                    val lines = if (text.isEmpty()) 0 else text.count { it == '\n' } + if (text.endsWith("\n")) 0 else 1
                    val words = text.split(Regex("\\s+")).count { it.isNotBlank() }
                    true to "%6d %6d %6d %s".format(lines, words, text.length, args.firstOrNull().orEmpty()).trim()
                }
            }
            "grep" -> {
                val flags = args.filter { it.startsWith("-") }
                val rest = args.filterNot { it.startsWith("-") }
                if (rest.isEmpty()) false to "grep: 需要关键词"
                else {
                    val ignoreCase = flags.any { it.contains('i') }
                    val pattern = rest[0]
                    val targets = rest.drop(1)
                    val hits = ArrayList<String>()
                    fun scan(f: File, base: String) {
                        if (hits.size >= 200) return
                        runCatching { f.readLines() }.getOrNull()?.forEachIndexed { idx, ln ->
                            val ok = if (ignoreCase) ln.contains(pattern, ignoreCase = true) else ln.contains(pattern)
                            if (ok && hits.size < 200) hits += "$base:${idx + 1}: ${ln.trim().take(200)}"
                        }
                    }
                    val roots = if (targets.isEmpty()) listOf(state.cwdDir()) else targets.mapNotNull { state.resolve(it) }
                    for (f in roots) {
                        if (f.isFile) scan(f, "/" + state.virtualOf(f))
                        else if (f.isDirectory) {
                            f.walkTopDown().maxDepth(6).filter { it.isFile && it.length() <= 800_000L && !it.name.startsWith(".") }
                                .forEach { scan(it, "/" + state.virtualOf(it)) }
                        }
                    }
                    true to (hits.joinToString("\n").ifBlank { "（未匹配到「$pattern」）" })
                }
            }
            "find" -> {
                val nameIdx = args.indexOf("-name")
                val pattern = if (nameIdx >= 0 && nameIdx + 1 < args.size) args[nameIdx + 1] else null
                val pathArg = args.getOrNull(0)?.takeIf { !it.startsWith("-") && it != pattern }
                val base = if (pathArg != null) state.resolve(pathArg, allowRoot = true) else state.cwdDir()
                if (base == null || !base.exists()) false to "find: 路径不存在：$pathArg"
                else {
                    val regex = pattern?.let { globToRegex(it) }
                    val outLines = ArrayList<String>()
                    base.walkTopDown().maxDepth(8).forEach { f ->
                        if (outLines.size >= 300) return@forEach
                        if (regex == null || regex.matches(f.name)) outLines += "/" + state.virtualOf(f)
                    }
                    true to outLines.joinToString("\n")
                }
            }
            "tree" -> {
                val base = args.firstOrNull { !it.startsWith("-") }?.let { state.resolve(it, allowRoot = true) } ?: state.cwdDir()
                if (base == null || !base.isDirectory) false to "tree: 目录不存在"
                else {
                    val sb = StringBuilder()
                    sb.append("/").append(state.virtualOf(base)).append('\n')
                    var count = 0
                    fun walk(dir: File, prefix: String, depth: Int) {
                        if (depth > 3 || count > 200) return
                        val children = dir.listFiles()?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() }) ?: return
                        children.forEachIndexed { idx, f ->
                            if (count++ > 200) return
                            val last = idx == children.lastIndex
                            sb.append(prefix).append(if (last) "└── " else "├── ").append(f.name).append(if (f.isDirectory) "/" else "").append('\n')
                            if (f.isDirectory) walk(f, prefix + if (last) "    " else "│   ", depth + 1)
                        }
                    }
                    walk(base, "", 0)
                    true to sb.toString().trimEnd()
                }
            }
            "uname" -> true to "Linux muyun-sandbox 6.1.0-muyun #1 SMP aarch64 Android 内置于沐云杪AI（无需 root，无需加载）"
            "whoami" -> true to "muyun"
            "id" -> true to "uid=0(muyun) gid=0(muyun) groups=0(muyun)（应用沙箱身份，不是系统 Root）"
            "hostname" -> true to "muyun-sandbox"
            "date" -> true to SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.CHINA).format(Date())
            "df", "free" -> {
                val total = state.root.totalSpace
                val free = state.root.usableSpace
                val used = (total - free).coerceAtLeast(0)
                true to "Filesystem     Size     Used     Avail  Use%  Mounted on\nworkspace      ${humanSize(total).padStart(8)} ${humanSize(used).padStart(8)} ${humanSize(free).padStart(8)}  ${if (total > 0) used * 100 / total else 0}%  /Mychangwu"
            }
            "ps" -> true to "  PID NAME\n    1 muyun-sandbox\n    2 builtin-terminal（内置即时终端）\n    3 js-runtime（Rhino 离线引擎，按需）"
            "env", "printenv" -> true to "HOME=/tmp\nPWD=/${state.cwdVirtual}\nSHELL=muyun-builtin-sh\nUSER=muyun\nWORKSPACE=${state.root.absolutePath}\nMODE=builtin-sandbox"
            "which", "command" -> {
                val c = args.lastOrNull() ?: ""
                val builtins = setOf("help", "pwd", "cd", "ls", "dir", "cat", "echo", "printf", "mkdir", "touch", "rm", "cp", "mv", "head", "tail", "wc", "grep", "find", "tree", "uname", "whoami", "id", "date", "df", "ps", "env", "which", "js")
                if (c in builtins) true to "/bin/$c（内置）" else false to "which: 内置沙箱未提供 $c"
            }
            "js" -> {
                val rest = stage.trim().removePrefix("js").trim()
                val code = if (rest.isNotBlank()) {
                    val first = tokenize(rest).firstOrNull().orEmpty()
                    val asFile = state.resolve(first)?.takeIf { it.isFile }
                    if (asFile != null) runCatching { asFile.readText() }.getOrDefault("") else rest
                } else stdin
                if (code.isBlank()) false to "js: 需要 JS 代码或 .js 文件，例如 js console.log(1+1)"
                else {
                    val r = JsRuntime.run(code)
                    r.ok to r.output.ifBlank { "（无输出）" }
                }
            }
            else -> {
                val hint = when (cmd) {
                    "apk", "apt", "apt-get", "apk-tools" -> "（内置沙箱不支持 $cmd；Linux 容器就绪后切换「Linux 容器」执行，或先使用内置离线环境）"
                    "node", "npm", "python3", "python", "java", "javac", "kotlinc", "gradle", "git", "curl", "wget" ->
                        "（$cmd 需要 Alpine 环境；当前为内置即时沙箱，可使用 js 运行 JavaScript，或在 Linux 环境就绪后切换）"
                    else -> "内置沙箱：未找到命令「$cmd」，输入 help 查看可用命令"
                }
                false to hint.trimEnd()
            }
        }
    }

    private fun globToRegex(glob: String): Regex {
        val sb = StringBuilder()
        for (c in glob) {
            when (c) {
                '*' -> sb.append(".*")
                '?' -> sb.append('.')
                else -> sb.append(Regex.escape(c.toString()))
            }
        }
        return Regex(sb.toString())
    }
}

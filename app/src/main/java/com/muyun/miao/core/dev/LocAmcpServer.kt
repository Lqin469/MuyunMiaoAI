// SPDX-License-Identifier: MIT
// Source: LOCAmcp 社区开源版 2.0.61 (MIT, Copyright (c) 2026 小鳄鱼)
//   内置二进制 app/src/main/jniLibs/{arm64-v8a,x86_64}/liblocamcp.so（原始 build/locamcp-*）
// Modified by MuyunMiaoAI 2026-12-18: 沐云杪本软件适配启动器——仅本机 127.0.0.1 监听、
//   随机 Bearer Token、工作目录迁入统一数据位置 MuyunData/软件/LOCAmcp、日志与状态流。
package com.muyun.miao.core.dev

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom

data class LocAmcpServerState(
    val running: Boolean = false,
    val starting: Boolean = false,
    val port: Int = LocAmcpServer.PORT,
    val pid: Long = 0L,
    val statusText: String = "未启动",
    val logs: List<String> = emptyList(),
    val binaryPath: String = "",
    val workDir: String = "",
    val lastError: String = "",
)

/**
 * 内置 LOCAmcp 服务管理（逆向分析 / 系统控制 / 网络与部署 工具提供者）：
 * - 可执行文件随 APK 以 liblocamcp.so 放入 nativeLibraryDir（支持 arm64-v8a / x86_64）；
 * - 启动参数：serve --host 127.0.0.1 --port 15399 --token <随机> --workdir <MuyunData/软件/LOCAmcp>；
 * - 通过应用内 MCP 客户端（McpService）以 Streamable HTTP 连接并注入对话工具。
 */
object LocAmcpServer {
    const val PORT = 15399
    private const val BIN_NAME = "liblocamcp.so"
    private const val MAX_LOGS = 120

    @Volatile
    var token: String = randomToken()
        private set

    private var process: Process? = null
    private val logLines = ArrayDeque<String>()

    private val _state = MutableStateFlow(LocAmcpServerState())
    val state: StateFlow<LocAmcpServerState> = _state

    fun adoptToken(raw: String) {
        val clean = raw.trim()
        if (clean.isNotBlank()) token = clean
    }

    private fun randomToken(): String {
        val bytes = ByteArray(12)
        SecureRandom().nextBytes(bytes)
        return "muyun-" + bytes.joinToString("") { "%02x".format(it) }
    }

    fun baseUrl(): String = "http://127.0.0.1:$PORT/mcp"

    fun headerLine(): String = "Authorization: Bearer $token"

    fun workDir(context: Context): File =
        File(DataWorkspace.resolveRoot(context.applicationContext).first, "${DataWorkspace.SOFTWARE_DIR}/逆向工具")
            .apply { runCatching { mkdirs() } }

    /** 当前设备 ABI 是否内置了可执行文件（nativeLibraryDir 中提取出的 liblocamcp.so）。 */
    fun resolveBinary(context: Context): File? = runCatching {
        val dir = context.applicationContext.applicationInfo.nativeLibraryDir ?: return null
        val f = File(dir, BIN_NAME)
        if (f.isFile && f.length() > 1_000_000L) f else null
    }.getOrNull()

    private fun processPid(p: Process): Long =
        runCatching { (p.javaClass.getMethod("pid").invoke(p) as? Long) ?: 0L }.getOrDefault(0L)

    private fun portOpen(): Boolean = runCatching {
        Socket().use { s ->
            s.connect(InetSocketAddress("127.0.0.1", PORT), 180)
            true
        }
    }.getOrDefault(false)

    private fun appendLog(line: String) {
        synchronized(logLines) {
            logLines.addLast(line)
            while (logLines.size > MAX_LOGS) logLines.removeFirst()
            val snapshot = logLines.toList()
            _state.value = _state.value.copy(logs = snapshot)
        }
    }

    /** 启动本机 LOCAmcp 服务（幂等：已运行且端口可达时直接返回成功）。 */
    @Synchronized
    fun start(context: Context): Result<Unit> {
        val app = context.applicationContext
        val bin = resolveBinary(app)
            ?: return Result.failure(IllegalStateException("当前设备 ABI 未内置 LOCAmcp（仅支持 arm64-v8a / x86_64）"))
        process?.takeIf { it.isAlive }?.let {
            if (portOpen()) {
                _state.value = _state.value.copy(
                    running = true,
                    starting = false,
                    pid = processPid(it),
                    statusText = "运行中 · 127.0.0.1:$PORT",
                    binaryPath = bin.absolutePath,
                    workDir = workDir(app).absolutePath,
                    lastError = "",
                )
                return Result.success(Unit)
            }
            runCatching { it.destroy() }
        }
        val dir = workDir(app)
        process = null
        _state.value = LocAmcpServerState(
            starting = true,
            statusText = "启动中…",
            binaryPath = bin.absolutePath,
            workDir = dir.absolutePath,
            logs = synchronized(logLines) { logLines.toList() },
        )
        return try {
            if (!bin.canExecute()) bin.setExecutable(true, false)
            val pb = ProcessBuilder(
                bin.absolutePath,
                "serve",
                "--host", "127.0.0.1",
                "--port", PORT.toString(),
                "--token", token,
                "--workdir", dir.absolutePath,
            )
            pb.directory(dir)
            pb.redirectErrorStream(true)
            pb.environment().apply {
                put("HOME", dir.absolutePath)
                put("TMPDIR", app.cacheDir.absolutePath)
                put("MYMCP_PORT", PORT.toString())
                put("MYMCP_TOKEN", token)
                put("MYMCP_WORK_DIR", dir.absolutePath)
            }
            val p = pb.start()
            process = p
            appendLog("正在启动内置工具引擎 pid=${processPid(p)} port=$PORT")
            Thread({
                runCatching {
                    p.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach { line -> runCatching { appendLog(line) } }
                    }
                }
            }, "locamcp-log").apply { isDaemon = true; start() }
            Thread({
                val code = runCatching { p.waitFor() }.getOrDefault(-1)
                synchronized(this) {
                    if (process === p) {
                        process = null
                        _state.value = _state.value.copy(
                            running = false,
                            starting = false,
                            pid = 0L,
                            statusText = if (code == 0) "已停止" else "已退出（$code）",
                            logs = synchronized(logLines) { logLines.toList() },
                        )
                    }
                }
            }, "locamcp-wait").apply { isDaemon = true; start() }

            val deadline = SystemClock.uptimeMillis() + 8000
            var up = false
            while (SystemClock.uptimeMillis() < deadline) {
                if (portOpen()) { up = true; break }
                if (!p.isAlive) break
                Thread.sleep(120)
            }
            if (up) {
                appendLog("内置工具引擎已就绪 · 127.0.0.1:$PORT")
                _state.value = _state.value.copy(
                    running = true,
                    starting = false,
                    pid = processPid(p),
                    statusText = "运行中 · 127.0.0.1:$PORT",
                    lastError = "",
                    logs = synchronized(logLines) { logLines.toList() },
                )
                Result.success(Unit)
            } else {
                val err = "服务未能监听 $PORT（进程${if (p.isAlive) "仍在运行，请查看日志" else "已退出"}）"
                appendLog(err)
                if (p.isAlive) runCatching { p.destroy() }
                if (process === p) process = null
                _state.value = _state.value.copy(
                    running = false,
                    starting = false,
                    pid = 0L,
                    statusText = "启动失败",
                    lastError = err,
                    logs = synchronized(logLines) { logLines.toList() },
                )
                Result.failure(IllegalStateException(err))
            }
        } catch (e: Exception) {
            appendLog("启动异常：${e.message ?: "未知错误"}")
            _state.value = _state.value.copy(
                running = false,
                starting = false,
                pid = 0L,
                statusText = "启动失败",
                lastError = e.message ?: "未知错误",
                logs = synchronized(logLines) { logLines.toList() },
            )
            Result.failure(e)
        }
    }

    @Synchronized
    fun stop() {
        val p = process
        process = null
        runCatching { p?.destroy() }
        if (p != null) {
            Thread({
                runCatching { if (!p.waitFor(1200, java.util.concurrent.TimeUnit.MILLISECONDS)) p.destroyForcibly() }
            }, "locamcp-stop").apply { isDaemon = true; start() }
        }
        appendLog("停止内置工具引擎")
        _state.value = _state.value.copy(running = false, starting = false, pid = 0L, statusText = "已停止")
    }
}

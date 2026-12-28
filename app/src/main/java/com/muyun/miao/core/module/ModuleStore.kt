package com.muyun.miao.core.module

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.PosixFilePermissions
import java.util.UUID

/**
 * 契约 #4：模块持久化与受管目录安全操作。
 * 对应设计文档 §4.4 / §8.1 / §9.3 / §15.2 #4。
 *
 * 宿主集成点（Android，参考实现仅用 JDK + Coroutines）：
 * - 生产实现把 load()/save() 替换为 DataStore Preferences 单 JSON 键
 *   `stringPreferencesKey("modules_v1")`（MiaoStore.kt:40-41）+ `edit` 事务，
 *   `sdcard_mount_mode` 为独立字符串键；withLock 的 Mutex 保留，序列化仍用 StoredModulesCodec。
 * - installedRoot() 对应 context.filesDir/modules，与 rootfs（LinuxEnv.kt:54-56）和
 *   MuyunData/环境（LinuxEnv.kt:420-425）物理隔离。
 */

interface ModuleStore {
    suspend fun load(): StoredModules
    suspend fun save(state: StoredModules)
    suspend fun <T> withLock(action: suspend (StoredModules) -> Pair<StoredModules, T>): T
    fun installedRoot(): File
    fun stagingRoot(opId: String): File
    fun trashRoot(pkg: String): File
}

/** 文件型实现：原子写 + 互斥锁；可直接用于 JVM 单测，亦作为 DataStore 适配参考。 */
class FileModuleStore(
    private val modulesDir: File,
) : ModuleStore {
    private val lock = Mutex()
    private val stateFile: File get() = File(modulesDir, "registry.json")

    init {
        modulesDir.mkdirs()
    }

    override suspend fun load(): StoredModules = lock.withLock { loadUnlocked() }

    private fun loadUnlocked(): StoredModules {
        if (!stateFile.isFile) return StoredModules()
        val raw = runCatching { stateFile.readText(Charsets.UTF_8) }.getOrNull() ?: return StoredModules()
        return StoredModulesCodec.decode(raw)
    }

    override suspend fun save(state: StoredModules) = lock.withLock { saveUnlocked(state) }

    private fun saveUnlocked(state: StoredModules) {
        val text = StoredModulesCodec.encode(state)
        val tmp = File(modulesDir, ".registry.${UUID.randomUUID()}.tmp")
        try {
            tmp.writeText(text, Charsets.UTF_8)
            if (!tmp.renameTo(stateFile)) {
                stateFile.writeText(text, Charsets.UTF_8)
                tmp.delete()
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    override suspend fun <T> withLock(action: suspend (StoredModules) -> Pair<StoredModules, T>): T =
        lock.withLock {
            val current = loadUnlocked()
            val (next, result) = action(current)
            if (next != current) saveUnlocked(next)
            result
        }

    override fun installedRoot(): File = modulesDir

    override fun stagingRoot(opId: String): File = File(File(modulesDir, ".staging"), opId)

    override fun trashRoot(pkg: String): File = File(File(modulesDir, ".trash"), pkg)
}

/** 受管目录安全文件操作：禁止跟随符号链接、禁止越出受管根。 */
object SafeFileOps {
    const val ERR_OUTSIDE_MANAGED = "MODULE_OUTSIDE_MANAGED_PATH"
    const val ERR_SYMLINK = "MODULE_SYMLINK_DETECTED"
    const val ERR_DELETE_FAILED = "MODULE_DELETE_FAILED"

    fun isInside(child: File, parent: File): Boolean {
        val p = parent.canonicalPath
        val c = child.canonicalPath
        return c == p || c.startsWith(p + File.separator)
    }

    /** 校验路径不含符号链接且规范路径落在 managedRoot 之内。 */
    fun assertManaged(child: File, managedRoot: File) {
        if (!isInside(child, managedRoot)) {
            throw SafeFileException(ERR_OUTSIDE_MANAGED, "路径越出受管根: ${child.path}")
        }
        var cursor: File? = child
        while (cursor != null && isInside(cursor, managedRoot)) {
            if (Files.isSymbolicLink(cursor.toPath())) {
                throw SafeFileException(ERR_SYMLINK, "受管路径包含符号链接: ${cursor.path}")
            }
            cursor = cursor.takeIf { it.canonicalPath != managedRoot.canonicalPath }?.parentFile
        }
    }

    /** 以 NOFOLLOW_LINKS 语义递归删除受管目录；绝不触碰 rootfs / MuyunData/环境 / 工作区。 */
    fun deleteManagedDirectory(target: File, managedRoot: File) {
        assertManaged(target, managedRoot)
        if (!target.exists()) return
        val failures = mutableListOf<String>()
        Files.walkFileTree(
            target.toPath(),
            emptySet(),
            Int.MAX_VALUE,
            object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (attrs.isSymbolicLink) {
                        failures.add("symlink:${dir}")
                        return FileVisitResult.SKIP_SUBTREE
                    }
                    // 安装后目录为只读 0555；删除前恢复写权限（仅限受管目录内）
                    runCatching { Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwx------")) }
                    return FileVisitResult.CONTINUE
                }

                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (attrs.isSymbolicLink) {
                        failures.add("symlink:$file")
                    } else {
                        runCatching { Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------")) }
                        runCatching { Files.delete(file) }.onFailure { failures.add("$file:${it.message}") }
                    }
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: java.io.IOException): FileVisitResult {
                    failures.add("$file:${exc.message}")
                    return FileVisitResult.CONTINUE
                }

                override fun postVisitDirectory(dir: Path, exc: java.io.IOException?): FileVisitResult {
                    if (exc != null) failures.add("$dir:${exc.message}")
                    else runCatching { Files.delete(dir) }.onFailure { failures.add("$dir:${it.message}") }
                    return FileVisitResult.CONTINUE
                }
            },
        )
        // 二次确认：目标已不存在或为空；若存在残留则显式失败，绝不吞异常。
        if (target.exists() && (target.list()?.isNotEmpty() == true || failures.isNotEmpty())) {
            throw SafeFileException(ERR_DELETE_FAILED, failures.joinToString("; ").ifBlank { target.path })
        }
    }

    /** 安装后文件 chmod 0444 / 目录 0555（Android 侧受 POSIX 权限支持时生效）。 */
    fun makeReadOnlyTree(dir: File): Boolean {
        var allOk = true
        Files.walkFileTree(
            dir.toPath(),
            object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    allOk = runCatching {
                        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("r--r--r--"))
                    }.isSuccess && allOk
                    return FileVisitResult.CONTINUE
                }

                override fun postVisitDirectory(d: Path, exc: java.io.IOException?): FileVisitResult {
                    allOk = runCatching {
                        Files.setPosixFilePermissions(d, PosixFilePermissions.fromString("r-xr-xr-x"))
                    }.isSuccess && allOk
                    return FileVisitResult.CONTINUE
                }
            },
        )
        return allOk
    }

    /** 严格不跟随符号链接的移动（同目录树内 rename，跨设备退回复制 + 校验 + 删除）。 */
    fun moveManaged(source: File, target: File, managedRoot: File) {
        assertManaged(source, managedRoot)
        assertManaged(target, managedRoot)
        target.parentFile?.mkdirs()
        if (target.exists()) throw SafeFileException(ERR_DELETE_FAILED, "目标已存在: ${target.path}")
        if (!source.renameTo(target)) {
            Files.move(
                source.toPath(),
                target.toPath(),
                java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                LinkOption.NOFOLLOW_LINKS,
            )
        }
    }
}

class SafeFileException(val code: String, message: String) : Exception("$code: $message")

/** 为 DataStore 适配提供的键名常量（对齐设计 §9.3）。 */
object ModuleStoreKeys {
    const val MODULES_V1 = "modules_v1"
    const val SDCARD_MOUNT_MODE = "sdcard_mount_mode"
    const val REGISTRY_JSON = "registry.json"
}

package com.muyun.miao.core.ai

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 同批并行调度的规范路径互斥表（设计 §4.1 / §11.4 / §15.2 #13）。
 * 按规范绝对路径映射 Mutex；无法确定规范路径时按独占键处理。
 */

object PathLockTable {
    private val registry = HashMap<String, Mutex>()

    fun normalize(path: String, projectRoot: String? = "/root/workspace"): String? {
        val raw = path.trim().replace('\\', '/')
        if (raw.isEmpty()) return null
        if (raw.startsWith("/")) return canonicalize(raw)
        val base = projectRoot ?: return null
        return canonicalize("$base/$raw")
    }

    /** 纯词法规范化：消解 . 与 ..，不访问文件系统，确保单测确定性。 */
    fun canonicalize(path: String): String {
        val absolute = path.startsWith("/")
        val out = ArrayDeque<String>()
        for (part in path.split('/')) {
            when (part) {
                "", "." -> continue
                ".." -> {
                    if (out.isNotEmpty() && out.last() != "..") out.removeLast()
                    else if (!absolute) out.addLast("..")
                }
                else -> out.addLast(part)
            }
        }
        return (if (absolute) "/" else "") + out.joinToString("/")
    }

    suspend fun <T> withPaths(paths: Collection<String>, block: suspend () -> T): T {
        val keys = if (paths.isEmpty()) listOf(EXCLUSIVE_KEY)
        else paths.mapNotNull { normalize(it) }.distinct().ifEmpty { listOf(EXCLUSIVE_KEY) }.sorted()
        val mutexes = synchronized(registry) {
            keys.map { registry.getOrPut(it) { Mutex() } }
        }
        // 固定字典序加锁，消除循环等待死锁
        return acquireInOrder(mutexes, 0, block)
    }

    private suspend fun <T> acquireInOrder(
        mutexes: List<Mutex>,
        index: Int,
        block: suspend () -> T,
    ): T {
        if (index >= mutexes.size) return block()
        return mutexes[index].withLock { acquireInOrder(mutexes, index + 1, block) }
    }

    const val EXCLUSIVE_KEY = "__UNRESOLVED_OR_EXCLUSIVE__"
}

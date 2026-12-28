package com.muyun.miao.core.ai

import com.muyun.miao.core.module.ToolInvocation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import java.util.concurrent.atomic.AtomicInteger

/**
 * 同批 tool_calls 有界并行调度 + 同路径 Mutex（设计 §4.1 / §11.4 / §12.1 A4 / §15.2 #13）。
 * 结果数组严格按原 tool_calls 索引与 toolCallId 回填，绝不乱序。
 */

data class BatchItem(
    val call: ToolInvocation,
    val parallelSafe: Boolean,
    val pathArgs: List<String>,
)

data class BatchResult(
    val index: Int,
    val callId: String,
    val ok: Boolean,
    val output: String,
    val errorCode: String = "",
)

class ToolBatchScheduler(
    private val maxParallel: Int = 4,
) {
    companion object {
        const val MAX_PARALLEL_TOOLS = 4
    }

    /** 计算并行度上界与实际可并行分组（供单测客观断言）。 */
    fun plan(items: List<BatchItem>): BatchPlan {
        val paths = items.map { item ->
            item.pathArgs.mapNotNull { key ->
                PathLockTable.normalize(item.call.args.optString(key, ""))
            }.toSet()
        }
        val conflicting = mutableSetOf<Int>()
        for (i in items.indices) {
            if (!items[i].parallelSafe) {
                conflicting.add(i)
                continue
            }
            for (j in items.indices) {
                if (i == j) continue
                if (paths[i].intersect(paths[j]).isNotEmpty()) {
                    conflicting.add(i)
                    conflicting.add(minOf(i, j))
                }
            }
        }
        val concurrency = minOf(
            maxParallel,
            items.size - conflicting.size + 1,
        ).coerceAtLeast(1)
        return BatchPlan(concurrency, conflicting.toList().sorted(), items.size)
    }

    data class BatchPlan(val maxConcurrency: Int, val serializedIndices: List<Int>, val total: Int)

    /** 执行同批调用；任一调用抛异常仅影响该项，绝不吞异常或合并到相邻结果。 */
    suspend fun executeBatch(
        items: List<BatchItem>,
        scope: CoroutineScope,
        runOne: suspend (ToolInvocation) -> BatchResult,
        onCancelAll: suspend () -> Unit = {},
    ): List<BatchResult> = coroutineScope {
        val semaphore = Semaphore(maxParallel.coerceAtLeast(1))
        val results = arrayOfNulls<BatchResult>(items.size)
        val active = AtomicInteger(0)
        val supervisor = SupervisorJob()

        items.forEachIndexed { index, item ->
            launch(Dispatchers.Default + supervisor) {
                semaphore.acquire()
                try {
                    val paths = if (!item.parallelSafe) {
                        listOf(PathLockTable.EXCLUSIVE_KEY)
                    } else {
                        item.pathArgs.mapNotNull { key ->
                            PathLockTable.normalize(item.call.args.optString(key, ""))
                        }
                    }
                    val result = PathLockTable.withPaths(paths) {
                        active.incrementAndGet()
                        try {
                            runOne(item.call)
                        } finally {
                            active.decrementAndGet()
                        }
                    }
                    results[index] = result.copy(index = index, callId = item.call.callId)
                } catch (e: Exception) {
                    results[index] = BatchResult(
                        index = index,
                        callId = item.call.callId,
                        ok = false,
                        output = "工具调度异常，已安全降级：${e.message ?: "未知错误"}",
                        errorCode = "BATCH_SCHEDULER_ERROR",
                    )
                } finally {
                    semaphore.release()
                }
            }
        }
        supervisor.complete()
        supervisor.join()
        // 任一被拒绝/取消时，由上层触发整批取消并补齐全部 tool 响应（§4.1）
        if (results.any { it != null && it.errorCode == "USER_REJECTED" }) {
            onCancelAll()
        }
        results.mapIndexed { idx, r ->
            r ?: BatchResult(idx, items[idx].call.callId, false, "工具未返回结果（已取消）", "BATCH_CANCELLED")
        }
    }
}

package com.muyun.miao.core.module

/**
 * 契约 #14a：模块健康探测、连续失败计数与证据版本绑定。
 * 对应设计文档 §4.4 / §4.6 / §7.5 / §8.3 / §13.1 #6 / §15.2 #14。
 *
 * 宿主集成点：
 * - probeRunner 由 ModuleToolExecutor 注入 LinuxEnv.run(PRoot) 执行 manifest.healthProbe.command；
 * - onDegraded 回调触发 ModuleToolRegistry.unregisterAll(pkg) 并在 UI 展示「重试探测/停用/卸载」；
 * - 证据三元组 (verifiedAppVersionCode, versionCode, manifestSha256) 任一变化即要求重新探测。
 */

object HealthCodes {
    const val PROBE_FAILED = "MODULE_HEALTH_PROBE_FAILED"
    const val EVIDENCE_STALE = "MODULE_EVIDENCE_STALE"
    const val DEGRADED_THRESHOLD_REACHED = "MODULE_DEGRADED_THRESHOLD_REACHED"
}

interface ModuleHealthChecker {
    suspend fun probe(pkg: String, manifest: ModuleManifest): Result<Unit>
    fun recordOutcome(pkg: String, ok: Boolean)
    suspend fun recordOutcomeSuspend(pkg: String, ok: Boolean, error: String? = null) { recordOutcome(pkg, ok) }
    fun stateOf(pkg: String): ModuleState
}

class DefaultModuleHealthChecker(
    private val store: ModuleStore,
    private val probeRunner: ModuleProbeRunner,
    private val onDegraded: (String, String) -> Unit = { _, _ -> },
    private val hostAppVersionCode: Int = CURRENT_APP_VERSION_CODE_PLACEHOLDER,
    private val failureThreshold: Int = 3,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : ModuleHealthChecker {
    override suspend fun probe(pkg: String, manifest: ModuleManifest): Result<Unit> {
        val record = store.load().modules.firstOrNull { it.pkg == pkg }
            ?: return Result.failure(HealthException(RepositoryCodes.PKG_NOT_FOUND, pkg))
        val evidenceFresh = record.verifiedAppVersionCode == hostAppVersionCode &&
            record.versionCode == manifest.versionCode &&
            record.manifestSha256 == ModulePackageVerifier.sha256Hex(
                java.io.File(store.installedRoot(), pkg).resolve("manifest.json").readBytes(),
            )
        if (!evidenceFresh) {
            return Result.failure(HealthException(HealthCodes.EVIDENCE_STALE, "证据三元组已变化，拒绝复用旧结论"))
        }
        return probeRunner.runProbe(manifest).onFailure { e ->
            recordOutcome(pkg, false)
            onDegraded(pkg, e.message ?: HealthCodes.PROBE_FAILED)
        }
    }

    override fun recordOutcome(pkg: String, ok: Boolean) {
        // 与 ModuleStore.withLock 共用事务语义；同步接口以 runBlocking 适配设计 §8.3。
        // Android 生产代码建议优先调用 recordOutcomeSuspend，避免在主线程 Looper 上阻塞等待。
        kotlinx.coroutines.runBlocking { recordOutcomeSuspend(pkg, ok) }
    }

    override suspend fun recordOutcomeSuspend(pkg: String, ok: Boolean, error: String?) {
        store.withLock { state ->
            var degradedNow = false
            val next = state.copy(modules = state.modules.map { m ->
                if (m.pkg != pkg) m else {
                    val failures = if (ok) 0 else m.consecutiveFailures + 1
                    val shouldDegrade = !ok && failures >= failureThreshold
                    if (shouldDegrade) degradedNow = true
                    m.copy(
                        consecutiveFailures = failures,
                        state = when {
                            shouldDegrade -> ModuleState.DEGRADED
                            ok && m.state == ModuleState.DEGRADED -> ModuleState.HEALTHY
                            else -> m.state
                        },
                        updatedAt = clock(),
                    )
                }
            })
            if (degradedNow) onDegraded(pkg, HealthCodes.DEGRADED_THRESHOLD_REACHED)
            next to Unit
        }
    }

    override fun stateOf(pkg: String): ModuleState =
        runCatching { kotlinx.coroutines.runBlocking { store.load() } }.getOrNull()
            ?.modules?.firstOrNull { it.pkg == pkg }?.state
            ?: throw HealthException(RepositoryCodes.PKG_NOT_FOUND, pkg)
}

class HealthException(val code: String, message: String) : Exception("$code: $message")

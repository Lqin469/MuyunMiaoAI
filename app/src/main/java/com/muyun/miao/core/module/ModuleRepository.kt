package com.muyun.miao.core.module

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID

/**
 * 契约 #5：模块完整生命周期状态机、撤销窗口、受管目录删除与升级重验。
 * 对应设计文档 §7.4 / §8.1 / §12.2 B3 / §15.2 #5。
 *
 * 宿主集成点：
 * - source=ModuleSource.IMPORT_STAGING 时由宿主从 MuyunData/模块/待安装/ 下的 .miumod.zip 读入字节后调用 installFromZip；
 * - lifecycleListener 由 MiaoViewModel 注入，用于同步 ModuleToolRegistry、取消运行中 Job、
 *   更新 moduleToolSetHash 与追加 module-audit.jsonl；
 * - healthProbe 执行由宿主 LinuxEnv.run 注入（参考实现以纯函数接口隔离 Android/PRoot）。
 */

enum class ModuleSource { ASSET_BUILTIN, FILE_PICKER, IMPORT_STAGING }

enum class ModuleEvent {
    INSTALL, VERIFY_OK, VERIFY_FAIL, ENABLE, DISABLE, DISABLE_DONE, PROBE_OK, PROBE_FAIL,
    TOOL_FAIL, INTEGRITY_MISMATCH, RECOVER, UNINSTALL, UNDO, COMMIT, APP_UPGRADE,
}

object RepositoryCodes {
    const val STATE_TRANSITION_INVALID = "MODULE_STATE_TRANSITION_INVALID"
    const val PKG_ALREADY_INSTALLED = "MODULE_PKG_ALREADY_INSTALLED"
    const val PKG_NOT_FOUND = "MODULE_PKG_NOT_FOUND"
    const val DEVELOPER_MODE_REQUIRED = "MODULE_DEVELOPER_MODE_REQUIRED"
    const val THIRD_PARTY_DISABLED = "MODULE_THIRD_PARTY_DISABLED"
    const val UNDO_WINDOW_EXPIRED = "MODULE_UNDO_WINDOW_EXPIRED"
    const val LIMIT_EXCEEDED = "MODULE_LIMIT_EXCEEDED"
    const val VERIFY_FAILED = "MODULE_VERIFY_FAILED"
    const val PROBE_FAILED = "MODULE_PROBE_FAILED"
}

/** 纯函数状态机：覆盖 §7.4 全部事件与不变量；返回 null 表示「模块不存在」。 */
object ModuleStateMachine {
    fun transition(current: ModuleState?, event: ModuleEvent): Result<ModuleState?> {
        val valid: Boolean
        val next: ModuleState? = when (event) {
            ModuleEvent.INSTALL -> {
                valid = current == null
                if (valid) ModuleState.VERIFYING else null
            }
            ModuleEvent.VERIFY_OK -> {
                valid = current == ModuleState.VERIFYING || current == ModuleState.ENABLING
                if (valid) ModuleState.INSTALLED_DISABLED else null
            }
            ModuleEvent.VERIFY_FAIL -> {
                valid = current == ModuleState.VERIFYING || current == ModuleState.ENABLING
                null
            }
            ModuleEvent.ENABLE -> {
                valid = current == ModuleState.INSTALLED_DISABLED || current == ModuleState.DEGRADED
                if (valid) ModuleState.ENABLING else null
            }
            ModuleEvent.DISABLE -> {
                valid = current == ModuleState.HEALTHY || current == ModuleState.DEGRADED
                if (valid) ModuleState.DISABLING else null
            }
            ModuleEvent.DISABLE_DONE -> {
                valid = current == ModuleState.DISABLING
                if (valid) ModuleState.INSTALLED_DISABLED else null
            }
            ModuleEvent.PROBE_OK -> {
                valid = current == ModuleState.ENABLING || current == ModuleState.DEGRADED
                if (valid) ModuleState.HEALTHY else null
            }
            ModuleEvent.PROBE_FAIL -> {
                valid = current in setOf(ModuleState.ENABLING, ModuleState.HEALTHY, ModuleState.DEGRADED)
                if (valid) ModuleState.DEGRADED else null
            }
            ModuleEvent.TOOL_FAIL, ModuleEvent.INTEGRITY_MISMATCH -> {
                valid = current in setOf(ModuleState.HEALTHY, ModuleState.DEGRADED, ModuleState.ENABLING)
                if (valid) ModuleState.DEGRADED else null
            }
            ModuleEvent.RECOVER -> {
                valid = current == ModuleState.DEGRADED
                if (valid) ModuleState.HEALTHY else null
            }
            ModuleEvent.UNINSTALL -> {
                valid = current in setOf(
                    ModuleState.HEALTHY,
                    ModuleState.DEGRADED,
                    ModuleState.INSTALLED_DISABLED,
                )
                if (valid) ModuleState.UNINSTALL_PENDING else null
            }
            ModuleEvent.UNDO -> {
                valid = current == ModuleState.UNINSTALL_PENDING
                if (valid) ModuleState.INSTALLED_DISABLED else null
            }
            ModuleEvent.COMMIT -> {
                valid = current == ModuleState.UNINSTALL_PENDING
                null
            }
            ModuleEvent.APP_UPGRADE -> {
                valid = current == ModuleState.HEALTHY || current == ModuleState.DEGRADED
                if (valid) ModuleState.VERIFYING else null
            }
        }
        return if (valid) Result.success(next)
        else Result.failure(RepositoryException(RepositoryCodes.STATE_TRANSITION_INVALID, "$current --$event--> ?"))
    }
}

interface ModuleLifecycleListener {
    fun onRegistered(manifest: ModuleManifest)
    fun onUnregistered(pkg: String)
    fun onAudit(event: String, pkg: String, detail: String)
}

interface ModuleProbeRunner {
    suspend fun runProbe(manifest: ModuleManifest): Result<Unit>
}

class ModuleRepository(
    private val store: ModuleStore,
    private val verifier: ModulePackageVerifier,
    private val probeRunner: ModuleProbeRunner,
    private val listener: ModuleLifecycleListener,
    private val hostAppVersionCode: Int = CURRENT_APP_VERSION_CODE_PLACEHOLDER,
    private val undoWindowMs: Long = 60_000L,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val allowThirdParty: Boolean = false,
) {
    private val opMutex = Mutex()

    suspend fun installFromZip(bytes: ByteArray, source: ModuleSource): Result<ModuleInstallRecord> =
        opMutex.withLock {
            val state = store.load()
            val opId = UUID.randomUUID().toString()
            val staging = store.stagingRoot(opId)
            val staged = verifier.verifyZip(bytes, staging).getOrElse { e ->
                SafeFileOps.deleteManagedDirectory(staging, store.installedRoot())
                listener.onAudit("INSTALL_VERIFY_FAIL", "", e.message ?: "")
                return@withLock Result.failure(e)
            }
            val manifest = staged.manifest
            if (state.modules.any { it.pkg == manifest.pkg }) {
                SafeFileOps.deleteManagedDirectory(staging, store.installedRoot())
                return@withLock Result.failure(
                    RepositoryException(RepositoryCodes.PKG_ALREADY_INSTALLED, manifest.pkg),
                )
            }
            if (manifest.trustLevel == ModuleTrustLevel.LOCAL_DEV && !state.developerMode) {
                SafeFileOps.deleteManagedDirectory(staging, store.installedRoot())
                return@withLock Result.failure(
                    RepositoryException(RepositoryCodes.DEVELOPER_MODE_REQUIRED, "LOCAL_DEV 需开启开发者模式"),
                )
            }
            if (manifest.trustLevel == ModuleTrustLevel.THIRD_PARTY && !allowThirdParty) {
                SafeFileOps.deleteManagedDirectory(staging, store.installedRoot())
                return@withLock Result.failure(
                    RepositoryException(RepositoryCodes.THIRD_PARTY_DISABLED, "D1 未开放 THIRD_PARTY"),
                )
            }
            val target = File(store.installedRoot(), manifest.pkg)
            runCatching {
                SafeFileOps.moveManaged(staged.dir, target, store.installedRoot())
                SafeFileOps.makeReadOnlyTree(target)
            }.onFailure { e ->
                SafeFileOps.deleteManagedDirectory(staging, store.installedRoot())
                SafeFileOps.deleteManagedDirectory(target, store.installedRoot())
                return@withLock Result.failure(e)
            }
            val now = clock()
            val record = ModuleInstallRecord(
                pkg = manifest.pkg,
                version = manifest.version,
                versionCode = manifest.versionCode,
                minAppVersionCode = manifest.minAppVersionCode,
                maxAppVersionCode = manifest.maxAppVersionCode,
                trustLevel = manifest.trustLevel,
                manifestSha256 = staged.manifestSha256,
                checksums = manifest.checksums,
                signatureKeyId = manifest.signature?.keyId,
                license = manifest.license,
                state = ModuleState.INSTALLED_DISABLED,
                installedAt = now,
                updatedAt = now,
                verifiedAppVersionCode = hostAppVersionCode,
                operationId = opId,
            )
            store.withLock { current ->
                val updated = current.copy(modules = current.modules + record)
                updated to Unit
            }
            listener.onAudit("INSTALL_OK", record.pkg, "${record.version} sha256=${record.manifestSha256}")
            Result.success(record)
        }

    suspend fun verify(pkg: String): Result<VerifyReport> = opMutex.withLock {
        val record = store.load().modules.firstOrNull { it.pkg == pkg }
            ?: return@withLock Result.failure(RepositoryException(RepositoryCodes.PKG_NOT_FOUND, pkg))
        val dir = File(store.installedRoot(), pkg)
        val manifestFile = File(dir, "manifest.json")
        val manifest = runCatching {
            ModuleManifestParser(hostAppVersionCode).parse(manifestFile.readText(Charsets.UTF_8)).getOrThrow()
        }.getOrElse { e ->
            markDegraded(pkg, e.message ?: VerifyCodes.MISSING_MANIFEST)
            return@withLock Result.success(VerifyReport(false, listOf(e.message ?: ""), ""))
        }
        val report = verifier.verifyDirectory(dir, manifest).getOrElse { e ->
            VerifyReport(false, listOf(e.message ?: ""), "")
        }
        if (!report.ok) markDegraded(pkg, report.errors.joinToString("; "))
        Result.success(report)
    }

    suspend fun enable(pkg: String): Result<Unit> = opMutex.withLock {
        val current = store.load()
        val record = current.modules.firstOrNull { it.pkg == pkg }
            ?: return@withLock Result.failure(RepositoryException(RepositoryCodes.PKG_NOT_FOUND, pkg))
        if (record.state != ModuleState.INSTALLED_DISABLED && record.state != ModuleState.DEGRADED) {
            return@withLock Result.failure(
                RepositoryException(RepositoryCodes.STATE_TRANSITION_INVALID, "${record.state} --ENABLE-->"),
            )
        }
        val dir = File(store.installedRoot(), pkg)
        val manifest = runCatching {
            ModuleManifestParser(hostAppVersionCode)
                .parse(File(dir, "manifest.json").readText(Charsets.UTF_8)).getOrThrow()
        }.getOrElse { return@withLock Result.failure(it) }
        val report = verifier.verifyDirectory(dir, manifest).getOrElse {
            return@withLock Result.failure(it)
        }
        if (!report.ok) {
            markDegraded(pkg, report.errors.joinToString("; "))
            return@withLock Result.failure(RepositoryException(RepositoryCodes.VERIFY_FAILED, report.errors.joinToString("; ")))
        }
        val enabledModules = current.modules.count {
            it.pkg != pkg && (it.state == ModuleState.HEALTHY || it.state == ModuleState.DEGRADED)
        }
        if (enabledModules >= current.maxEnabledModules) {
            return@withLock Result.failure(
                RepositoryException(RepositoryCodes.LIMIT_EXCEEDED, "启用模块数上限 ${current.maxEnabledModules}"),
            )
        }
        val enabledToolCount = current.modules.filter {
            it.pkg != pkg && (it.state == ModuleState.HEALTHY || it.state == ModuleState.DEGRADED)
        }.sumOf { manifestToolCount(File(store.installedRoot(), it.pkg)) }
        if (enabledToolCount + manifest.tools.size > current.maxModuleTools) {
            return@withLock Result.failure(
                RepositoryException(RepositoryCodes.LIMIT_EXCEEDED, "模块工具数上限 ${current.maxModuleTools}"),
            )
        }
        store.withLock { s ->
            s.copy(modules = s.modules.map {
                if (it.pkg == pkg) it.copy(state = ModuleState.ENABLING, updatedAt = clock(), lastProbeError = "")
                else it
            }) to Unit
        }
        val probe = probeRunner.runProbe(manifest)
        val nextState = if (probe.isSuccess) ModuleState.HEALTHY else ModuleState.DEGRADED
        store.withLock { s ->
            s.copy(modules = s.modules.map {
                if (it.pkg == pkg) it.copy(
                    state = nextState,
                    updatedAt = clock(),
                    verifiedAppVersionCode = hostAppVersionCode,
                    lastProbeError = probe.exceptionOrNull()?.message ?: "",
                ) else it
            }) to Unit
        }
        if (probe.isSuccess) {
            listener.onRegistered(manifest)
            listener.onAudit("ENABLE_OK", pkg, "tools=${manifest.tools.size}")
            Result.success(Unit)
        } else {
            listener.onAudit("ENABLE_PROBE_FAIL", pkg, probe.exceptionOrNull()?.message ?: "")
            Result.failure(RepositoryException(RepositoryCodes.PROBE_FAILED, probe.exceptionOrNull()?.message ?: ""))
        }
    }

    suspend fun disable(pkg: String): Result<Unit> = opMutex.withLock {
        val s = store.load()
        val record = s.modules.firstOrNull { it.pkg == pkg }
            ?: return@withLock Result.failure(RepositoryException(RepositoryCodes.PKG_NOT_FOUND, pkg))
        if (record.state != ModuleState.HEALTHY && record.state != ModuleState.DEGRADED) {
            return@withLock Result.failure(
                RepositoryException(RepositoryCodes.STATE_TRANSITION_INVALID, "${record.state} --DISABLE-->"),
            )
        }
        store.withLock { cur ->
            cur.copy(modules = cur.modules.map {
                if (it.pkg == pkg) it.copy(state = ModuleState.DISABLING, updatedAt = clock())
                else it
            }) to Unit
        }
        listener.onUnregistered(pkg)
        store.withLock { cur ->
            cur.copy(modules = cur.modules.map {
                if (it.pkg == pkg) it.copy(state = ModuleState.INSTALLED_DISABLED, updatedAt = clock())
                else it
            }) to Unit
        }
        listener.onAudit("DISABLE_OK", pkg, "")
        Result.success(Unit)
    }

    suspend fun uninstall(pkg: String): Result<UninstallTicket> = opMutex.withLock {
        val s = store.load()
        val record = s.modules.firstOrNull { it.pkg == pkg }
            ?: return@withLock Result.failure(RepositoryException(RepositoryCodes.PKG_NOT_FOUND, pkg))
        if (record.state !in setOf(ModuleState.HEALTHY, ModuleState.DEGRADED, ModuleState.INSTALLED_DISABLED)) {
            return@withLock Result.failure(
                RepositoryException(RepositoryCodes.STATE_TRANSITION_INVALID, "${record.state} --UNINSTALL-->"),
            )
        }
        val previous = record.state
        val source = File(store.installedRoot(), pkg)
        val trash = store.trashRoot(pkg)
        runCatching {
            if (source.exists()) SafeFileOps.moveManaged(source, trash, store.installedRoot())
        }.onFailure { return@withLock Result.failure(it) }
        listener.onUnregistered(pkg)
        val deadline = clock() + undoWindowMs
        store.withLock { cur ->
            cur.copy(modules = cur.modules.map {
                if (it.pkg == pkg) it.copy(
                    state = ModuleState.UNINSTALL_PENDING,
                    preUndoState = previous,
                    undoDeadlineAt = deadline,
                    updatedAt = clock(),
                ) else it
            }) to Unit
        }
        listener.onAudit("UNINSTALL_PENDING", pkg, "deadline=$deadline")
        Result.success(UninstallTicket(pkg, deadline))
    }

    suspend fun undoUninstall(ticket: UninstallTicket): Result<Unit> = opMutex.withLock {
        val s = store.load()
        val record = s.modules.firstOrNull { it.pkg == ticket.pkg }
            ?: return@withLock Result.failure(RepositoryException(RepositoryCodes.PKG_NOT_FOUND, ticket.pkg))
        if (record.state != ModuleState.UNINSTALL_PENDING) {
            return@withLock Result.failure(
                RepositoryException(RepositoryCodes.STATE_TRANSITION_INVALID, "${record.state} --UNDO-->"),
            )
        }
        if (clock() > record.undoDeadlineAt) {
            return@withLock Result.failure(RepositoryException(RepositoryCodes.UNDO_WINDOW_EXPIRED, ticket.pkg))
        }
        val trash = store.trashRoot(ticket.pkg)
        val target = File(store.installedRoot(), ticket.pkg)
        runCatching { SafeFileOps.moveManaged(trash, target, store.installedRoot()) }
            .onFailure { return@withLock Result.failure(it) }
        val restored = record.preUndoState ?: ModuleState.INSTALLED_DISABLED
        store.withLock { cur ->
            cur.copy(modules = cur.modules.map {
                if (it.pkg == ticket.pkg) it.copy(
                    state = restored,
                    preUndoState = null,
                    undoDeadlineAt = 0L,
                    updatedAt = clock(),
                ) else it
            }) to Unit
        }
        if (restored == ModuleState.HEALTHY || restored == ModuleState.DEGRADED) {
            runCatching {
                ModuleManifestParser(hostAppVersionCode)
                    .parse(File(target, "manifest.json").readText(Charsets.UTF_8)).getOrThrow()
            }.onSuccess { listener.onRegistered(it) }
        }
        listener.onAudit("UNDO_OK", ticket.pkg, "restored=$restored")
        Result.success(Unit)
    }

    /** 仅删除 .trash/<pkg>，并对撤销窗口与受管路径做二次断言。 */
    suspend fun commitUninstall(pkg: String, force: Boolean = false): Result<Unit> = opMutex.withLock {
        val s = store.load()
        val record = s.modules.firstOrNull { it.pkg == pkg }
            ?: return@withLock Result.failure(RepositoryException(RepositoryCodes.PKG_NOT_FOUND, pkg))
        if (record.state != ModuleState.UNINSTALL_PENDING) {
            return@withLock Result.failure(
                RepositoryException(RepositoryCodes.STATE_TRANSITION_INVALID, "${record.state} --COMMIT-->"),
            )
        }
        if (!force && clock() <= record.undoDeadlineAt) {
            return@withLock Result.failure(RepositoryException(RepositoryCodes.UNDO_WINDOW_EXPIRED, "撤销窗口未结束"))
        }
        val trash = store.trashRoot(pkg)
        val trashParent = File(store.installedRoot(), ".trash")
        runCatching { SafeFileOps.deleteManagedDirectory(trash, trashParent) }
            .onFailure { return@withLock Result.failure(it) }
        store.withLock { cur ->
            cur.copy(modules = cur.modules.filterNot { it.pkg == pkg }) to Unit
        }
        listener.onAudit("UNINSTALL_COMMIT", pkg, "仅清理受管 .trash/$pkg")
        Result.success(Unit)
    }

    /** 启动/重启恢复：完成已过撤销窗口的卸载。 */
    suspend fun sweepExpiredUninstalls(): List<String> {
        val now = clock()
        val expired = store.load().modules
            .filter { it.state == ModuleState.UNINSTALL_PENDING && now > it.undoDeadlineAt }
            .map { it.pkg }
        expired.forEach { runCatching { commitUninstall(it, force = true) } }
        return expired
    }

    suspend fun onAppUpgrade(): List<String> = opMutex.withLock {
        val degraded = mutableListOf<String>()
        val modules = store.load().modules.filter {
            it.state == ModuleState.HEALTHY || it.state == ModuleState.DEGRADED
        }
        for (m in modules) {
            val dir = File(store.installedRoot(), m.pkg)
            val manifestFile = File(dir, "manifest.json")
            val parsed = runCatching {
                ModuleManifestParser(hostAppVersionCode)
                    .parse(manifestFile.readText(Charsets.UTF_8)).getOrThrow()
            }
            val manifest = parsed.getOrNull()
            if (manifest == null) {
                markDegraded(m.pkg, parsed.exceptionOrNull()?.message ?: "")
                degraded.add(m.pkg)
                continue
            }
            val report = verifier.verifyDirectory(dir, manifest).getOrElse {
                VerifyReport(false, listOf(it.message ?: ""), "")
            }
            val probe = if (report.ok) probeRunner.runProbe(manifest) else Result.failure(Exception("integrity"))
            val ok = report.ok && probe.isSuccess
            store.withLock { cur ->
                cur.copy(modules = cur.modules.map {
                    if (it.pkg == m.pkg) it.copy(
                        state = if (ok) ModuleState.HEALTHY else ModuleState.DEGRADED,
                        verifiedAppVersionCode = hostAppVersionCode,
                        lastProbeError = if (ok) "" else (report.errors.joinToString("; ") + probe.exceptionOrNull()?.message.orEmpty()),
                        updatedAt = clock(),
                    ) else it
                }) to Unit
            }
            if (ok) listener.onRegistered(manifest) else listener.onUnregistered(m.pkg)
            if (!ok) degraded.add(m.pkg)
            listener.onAudit("APP_UPGRADE_REVERIFY", m.pkg, "ok=$ok")
        }
        degraded
    }

    suspend fun list(): List<ModuleInstallRecord> = store.load().modules

    private suspend fun markDegraded(pkg: String, reason: String) {
        store.withLock { cur ->
            cur.copy(modules = cur.modules.map {
                if (it.pkg == pkg) it.copy(
                    state = ModuleState.DEGRADED,
                    lastProbeError = reason,
                    consecutiveFailures = it.consecutiveFailures + 1,
                    updatedAt = clock(),
                ) else it
            }) to Unit
        }
        listener.onUnregistered(pkg)
        listener.onAudit("DEGRADED", pkg, reason)
    }

    private fun manifestToolCount(dir: File): Int {
        val f = File(dir, "manifest.json")
        if (!f.isFile) return 0
        return runCatching {
            org.json.JSONObject(f.readText(Charsets.UTF_8)).optJSONArray("tools")?.length() ?: 0
        }.getOrDefault(0)
    }
}

class RepositoryException(val code: String, message: String) : Exception("$code: $message")

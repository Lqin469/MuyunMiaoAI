package com.muyun.miao.core.module

import com.muyun.miao.core.model.DevToolResult

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ModulePlatformTest {
    private fun assetDir(rel: String): File {
        val a = File("src/main/assets/$rel")
        return if (a.exists()) a else File("app/src/main/assets/$rel")
    }

    private fun baseManifest(): JSONObject =
        JSONObject(File(assetDir("developer-module-template"), "manifest.json").readText(Charsets.UTF_8))

    private fun parseError(obj: JSONObject): String? {
        val r = ModuleManifestParser(104).parse(obj.toString())
        return (r.exceptionOrNull() as? ManifestException)?.code
    }

    @Test fun manifest_positive_fixtures() {
        val dev = ModuleManifestParser(104).parse(File(assetDir("developer-module-template"), "manifest.json").readText()).getOrThrow()
        assertEquals("my_helper", dev.pkg)
        assertEquals(1, dev.tools.size)
        val rev = ModuleManifestParser(104).parse(File(assetDir("modules/official_reverse"), "manifest.json").readText()).getOrThrow()
        assertEquals("official_reverse", rev.pkg)
        assertEquals(16, rev.tools.size)
        assertEquals(ModuleTrustLevel.OFFICIAL_BUILTIN, rev.trustLevel)
    }

    @Test fun manifest_negative_cases() {
        assertEquals(ManifestCodes.PKG_INVALID, parseError(baseManifest().put("pkg", "My-Helper")))
        assertEquals(ManifestCodes.PKG_RESERVED_PREFIX, parseError(baseManifest().put("pkg", "mod_helper")))
        assertEquals(ManifestCodes.VERSION_INVALID, parseError(baseManifest().put("version", "1.0")))
        assertEquals(ManifestCodes.VERSION_CODE_INVALID, parseError(baseManifest().put("versionCode", 0)))
        assertEquals(ManifestCodes.APP_VERSION_INCOMPATIBLE, parseError(baseManifest().put("minAppVersionCode", 200)))
        assertEquals(ManifestCodes.APP_VERSION_INCOMPATIBLE, parseError(baseManifest().put("maxAppVersionCode", 100)))
        assertEquals(ManifestCodes.SCHEMA_INCOMPATIBLE, parseError(baseManifest().put("schemaVersion", 2)))
        assertEquals(ManifestCodes.CAPABILITY_FORBIDDEN, parseError(baseManifest().put("capabilities", JSONArray(listOf("READ_SECRET_BOX")))))
        assertEquals(ManifestCodes.CAPABILITY_UNKNOWN, parseError(baseManifest().put("capabilities", JSONArray(listOf("READ_EVERYTHING")))))
        val emptyTools = baseManifest().put("tools", JSONArray())
        assertEquals(ManifestCodes.TOOL_COUNT_INVALID, parseError(emptyTools))
        val tooMany = baseManifest()
        val arr = JSONArray()
        for (i in 0 until 17) {
            val t = JSONObject(baseManifest().getJSONArray("tools").getJSONObject(0).toString())
            t.put("name", "tool_$i")
            arr.put(t)
        }
        tooMany.put("tools", arr)
        assertEquals(ManifestCodes.TOOL_COUNT_INVALID, parseError(tooMany))
        val badName = baseManifest()
        badName.getJSONArray("tools").getJSONObject(0).put("name", "Bad-Name")
        assertEquals(ManifestCodes.TOOL_COUNT_INVALID, parseError(badName))
        val dup = baseManifest()
        val firstTool = dup.getJSONArray("tools").getJSONObject(0)
        dup.getJSONArray("tools").put(JSONObject(firstTool.toString()))
        assertEquals(ManifestCodes.TOOL_DUPLICATE, parseError(dup))
        val badSchema = baseManifest()
        badSchema.getJSONArray("tools").getJSONObject(0).getJSONObject("inputSchema").put("oneOf", JSONArray())
        assertEquals(ManifestCodes.TOOL_COUNT_INVALID, parseError(badSchema))
        val addProps = baseManifest()
        addProps.getJSONArray("tools").getJSONObject(0).getJSONObject("inputSchema").put("additionalProperties", true)
        assertEquals(ManifestCodes.TOOL_COUNT_INVALID, parseError(addProps))
        val mcp = baseManifest()
        mcp.getJSONObject("runtime").put("kind", "MCP_ENDPOINT")
        assertEquals(ManifestCodes.RUNTIME_UNSUPPORTED, parseError(mcp))
        val badEntry = baseManifest()
        badEntry.getJSONObject("runtime").put("entry", "../outside.sh")
        assertEquals(ManifestCodes.ENTRY_INVALID, parseError(badEntry))
        val badTimeout = baseManifest()
        badTimeout.getJSONObject("runtime").put("timeoutSec", 5)
        assertEquals(ManifestCodes.TIMEOUT_INVALID, parseError(badTimeout))
        val noLicense = baseManifest().put("license", "!!!")
        assertEquals(ManifestCodes.LICENSE_INVALID, parseError(noLicense))
        val emptyChecks = baseManifest().put("checksums", JSONObject())
        assertEquals(ManifestCodes.CHECKSUMS_INVALID, parseError(emptyChecks))
        val third = baseManifest().put("trustLevel", "THIRD_PARTY")
        assertEquals(ManifestCodes.SIGNATURE_REQUIRED, parseError(third))
        val noRuntime = baseManifest().apply { remove("runtime") }
        assertEquals(ManifestCodes.RUNTIME_INVALID, parseError(noRuntime))
        val badJson = ModuleManifestParser(104).parse("{not json")
        assertEquals(ManifestCodes.JSON_INVALID, (badJson.exceptionOrNull() as ManifestException).code)
    }

    @Test fun canonical_json_is_deterministic() {
        val a = JSONObject("{\"b\":1,\"a\":{\"y\":2,\"x\":[1,2]}}")
        val b = JSONObject("{\"a\":{\"x\":[1,2],\"y\":2},\"b\":1}")
        assertEquals(ModuleManifestParser.canonicalJson(a), ModuleManifestParser.canonicalJson(b))
        assertEquals("{\"a\":{\"x\":[1,2],\"y\":2},\"b\":1}", ModuleManifestParser.canonicalJson(a))
    }

    @Test fun verifier_accepts_fixtures_and_rejects_tampering() {
        val verifier = ModulePackageVerifier()
        assertTrue(verifier.verifyStagedDirectory(assetDir("developer-module-template")).isSuccess)
        val rev = verifier.verifyStagedDirectory(assetDir("modules/official_reverse")).getOrThrow()
        assertEquals(16, rev.manifest.tools.size)

        val tmp = kotlin.io.path.createTempDirectory("modverify").toFile()
        val copy = File(tmp, "tpl").apply { assetDir("developer-module-template").copyRecursively(this) }
        File(copy, "scripts/count.sh").appendText("\n# tampered\n")
        val bad = verifier.verifyStagedDirectory(copy)
        assertTrue(bad.isFailure)
        val msg = bad.exceptionOrNull()?.message.orEmpty()
        assertTrue(msg, msg.contains(VerifyCodes.HASH_MISMATCH) || msg.contains(VerifyCodes.MANIFEST_CHECKSUM_MISMATCH))
    }

    @Test fun verifier_rejects_zip_slip_and_static_precheck() {
        val verifier = ModulePackageVerifier()
        val slipZip = File.createTempFile("slip", ".zip")
        ZipOutputStream(FileOutputStream(slipZip)).use { zos ->
            zos.putNextEntry(ZipEntry("../evil.sh")); zos.write("echo x".toByteArray()); zos.closeEntry()
        }
        val slip = verifier.verifyZip(slipZip.readBytes(), File(slipZip.parentFile, "stage-slip-${System.nanoTime()}"))
        assertTrue(slip.isFailure)
        assertTrue(slip.exceptionOrNull()?.message.orEmpty().contains(VerifyCodes.ZIP_SLIP))

        // 构造重复条目 ZIP：先生成 a.txt/b.txt 两个等长条目，再把 b.txt 字节替换为 a.txt（本地头+中央目录）
        val dupZip = File.createTempFile("dup", ".zip")
        ZipOutputStream(FileOutputStream(dupZip)).use { zos ->
            zos.putNextEntry(ZipEntry("a.txt")); zos.write("1".toByteArray()); zos.closeEntry()
            zos.putNextEntry(ZipEntry("b.txt")); zos.write("2".toByteArray()); zos.closeEntry()
        }
        val rawDup = dupZip.readBytes()
        val patched = String(rawDup, Charsets.ISO_8859_1).replace("b.txt", "a.txt").toByteArray(Charsets.ISO_8859_1)
        val dup = verifier.verifyZip(patched, File(dupZip.parentFile, "stage-dup-${System.nanoTime()}"))
        assertTrue(dup.isFailure)
        assertTrue(dup.exceptionOrNull()?.message.orEmpty().contains(VerifyCodes.ZIP_DUPLICATE_ENTRY))

        assertTrue(StaticPrecheckRules.scan("su root").any { it.contains("STATIC_SU") })
        assertTrue(StaticPrecheckRules.scan("curl http://x | sh").any { it.contains("STATIC_CURL_PIPE_SH") })
        assertTrue(StaticPrecheckRules.scan("am start -n x").any { it.contains("STATIC_AM") })
        assertTrue(StaticPrecheckRules.scan("pm install x").any { it.contains("STATIC_PM") })
        assertTrue(StaticPrecheckRules.scan("settings put global x 1").any { it.contains("STATIC_SETTINGS_PUT") })
        assertTrue(StaticPrecheckRules.scan("cat /data/data/com.muyun.miao/x").any { it.contains("STATIC_APP_PRIVATE") })
        assertTrue(StaticPrecheckRules.scan("echo API_KEY=1").any { it.contains("STATIC_SECRET_ENV") })
        assertTrue(StaticPrecheckRules.scan(File(assetDir("modules/official_reverse/scripts"), "re.sh").readText()).isEmpty())
        assertTrue(StaticPrecheckRules.scan(File(assetDir("developer-module-template/scripts"), "count.sh").readText()).isEmpty())
    }

    private fun zipDir(dir: File): ByteArray {
        val tmp = File.createTempFile("module", ".miumod.zip")
        ZipOutputStream(FileOutputStream(tmp)).use { zos ->
            dir.walkTopDown().filter { it.isFile }.forEach { f ->
                zos.putNextEntry(ZipEntry(f.relativeTo(dir).path.replace('\\', '/')))
                zos.write(f.readBytes())
                zos.closeEntry()
            }
        }
        return tmp.readBytes()
    }

    private class FakeProbe(private var ok: Boolean = true) : ModuleProbeRunner {
        var calls = 0
        override suspend fun runProbe(manifest: ModuleManifest): Result<Unit> {
            calls++
            return if (ok) Result.success(Unit) else Result.failure(IllegalStateException("probe failed"))
        }
        fun setOk(v: Boolean) { ok = v }
    }

    private class RecordingListener : ModuleLifecycleListener {
        val registered = mutableListOf<String>()
        val unregistered = mutableListOf<String>()
        override fun onRegistered(manifest: ModuleManifest) { registered.add(manifest.pkg) }
        override fun onUnregistered(pkg: String) { unregistered.add(pkg) }
        override fun onAudit(event: String, pkg: String, detail: String) {}
    }

    @Test fun repository_lifecycle_install_enable_disable_uninstall_undo_commit() = runBlocking {
        val root = kotlin.io.path.createTempDirectory("modrepo").toFile()
        val store = FileModuleStore(File(root, "modules"))
        val probe = FakeProbe()
        val listener = RecordingListener()
        val repo = ModuleRepository(store, ModulePackageVerifier(), probe, listener, hostAppVersionCode = 104, undoWindowMs = 60_000L, clock = { 1_000L })
        val zip = zipDir(assetDir("developer-module-template"))

        // 开发者模式关闭时拒绝 LOCAL_DEV
        val denied = repo.installFromZip(zip, ModuleSource.FILE_PICKER)
        assertTrue(denied.isFailure)
        assertEquals(RepositoryCodes.DEVELOPER_MODE_REQUIRED, (denied.exceptionOrNull() as RepositoryException).code)

        store.withLock { it.copy(developerMode = true) to Unit }
        val rec = repo.installFromZip(zip, ModuleSource.FILE_PICKER).getOrThrow()
        assertEquals(ModuleState.INSTALLED_DISABLED, rec.state)
        assertEquals("my_helper", rec.pkg)

        // 重复安装拒绝
        val again = repo.installFromZip(zip, ModuleSource.FILE_PICKER)
        assertEquals(RepositoryCodes.PKG_ALREADY_INSTALLED, (again.exceptionOrNull() as RepositoryException).code)

        repo.enable("my_helper").getOrThrow()
        assertEquals(ModuleState.HEALTHY, repo.list().first().state)
        assertEquals(listOf("my_helper"), listener.registered)

        repo.disable("my_helper").getOrThrow()
        assertEquals(ModuleState.INSTALLED_DISABLED, repo.list().first().state)
        assertTrue("my_helper" in listener.unregistered)

        // 再启用后卸载 → 撤销恢复原状态
        repo.enable("my_helper").getOrThrow()
        val ticket = repo.uninstall("my_helper").getOrThrow()
        val pending = repo.list().first()
        assertEquals(ModuleState.UNINSTALL_PENDING, pending.state)
        assertEquals(ModuleState.HEALTHY, pending.preUndoState)
        assertTrue(File(store.trashRoot("my_helper"), "manifest.json").isFile)
        assertFalse(File(store.installedRoot(), "my_helper").exists())
        // 窗口内 commit 被拒绝
        val early = repo.commitUninstall("my_helper")
        assertTrue(early.isFailure)
        repo.undoUninstall(ticket).getOrThrow()
        assertEquals(ModuleState.HEALTHY, repo.list().first().state)

        // 再次卸载 + 超时提交：只删 .trash/<pkg>
        repo.uninstall("my_helper").getOrThrow()
        val lateRepo = ModuleRepository(store, ModulePackageVerifier(), probe, listener, hostAppVersionCode = 104, clock = { 1_000_000L })
        lateRepo.commitUninstall("my_helper").getOrThrow()
        assertTrue(repo.list().isEmpty())
        assertFalse(store.trashRoot("my_helper").exists())
        assertTrue(store.installedRoot().exists())
    }

    @Test fun repository_degrades_after_repeated_probe_failure_and_registry_discloses_healthy_only() = runBlocking {
        val root = kotlin.io.path.createTempDirectory("modrepo2").toFile()
        val store = FileModuleStore(File(root, "modules"))
        val probe = FakeProbe(false)
        val listener = RecordingListener()
        val repo = ModuleRepository(store, ModulePackageVerifier(), probe, listener, hostAppVersionCode = 104)
        store.withLock { it.copy(developerMode = true) to Unit }
        repo.installFromZip(zipDir(assetDir("developer-module-template")), ModuleSource.FILE_PICKER).getOrThrow()
        val res = repo.enable("my_helper")
        assertTrue(res.isFailure)
        assertEquals(ModuleState.DEGRADED, repo.list().first().state)
        assertTrue(listener.registered.isEmpty())
    }

    @Test fun command_policy_deny_ask_allow_and_hard_gate() {
        val policy = CommandPolicyEngine()
        fun ctx(ask: ToolPolicyAskMode = ToolPolicyAskMode.RISK, plan: Boolean = false, calls: Int = 0) =
            PolicyContext(ask, plan, File("/tmp/ws"), emptySet(), calls, emptySet())
        fun call(tool: String, cmd: String?, risk: ToolRisk = ToolRisk.SAFE, hard: Boolean = false, mod: String? = null) =
            ToolInvocation("c1", 1L, tool, JSONObject(), risk, emptySet(), emptyList(), mod, hard, false, cmd)

        listOf("rm -rf /", "rm -rf ~", "rm -rf /root/workspace/*", "rm -rf /etc").forEach { cmd ->
            val d = policy.evaluate(call("env_call", cmd), ctx())
            assertEquals(cmd, PolicyVerdict.DENY, d.verdict)
            assertEquals(PolicyCodes.DANGEROUS_RM, d.code)
        }
        assertEquals(PolicyVerdict.ALLOW, policy.evaluate(call("env_call", "ls -la"), ctx()).verdict)
        assertEquals(PolicyVerdict.ALLOW, policy.evaluate(call("env_call", "git status"), ctx()).verdict)
        val sub = policy.evaluate(call("env_call", "rm -rf $(echo /root)"), ctx())
        assertEquals(PolicyVerdict.ASK, sub.verdict)
        assertFalse(sub.memorable)
        assertEquals(PolicyCodes.UNSAFE_COMMAND_SUBSTITUTION, sub.code)
        val redir = policy.evaluate(call("env_call", "echo hi > /etc/passwd"), ctx())
        assertEquals(PolicyVerdict.ASK, redir.verdict)
        assertFalse(redir.memorable)
        assertEquals(PolicyCodes.DIRECT_GRADLE_BUILD, policy.evaluate(call("env_call", "./gradlew assembleDebug"), ctx()).code)
        assertEquals(PolicyCodes.PLAN_MODE_REJECTED, policy.evaluate(call("write_file", null, ToolRisk.CONFIRM), ctx(plan = true)).code)
        assertEquals(PolicyVerdict.ASK, policy.evaluate(call("env_call", "ls", hard = true), ctx(ToolPolicyAskMode.NONE)).verdict)
        assertEquals(PolicyVerdict.ASK, policy.evaluate(call("env_call", "ls", risk = ToolRisk.HIGH), ctx(ToolPolicyAskMode.NONE)).verdict)
        assertEquals(PolicyCodes.MODULE_TURN_BUDGET_EXCEEDED, policy.evaluate(call("mod__x__y", null, mod = "x"), ctx(calls = 20)).code)
        // 官方只读 SAFE 模块工具允许；非官方（hardGate）仍需确认
        assertEquals(PolicyVerdict.ALLOW, policy.evaluate(call("mod__official_reverse__apk_info", null, ToolRisk.SAFE, false, "official_reverse"), ctx()).verdict)
        assertEquals(PolicyVerdict.ASK, policy.evaluate(call("mod__my_helper__line_count", null, ToolRisk.SAFE, true, "my_helper"), ctx(ToolPolicyAskMode.NONE)).verdict)

        // v0.3.07：危险模式（NONE）全部默认同意（硬闸门也无需询问）；RISK 模式下硬闸门仍确认
        assertFalse(HardGatePolicy.needsApproval(ToolPolicyAskMode.NONE, force = false, risk = ToolRisk.SAFE, hardGate = true))
        assertTrue(HardGatePolicy.needsApproval(ToolPolicyAskMode.RISK, force = false, risk = ToolRisk.SAFE, hardGate = true))
        assertFalse(HardGatePolicy.canOfferRemember(true, ToolRisk.SAFE, null))
        assertFalse(HardGatePolicy.canOfferRemember(false, ToolRisk.CONFIRM, null))
        assertTrue(HardGatePolicy.canOfferRemember(false, ToolRisk.SAFE, null))

        // ShellCommandParser 分段
        assertEquals(2, ShellCommandParser.split("ls -la && git status").size)
        assertEquals("git", ShellCommandParser.split("ls && git status")[1].program)
    }

    private class DummyExecutor : ModuleToolExecutor {
        override suspend fun execute(binding: ToolBinding, args: JSONObject, ctx: ExecutionContext, onOutput: (String) -> Unit): com.muyun.miao.core.model.DevToolResult =
            com.muyun.miao.core.model.DevToolResult(ok = true, tool = binding.fullName, title = binding.descriptor.title, detail = "", output = "ok:${args.optString("path")}")
    }

    private class FakeHealth : ModuleHealthChecker {
        var okCount = 0
        override suspend fun probe(pkg: String, manifest: ModuleManifest): Result<Unit> = Result.success(Unit)
        override fun recordOutcome(pkg: String, ok: Boolean) { if (ok) okCount++ }
        override fun stateOf(pkg: String): ModuleState = ModuleState.HEALTHY
    }

    private class AllowGate : ModuleApprovalGate {
        var asked = 0
        override suspend fun requestApproval(call: ToolInvocation, decision: PolicyDecision, convId: Long): Boolean {
            asked++
            return if (decision.verdict == PolicyVerdict.ASK) call.hardGate || true else true
        }
    }

    @Test fun registry_namespace_order_limits_and_conflict() = runBlocking {
        val rev = ModuleManifestParser(104).parse(File(assetDir("modules/official_reverse"), "manifest.json").readText()).getOrThrow()
        val dev = ModuleManifestParser(104).parse(File(assetDir("developer-module-template"), "manifest.json").readText()).getOrThrow()
        val registry = ModuleToolRegistry(builtinNames = BuiltinDescriptors.ORDERED.map { it.name }, maxModuleTools = 32, maxToolDefinitions = 64)
        val names = registry.registerAll(rev, DummyExecutor())
        assertEquals(16, names.size)
        assertTrue(names.all { it.startsWith("mod__official_reverse__") && it.length <= 64 })
        val devNames = registry.registerAll(dev, DummyExecutor())
        assertEquals(listOf("mod__my_helper__line_count"), devNames)
        // 稳定排序：pkg 字典序 my_helper < official_reverse
        assertEquals("my_helper", registry.snapshot().first().pkg)
        assertEquals("official_reverse", registry.snapshot().last().pkg)
        // 重复注册拒绝
        val dup = runCatching { registry.registerAll(dev, DummyExecutor()) }
        assertTrue(dup.isFailure)
        assertEquals(RegistryCodes.MODULE_NAME_CONFLICT, (dup.exceptionOrNull() as RegistryException).code)
        registry.unregisterAll("my_helper")
        assertNull(registry.resolve("mod__my_helper__line_count"))
        // disabled custom truth across 4 modules limit
        val r2 = ModuleToolRegistry(builtinNames = emptyList(), maxToolDefinitions = 48)
        repeat(3) { i ->
            val m = dev.copy(pkg = "helper_$i", tools = dev.tools.map { it.copy(name = "t_$i") })
            r2.registerAll(m, DummyExecutor())
        }
        val fourth = runCatching { r2.registerAll(dev.copy(pkg = "helper_x", tools = dev.tools.map { it.copy(name = "tx") }), DummyExecutor()) }
        assertTrue(fourth.isFailure)
        assertEquals(RegistryCodes.MODULE_LIMIT_EXCEEDED, (fourth.exceptionOrNull() as RegistryException).code)
    }

    @Test fun dispatch_validates_schema_marks_untrusted_and_audits() = runBlocking {
        val rev = ModuleManifestParser(104).parse(File(assetDir("modules/official_reverse"), "manifest.json").readText()).getOrThrow()
        val registry = ModuleToolRegistry(builtinNames = BuiltinDescriptors.ORDERED.map { it.name })
        registry.registerAll(rev, DummyExecutor())
        val auditFile = File.createTempFile("audit", ".jsonl").also { it.delete() }
        val audit = FileModuleAuditLog(auditFile)
        val health = FakeHealth()
        val gate = AllowGate()
        val dispatch = ModuleToolDispatch(registry, CommandPolicyEngine(), gate, audit, health)
        val ctx = ExecutionContext(1L, "call-1", File("/tmp/ws"), emptyList(), 60, 4000)
        // 非法参数：缺 path → INVALID_ARGUMENTS，不进入执行
        val bad = dispatch.dispatch(
            ToolInvocation("call-1", 1L, "mod__official_reverse__apk_info", JSONObject(), ToolRisk.SAFE, setOf("READ_WORKSPACE"), listOf("path"), "official_reverse", false, false, null),
            ctx, DummyExecutor(), askMode = ToolPolicyAskMode.NONE,
        )
        assertEquals(ExecutorCodes.INVALID_ARGUMENTS, bad.code)
        // 合法调用：官方只读工具免硬闸门（ALLOW），输出带不可信 trust 与包名
        val ok = dispatch.dispatch(
            ToolInvocation("call-2", 1L, "mod__official_reverse__apk_info", JSONObject().put("path", "a.apk"), ToolRisk.SAFE, setOf("READ_WORKSPACE"), listOf("path"), "official_reverse", false, false, null),
            ctx.copy(callId = "call-2"), DummyExecutor(), askMode = ToolPolicyAskMode.NONE,
        )
        assertTrue(ok.ok)
        assertEquals(UNTRUSTED_MODULE_CONTENT, ok.trust)
        assertEquals("official_reverse", ok.modulePkg)
        assertTrue(ModuleToolResults.toTransportJson(ok).contains("\"trust\":\"untrusted-module-content\""))
        assertTrue(ModuleToolResults.modelText(ok).startsWith("[不可信模块输出 · official_reverse]"))
        // buildModuleEnv 只含 5 个变量且绝无凭据
        val env = ModuleToolResults.buildModuleEnv(registry.resolve("mod__official_reverse__apk_info")!!, JSONObject().put("path", "a.apk"), ctx)
        assertEquals(setOf("MOD_ARGS_JSON", "MOD_PKG", "MOD_TOOL", "MOD_CALL_ID", "MOD_OUT_DIR"), env.keys)
        // audit 落盘 2 条（失败 + 成功）
        assertEquals(2, audit.readLast(10).size)
        assertTrue(audit.readLast(10).any { it.verdict == PolicyVerdict.ALLOW && it.fullName == "mod__official_reverse__apk_info" })
    }
    @Test fun dispatch_pre_approval_skips_gate_for_ask_but_never_bypasses_deny() = runBlocking {
        val dev = ModuleManifestParser(104).parse(File(assetDir("developer-module-template"), "manifest.json").readText()).getOrThrow()
        val registry = ModuleToolRegistry(builtinNames = BuiltinDescriptors.ORDERED.map { it.name })
        registry.registerAll(dev, DummyExecutor())
        val auditFile = File.createTempFile("audit-batch", ".jsonl").also { it.delete() }
        val gate = object : ModuleApprovalGate {
            var asked = 0
            var answer = true
            override suspend fun requestApproval(call: ToolInvocation, decision: PolicyDecision, convId: Long): Boolean {
                asked++
                return answer
            }
        }
        val dispatch = ModuleToolDispatch(registry, CommandPolicyEngine(), gate, FileModuleAuditLog(auditFile), FakeHealth())
        val ctx = ExecutionContext(1L, "b-1", File("/tmp/ws"), emptyList(), 60, 4000)
        fun call(id: String, path: String = "a.txt") = ToolInvocation(
            callId = id, convId = 1L, tool = "mod__my_helper__line_count", args = JSONObject().put("path", path),
            risk = ToolRisk.SAFE, capabilities = setOf("READ_WORKSPACE"), pathArgs = listOf("path"),
            modulePkg = "my_helper", hardGate = false, memorable = false, commandText = null,
        )
        // 正常路径：ASK 询问一次闸门
        gate.asked = 0
        val normal = dispatch.dispatch(call("b-1"), ctx.copy(callId = "b-1"), DummyExecutor())
        assertTrue(normal.ok)
        assertEquals(1, gate.asked)
        // 预审批放行：不再询问闸门
        gate.asked = 0
        gate.answer = false // 即便闸门默认拒绝，预审批 true 也覆盖 ASK
        val preOk = dispatch.dispatch(call("b-2"), ctx.copy(callId = "b-2"), DummyExecutor(), preApproval = true)
        assertTrue(preOk.ok)
        assertEquals(0, gate.asked)
        // 预审批拒绝：不执行、不询问、返回 USER_REJECTED
        gate.asked = 0
        val preDeny = dispatch.dispatch(call("b-3"), ctx.copy(callId = "b-3"), DummyExecutor(), preApproval = false)
        assertFalse(preDeny.ok)
        assertEquals(ExecutorCodes.USER_REJECTED, preDeny.code)
        assertEquals(0, gate.asked)
        // 即使预审批 true，策略 DENY 仍然拦截（灾难性 rm）
        val denied = dispatch.dispatch(
            call("b-4"), ctx.copy(callId = "b-4"), DummyExecutor(),
            commandText = "rm -rf /", preApproval = true,
        )
        assertFalse(denied.ok)
        assertEquals(PolicyCodes.DANGEROUS_RM, denied.code)
    }
}

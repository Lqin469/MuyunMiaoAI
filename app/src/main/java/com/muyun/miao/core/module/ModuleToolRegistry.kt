package com.muyun.miao.core.module

import com.muyun.miao.core.model.DevToolResult
import org.json.JSONObject

/**
 * 契约 #6a：运行时工具注册、命名空间、冲突仲裁与稳定排序。
 * 对应设计文档 §4.2 / §7.3 / §8.2 / §15.2 #6。
 *
 * 「注册 ≠ 披露 ≠ 授权」三分离：
 * - 注册：本类持有 LinkedHashMap<String, ToolBinding>，顺序确定（参考 13-Qyaill ToolRegistry.kt:10）；
 * - 披露：NativeToolCatalog.buildDefinitions(servers, moduleRegistry) 按固定分区序输出并受上限约束；
 * - 授权：CommandPolicyEngine + 每调用确认闸门，独立于注册表。
 */

interface ToolBinding {
    val fullName: String
    val pkg: String
    val descriptor: ToolDescriptor
    val trustLevel: ModuleTrustLevel
    val untrusted: Boolean get() = true
}

data class ModuleToolBinding(
    override val fullName: String,
    override val pkg: String,
    override val descriptor: ToolDescriptor,
    override val trustLevel: ModuleTrustLevel,
    val executor: ModuleToolExecutor,
) : ToolBinding

interface ModuleToolExecutor {
    suspend fun execute(
        binding: ToolBinding,
        args: JSONObject,
        ctx: ExecutionContext,
        onOutput: (String) -> Unit,
    ): DevToolResult
}

object RegistryCodes {
    const val MODULE_NAME_CONFLICT = "MODULE_NAME_CONFLICT"
    const val MODULE_LIMIT_EXCEEDED = "MODULE_LIMIT_EXCEEDED"
    const val RESERVED_NAMESPACE = "RESERVED_NAMESPACE"
    const val MODULE_NOT_ENABLED = "MODULE_NOT_ENABLED"
    const val TOTAL_TOOL_LIMIT_EXCEEDED = "TOTAL_TOOL_LIMIT_EXCEEDED"
}

class RegistryException(val code: String, message: String) : Exception("$code: $message")

/**
 * @param builtinNames 内置 32 个工具名（DevSandbox.tools 的原顺序），作为保留分区
 * @param maxEnabledModules 启用模块上限（默认 3，【默认假设，可推翻】）
 * @param maxModuleTools 模块工具上限（默认 16，与 official_reverse 16 工具及 32+16=48 总上限对齐，D6 待确认）
 * @param maxToolDefinitions 总工具定义上限（默认 64：33 个内置工具 + 模块工具，v0.3.14 由 48 上调）
 * @param externalToolCount 当前外部 MCP 已启用工具数（由宿主在快照时更新，用于总量上限检查）
 */
class ModuleToolRegistry(
    private val builtinNames: List<String> = emptyList(),
    private val maxEnabledModules: Int = 3,
    private val maxModuleTools: Int = 16,
    private val maxToolDefinitions: Int = 64,
    @Volatile private var externalToolCount: Int = 0,
) {
    private val bindings = LinkedHashMap<String, ModuleToolBinding>()
    private val pkgOrder = mutableListOf<String>()
    private val guard = Any()

    fun setExternalToolCount(count: Int) {
        synchronized(guard) { externalToolCount = count }
    }

    /** 全名构建（与 ToolDescriptor.fullNameOf 一致，长度 ≤64）。 */
    fun fullName(pkg: String, toolName: String): String {
        val p = ToolDescriptor.sanitizeToolSegment(pkg)
        val t = ToolDescriptor.sanitizeToolSegment(toolName)
        return "mod__${p}__${t}".take(64)
    }

    /**
     * 注册单个模块的全部工具；原子生效（任一冲突/超限则整包不注册，绝不静默覆盖）。
     * @return 已注册工具全名列表，顺序与 manifest.tools 一致
     */
    fun registerAll(manifest: ModuleManifest, executor: ModuleToolExecutor): List<String> {
        synchronized(guard) {
            val pkg = manifest.pkg
            if (pkg in pkgOrder) throw RegistryException(RegistryCodes.MODULE_NAME_CONFLICT, "模块已注册: $pkg")
            if (pkgOrder.size >= maxEnabledModules) {
                throw RegistryException(RegistryCodes.MODULE_LIMIT_EXCEEDED, "启用模块数上限 $maxEnabledModules")
            }
            // 按 (pkg, tool) 稳定排序仲裁；当前模块尚未入表，仅与既有绑定比对
            val ordered = manifest.tools.sortedWith(compareBy({ it.name }, { it.fullNameOf(pkg) }))
            val staged = LinkedHashMap<String, ModuleToolBinding>()
            for (descriptor in ordered) {
                val name = descriptor.fullNameOf(pkg)
                if (name.length > 64) {
                    throw RegistryException(RegistryCodes.MODULE_NAME_CONFLICT, "全名超过 64 字符: $name")
                }
                if (name.startsWith("mcp__") || name.startsWith("mod__") && !name.startsWith("mod__$pkg")) {
                    throw RegistryException(RegistryCodes.RESERVED_NAMESPACE, "命名空间冲突: $name")
                }
                if (name in builtinNames || name in bindings || name in staged) {
                    throw RegistryException(
                        RegistryCodes.MODULE_NAME_CONFLICT,
                        "工具名冲突 $name（按 (pkg,tool) 稳定排序仲裁，拒绝后来者）",
                    )
                }
                staged[name] = ModuleToolBinding(
                    fullName = name,
                    pkg = pkg,
                    descriptor = descriptor.normalizedFor(manifest.trustLevel),
                    trustLevel = manifest.trustLevel,
                    executor = executor,
                )
            }
            if (bindings.size + staged.size > maxModuleTools) {
                throw RegistryException(RegistryCodes.MODULE_LIMIT_EXCEEDED, "模块工具上限 $maxModuleTools")
            }
            if (builtinNames.size + externalToolCount + bindings.size + staged.size > maxToolDefinitions) {
                throw RegistryException(
                    RegistryCodes.TOTAL_TOOL_LIMIT_EXCEEDED,
                    "总工具定义上限 $maxToolDefinitions",
                )
            }
            // 保持 manifest.tools 原顺序写入（冲突仲裁只影响拒绝顺序，不影响披露顺序）
            val registered = ArrayList<String>(manifest.tools.size)
            for (descriptor in manifest.tools) {
                val name = descriptor.fullNameOf(pkg)
                val binding = staged.getValue(name)
                bindings[name] = binding
                registered.add(name)
            }
            pkgOrder.add(pkg)
            return registered
        }
    }

    fun unregisterAll(pkg: String) {
        synchronized(guard) {
            val keys = bindings.filter { it.value.pkg == pkg }.map { it.key }
            keys.forEach { bindings.remove(it) }
            pkgOrder.remove(pkg)
        }
    }

    fun resolve(name: String): ToolBinding? = synchronized(guard) { bindings[name] }

    /** 固定排序：pkg 字典序升序 → 同包内 manifest.tools 原顺序。保证 Prompt Cache 前缀稳定。 */
    fun snapshot(): List<ToolBinding> = synchronized(guard) {
        val sortedPkgs = pkgOrder.sorted()
        val out = ArrayList<ToolBinding>(bindings.size)
        for (p in sortedPkgs) {
            for (b in bindings.values) {
                if (b.pkg == p) out.add(b)
            }
        }
        out
    }

    fun enabledPkgs(): List<String> = synchronized(guard) { pkgOrder.sorted() }

    fun size(): Int = synchronized(guard) { bindings.size }
}

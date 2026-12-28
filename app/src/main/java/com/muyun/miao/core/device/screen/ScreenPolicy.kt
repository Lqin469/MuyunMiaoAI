package com.muyun.miao.core.device.screen

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * v0.3.00（12 V1 / 06 #27）：读屏质量门、快照 TTL 与单飞截图约束（纯逻辑，供无障碍层接入）。
 */
data class ScreenNode(val id: String, val text: String = "", val desc: String = "", val clickable: Boolean = false, val password: Boolean = false)

data class ScreenSnapshot(
    val nodes: List<ScreenNode>,
    val capturedAt: Long,
    val packageName: String = "",
) {
    val textLength: Int get() = nodes.sumOf { it.text.length + it.desc.length }
    val clickableCount: Int get() = nodes.count { it.clickable }
    fun findSignature(id: String): ScreenNode? = nodes.firstOrNull { it.id == id }
}

data class ScreenReadVerdict(val accepted: Boolean, val code: String = "", val reason: String = "")

object ScreenReadPolicy {
    const val TTL_MS = 90_000L
    const val MAX_NODES = 400
    const val MIN_NODES = 6
    const val MIN_TEXT = 24
    const val MIN_CLICKABLE = 1

    fun accept(snapshot: ScreenSnapshot, now: Long, operableOnly: Boolean = false): ScreenReadVerdict {
        if (now - snapshot.capturedAt > TTL_MS) return ScreenReadVerdict(false, "SCREEN_SNAPSHOT_STALE", "快照超过 90 秒 TTL")
        if (snapshot.nodes.size < MIN_NODES) return ScreenReadVerdict(false, "SCREEN_TREE_TOO_SMALL", "节点数不足 $MIN_NODES")
        if (snapshot.nodes.size > MAX_NODES) return ScreenReadVerdict(false, "SCREEN_TREE_TOO_LARGE", "节点数超过 $MAX_NODES")
        if (snapshot.textLength < MIN_TEXT) return ScreenReadVerdict(false, "SCREEN_TEXT_TOO_SHORT", "可读文本不足 $MIN_TEXT 字")
        if (!operableOnly && snapshot.clickableCount < MIN_CLICKABLE) {
            return ScreenReadVerdict(false, "SCREEN_NO_OPERABLE_NODE", "没有可交互控件")
        }
        return ScreenReadVerdict(true)
    }

    /** 按节点签名在当前树重定位；找不到返回 null（调用方返回 SCREEN_NODE_STALE，不做坐标兜底）。 */
    fun relocate(snapshot: ScreenSnapshot, nodeSignature: String): ScreenNode? = snapshot.findSignature(nodeSignature)

    /** 读屏/截图文本一律视为不可信来源，密码框内容掩码。 */
    fun sanitizeForModel(snapshot: ScreenSnapshot): String = buildString {
        snapshot.nodes.forEach { n ->
            if (n.password) append("[password: ***]") else append(n.text).append(' ').append(n.desc)
        }
    }.trim()
}

/** 单飞截图闸门：同一时刻只允许一次截图（1.5s 超时由调用方传入超时协程约束）。 */
class ScreenCaptureGate {
    private val mutex = Mutex()
    private var lastCaptureAt = 0L

    suspend fun capture(timeoutMs: Long = 1500L, timeout: () -> Long = { System.currentTimeMillis() }, capture: suspend () -> ByteArray?): ByteArray? =
        mutex.withLock {
            val now = timeout()
            if (lastCaptureAt != 0L && now - lastCaptureAt < 200L) return null
            val started = now
            val bytes = capture()
            if (timeout() - started > timeoutMs) {
                lastCaptureAt = timeout()
                return null
            }
            lastCaptureAt = timeout()
            bytes
        }
}

enum class DisplayTier { L0_FOREGROUND, L1_BACKGROUND_ONLY, L2_VIRTUAL_DISPLAY }
enum class PrivilegeChannel { NONE, SHIZUKU_NEW_PROCESS, SHIZUKU_USER_SERVICE, ROOT }

data class DisplayCapability(
    val sdkInt: Int,
    val tier: DisplayTier,
    val channel: PrivilegeChannel,
    val virtualDisplaySupported: Boolean,
    val reason: String,
)

object VirtualDisplayCapability {
    const val MIN_SDK = 34
    const val VD_UNSUPPORTED = "VD_UNSUPPORTED"
    const val VD_SDK_TOO_LOW = "VD_SDK_TOO_LOW"
    const val VD_NO_PRIVILEGE = "VD_NO_PRIVILEGE"
    const val VD_UNSUPPORTED_ROM = "VD_UNSUPPORTED_ROM"

    /** 仅做分档判定；真正的 1×1 探针由真机特权进程执行（本机无特权通道时返回明确原因，不静默降级）。 */
    fun classify(sdkInt: Int, channel: PrivilegeChannel, probeOk: Boolean? = null): DisplayCapability {
        val privileged = channel == PrivilegeChannel.SHIZUKU_USER_SERVICE || channel == PrivilegeChannel.ROOT
        return when {
            sdkInt < MIN_SDK -> DisplayCapability(sdkInt, DisplayTier.L1_BACKGROUND_ONLY, channel, false, VD_SDK_TOO_LOW)
            !privileged -> DisplayCapability(sdkInt, DisplayTier.L1_BACKGROUND_ONLY, channel, false, VD_NO_PRIVILEGE)
            probeOk == false -> DisplayCapability(sdkInt, DisplayTier.L1_BACKGROUND_ONLY, channel, false, VD_UNSUPPORTED_ROM)
            probeOk == true -> DisplayCapability(sdkInt, DisplayTier.L2_VIRTUAL_DISPLAY, channel, true, "")
            else -> DisplayCapability(sdkInt, DisplayTier.L1_BACKGROUND_ONLY, channel, false, VD_UNSUPPORTED)
        }
    }
}

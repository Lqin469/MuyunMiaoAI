package com.muyun.miao.core.device

import com.muyun.miao.core.device.screen.DisplayTier
import com.muyun.miao.core.device.screen.PrivilegeChannel
import com.muyun.miao.core.device.screen.ScreenCaptureGate
import com.muyun.miao.core.device.screen.ScreenNode
import com.muyun.miao.core.device.screen.ScreenReadPolicy
import com.muyun.miao.core.device.screen.ScreenSnapshot
import com.muyun.miao.core.device.screen.VirtualDisplayCapability
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ScreenPolicyTest {
    private fun snapshot(n: Int = 8, textLen: Int = 4) = ScreenSnapshot(
        nodes = (0 until n).map { i -> ScreenNode("n$i", text = "t".repeat(textLen), clickable = i == 0) },
        capturedAt = 1000L,
    )

    @Test fun quality_gate_rejects_small_or_short_or_stale_snapshot() {
        assertTrue(ScreenReadPolicy.accept(snapshot(), 2000L).accepted)
        assertEquals("SCREEN_TREE_TOO_SMALL", ScreenReadPolicy.accept(snapshot(n = 5), 2000L).code)
        assertEquals("SCREEN_TEXT_TOO_SHORT", ScreenReadPolicy.accept(snapshot(textLen = 2), 2000L).code)
        val noClick = ScreenSnapshot((0 until 8).map { ScreenNode("n$it", text = "text$it") }, 1000L)
        assertEquals("SCREEN_NO_OPERABLE_NODE", ScreenReadPolicy.accept(noClick, 2000L).code)
        assertTrue(ScreenReadPolicy.accept(noClick, 2000L, operableOnly = true).accepted)
        assertEquals("SCREEN_SNAPSHOT_STALE", ScreenReadPolicy.accept(snapshot(), 1000L + 90_001L).code)
        assertNull(ScreenReadPolicy.relocate(snapshot(), "missing"))
        assertNotNull(ScreenReadPolicy.relocate(snapshot(), "n3"))
        val secret = ScreenSnapshot(listOf(ScreenNode("p", text = "123456", password = true)), 1L)
        assertFalse(ScreenReadPolicy.sanitizeForModel(secret).contains("123456"))
    }

    @Test fun capture_gate_is_single_flight_and_throttled() = runBlocking {
        val gate = ScreenCaptureGate()
        val active = AtomicInteger(0); val maxActive = AtomicInteger(0); val calls = AtomicInteger(0)
        val res = (0 until 3).map { async {
            gate.capture(timeoutMs = 1500L) {
                calls.incrementAndGet()
                val n = active.incrementAndGet(); maxActive.updateAndGet { maxOf(it, n) }
                Thread.sleep(30)
                active.decrementAndGet()
                byteArrayOf(1)
            }
        } }.awaitAll()
        assertEquals(1, maxActive.get())
        assertEquals(1, calls.get()) // 后两次被 200ms 快照节流/单飞复用
        assertTrue(res.first() != null)
    }

    @Test fun virtual_display_capability_reports_honest_reason() {
        assertEquals(VirtualDisplayCapability.VD_SDK_TOO_LOW, VirtualDisplayCapability.classify(33, PrivilegeChannel.ROOT, true).reason)
        assertEquals(VirtualDisplayCapability.VD_NO_PRIVILEGE, VirtualDisplayCapability.classify(34, PrivilegeChannel.SHIZUKU_NEW_PROCESS, true).reason)
        assertEquals(VirtualDisplayCapability.VD_UNSUPPORTED_ROM, VirtualDisplayCapability.classify(34, PrivilegeChannel.ROOT, false).reason)
        val ok = VirtualDisplayCapability.classify(34, PrivilegeChannel.SHIZUKU_USER_SERVICE, true)
        assertTrue(ok.virtualDisplaySupported)
        assertEquals(DisplayTier.L2_VIRTUAL_DISPLAY, ok.tier)
        assertFalse(VirtualDisplayCapability.classify(34, PrivilegeChannel.NONE).virtualDisplaySupported)
    }
}

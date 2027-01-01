package com.muyun.miao.core.util

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.3.15：返回键分发栈（LIFO、只分发启用项）单测。 */
class BackRegistryTest {
    @After fun cleanup() { BackRegistry.clearForTest() }

    @Test fun dispatch_prefers_last_enabled_entry() {
        val calls = mutableListOf<String>()
        val first = BackEntry().apply { enabled = true; action = { calls += "first" } }
        val second = BackEntry().apply { enabled = true; action = { calls += "second" } }
        BackRegistry.add(first)
        BackRegistry.add(second)
        assertTrue(BackRegistry.dispatch())
        assertEquals(listOf("second"), calls)
    }

    @Test fun disabled_and_removed_entries_are_skipped() {
        val calls = mutableListOf<String>()
        val first = BackEntry().apply { enabled = true; action = { calls += "first" } }
        val disabled = BackEntry().apply { enabled = false; action = { calls += "disabled" } }
        val removed = BackEntry().apply { enabled = true; action = { calls += "removed" } }
        BackRegistry.add(first)
        BackRegistry.add(disabled)
        BackRegistry.add(removed)
        BackRegistry.remove(removed)
        assertTrue(BackRegistry.dispatch())
        assertEquals(listOf("first"), calls)
    }

    @Test fun dispatch_returns_false_when_nothing_handles_back() {
        BackRegistry.add(BackEntry().apply { enabled = false; action = {} })
        assertFalse(BackRegistry.dispatch())
    }
}

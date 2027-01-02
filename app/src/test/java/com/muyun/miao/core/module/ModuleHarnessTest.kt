package com.muyun.miao.core.module

import com.muyun.miao.core.ai.NativeToolCatalog
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltinDescriptorsTest {
    @Test fun ordered_has_35_and_matches_legacy_order() {
        // v0.5.0：新增内置交付工具 deliver；v0.5.5：新增 mcp_register（均追加在末尾，保持既有顺序以命中 Prompt Cache）
        assertEquals(35, BuiltinDescriptors.ORDERED.size)
        assertEquals(35, BuiltinDescriptors.ORDERED.map { it.name }.distinct().size)
        assertEquals("write_file", BuiltinDescriptors.ORDERED.first().name)
        assertEquals("js_run", BuiltinDescriptors.ORDERED[31].name)
        assertEquals("mcp_register", BuiltinDescriptors.ORDERED.last().name)
    }

    @Test fun buildDefinitions_baseline_snapshot_is_stable() {
        val defs1 = NativeToolCatalog.buildDefinitions(emptyList())
        val defs2 = NativeToolCatalog.buildDefinitions(emptyList())
        assertEquals(35, defs1.size)
        assertEquals(defs1.joinToString("|") { it.name + it.description + it.parameters.toString() },
            defs2.joinToString("|") { it.name + it.description + it.parameters.toString() })
        assertEquals("write_file", defs1.first().name)
        assertEquals("mcp_register", defs1.last().name)
        for (d in defs1) {
            assertEquals("object", d.parameters.optString("type"))
            assertTrue(d.parameters.has("properties"))
        }
    }

    @Test fun risk_is_derived_from_single_descriptor() {
        assertEquals(ToolRisk.CONFIRM, BuiltinDescriptors.riskOf("device_shell", JSONObject()))
        assertEquals(ToolRisk.SAFE, BuiltinDescriptors.riskOf("read_file", JSONObject()))
        assertEquals(ToolRisk.CONFIRM, BuiltinDescriptors.riskOf("device_ui", JSONObject().put("action", "open")))
        assertEquals(ToolRisk.SAFE, BuiltinDescriptors.riskOf("device_ui", JSONObject().put("action", "screen")))
        assertEquals(ToolRisk.CONFIRM, BuiltinDescriptors.riskOf("delete_file", JSONObject()))
    }
}

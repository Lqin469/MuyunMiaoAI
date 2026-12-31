package com.muyun.miao.core.ai

import com.muyun.miao.core.dev.DevSandbox
import com.muyun.miao.core.model.DevToolResult
import com.muyun.miao.core.model.McpServer
import com.muyun.miao.core.model.McpToolInfo
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.2.03：原生工具目录 / 结果格式单测。 */
class NativeToolCatalogTest {
    @Test
    fun everyBuiltinToolHasSchemaDefinition() {
        val defs = NativeToolCatalog.buildDefinitions(emptyList())
        val names = defs.map { it.name }
        assertEquals(DevSandbox.tools.size, defs.size)
        assertEquals(names.size, names.toSet().size)
        for ((name, _) in DevSandbox.tools) {
            val def = defs.firstOrNull { it.name == name }
            assertNotNull("缺少工具定义：$name", def)
            assertEquals("object", def!!.parameters.getString("type"))
            assertTrue(def.description.isNotBlank())
            assertTrue(def.parameters.has("properties"))
        }
        // env_call 必填 name
        val envCall = defs.first { it.name == "env_call" }
        assertEquals("name", envCall.parameters.getJSONArray("required").getString(0))
    }

    @Test
    fun externalMcpToolsAreRegisteredAndResolvable() {
        val server = McpServer(
            id = 7L,
            name = "My MCP",
            url = "https://example.com/mcp",
            enabled = true,
            tools = listOf(
                McpToolInfo(name = "search_docs", description = "搜索文档", inputSchema = "{\"type\":\"object\",\"properties\":{\"q\":{\"type\":\"string\"}}}", enabled = true),
                McpToolInfo(name = "disabled_tool", enabled = false),
            ),
        )
        val defs = NativeToolCatalog.buildDefinitions(listOf(server))
        val mcp = defs.firstOrNull { it.name.startsWith("mcp__") }
        assertNotNull(mcp)
        assertEquals("mcp__my_mcp__search_docs", mcp!!.name)
        assertTrue(mcp.parameters.has("properties"))
        val route = NativeToolCatalog.resolveMcp(listOf(server), mcp.name)
        assertNotNull(route)
        assertEquals("search_docs", route!!.tool.name)
        assertNull(NativeToolCatalog.resolveMcp(listOf(server), "mcp__my_mcp__disabled_tool"))
    }

    @Test
    fun toolResultTransportAndModelProjection() {
        val ok = DevToolResult(
            ok = true, tool = "write_file", title = "写入文件", detail = "index.html",
            output = "已写入 index.html", files = listOf("应用/demo/index.html"), addedChars = 120,
        )
        val json = JSONObject(NativeToolResults.toTransportJson("write_file", ok))
        assertEquals("success", json.getString("status"))
        assertEquals("index.html", json.getJSONObject("data").getString("detail"))
        assertTrue(NativeToolResults.modelText("write_file", ok).startsWith("Wrote file successfully: index.html"))

        val err = DevToolResult(ok = false, tool = "env_call", title = "调用环境工具", detail = "lite", output = "用户拒绝执行该工具，本次未执行。")
        val errJson = JSONObject(NativeToolResults.toTransportJson("env_call", err))
        assertEquals("error", errJson.getString("status"))
        assertEquals("USER_REJECTED", errJson.getString("code"))
        assertEquals("error", JSONObject(NativeToolResults.modelText("env_call", err)).getString("status"))
    }
}

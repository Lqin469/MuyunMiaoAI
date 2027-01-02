package com.muyun.miao.core.ai

import com.muyun.miao.core.model.McpServer
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.5：AI 配对 MCP 后写入工作区 mcp.json / 调用注册工具，设置页可见（解析、扫描、合并去重）。 */
class McpWorkspaceSyncTest {

    private fun tempDir(name: String): File {
        val d = File(System.getProperty("java.io.tmpdir") ?: "/tmp", "muyun_mcp_$name")
        d.deleteRecursively(); d.mkdirs(); return d
    }

    @Test fun parses_mcpServers_object_with_headers_and_skips_stdio() {
        val json = """
            {
              "mcpServers": {
                "xie": { "type": "streamable-http", "url": "http://127.0.0.1:8788/mcp", "headers": { "X-Key": "abc" } },
                "stdio": { "command": "npx", "args": ["-y", "some-mcp"] }
              }
            }
        """.trimIndent()
        val list = McpWorkspaceSync.parseConfig(json, "fallback", "project", "projects/xie/mcp.json")
        assertEquals(1, list.size)
        val e = list.single()
        assertEquals("xie", e.name)
        assertEquals("http://127.0.0.1:8788/mcp", e.url)
        assertEquals("X-Key: abc", e.headers)
        assertEquals("project", e.scope)
    }

    @Test fun parses_single_server_array_and_transport_nested_url() {
        val single = McpWorkspaceSync.parseConfig("""{"name":"桥接","url":"http://127.0.0.1:9000/mcp"}""")
        assertEquals(listOf("桥接"), single.map { it.name })
        val arr = McpWorkspaceSync.parseConfig("""[{"name":"a","url":"https://a.example/mcp"},{"name":"b","endpoint":"http://b.local/mcp"}]""")
        assertEquals(listOf("a", "b"), arr.map { it.name })
        val nested = McpWorkspaceSync.parseConfig("""{"servers":[{"name":"c","transport":{"type":"streamable-http","url":"http://127.0.0.1:7000/mcp"}}]}""")
        assertEquals("http://127.0.0.1:7000/mcp", nested.single().url)
        // 非 http 地址不解析
        assertTrue(McpWorkspaceSync.parseConfig("""{"mcpServers":{"x":{"command":"node server.js"}}}""").isEmpty())
    }

    @Test fun scan_finds_global_and_project_configs() {
        val root = tempDir("scan")
        File(root, "mcp.json").writeText("""{"mcpServers":{"root-srv":{"url":"http://127.0.0.1:1111/mcp"}}}""")
        val proj = File(root, "projects/xie-mcp-bridge").apply { mkdirs() }
        File(proj, "mcp.json").writeText("""{"mcpServers":{"xie":{"url":"http://127.0.0.1:8788/mcp"}}}""")
        File(proj, "build").mkdirs()
        File(proj, "build/mcp.json").writeText("""{"mcpServers":{"ignored":{"url":"http://127.0.0.1:2222/mcp"}}}""")
        val entries = McpWorkspaceSync.scan(root)
        assertEquals(listOf("root-srv", "xie"), entries.map { it.name })
        assertEquals("global", entries[0].scope)
        assertEquals("project", entries[1].scope)
        // 重复扫描同 URL 去重
        assertEquals(2, entries.distinctBy { McpWorkspaceSync.normalizeUrl(it.url) }.size)
    }

    @Test fun merge_dedupes_by_url_fills_headers_and_renames_conflicts() {
        var idGen = 100L
        val existing = listOf(
            McpServer(id = 1L, name = "xie", url = "http://127.0.0.1:8788/mcp/", headers = ""),
            McpServer(id = 2L, name = "other", url = "http://127.0.0.1:9999/mcp"),
        )
        val entries = listOf(
            // 同 URL（尾斜杠差异）→ 视为已存在，仅补 headers
            McpImportEntry("xie", "http://127.0.0.1:8788/mcp", "X-Key: t", "project"),
            // 同名不同 URL → 自动重命名避免覆盖
            McpImportEntry("xie", "http://127.0.0.1:7777/mcp", "", "global"),
            McpImportEntry("fresh", "http://127.0.0.1:6666/mcp"),
        )
        val (merged, added) = McpWorkspaceSync.merge(existing, entries) { idGen++ }
        assertEquals(2, added.size)
        assertEquals(4, merged.size)
        val xie = merged.first { it.url.contains("8788") }
        assertEquals("X-Key: t", xie.headers)
        assertEquals("xie-2", merged.first { it.url.contains("7777") }.name)
        assertEquals("fresh", merged.last().name)
        assertTrue(added.any { it.name == "xie-2" })
        assertFalse(merged.any { it.name == "xie" && it.url.contains("7777") })
    }
}

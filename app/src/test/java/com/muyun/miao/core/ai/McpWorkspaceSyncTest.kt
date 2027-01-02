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

    @Test fun merge_dedupes_by_url_or_name_fills_headers_and_adds_only_new() {
        var idGen = 100L
        val existing = listOf(
            McpServer(id = 1L, name = "xie", url = "http://127.0.0.1:8788/mcp/", headers = ""),
            McpServer(id = 2L, name = "other", url = "http://127.0.0.1:9999/mcp"),
        )
        val entries = listOf(
            // 同 URL（尾斜杠/大小写差异）→ 已存在，仅补 headers
            McpImportEntry("xie", "HTTP://127.0.0.1:8788/mcp", "X-Key: t", "project"),
            // 同名不同 URL → v0.6.0 视为相同 MCP，不重复添加（不再自动 -2）
            McpImportEntry("XIE", "http://127.0.0.1:7777/mcp", "", "global"),
            // 同 URL 不同名 → 已存在，不重复添加
            McpImportEntry("other-new-name", "http://127.0.0.1:9999/mcp/", "", "global"),
            McpImportEntry("fresh", "http://127.0.0.1:6666/mcp"),
            // 同一批里重复的 fresh 也只添加一次
            McpImportEntry("FRESH", "http://127.0.0.1:6666/mcp", "", "global"),
        )
        val (merged, added) = McpWorkspaceSync.merge(existing, entries) { idGen++ }
        assertEquals(1, added.size)
        assertEquals(3, merged.size)
        assertEquals(listOf("fresh"), added.map { it.name })
        val xie = merged.first { it.url.contains("8788") }
        assertEquals("X-Key: t", xie.headers)
        assertFalse(merged.any { it.url.contains("7777") })
        assertFalse(merged.any { it.name == "xie-2" || it.name == "other-new-name" })
    }

    @Test fun find_duplicate_matches_normalized_url_or_name_ignore_case() {
        val existing = listOf(
            McpServer(id = 1L, name = "xie", url = "http://127.0.0.1:8788/mcp/", enabled = true),
            McpServer(id = 2L, name = "builtin-x", url = "http://127.0.0.1:9999/mcp", builtin = "locamcp"),
        )
        // 同 URL（大小写/尾斜杠）
        assertEquals(1L, McpWorkspaceSync.findDuplicate(existing, McpImportEntry("alias", "HTTP://127.0.0.1:8788/mcp"))?.id)
        // 同名（忽略大小写）
        assertEquals(1L, McpWorkspaceSync.findDuplicate(existing, McpImportEntry("XIE", "http://127.0.0.1:7777/mcp"))?.id)
        // 内置服务不参与重复判定
        assertEquals(null, McpWorkspaceSync.findDuplicate(existing, McpImportEntry("b", "http://127.0.0.1:9999/mcp")))
        // 全新服务不重复
        assertEquals(null, McpWorkspaceSync.findDuplicate(existing, McpImportEntry("new", "http://127.0.0.1:6666/mcp")))
    }

    @Test fun parses_token_aliases_and_merges_token_into_existing_server() {
        val json = """
            {
              "mcpServers": {
                "a": { "url": "http://127.0.0.1:9001/mcp", "token": "t-a" },
                "b": { "url": "http://127.0.0.1:9002/mcp", "headers": { "Authorization": "Bearer raw" }, "accessToken": "t-b" },
                "c": { "transport": { "type": "streamable-http", "url": "http://127.0.0.1:9003/mcp", "bearerToken": "t-c" } }
              }
            }
        """.trimIndent()
        val list = McpWorkspaceSync.parseConfig(json)
        assertEquals("t-a", list.first { it.name == "a" }.token)
        assertEquals("t-b", list.first { it.name == "b" }.token)
        assertEquals("t-c", list.first { it.name == "c" }.token)

        // 已存在服务 token 为空时由新条目补齐；已有 token 不被覆盖
        var id = 1L
        val existing = listOf(
            McpServer(id = 1L, name = "lan", url = "http://192.168.1.11:9945/mcp", token = ""),
            McpServer(id = 2L, name = "keep", url = "http://127.0.0.1:9946/mcp", token = "old"),
        )
        val entries = listOf(
            McpImportEntry("lan", "http://192.168.1.11:9945/mcp", token = "new-token"),
            McpImportEntry("keep", "http://127.0.0.1:9946/mcp", token = "overwrite"),
            McpImportEntry("fresh", "http://127.0.0.1:9947/mcp", token = "t-fresh"),
        )
        val (merged, added) = McpWorkspaceSync.merge(existing, entries) { id++ }
        assertEquals(listOf("fresh"), added.map { it.name })
        assertEquals("new-token", merged.first { it.name == "lan" }.token)
        assertEquals("old", merged.first { it.name == "keep" }.token)
        assertEquals("t-fresh", added.single().token)
    }

    @Test fun remove_from_config_handles_object_array_single_and_name_map() {
        val obj = """{"mcpServers":{"lan":{"url":"http://192.168.1.11:9945/mcp"},"keep":{"url":"http://127.0.0.1:8788/mcp"}}}"""
        val afterObj = McpWorkspaceSync.removeFromConfig(obj, "http://192.168.1.11:9945/mcp", "lan")!!
        assertFalse(afterObj.contains("192.168.1.11"))
        assertTrue(afterObj.contains("127.0.0.1:8788"))

        val arr = """[{"name":"a","url":"http://127.0.0.1:1/mcp"},{"name":"lan","url":"http://192.168.1.11:9945/mcp/"}]"""
        val afterArr = McpWorkspaceSync.removeFromConfig(arr, "http://192.168.1.11:9945/mcp", "lan")!!
        assertFalse(afterArr.contains("192.168.1.11"))
        assertTrue(afterArr.contains("127.0.0.1:1"))

        // 顶层 { 名称: { url } } 映射，按名称匹配
        val nameMap = """{"lan-mcp":{"url":"http://192.168.1.11:9945/mcp"},"other":{"url":"http://127.0.0.1:2/mcp"}}"""
        val afterMap = McpWorkspaceSync.removeFromConfig(nameMap, "", "lan-mcp")!!
        assertFalse(afterMap.contains("lan-mcp"))
        assertTrue(afterMap.contains("other"))

        // 单服务根对象 → 清空为 {}
        assertEquals("{}", McpWorkspaceSync.removeFromConfig("""{"name":"x","url":"http://127.0.0.1:3/mcp"}""", "http://127.0.0.1:3/mcp", "x"))
        // 不匹配返回 null（不修改文件）
        assertEquals(null, McpWorkspaceSync.removeFromConfig(obj, "http://127.0.0.1:9999/mcp", "nope"))
    }

    @Test fun remove_from_workspace_deletes_ai_added_mcp_and_keeps_others() {
        val root = tempDir("remove")
        val proj = File(root, "projects/lan-proxy").apply { mkdirs() }
        val cfg = File(proj, "mcp.json")
        cfg.writeText(
            """{"mcpServers":{"lan-mcp":{"url":"http://192.168.1.11:9945/mcp"},"keep":{"url":"http://127.0.0.1:8788/mcp"}}}""",
        )
        val changed = McpWorkspaceSync.removeFromWorkspace(root, "http://192.168.1.11:9945/mcp", "lan-mcp")
        assertEquals(1, changed)
        val text = cfg.readText()
        assertFalse("删除后工作区配置不应再含 lan-mcp", text.contains("192.168.1.11"))
        assertTrue("其它 MCP 配置需保留", text.contains("127.0.0.1:8788"))
        // 再删一次不匹配 → 0，不破坏文件
        assertEquals(0, McpWorkspaceSync.removeFromWorkspace(root, "http://192.168.1.11:9945/mcp", "lan-mcp"))
        // scan 再同步不会复活已删除的服务
        assertTrue(McpWorkspaceSync.scan(root).none { it.name == "lan-mcp" })
    }
}

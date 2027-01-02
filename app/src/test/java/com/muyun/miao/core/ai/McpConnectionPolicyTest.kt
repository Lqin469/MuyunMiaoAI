package com.muyun.miao.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.6.6：MCP 连接策略（令牌→Authorization、TLS 错配识别、局域网 https→http 降级）。 */
class McpConnectionPolicyTest {

    @Test fun token_becomes_bearer_header_unless_authorization_already_set() {
        val withToken = McpConnectionPolicy.effectiveHeaders("X-Key: abc", "secret-token")
        assertTrue(withToken.contains("X-Key" to "abc"))
        assertTrue(withToken.contains("Authorization" to "Bearer secret-token"))

        // headers 已显式含 Authorization（大小写不敏感）→ 以 headers 为准，不重复添加
        val explicit = McpConnectionPolicy.effectiveHeaders("authorization: Bearer raw", "ignored")
        assertEquals(1, explicit.count { it.first.equals("Authorization", ignoreCase = true) })
        assertEquals("Bearer raw", explicit.first { it.first.equals("Authorization", ignoreCase = true) }.second)

        // 空令牌不添加
        assertTrue(McpConnectionPolicy.effectiveHeaders("", "  ").isEmpty())
    }

    @Test fun tls_mismatch_and_private_host_downgrade_rules() {
        assertTrue(McpConnectionPolicy.isTlsMismatchMessage("Unable to parse TLS packet header"))
        assertTrue(McpConnectionPolicy.isTlsMismatchMessage("javax.net.ssl.SSLHandshakeException: handshake failed"))
        assertFalse(McpConnectionPolicy.isTlsMismatchMessage("HTTP 401 Unauthorized"))

        // 局域网/回环 https → 可降级为 http；公网地址不降级
        assertEquals(
            "http://192.168.1.11:9945/mcp",
            McpConnectionPolicy.downgradeToHttp("https://192.168.1.11:9945/mcp"),
        )
        assertEquals(
            "http://127.0.0.1:8788/mcp",
            McpConnectionPolicy.downgradeToHttp("https://127.0.0.1:8788/mcp"),
        )
        assertNull(McpConnectionPolicy.downgradeToHttp("https://api.example.com/mcp"))
        assertNull(McpConnectionPolicy.downgradeToHttp("http://192.168.1.11:9945/mcp"))
    }
}

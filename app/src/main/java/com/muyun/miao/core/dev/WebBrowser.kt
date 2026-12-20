package com.muyun.miao.core.dev

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * 内置浏览器能力（参考 Aiqyll BrowserTool / dsh-Go 内置浏览器）：
 * - normalizeUrl / searchUrl：地址补全与搜索跳转；
 * - fetchText：AI 直接读取网页正文（去脚本样式与标签），供 browse 工具调用；
 * - 实际页面渲染在应用内 BrowserScreen 的 WebView 中完成。
 */
object WebBrowser {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        // v0.1.78：不自动跟随重定向——改为手动逐跳校验 host/协议，堵住「公网 302 → 127.0.0.1/内网」绕过 SSRF 拦截
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private const val MAX_REDIRECTS = 5
    private const val UA = "Mozilla/5.0 (Linux; Android 14; MiaoAI) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    /** 网页读取上限 2 MB，避免超大响应整页读入内存导致 OOM（v0.1.60，安全审计问题 9）。 */
    private const val MAX_BODY_BYTES = 2L * 1024 * 1024

    private val BLOCKED_HOST_PATTERNS = listOf(
        Regex("^127\\."), Regex("^10\\."), Regex("^192\\.168\\."), Regex("^169\\.254\\."),
        Regex("^172\\.(1[6-9]|2\\d|3[01])\\."), Regex("^\\[?::1\\]?$"),
        Regex("^\\[?(fc|fd)[0-9a-f]{2}:"), Regex("^\\[?fe80:"),
    )

    /** 拦截本机与私有网段，防止 AI 通过内置浏览器读取内网/本机服务（安全审计问题 9）。 */
    private fun isBlockedHost(host: String): Boolean {
        val h = host.trim().lowercase().trim('[', ']')
        if (h.isEmpty()) return true
        // IPv6 回环/私网（fc00::/7、fe80::/10）仅对含冒号的 IPv6 字面量生效，避免误伤以 fc/fd 开头的普通域名
        val ipv6Private = h.contains(':') && (h == "::1" || h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe80"))
        return h == "localhost" || h.endsWith(".local") || h == "0.0.0.0" || ipv6Private ||
            BLOCKED_HOST_PATTERNS.any { it.containsMatchIn(h) }
    }

    /** 仅允许 http/https 协议（v0.1.78：不再放行 file:// / about: 等本地协议）。 */
    private fun validatePublicUrl(url: String): java.net.URL {
        val parsed = URL(url)
        val scheme = parsed.protocol.lowercase()
        if (scheme != "http" && scheme != "https") {
            throw IllegalStateException("仅支持 http/https 网页地址：$url")
        }
        val host = parsed.host.orEmpty()
        if (isBlockedHost(host)) {
            throw IllegalStateException("已拦截本机/内网地址：$host（内置浏览器仅用于读取公网网页，不能访问 localhost 或私有网段）")
        }
        return parsed
    }

    fun searchUrl(query: String): String =
        "https://www.bing.com/search?q=" + URLEncoder.encode(query.trim(), "UTF-8")

    /** 输入框/工具给的地址：合法 http(s) 直接使用；像域名则补 https://；否则按搜索词处理。 */
    fun normalizeUrl(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty()) return "https://www.bing.com"
        val lower = text.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) return text
        val looksLikeDomain = text.matches(Regex("^[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+(/.*)?$")) ||
            text.matches(Regex("^(localhost|\\d{1,3}(\\.\\d{1,3}){3})(:\\d+)?(/.*)?$"))
        return if (looksLikeDomain) "https://$text" else searchUrl(text)
    }

    private val SEARCH_URL_HINTS = listOf("bing.com/search", "baidu.com/s", "google.com/search", "duckduckgo.com/html", "so.com/s", "sogou.com/web")

    fun isSearchUrl(url: String): Boolean = SEARCH_URL_HINTS.any { url.contains(it, ignoreCase = true) }

    /** 解析 Bing 搜索结果条目（标题 + 链接 + 摘要），只返回精简结果，避免把导航/菜单整页塞给 AI 浪费 Token。 */
    private fun extractSearchResults(html: String, max: Int = 5): List<Triple<String, String, String>> {
        val out = ArrayList<Triple<String, String, String>>()
        val blocks = Regex("(?is)<li[^>]*class=\"[^\"]*b_algo[^\"]*\"[^>]*>(.*?)</li>").findAll(html).map { it.groupValues[1] }.toList()
        for (b in blocks) {
            if (out.size >= max) break
            val a = Regex("(?is)<h2[^>]*>.*?<a[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>").find(b) ?: continue
            val href = a.groupValues[1].trim()
            if (!href.startsWith("http")) continue
            val title = stripHtml(a.groupValues[2]).replace("\n", " ").trim().take(90)
            val snippetRaw = Regex("(?is)<p[^>]*>(.*?)</p>").find(b)?.groupValues?.get(1)
                ?: Regex("(?is)<div[^>]*class=\"[^\"]*b_caption[^\"]*\"[^>]*>(.*?)</div>").find(b)?.groupValues?.get(1).orEmpty()
            val snippet = stripHtml(snippetRaw).replace("\n", " ").trim().take(140)
            if (title.isNotBlank()) out += Triple(title, href, snippet)
        }
        if (out.isNotEmpty()) return out
        // 兜底：通用标题链接提取（取包含摘要的 h2/h3 链接，最多 max 条）
        val generic = Regex("(?is)<h[23][^>]*>\\s*<a[^>]*href=\"(https?://[^\"]+)\"[^>]*>(.*?)</a>\\s*</h[23]>").findAll(html)
        for (m in generic) {
            if (out.size >= max) break
            val title = stripHtml(m.groupValues[2]).replace("\n", " ").trim().take(90)
            if (title.isNotBlank()) out += Triple(title, m.groupValues[1].trim(), "")
        }
        return out
    }

    /**
     * 拉取网页并转为纯文本（最多 maxChars 字符）。
     * v0.1.59：搜索页只解析前 5 条结果（标题/链接/摘要）；解析不到时明确说明，不再把整页导航与无关结果塞给模型。
     * v0.1.78：手动跟随最多 5 次重定向，每一跳都校验 http(s) 与公网 host（修复 302 跳转到本机/内网绕过 SSRF 拦截）。
     */
    suspend fun fetchText(rawUrl: String, maxChars: Int = 6000): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            var url = normalizeUrl(rawUrl)
            var redirects = 0
            var resp: okhttp3.Response? = null
            try {
                var base = validatePublicUrl(url)
                while (true) {
                    val req = Request.Builder().url(base.toString()).header("User-Agent", UA).header("Accept-Language", "zh-CN,zh;q=0.9").build()
                    val r = client.newCall(req).execute()
                    resp?.close()
                    resp = r
                    if (r.isRedirect) {
                        val loc = r.header("Location").orEmpty()
                        if (loc.isBlank()) throw IllegalStateException("重定向缺少 Location（HTTP ${r.code}）")
                        if (redirects >= MAX_REDIRECTS) throw IllegalStateException("重定向次数过多（超过 $MAX_REDIRECTS 次）")
                        // 以当前跳地址为基准解析相对 Location，再逐跳校验目标协议与 host
                        base = validatePublicUrl(URL(base, loc).toString())
                        url = base.toString()
                        redirects++
                        continue
                    }
                    break
                }
                val r = resp!!
                if (!r.isSuccessful) throw IllegalStateException("HTTP ${r.code}")
                val mime = r.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase()
                if (mime.isNotEmpty() && mime != "text/html" && mime != "text/plain" &&
                    mime != "application/xhtml+xml" && mime != "application/xml" && mime != "text/xml"
                ) {
                    return@runCatching "（该地址不是网页内容（$mime），内置浏览器不下载非网页文件）"
                }
                // v0.1.60：最多读取 2 MB，防止大文件/超大页面占满内存
                val body = r.peekBody(MAX_BODY_BYTES).string()
                if (isSearchUrl(url)) {
                    val results = extractSearchResults(body, 5)
                    if (results.isEmpty()) {
                        return@runCatching "（搜索未返回可用结果条目：可能被反爬、页面改版或关键词无结果。请不要重复用内置浏览器搜索，改用本地工具或让用户提供具体网址。）"
                    }
                    val text = results.joinToString("\n\n") { (t, u, sn) ->
                        "· $t\n  $u" + if (sn.isNotBlank()) "\n  摘要：$sn" else ""
                    }
                    return@runCatching "搜索结果（最多 5 条，仅供快速参考）：\n$text"
                }
                val text = stripHtml(body)
                if (text.isBlank()) "（页面没有可读文本）" else if (text.length > maxChars) text.take(maxChars) + "\n…（已截断）" else text
            } finally {
                runCatching { resp?.close() }
            }
        }
    }

    fun stripHtml(html: String): String {
        var s = html
        s = s.replace(Regex("(?is)<(script|style|noscript|svg|head)[^>]*>.*?</\\1>"), " ")
        s = s.replace(Regex("(?is)<!--.*?-->"), " ")
        s = s.replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>|</h[1-6]>|</tr>"), "\n")
        s = s.replace(Regex("(?s)<[^>]+>"), " ")
        s = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        s = s.replace(Regex("&#(\\d+);")) { m -> m.groupValues[1].toIntOrNull()?.let { cp -> runCatching { String(Character.toChars(cp)) }.getOrDefault("") } ?: "" }
        s = s.replace(Regex("[ \\t\\x0B\\f\\r]+"), " ")
        s = s.replace(Regex("\\n\\s*\\n+"), "\n")
        return s.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n").trim()
    }
}

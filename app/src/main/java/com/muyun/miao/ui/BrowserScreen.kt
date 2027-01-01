package com.muyun.miao.ui

import com.muyun.miao.ui.common.AppBackHandler

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.muyun.miao.MiaoUiState
import com.muyun.miao.MiaoViewModel
import com.muyun.miao.core.dev.WebBrowser
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.MiaoInput
import com.muyun.miao.core.ui.PillChip
import com.muyun.miao.core.ui.ScreenTitle

/**
 * 内置浏览器（参考 Aiqyll BrowserManager / dsh-Go 内置浏览器）：
 * - WebView 渲染网页，支持地址栏、搜索、后退/前进/刷新/首页；
 * - AI 通过 browse 工具直接打开网页或读取正文，打开请求由 MiaoRoot 消费 pendingBrowserUrl 并跳转到本页。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    state: MiaoUiState,
    vm: MiaoViewModel,
    initialUrl: String,
    onBack: () -> Unit,
) {
    val palette = MiaoColors.current
    val startUrl = remember(initialUrl) {
        if (initialUrl.isBlank()) "https://www.bing.com" else WebBrowser.normalizeUrl(initialUrl)
    }
    var address by remember { mutableStateOf(startUrl) }
    var currentUrl by remember { mutableStateOf(startUrl) }
    var loading by remember { mutableStateOf(true) }
    var webRef by remember { mutableStateOf<WebView?>(null) }

    fun go(raw: String) {
        val url = WebBrowser.normalizeUrl(raw)
        address = url
        webRef?.loadUrl(url)
    }

    AppBackHandler {
        val w = webRef
        if (w != null && w.canGoBack()) w.goBack() else onBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { webRef?.destroy() }
            webRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        ScreenTitle(
            title = "浏览器",
            subtitle = "内置浏览器 · AI 可通过 browse 工具直接调用",
            onBack = onBack,
        )
        Spacer(Modifier.height(10.dp))

        // 地址栏
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiaoInput(
                value = address,
                onValueChange = { if (it.length <= 800) address = it },
                modifier = Modifier.weight(1f),
                placeholder = "搜索或输入网址…",
                singleLine = true,
                minHeight = 44.dp,
                shape = RoundedCornerShape(999.dp),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
            )
            Spacer(Modifier.width(8.dp))
            PillChip(
                text = "前往",
                selected = true,
                onClick = { go(address) },
            )
        }
        Spacer(Modifier.height(8.dp))

        // 导航按钮
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillChip(text = "后退", selected = false, onClick = { webRef?.takeIf { it.canGoBack() }?.goBack() })
            PillChip(text = "前进", selected = false, onClick = { webRef?.takeIf { it.canGoForward() }?.goForward() })
            PillChip(text = "刷新", selected = false, onClick = { webRef?.reload() })
            PillChip(text = "首页", selected = false, onClick = { go("https://www.bing.com") })
            PillChip(text = "AI 对话", selected = false, onClick = { go("https://www.bing.com/search?q=" + java.net.URLEncoder.encode("AI", "UTF-8")) })
            Text(
                text = if (loading) "加载中…" else currentUrl.take(48),
                color = palette.textFaint,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(8.dp))

        // 网页内容
        val shape = RoundedCornerShape(20.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(shape)
                .background(Color.White)
                .border(1.dp, palette.hairline, shape),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.useWideViewPort = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        // v0.1.60（安全审计问题 17）：加载任意网站时关闭文件访问
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                                loading = true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                loading = false
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    address = url
                                }
                            }
                        }
                        webRef = this
                        loadUrl(startUrl)
                    }
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "提示：在 AI 对话中可让 AI 调用内置浏览器（browse open/read）打开网页或读取正文；也可以让 AI 通过 device_ui（action=open）打开其他应用。",
            color = palette.textFaint,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

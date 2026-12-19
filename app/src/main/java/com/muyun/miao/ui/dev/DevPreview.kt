package com.muyun.miao.ui.dev

import android.graphics.BitmapFactory
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.muyun.miao.core.dev.CodeUiPreview
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.dev.JavaUiPreview
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.pressable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File

/** 统一文件类型徽标（4–5 字符）：WEB / IMG / MD / JSON / KT 等。 */
@Composable
fun DevFileBadge(
    name: String,
    modifier: Modifier = Modifier,
    size: Int = 38,
) {
    val palette = MiaoColors.current
    val kind = DevWorkspace.previewKind(name)
    val tint = when (kind) {
        "web" -> palette.primary
        "image", "svg" -> Color(0xFF16A36A)
        "java" -> Color(0xFFD97706)
        "codeui" -> Color(0xFF0E8A8A)
        "text" -> Color(0xFF7C5CE6)
        else -> palette.textSub
    }
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.28f).dp))
            .background(tint.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = DevWorkspace.badgeOf(name),
            color = tint,
            fontSize = (size * 0.26f).coerceIn(8f, 11f).sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** 开发产物预览弹窗：HTML 用 WebView 沙盒运行、图片直接显示、文本/代码显示源码、其它显示文件信息。 */
@Composable
fun DevFilePreviewDialog(
    relPath: String,
    onDismiss: () -> Unit,
) {
    val palette = MiaoColors.current
    val context = LocalContext.current
    val root = remember { DevWorkspace.resolveRoot(context).first }
    val file = remember(relPath, root) { runCatching { File(root, relPath) }.getOrNull() }
    val exists = file?.exists() == true
    val name = file?.name ?: relPath.substringAfterLast('/')
    val kind = DevWorkspace.previewKind(name)
    val shape = RoundedCornerShape(24.dp)
    // v0.1.42 实时预览：监听目标文件最后修改时间，文件一改动自动刷新 HTML / Java 界面画面
    var fileVersion by remember(relPath) { mutableStateOf(file?.lastModified() ?: 0L) }
    LaunchedEffect(relPath, root) {
        while (isActive) {
            delay(500L)
            val latest = runCatching { File(root, relPath).lastModified() }.getOrDefault(0L)
            if (latest != fileVersion) fileVersion = latest
        }
    }
    val fileExistsNow = fileVersion > 0L || exists

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 36.dp)
                .clip(shape)
                .background(palette.surface.copy(alpha = 0.98f))
                .border(1.dp, palette.hairline, shape)
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DevFileBadge(name = name, size = 38)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = name,
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (exists && file != null) {
                            "$relPath · ${DevWorkspace.sizeLabel(file.length())}${if (kind == "java" || kind == "web" || kind == "codeui") " · 实时" else ""}"
                        } else {
                            relPath
                        },
                        color = palette.textFaint,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .pressable(onClick = onDismiss, shape = RoundedCornerShape(999.dp), scaleDown = 0.88f),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭预览",
                        tint = palette.textSub,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            val contentShape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (kind == "web" || kind == "image" || kind == "java" || kind == "codeui") 470.dp else 380.dp)
                    .clip(contentShape)
                    .background(palette.text.copy(alpha = 0.04f))
                    .border(1.dp, palette.hairline, contentShape),
            ) {
                when {
                    !fileExistsNow || file == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("文件不存在或已被删除", color = palette.textSub, fontSize = 13.sp)
                    }
                    kind == "web" -> WebViewPreview(file = file, version = fileVersion)
                    kind == "java" -> JavaPreview(file = file, version = fileVersion, root = root)
                    kind == "codeui" -> CodeUiPreviewView(file = file, version = fileVersion)
                    kind == "image" -> ImagePreview(file = file)
                    kind == "svg" || kind == "text" -> TextPreview(file = file)
                    else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            DevFileBadge(name = name, size = 54)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "该文件类型暂不支持直接预览",
                                color = palette.textSub,
                                fontSize = 13.sp,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${DevWorkspace.sizeLabel(file.length())} · ${file.absolutePath}",
                                color = palette.textFaint,
                                fontSize = 11.sp,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }
            if (kind == "web") {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "已在内置沙盒 WebView 中运行 · 支持 HTML / CSS / JavaScript · 文件改动自动刷新",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            } else if (kind == "java") {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Java 实时 UI 预览 · 自动解析 Android 布局/控件或 Swing 界面，文件改动自动刷新；服务类显示类结构与源码",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            } else if (kind == "codeui") {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "多语言实时 UI 预览 · Python(Tkinter/PyQt/Kivy)、C/C++(GTK/Qt/ImGui/Win32)、C#(WinForms/WPF/MAUI)、Kotlin(Compose)，文件改动自动刷新；无界面源码显示结构预览",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun WebViewPreview(file: File, version: Long = file.lastModified()) {
    val html = remember(file.path, version) {
        runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
    }
    val key = file.path + ":" + version
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                // v0.1.60（安全审计问题 17）：预览页不需要文件访问权限，关闭避免 AI 生成页面读取本地文件
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                setBackgroundColor(android.graphics.Color.WHITE)
                webChromeClient = WebChromeClient()
                webViewClient = WebViewClient()
                tag = key
                loadDataWithBaseURL("https://miao.local/", html, "text/html", "utf-8", null)
            }
        },
        update = { view ->
            if (view.tag != key) {
                view.tag = key
                view.loadDataWithBaseURL("https://miao.local/", html, "text/html", "utf-8", null)
            }
        },
    )
}

/** Java 实时界面预览：Java 源码 / 关联 XML 布局 → 简化 HTML 界面，由 WebView 渲染；文件变动刷新。 */
@Composable
private fun JavaPreview(file: File, version: Long, root: File) {
    val html = remember(file.path, version) {
        runCatching {
            val source = file.readText(Charsets.UTF_8)
            val layoutName = JavaUiPreview.findLayoutName(source)
            val layoutXml = layoutName?.let { JavaUiPreview.layoutXmlFor(root, file, it) }
            JavaUiPreview.render(source, file.name, layoutXml)
        }.getOrElse { e ->
            "<html><body style=\"font-family:sans-serif;padding:16px;color:#666\">Java 预览生成失败：${e.message}</body></html>"
        }
    }
    val key = file.path + ":" + version
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                setBackgroundColor(android.graphics.Color.rgb(242, 244, 248))
                webChromeClient = WebChromeClient()
                webViewClient = WebViewClient()
                tag = key
                loadDataWithBaseURL("https://miao.local/", html, "text/html", "utf-8", null)
            }
        },
        update = { view ->
            if (view.tag != key) {
                view.tag = key
                view.loadDataWithBaseURL("https://miao.local/", html, "text/html", "utf-8", null)
            }
        },
    )
}

/** Python / C / C++ / C# / Kotlin 源码 UI 实时预览（WebView 渲染生成 HTML）。 */
@Composable
private fun CodeUiPreviewView(file: File, version: Long) {
    val html = remember(file.path, version) {
        runCatching { CodeUiPreview.render(file.readText(Charsets.UTF_8), file.name) }
            .getOrElse { e ->
                "<html><body style=\"font-family:sans-serif;padding:16px;color:#666\">界面预览生成失败：${e.message}</body></html>"
            }
    }
    val key = file.path + ":" + version
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                setBackgroundColor(android.graphics.Color.rgb(242, 244, 248))
                webChromeClient = WebChromeClient()
                webViewClient = WebViewClient()
                tag = key
                loadDataWithBaseURL("https://miao.local/", html, "text/html", "utf-8", null)
            }
        },
        update = { view ->
            if (view.tag != key) {
                view.tag = key
                view.loadDataWithBaseURL("https://miao.local/", html, "text/html", "utf-8", null)
            }
        },
    )
}

@Composable
private fun ImagePreview(file: File) {
    val bitmap = remember(file.path, file.lastModified()) { decodeSampledBitmap(file, 1400) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = file.name,
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            contentScale = ContentScale.Fit,
        )
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("图片解码失败", color = MiaoColors.current.textSub, fontSize = 13.sp)
        }
    }
}

@Composable
private fun TextPreview(file: File) {
    val palette = MiaoColors.current
    val text = remember(file.path, file.lastModified()) { DevWorkspace.readText(file, 60_000) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
    ) {
        Text(
            text = text.ifBlank { "（空文件）" },
            color = palette.text,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

private fun decodeSampledBitmap(file: File, maxSize: Int): android.graphics.Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    var sample = 1
    while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    BitmapFactory.decodeFile(file.absolutePath, opts)
}.getOrNull()

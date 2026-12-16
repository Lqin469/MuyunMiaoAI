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
import androidx.compose.runtime.remember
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
import com.muyun.miao.core.dev.DevWorkspace
import com.muyun.miao.core.ui.MiaoColors
import com.muyun.miao.core.ui.pressable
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
                            "$relPath · ${DevWorkspace.sizeLabel(file.length())}"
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
                    .height(if (kind == "web" || kind == "image") 470.dp else 380.dp)
                    .clip(contentShape)
                    .background(palette.text.copy(alpha = 0.04f))
                    .border(1.dp, palette.hairline, contentShape),
            ) {
                when {
                    !exists || file == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("文件不存在或已被删除", color = palette.textSub, fontSize = 13.sp)
                    }
                    kind == "web" -> WebViewPreview(file = file)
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
                    text = "已在内置沙盒 WebView 中运行 · 支持 HTML / CSS / JavaScript",
                    color = palette.textFaint,
                    fontSize = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun WebViewPreview(file: File) {
    val html = remember(file.path, file.lastModified()) {
        runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
    }
    val key = file.path + ":" + file.lastModified()
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = true
                settings.allowContentAccess = true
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

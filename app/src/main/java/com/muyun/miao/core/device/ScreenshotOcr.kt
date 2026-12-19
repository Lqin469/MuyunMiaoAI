package com.muyun.miao.core.device

import android.content.Context
import android.graphics.Bitmap
import com.google.mlkit.common.MlKit
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * 本地截图文字识别（v0.1.56，参考 dsh-Go MlKitLocalOcr 的「控件树读不到时用截图 OCR + 坐标点击」策略）：
 * - 使用 ML Kit 中文模型在设备端离线识别截图文字与包围盒，不上传图片；
 * - 控件树为空 / 读不到文本 / 找不到目标文字时自动降级：截屏 → OCR → 按文字中心坐标手势点击；
 * - OCR 识别只在内存处理截图，不写入工作区；显式 screenshot 文件由任务结束后自动清理。
 */
object ScreenshotOcr {
    data class Line(
        val text: String,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    ) {
        val centerX: Int get() = (left + right) / 2
        val centerY: Int get() = (top + bottom) / 2
        val area: Long get() = (right - left).coerceAtLeast(0).toLong() * (bottom - top).coerceAtLeast(0)
    }

    data class Outcome(val ok: Boolean, val lines: List<Line>, val error: String = "")

    data class TapOutcome(
        val ok: Boolean,
        val matched: Line? = null,
        val tapped: Boolean = false,
        val lines: List<Line> = emptyList(),
        val message: String = "",
    )

    @Volatile
    private var mlkitReady = false
    private val recognizer: TextRecognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    private fun ensureInit(context: Context?) {
        if (mlkitReady || context == null) return
        synchronized(this) {
            if (!mlkitReady) {
                // 参考 dsh-Go MlKitRuntime：首次识别前初始化 ML Kit（离线中文模型随包，不联网下载）
                runCatching { MlKit.initialize(context.applicationContext) }
                mlkitReady = true
            }
        }
    }

    suspend fun recognize(bitmap: Bitmap, context: Context? = null): Outcome {
        if (bitmap.isRecycled) return Outcome(false, emptyList(), "截图已回收")
        ensureInit(context)
        return suspendCancellableCoroutine { cont ->
            val image = runCatching { InputImage.fromBitmap(bitmap, 0) }.getOrNull()
            if (image == null) {
                if (cont.isActive) cont.resume(Outcome(false, emptyList(), "截图格式不支持"))
                return@suspendCancellableCoroutine
            }
            runCatching {
                recognizer.process(image)
                    .addOnSuccessListener { result ->
                        val lines = ArrayList<Line>()
                        for (block in result.textBlocks) {
                            for (line in block.lines) {
                                val b = line.boundingBox ?: continue
                                val t = line.text.trim()
                                if (t.isEmpty()) continue
                                lines += Line(t, b.left, b.top, b.right, b.bottom)
                            }
                        }
                        lines.sortWith(compareBy({ it.top }, { it.left }))
                        if (cont.isActive) cont.resume(Outcome(true, lines))
                    }
                    .addOnFailureListener { e ->
                        if (cont.isActive) cont.resume(Outcome(false, emptyList(), e.message ?: "OCR 识别失败"))
                    }
            }.onFailure { e ->
                if (cont.isActive) cont.resume(Outcome(false, emptyList(), e.message ?: "OCR 启动失败"))
            }
        }
    }

    /** 截屏并识别（不保存截图文件，任务结束无需清理）。 */
    suspend fun capture(svc: MiaoAccessibilityService, context: Context? = null): Pair<Bitmap?, Outcome> {
        val bmp = svc.screenshot() ?: return null to Outcome(false, emptyList(), "系统截图失败（需 Android 11+ 且无障碍已授权截图）")
        val out = recognize(bmp, context)
        return bmp to out
    }

    /** 把 OCR 行格式化给 AI：带编号、文字、中心坐标与框，便于直接 tap(x,y)。 */
    fun formatLines(lines: List<Line>, max: Int = 32): String {
        if (lines.isEmpty()) return "（截图未识别到文字）"
        return lines.take(max).joinToString("\n") { l ->
            val t = l.text.replace("\n", " ").take(48)
            "· 「$t」 中心(${l.centerX},${l.centerY}) 框(${l.left},${l.top},${l.right},${l.bottom})"
        }
    }

    /** 在 OCR 结果中查找目标文字：精确匹配优先，其次包含匹配（取最靠前/面积最小的一行）。 */
    fun findLine(lines: List<Line>, target: String, exact: Boolean = false): Line? {
        val q = target.trim()
        if (q.isBlank()) return null
        val exactHit = lines.filter { it.text.trim().equals(q, ignoreCase = true) }
        if (exactHit.isNotEmpty()) return exactHit.minByOrNull { it.area }
        if (exact) return null
        val contains = lines.filter { it.text.contains(q, ignoreCase = true) }
        return contains.minByOrNull { it.area } ?: contains.firstOrNull()
    }

    /** 截图识别并点击包含目标文字的区域中心。 */
    suspend fun tapText(svc: MiaoAccessibilityService, target: String, exact: Boolean = false, context: Context? = null): TapOutcome {
        val (bmp, outcome) = capture(svc, context)
        try {
            if (!outcome.ok) return TapOutcome(false, lines = outcome.lines, message = outcome.error)
            val hit = findLine(outcome.lines, target, exact)
                ?: return TapOutcome(false, lines = outcome.lines, message = "截图识别未找到文字「$target」")
            val tapped = svc.tap(hit.centerX.toFloat(), hit.centerY.toFloat())
            return TapOutcome(
                ok = tapped, matched = hit, tapped = tapped, lines = outcome.lines,
                message = if (tapped) "截图识别到「${hit.text}」，已点击中心 (${hit.centerX},${hit.centerY})" else "已识别「${hit.text}」但手势点击失败",
            )
        } finally {
            runCatching { bmp?.recycle() }
        }
    }
}

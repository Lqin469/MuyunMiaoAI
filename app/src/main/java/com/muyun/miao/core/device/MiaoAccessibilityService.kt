package com.muyun.miao.core.device

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.muyun.miao.core.device.screen.ScreenCaptureGate
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.util.ArrayDeque
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 无障碍服务（v0.1.53 完整实现）：
 * - 为原生设备自动化工具（app_send_message / device_ui 与内置工具适配）提供 UI 树读取、点击、输入、手势与截图能力；
 * - 不再只是「检测是否开启」的空服务，实例在 onServiceConnected 时登记供 PhoneAgent 调用；
 * - 只响应用户在对话中明确发起的工具调用，不后台窃取界面内容。
 */
class MiaoAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        private var instance: MiaoAccessibilityService? = null

        /** 正在运行的服务实例（未开启或未连接时为 null）。 */
        fun instance(): MiaoAccessibilityService? = instance

        /** 无障碍服务是否已真实连接（系统已开启且服务 onServiceConnected 已回调）。 */
        fun isConnected(): Boolean = instance != null

        /** 当前无障碍服务是否已在系统设置中启用。 */
        fun isEnabled(context: Context): Boolean = runCatching {
            val expected = ComponentName(context, MiaoAccessibilityService::class.java)
            val raw = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ).orEmpty()
            raw.split(':').any { item ->
                ComponentName.unflattenFromString(item)?.let { it == expected } ?: false
            }
        }.getOrDefault(false)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    // ---------------- UI 树读取 ----------------

    fun rootNode(): AccessibilityNodeInfo? = runCatching { rootInActiveWindow }.getOrNull()

    /** 广度优先遍历当前窗口节点（限制数量，避免超大列表卡顿）。 */
    fun collectNodes(max: Int = 300, from: AccessibilityNodeInfo? = rootNode()): List<AccessibilityNodeInfo> {
        val start = from ?: return emptyList()
        val out = ArrayList<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(start)
        while (queue.isNotEmpty() && out.size < max) {
            val node = queue.poll() ?: continue
            out.add(node)
            val count = runCatching { node.childCount }.getOrDefault(0)
            for (i in 0 until count) {
                runCatching { node.getChild(i) }.getOrNull()?.let { queue.add(it) }
            }
        }
        return out
    }

    fun textOf(node: AccessibilityNodeInfo?): String =
        runCatching { node?.text?.toString().orEmpty() }.getOrDefault("").trim()

    fun descOf(node: AccessibilityNodeInfo?): String =
        runCatching { node?.contentDescription?.toString().orEmpty() }.getOrDefault("").trim()

    fun idOf(node: AccessibilityNodeInfo?): String =
        runCatching { node?.viewIdResourceName.orEmpty() }.getOrDefault("")

    fun packageOf(node: AccessibilityNodeInfo?): String =
        runCatching { node?.packageName?.toString().orEmpty() }.getOrDefault("")

    fun boundsOf(node: AccessibilityNodeInfo?): Rect = Rect().also { node?.getBoundsInScreen(it) }

    fun isVisible(node: AccessibilityNodeInfo?): Boolean =
        runCatching { node?.isVisibleToUser == true }.getOrDefault(false)

    /** 节点是否可编辑输入框（EditText / 可编辑节点）。 */
    fun isEditable(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        val cls = runCatching { node.className?.toString().orEmpty() }.getOrDefault("")
        val editable = runCatching { node.isEditable }.getOrDefault(false)
        return editable || cls.contains("EditText", ignoreCase = true) || cls.contains("AutoCompleteTextView", ignoreCase = true)
    }

    /** 点击节点（自身不可点时向上找可点击父节点），返回是否成功派发。 */
    fun clickNode(node: AccessibilityNodeInfo?): Boolean {
        var cur = node ?: return false
        repeat(7) {
            val clickable = runCatching { cur.isClickable }.getOrDefault(false)
            if (clickable) {
                val ok = runCatching { cur.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)
                if (ok) return true
            }
            cur = runCatching { cur.parent }.getOrNull() ?: return false
        }
        return false
    }

    /** 设置输入框文本：优先 ACTION_SET_TEXT，失败时尝试聚焦后再次设置。 */
    fun setText(node: AccessibilityNodeInfo?, text: String): Boolean {
        val n = node ?: return false
        runCatching { n.performAction(AccessibilityNodeInfo.ACTION_FOCUS) }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = runCatching { n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false)
        if (ok) return true
        // 部分自定义输入框需先清空再粘贴式设置
        val clear = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "")
        }
        runCatching { n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, clear) }
        return runCatching { n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false)
    }

    fun globalBack(): Boolean = runCatching { performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) }.getOrDefault(false)

    fun globalHome(): Boolean = runCatching { performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) }.getOrDefault(false)

    fun globalRecents(): Boolean = runCatching { performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS) }.getOrDefault(false)

    /** 手势点击（无障碍手势派发，无需 Root）。 */
    fun tap(x: Float, y: Float): Boolean = runCatching {
        val path = Path().apply { moveTo(x.coerceAtLeast(1f), y.coerceAtLeast(1f)) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 80L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val latch = CountDownLatch(1)
        var ok = false
        val dispatched = dispatchGesture(
            gesture,
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    ok = true
                    latch.countDown()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    latch.countDown()
                }
            },
            null,
        )
        if (dispatched) latch.await(1500, TimeUnit.MILLISECONDS)
        ok
    }.getOrDefault(false)

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 300L): Boolean = runCatching {
        val path = Path().apply {
            moveTo(x1.coerceAtLeast(1f), y1.coerceAtLeast(1f))
            lineTo(x2.coerceAtLeast(1f), y2.coerceAtLeast(1f))
        }
        val duration = durationMs.coerceIn(80L, 3000L)
        val stroke = GestureDescription.StrokeDescription(path, 0L, duration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val latch = CountDownLatch(1)
        var ok = false
        val dispatched = dispatchGesture(
            gesture,
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    ok = true
                    latch.countDown()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    latch.countDown()
                }
            },
            null,
        )
        if (dispatched) latch.await(duration + 1200, TimeUnit.MILLISECONDS)
        ok
    }.getOrDefault(false)

    /** v0.3.01：截图单飞闸门（12 §3 / ScreenPolicy）：同一时刻只允许一次截图，200ms 内复用/拒绝重复截图。 */
    private val captureGate = ScreenCaptureGate()

    /** 无障碍截图（Android 11+，需配置 canTakeScreenshot）；低版本返回 null；经单飞闸门约束。 */
    fun screenshot(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runBlocking {
            val bytes = captureGate.capture(timeoutMs = 1800L) {
                val raw = captureRawBitmap() ?: return@capture null
                try {
                    val baos = ByteArrayOutputStream()
                    raw.compress(Bitmap.CompressFormat.PNG, 100, baos)
                    baos.toByteArray()
                } finally {
                    runCatching { raw.recycle() }
                }
            }
            bytes?.let { b -> runCatching { BitmapFactory.decodeByteArray(b, 0, b.size) }.getOrNull() }
        }
    }

    private fun captureRawBitmap(): Bitmap? {
        val latch = CountDownLatch(1)
        var bitmap: Bitmap? = null
        runCatching {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        runCatching {
                            val buffer = result.hardwareBuffer
                            val wrapped = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)
                            bitmap = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                            buffer.close()
                        }
                        latch.countDown()
                    }

                    override fun onFailure(errorCode: Int) {
                        latch.countDown()
                    }
                },
            )
            latch.await(2500, TimeUnit.MILLISECONDS)
        }
        return bitmap
    }

    /** 简单节点树文本（调试/提供给 AI 阅读当前界面）。 */
    fun dumpNodes(maxNodes: Int = 80, from: AccessibilityNodeInfo? = rootNode()): String {
        val nodes = collectNodes(maxNodes, from)
        val sb = StringBuilder()
        var count = 0
        for (n in nodes) {
            // v0.3.01：密码框内容掩码，读屏文本一律视为不可信来源（12 §3 / ScreenReadPolicy.sanitizeForModel）
            val rawText = textOf(n)
            val text = if (rawText.isNotBlank() && runCatching { n.isPassword }.getOrDefault(false)) "***" else rawText
            val desc = descOf(n)
            val id = idOf(n).substringAfterLast('/')
            if (text.isBlank() && desc.isBlank() && id.isBlank()) continue
            if (!isVisible(n)) continue
            val cls = runCatching { n.className?.toString().orEmpty() }.getOrDefault("").substringAfterLast('.')
            val b = boundsOf(n)
            val clickable = runCatching { n.isClickable }.getOrDefault(false)
            sb.append("- ").append(cls)
            if (text.isNotBlank()) sb.append(" text=\"").append(text.take(60)).append("\"")
            if (desc.isNotBlank()) sb.append(" desc=\"").append(desc.take(60)).append("\"")
            if (id.isNotBlank()) sb.append(" id=").append(id)
            sb.append(" bounds=[").append(b.left).append(',').append(b.top).append(',').append(b.right).append(',').append(b.bottom).append("]")
            if (clickable) sb.append(" clickable")
            if (runCatching { n.isEditable }.getOrDefault(false)) sb.append(" editable")
            sb.append('\n')
            count++
            if (count >= maxNodes) break
        }
        return sb.toString().trim()
    }
}

package com.muyun.miao.core.dev

import org.mozilla.javascript.ClassShutter
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.ScriptableObject

/**
 * 内置离线 JavaScript 运行时（v0.1.57，集成高星开源项目 Mozilla Rhino，MPL-2.0）：
 * - 无需下载 Node.js / 外部环境即可运行 JS 代码与计算逻辑，作为「简易开发环境」的脚本引擎；
 * - 解释模式运行（optimizationLevel=-1）兼容 Android；定时检查指令数超过 timeoutMs 立即中断，避免死循环卡死；
 * - 提供 print / console.log 收集输出，最后一行附带表达式结果。
 */
object JsRuntime {
    data class Result(val ok: Boolean, val output: String)

    private val deadlineNanos = ThreadLocal<Long>()

    private val factory = object : ContextFactory() {
        override fun makeContext(): Context {
            val cx = super.makeContext()
            cx.instructionObserverThreshold = 4000
            return cx
        }

        override fun observeInstructionCount(cx: Context, instructionCount: Int) {
            val dl = deadlineNanos.get() ?: 0L
            if (dl > 0L && System.nanoTime() > dl) throw JsTimeout()
        }
    }

    private class JsTimeout : RuntimeException("执行超时")

    private const val PRELUDE = """
var __muyun_out = [];
function print() {
  var parts = [];
  for (var i = 0; i < arguments.length; i++) {
    var a = arguments[i];
    try { parts.push(typeof a === 'object' && a !== null ? JSON.stringify(a) : String(a)); }
    catch (e) { parts.push(String(a)); }
  }
  __muyun_out.push(parts.join(' '));
}
var console = { log: print, info: print, warn: print, error: print, debug: print };
"""

    fun run(code: String, timeoutMs: Long = 8000L): Result {
        val timeout = timeoutMs.coerceIn(500L, 60_000L)
        deadlineNanos.set(System.nanoTime() + timeout * 1_000_000L)
        return try {
            val cx = factory.enterContext()
            try {
                cx.optimizationLevel = -1
                cx.languageVersion = Context.VERSION_ES6
                cx.wrapFactory.isJavaPrimitiveWrap = false
                // v0.1.60（安全审计问题 3）：禁止脚本访问任何 Java 类（Packages / java / org 等），并只暴露安全标准对象，
                // 防止 AI 生成脚本读取应用私有目录（含 DataStore）或调用 Runtime/网络类。
                cx.setClassShutter(ClassShutter { false })
                val scope = cx.initSafeStandardObjects()
                cx.evaluateString(scope, PRELUDE, "muyun-prelude.js", 1, null)
                val result = cx.evaluateString(scope, code, "muyun-script.js", 1, null)
                val printed = cx.evaluateString(scope, "__muyun_out.join('\\n')", "muyun-out.js", 1, null)
                val printedText = if (printed == null || printed === Context.getUndefinedValue()) "" else Context.toString(printed)
                val resultText = when {
                    result == null || result === Context.getUndefinedValue() -> ""
                    result is org.mozilla.javascript.Undefined -> ""
                    else -> Context.toString(result)
                }
                val out = buildString {
                    if (printedText.isNotBlank()) append(printedText.trimEnd())
                    if (resultText.isNotBlank()) {
                        if (isNotEmpty()) append('\n')
                        append("=> ").append(resultText)
                    }
                }
                Result(true, out)
            } catch (e: JsTimeout) {
                Result(false, "JavaScript 执行超时（${timeout}ms），已中断（检查是否存在死循环）")
            } catch (e: StackOverflowError) {
                Result(false, "JavaScript 递归过深（栈溢出），已中断")
            } catch (t: Throwable) {
                val msg = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
                Result(false, "JavaScript 执行失败：$msg")
            } finally {
                Context.exit()
            }
        } catch (t: Throwable) {
            Result(false, "JavaScript 引擎初始化失败：${t.message ?: t.javaClass.simpleName}")
        } finally {
            deadlineNanos.remove()
        }
    }
}

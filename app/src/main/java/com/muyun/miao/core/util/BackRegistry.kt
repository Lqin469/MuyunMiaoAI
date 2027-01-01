package com.muyun.miao.core.util

/**
 * v0.3.15：页面/弹层返回栈（纯 Kotlin，可单测）。
 *
 * 应用内页面不再各自注册系统 BackHandler（多个系统回调的启用/禁用切换在键盘弹出时容易与 IME
 * 抢返回事件，导致键盘没关就先退页/清空草稿）。改为统一登记到本栈：
 *  - 只有根级 `ImeBackGuard` 注册一个始终启用的系统返回回调；
 *  - 每次按返回先判断软键盘是否可见（可见只收键盘），不可见才交给本栈；
 *  - 本栈按「后登记优先」（LIFO，等同原 BackHandler 语义）取最后一个启用的回调执行。
 */
class BackEntry {
    @Volatile var enabled: Boolean = false
    @Volatile var action: (() -> Unit)? = null
}

object BackRegistry {
    private val lock = Any()
    private val entries = ArrayList<BackEntry>()

    fun add(entry: BackEntry) {
        synchronized(lock) {
            if (!entries.contains(entry)) entries.add(entry)
        }
    }

    fun remove(entry: BackEntry) {
        synchronized(lock) { entries.remove(entry) }
    }

    /** 执行优先级最高的已启用返回回调；没有可处理的回调返回 false。 */
    fun dispatch(): Boolean {
        val target = synchronized(lock) {
            entries.lastOrNull { it.enabled && it.action != null }
        }
        val action = target?.action ?: return false
        action()
        return true
    }

    /** 仅测试使用：清空登记表。 */
    fun clearForTest() {
        synchronized(lock) { entries.clear() }
    }
}

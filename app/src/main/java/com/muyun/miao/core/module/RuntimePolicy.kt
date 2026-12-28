package com.muyun.miao.core.module

/** v0.3.00：宿主进程级安全策略快照（由 MiaoViewModel 从持久化设置同步，进程重启后重新加载）。 */
object RuntimePolicy {
    @Volatile var sharedStorageMode: SharedStorageMode = SharedStorageMode.NONE
    @Volatile var localFileAccess: Boolean = false
    @Volatile var deviceShellEnabled: Boolean = false
    @Volatile var backgroundScreenRead: Boolean = false
}

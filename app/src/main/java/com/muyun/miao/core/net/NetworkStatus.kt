package com.muyun.miao.core.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * v0.4.0：全局网络可用性监听（Wi-Fi / 移动数据互切、断网重连）。
 * 供对话流重试/续传在重试前等待网络恢复（指数退避 + 抖动由 StreamRecovery 负责）。
 */
object NetworkStatus {
    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online
    @Volatile private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val app = context.applicationContext
        val cm = runCatching { app.getSystemService(ConnectivityManager::class.java) }.getOrNull() ?: return
        _online.value = isConnected(cm)
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { _online.value = true }
                override fun onLost(network: Network) { _online.value = isConnected(cm) }
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    _online.value = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }
            })
        }
    }

    fun isOnline(): Boolean = _online.value

    /** 等待网络恢复（最多 timeoutMs）；已在线立即返回 true。 */
    suspend fun awaitOnline(timeoutMs: Long = 20_000L): Boolean {
        if (_online.value) return true
        return withTimeoutOrNull(timeoutMs) { _online.first { it } } ?: _online.value
    }

    private fun isConnected(cm: ConnectivityManager): Boolean = runCatching {
        val n = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(n) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)
}

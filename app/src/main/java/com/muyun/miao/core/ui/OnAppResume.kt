package com.muyun.miao.core.ui

import android.app.Activity
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * 应用回到前台回调（替代 Aiqyll 依赖的 lifecycle-runtime-compose `LifecycleResumeEffect`，
 * 避免新增离线环境未验证的依赖）。监听当前 Activity 的 onActivityResumed。
 */
@Composable
fun OnAppResume(onResume: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    val current by rememberUpdatedState(onResume)
    DisposableEffect(activity) {
        val app = activity?.application ?: return@DisposableEffect onDispose {}
        val callback = object : android.app.Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityResumed(a: Activity) {
                if (a === activity) current()
            }
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        }
        app.registerActivityLifecycleCallbacks(callback)
        onDispose { app.unregisterActivityLifecycleCallbacks(callback) }
    }
}


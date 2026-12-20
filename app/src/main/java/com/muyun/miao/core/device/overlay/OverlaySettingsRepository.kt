package com.muyun.miao.core.device.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.muyun.miao.core.util.FileLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private val Context.overlayDataStore by preferencesDataStore(
    name = "overlay_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

/** 悬浮窗里"显示什么/长什么样"的聚合快照：Compose 侧只订阅这一个流，避免 8 个 flow 各收集一次。 */
data class OverlayDisplaySettings(
    val showProgress: Boolean = true,
    val showThinking: Boolean = true,
    val showReply: Boolean = true,
    val showBalance: Boolean = false,
    val showModel: Boolean = false,
    val showElapsed: Boolean = true,
    /** token 消耗（本次任务累计）：V1.74 新增主功能，默认开。 */
    val showTokens: Boolean = true,
    val bubbleScale: Float = 0.85f,
    /** 气泡整体不透明度（0.4–1.0）：低于 1 时气泡半透明，能看清后面的内容。 */
    val bubbleAlpha: Float = 1.0f,
    /** 悬浮球尺寸倍率（0.6–1.4），与气泡缩放解耦 —— 允许把球单独调小。 */
    val ballScale: Float = 0.75f,
    /** 展开态自动收起秒数；0 = 不自动收起（默认）。 */
    val idleHideSeconds: Int = 0,
    val collapsed: Boolean = true,
    /** 自定义形象绝对路径；null=用 assets 里的默认形象。 */
    val avatarPath: String? = null
)

/**
 * 悬浮窗的全部可配置项（DataStore `overlay_prefs`）。
 *
 * 默认值刻意"保守可见"：总开关关、回复/思维链/进度开、余额与模型关。
 * 理由是这个悬浮窗的第一职责是"让你知道后台在干什么"，余额/模型属于附加信息，
 * 默认塞进去会把气泡撑大、也会多打一次余额接口。
 *
 * 位置与收起状态持久化：用户拖到哪、有没有收起来，重启后要沿用，否则每次都要重新摆。
 *
 * SPDX-License-Identifier: GPL-3.0-only
 * Source: Aiqyll V2.22 feature/overlay/data/OverlaySettingsRepository.kt
 * Modified: 去掉 Hilt 注解（由 MiaoServices 构造），DataStore 损坏处理改为 ReplaceFileCorruptionHandler，其余逻辑照搬。
 */
class OverlaySettingsRepository(
    private val context: Context
) {
    companion object {
        /** 默认悬浮球形象素材（v0.1.68 新设计：蓝发鲸鱼少女抱小鲸鱼，换图只需替换该素材）。 */
        const val DEFAULT_AVATAR_ASSET = "overlay/whale_girl.webp"

        /** 自定义形象目录（相对 filesDir）。 */
        const val AVATAR_DIR = "overlay"

        /** 自定义形象最长边像素：512 足够 56dp 头像，再大只是白占空间。 */
        private const val MAX_AVATAR_PX = 512

        /** 收起时机的候选值（秒）；0 表示不收起。 */
        val IDLE_HIDE_OPTIONS = listOf(0, 8, 15, 30)

        /**
         * 默认尺寸（V2.21 起改为「小型」）：
         * - 球 0.75 × 56dp ≈ 42dp，随手点得到，又不挡阅读；
         * - 气泡 0.85 × 240dp ≈ 204dp，长句换行仍在可读范围内。
         *
         * 只改默认值：用户已经调过的不覆盖（存的是绝对值，读出来有就用）。
         */
        const val DEFAULT_BALL_SCALE = 0.75f
        const val DEFAULT_BUBBLE_SCALE = 0.85f

        const val SCALE_MIN = 0.8f
        const val SCALE_MAX = 1.3f

        /** 悬浮球尺寸下限放宽到 0.6：用户要求"能调得更小"，球不承载正文，缩到 0.6 仍可点中。 */
        const val BALL_SCALE_MIN = 0.6f
        const val BALL_SCALE_MAX = 1.4f

        /** 气泡透明度下限 0.4：再低会看不清字，失去"读进度"的意义。 */
        const val BUBBLE_ALPHA_MIN = 0.4f
        const val BUBBLE_ALPHA_MAX = 1.0f
    }

    private val enabledKey = booleanPreferencesKey("enabled")
    private val showProgressKey = booleanPreferencesKey("show_progress")
    private val showThinkingKey = booleanPreferencesKey("show_thinking")
    private val showReplyKey = booleanPreferencesKey("show_reply")
    private val showBalanceKey = booleanPreferencesKey("show_balance")
    private val showModelKey = booleanPreferencesKey("show_model")
    private val showElapsedKey = booleanPreferencesKey("show_elapsed")
    private val showTokensKey = booleanPreferencesKey("show_tokens")
    private val avatarPathKey = stringPreferencesKey("avatar_path")
    private val idleHideKey = intPreferencesKey("idle_hide_seconds")
    private val bubbleScaleKey = floatPreferencesKey("bubble_scale")
    private val bubbleAlphaKey = floatPreferencesKey("bubble_alpha")
    private val ballScaleKey = floatPreferencesKey("ball_scale")
    private val positionXKey = floatPreferencesKey("position_x")
    private val positionYKey = floatPreferencesKey("position_y")
    private val collapsedKey = booleanPreferencesKey("collapsed")

    /** 位置比例语义版本标记：false/缺失 = 旧版「距顶部比例」，true = 新版「距底部比例」。 */
    private val positionAnchorKey = booleanPreferencesKey("position_bottom_anchor")

    val enabledFlow: Flow<Boolean> = context.overlayDataStore.data.map { it[enabledKey] ?: false }

    suspend fun setEnabled(enabled: Boolean) {
        context.overlayDataStore.edit { it[enabledKey] = enabled }
    }

    val avatarPathFlow: Flow<String?> = context.overlayDataStore.data.map { it[avatarPathKey] }

    suspend fun setAvatarPath(path: String?) {
        context.overlayDataStore.edit { prefs ->
            if (path == null) prefs.remove(avatarPathKey) else prefs[avatarPathKey] = path
        }
    }

    /**
     * 把历史位置从「距顶部比例」迁移到「距底部比例」，只做一次（幂等）。
     *
     * V1.75 起窗口锚点改到底部（气泡向上长、形象不动），原来的 y 比例语义反了；
     * 不迁移的话老用户升级后悬浮窗会跳到屏幕另一头。
     */
    suspend fun migratePositionToBottomAnchor() {
        context.overlayDataStore.edit { prefs ->
            if (prefs[positionAnchorKey] == true) return@edit
            val oldTopRatio = prefs[positionYKey] ?: 0.55f
            prefs[positionYKey] = OverlayWindowGeometry.topRatioToBottomRatio(oldTopRatio)
            prefs[positionAnchorKey] = true
            FileLogger.i("OverlaySettings", "悬浮窗位置语义已迁移到底部锚点: $oldTopRatio → ${prefs[positionYKey]}")
        }
    }

    val positionXFlow: Flow<Float> = context.overlayDataStore.data.map { it[positionXKey] ?: 0.02f }
    val positionYFlow: Flow<Float> = context.overlayDataStore.data.map { it[positionYKey] ?: 0.55f }

    suspend fun setPosition(x: Float, y: Float) {
        context.overlayDataStore.edit {
            it[positionXKey] = x.coerceIn(0f, 1f)
            it[positionYKey] = y.coerceIn(0f, 1f)
        }
    }

    val collapsedFlow: Flow<Boolean> = context.overlayDataStore.data.map { it[collapsedKey] ?: true }

    suspend fun setCollapsed(collapsed: Boolean) {
        context.overlayDataStore.edit { it[collapsedKey] = collapsed }
    }

    suspend fun setIdleHideSeconds(seconds: Int) {
        context.overlayDataStore.edit { it[idleHideKey] = seconds.coerceIn(0, 3600) }
    }

    suspend fun setBubbleScale(scale: Float) {
        context.overlayDataStore.edit { it[bubbleScaleKey] = scale.coerceIn(SCALE_MIN, SCALE_MAX) }
    }

    suspend fun setBubbleAlpha(alpha: Float) {
        context.overlayDataStore.edit {
            it[bubbleAlphaKey] = alpha.coerceIn(BUBBLE_ALPHA_MIN, BUBBLE_ALPHA_MAX)
        }
    }

    suspend fun setBallScale(scale: Float) {
        context.overlayDataStore.edit {
            it[ballScaleKey] = scale.coerceIn(BALL_SCALE_MIN, BALL_SCALE_MAX)
        }
    }

    suspend fun setShowProgress(value: Boolean) = editBoolean(showProgressKey, value)
    suspend fun setShowThinking(value: Boolean) = editBoolean(showThinkingKey, value)
    suspend fun setShowReply(value: Boolean) = editBoolean(showReplyKey, value)
    suspend fun setShowBalance(value: Boolean) = editBoolean(showBalanceKey, value)
    suspend fun setShowModel(value: Boolean) = editBoolean(showModelKey, value)
    suspend fun setShowElapsed(value: Boolean) = editBoolean(showElapsedKey, value)
    suspend fun setShowTokens(value: Boolean) = editBoolean(showTokensKey, value)

    private suspend fun editBoolean(
        key: androidx.datastore.preferences.core.Preferences.Key<Boolean>,
        value: Boolean
    ) {
        context.overlayDataStore.edit { it[key] = value }
    }

    /** 一次性读出全部显示项；服务与设置页都用它，避免各处默认值写重复。 */
    suspend fun displaySettings(): OverlayDisplaySettings = displayFlow.first()

    val displayFlow: Flow<OverlayDisplaySettings> = context.overlayDataStore.data.map { prefs ->
        OverlayDisplaySettings(
            showProgress = prefs[showProgressKey] ?: true,
            showThinking = prefs[showThinkingKey] ?: true,
            showReply = prefs[showReplyKey] ?: true,
            showBalance = prefs[showBalanceKey] ?: false,
            showModel = prefs[showModelKey] ?: false,
            showElapsed = prefs[showElapsedKey] ?: true,
            showTokens = prefs[showTokensKey] ?: true,
            bubbleScale = (prefs[bubbleScaleKey] ?: DEFAULT_BUBBLE_SCALE).coerceIn(SCALE_MIN, SCALE_MAX),
            bubbleAlpha = (prefs[bubbleAlphaKey] ?: 1.0f).coerceIn(BUBBLE_ALPHA_MIN, BUBBLE_ALPHA_MAX),
            ballScale = (prefs[ballScaleKey] ?: DEFAULT_BALL_SCALE).coerceIn(BALL_SCALE_MIN, BALL_SCALE_MAX),
            idleHideSeconds = prefs[idleHideKey] ?: 0,
            collapsed = prefs[collapsedKey] ?: true,
            avatarPath = prefs[avatarPathKey]
        )
    }

    /** 当前位置比例；与服务里的像素换算分开，保证旋转屏幕后仍按比例落位。 */
    val positionFlow: Flow<Pair<Float, Float>> = combine(positionXFlow, positionYFlow) { x, y -> x to y }

    /**
     * 把用户选中的图片复制进应用私有目录，返回新路径；失败返回 null（调用方提示"读取失败"）。
     *
     * 为什么必须复制而不是直接存 content:// URI：图片选择器给的 URI 授权是临时的，
     * 进程重启后大概率失效，悬浮窗会变成空白；复制成私有文件才能真正持久。
     * 顺带缩到 ≤512px 并清掉旧头像，避免 filesDir 越攒越大。
     */
    suspend fun copyAvatarFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return@runCatching null
            val scaled = scaleDown(bitmap, MAX_AVATAR_PX)
            val dir = File(context.filesDir, AVATAR_DIR).apply { mkdirs() }
            dir.listFiles()?.forEach { old ->
                if (old.name.startsWith("avatar_")) old.delete()
            }
            val target = File(dir, "avatar_${System.currentTimeMillis()}.img")
            FileOutputStream(target).use { out ->
                // CompressFormat.WEBP 在 API 30+ 被标记 deprecated（推荐 WEBP_LOSSY），
                // 但 WEBP_LOSSY 是 30 才有的常量，minSdk 26 只能用旧常量。
                @Suppress("DEPRECATION")
                scaled.compress(Bitmap.CompressFormat.WEBP, 90, out)
            }
            target.absolutePath
        }.getOrNull()
    }

    /** 等比缩放到最长边不超过 [maxPx]；本来就小的图直接返回。 */
    private fun scaleDown(source: Bitmap, maxPx: Int): Bitmap {
        val longest = maxOf(source.width, source.height)
        if (longest <= maxPx || longest == 0) return source
        val ratio = maxPx.toFloat() / longest
        val width = (source.width * ratio).toInt().coerceAtLeast(1)
        val height = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }
}

/** 是否已获得"在其他应用上层显示"权限；没有该权限时服务只保留通知，不添加窗口。 */
fun hasOverlayPermission(context: Context): Boolean = Settings.canDrawOverlays(context)

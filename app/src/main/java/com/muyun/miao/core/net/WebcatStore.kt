package com.muyun.miao.core.net

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 使用统计快照（统计页展示用）。 */
data class WebcatStatsSnapshot(
    val todayLaunches: Int = 0,
    val totalLaunches: Int = 0,
    val totalSeconds: Long = 0L,
    val lastUseDate: String = "",
) {
    /** 累计使用分钟：每次前台停留时长累加（秒级），展示时向上取整。 */
    val totalMinutes: Int
        get() = if (totalSeconds <= 0L) 0 else ((totalSeconds + 59L) / 60L).toInt()
}

/**
 * webcat 本地统计与公告去重持久化（SharedPreferences `webcat_stats`，键名统一 `stat_*` / `ann_*`）：
 * - 冷启动：进程首启计 1 次（由 WebcatManager 进程级守卫保证同进程只调一次）；
 * - 前台时长：进入后台 / 退出时结算累加（秒级）；
 * - 最近使用：最后一次冷启动日期 yyyy-MM-dd。
 */
object WebcatStore {
    private const val PREFS = "webcat_stats"

    private const val KEY_TODAY_DATE = "stat_today_date"
    private const val KEY_TODAY_LAUNCHES = "stat_today_launches"
    private const val KEY_TOTAL_LAUNCHES = "stat_total_launches"
    private const val KEY_TOTAL_SECONDS = "stat_total_seconds"
    private const val KEY_PENDING_MS = "stat_pending_ms"
    private const val KEY_LAST_USE = "stat_last_use"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun todayKey(now: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))

    /** 冷启动计数：同日累计 +1，跨天今日归零重计；累计启动 +1；最近使用更新为今天。 */
    @Synchronized
    fun recordColdStart(context: Context, now: Long = System.currentTimeMillis()) {
        val p = prefs(context)
        val today = todayKey(now)
        val storedDate = p.getString(KEY_TODAY_DATE, "") ?: ""
        val todayCount = if (storedDate == today) p.getInt(KEY_TODAY_LAUNCHES, 0) else 0
        val total = p.getInt(KEY_TOTAL_LAUNCHES, 0)
        p.edit()
            .putString(KEY_TODAY_DATE, today)
            .putInt(KEY_TODAY_LAUNCHES, todayCount + 1)
            .putInt(KEY_TOTAL_LAUNCHES, total + 1)
            .putString(KEY_LAST_USE, today)
            .apply()
    }

    /** 前台时长结算（毫秒累计，满 1 秒入账，余数保留）。 */
    @Synchronized
    fun addForegroundMillis(context: Context, deltaMs: Long) {
        if (deltaMs <= 0L) return
        // 单次最多结算 24 小时，避免异常时钟把时长写夸张
        val safe = deltaMs.coerceAtMost(24L * 60 * 60 * 1000)
        val p = prefs(context)
        val pending = p.getLong(KEY_PENDING_MS, 0L) + safe
        val addSeconds = pending / 1000L
        val remain = pending % 1000L
        val total = p.getLong(KEY_TOTAL_SECONDS, 0L) + addSeconds
        p.edit()
            .putLong(KEY_TOTAL_SECONDS, total)
            .putLong(KEY_PENDING_MS, remain)
            .apply()
    }

    @Synchronized
    fun snapshot(context: Context, now: Long = System.currentTimeMillis()): WebcatStatsSnapshot {
        val p = prefs(context)
        val today = todayKey(now)
        val storedDate = p.getString(KEY_TODAY_DATE, "") ?: ""
        val todayCount = if (storedDate == today) p.getInt(KEY_TODAY_LAUNCHES, 0) else 0
        val last = p.getString(KEY_LAST_USE, "") ?: ""
        return WebcatStatsSnapshot(
            todayLaunches = todayCount,
            totalLaunches = p.getInt(KEY_TOTAL_LAUNCHES, 0),
            totalSeconds = p.getLong(KEY_TOTAL_SECONDS, 0L),
            lastUseDate = last,
        )
    }

    // ---------------- 公告去重（ann_ver_<appId> / ann_shown_<appId>_<version>） ----------------

    private fun annVerKey() = "ann_ver_${WebcatConfig.APP_ID}"
    private fun annShownKey(version: Int) = "ann_shown_${WebcatConfig.APP_ID}_$version"

    @Synchronized
    fun isAnnounceShown(context: Context, version: Int): Boolean {
        if (version <= 0) return false
        return prefs(context).getBoolean(annShownKey(version), false)
    }

    @Synchronized
    fun lastAnnounceVersion(context: Context): Int =
        prefs(context).getInt(annVerKey(), 0)

    /** 标记某版本公告已弹出（同时抬高 ann_ver 记录）。 */
    @Synchronized
    fun markAnnounceShown(context: Context, version: Int) {
        val p = prefs(context)
        val editor = p.edit()
        if (version > 0) {
            editor.putBoolean(annShownKey(version), true)
            if (version > p.getInt(annVerKey(), 0)) editor.putInt(annVerKey(), version)
        }
        editor.apply()
    }

    /** 供统计页/调试读取当前是否处于「已弹出版本」。 */
    @Synchronized
    fun shouldShowAnnounce(context: Context, announce: WebcatAnnounce): Boolean {
        if (!announce.enabled || announce.blank) return false
        if (announce.oneShot) {
            if (announce.version <= 0) return true
            if (isAnnounceShown(context, announce.version)) return false
            return announce.version > lastAnnounceVersion(context) || lastAnnounceVersion(context) == 0
        }
        // oneShot=false：version > 0 每次启动都弹；version 缺省时不做去重（每次也弹）
        return true
    }
}

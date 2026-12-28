package com.lockout.app.data.prefs

import android.content.Context
import java.time.DayOfWeek

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("lockout_prefs", Context.MODE_PRIVATE)

    var onboardingCompleted: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING_DONE, value).apply()

    var settingsDayOfWeek: DayOfWeek
        get() {
            val value = prefs.getInt(KEY_SETTINGS_DAY, DayOfWeek.SUNDAY.value)
            return runCatching { DayOfWeek.of(value) }.getOrDefault(DayOfWeek.SUNDAY)
        }
        set(value) = prefs.edit().putInt(KEY_SETTINGS_DAY, value.value).apply()

    var lastPruneEpochDay: Long
        get() = prefs.getLong(KEY_LAST_PRUNE_DAY, -1L)
        set(value) = prefs.edit().putLong(KEY_LAST_PRUNE_DAY, value).apply()

    // Tamper-resistant clock anchor
    var effectiveEpochDay: Long
        get() = prefs.getLong(KEY_EFFECTIVE_EPOCH_DAY, -1L)
        set(value) = prefs.edit().putLong(KEY_EFFECTIVE_EPOCH_DAY, value).apply()

    var anchorWallMs: Long
        get() = prefs.getLong(KEY_ANCHOR_WALL_MS, -1L)
        set(value) = prefs.edit().putLong(KEY_ANCHOR_WALL_MS, value).apply()

    var anchorElapsedMs: Long
        get() = prefs.getLong(KEY_ANCHOR_ELAPSED_MS, -1L)
        set(value) = prefs.edit().putLong(KEY_ANCHOR_ELAPSED_MS, value).apply()

    var anchorZoneId: String?
        get() = prefs.getString(KEY_ANCHOR_ZONE_ID, null)
        set(value) = prefs.edit().putString(KEY_ANCHOR_ZONE_ID, value).apply()

    // Bedtime settings
    var bedtimeEnabled: Boolean
        get() = prefs.getBoolean(KEY_BEDTIME_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_BEDTIME_ENABLED, value).apply()

    var bedtimeStartMinute: Int
        get() = prefs.getInt(KEY_BEDTIME_START_MIN, 22 * 60) // 22:00
        set(value) = prefs.edit().putInt(KEY_BEDTIME_START_MIN, value).apply()

    var bedtimeEndMinute: Int
        get() = prefs.getInt(KEY_BEDTIME_END_MIN, 7 * 60) // 07:00
        set(value) = prefs.edit().putInt(KEY_BEDTIME_END_MIN, value).apply()

    // Auto limits
    var autoLimitsEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_LIMITS_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_LIMITS_ENABLED, value).apply()

    var autoLimitCutPercent: Int
        get() = prefs.getInt(KEY_AUTO_LIMIT_CUT_PCT, 20)
        set(value) = prefs.edit().putInt(KEY_AUTO_LIMIT_CUT_PCT, value).apply()

    var lastAutoLimitEpochDay: Long
        get() = prefs.getLong(KEY_LAST_AUTO_LIMIT_DAY, -1L)
        set(value) = prefs.edit().putLong(KEY_LAST_AUTO_LIMIT_DAY, value).apply()

    var lastAutoReduceRolloverEpochDay: Long
        get() = prefs.getLong(KEY_LAST_AUTO_REDUCE_ROLLOVER_DAY, -1L)
        set(value) = prefs.edit().putLong(KEY_LAST_AUTO_REDUCE_ROLLOVER_DAY, value).apply()

    // Themes
    var themeMode: ThemeMode
        get() {
            val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
            return runCatching { ThemeMode.valueOf(raw ?: ThemeMode.SYSTEM.name) }
                .getOrDefault(ThemeMode.SYSTEM)
        }
        set(value) = prefs.edit().putString(KEY_THEME_MODE, value.name).apply()

    var useMaterialYou: Boolean
        get() = prefs.getBoolean(KEY_MATERIAL_YOU, false)
        set(value) = prefs.edit().putBoolean(KEY_MATERIAL_YOU, value).apply()

    var accentColorArgb: Long
        get() = prefs.getLong(KEY_ACCENT_COLOR, 0xFFC8FF4DL)
        set(value) = prefs.edit().putLong(KEY_ACCENT_COLOR, value).apply()

    // Debug-only temporary unlock
    var debugUnlockAllUntilElapsedMs: Long
        get() = prefs.getLong(KEY_DEBUG_UNLOCK_UNTIL, 0L)
        set(value) = prefs.edit().putLong(KEY_DEBUG_UNLOCK_UNTIL, value).apply()

    // Daily / Weekly summary tracking
    var lastDailyReportEpochDay: Long
        get() = prefs.getLong(KEY_LAST_DAILY_REPORT_DAY, -1L)
        set(value) = prefs.edit().putLong(KEY_LAST_DAILY_REPORT_DAY, value).apply()

    var lastWeeklyReportEpochDay: Long
        get() = prefs.getLong(KEY_LAST_WEEKLY_REPORT_DAY, -1L)
        set(value) = prefs.edit().putLong(KEY_LAST_WEEKLY_REPORT_DAY, value).apply()

    // New options: Pause before opening, Ask why, Protection check
    var pauseBeforeOpenEnabled: Boolean
        get() = prefs.getBoolean(KEY_PAUSE_BEFORE_OPEN, false)
        set(value) = prefs.edit().putBoolean(KEY_PAUSE_BEFORE_OPEN, value).apply()

    var pauseDurationSeconds: Int
        get() = prefs.getInt(KEY_PAUSE_DURATION_SEC, 6).coerceIn(3, 60)
        set(value) = prefs.edit().putInt(KEY_PAUSE_DURATION_SEC, value.coerceIn(3, 60)).apply()

    var askWhyEnabled: Boolean
        get() = prefs.getBoolean(KEY_ASK_WHY, false)
        set(value) = prefs.edit().putBoolean(KEY_ASK_WHY, value).apply()

    var protectionCheckEnabled: Boolean
        get() = prefs.getBoolean(KEY_PROTECTION_CHECK, true)
        set(value) = prefs.edit().putBoolean(KEY_PROTECTION_CHECK, value).apply()

    // Toggle to show/hide Auto reduce UI on app & group sheets (off by default for simplicity)
    var showAutoReduceOption: Boolean
        get() = prefs.getBoolean(KEY_SHOW_AUTO_REDUCE, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_AUTO_REDUCE, value).apply()

    companion object {
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_SETTINGS_DAY = "settings_day"
        private const val KEY_LAST_PRUNE_DAY = "last_prune_day"
        private const val KEY_EFFECTIVE_EPOCH_DAY = "effective_epoch_day"
        private const val KEY_ANCHOR_WALL_MS = "anchor_wall_ms"
        private const val KEY_ANCHOR_ELAPSED_MS = "anchor_elapsed_ms"
        private const val KEY_ANCHOR_ZONE_ID = "anchor_zone_id"
        private const val KEY_BEDTIME_ENABLED = "bedtime_enabled"
        private const val KEY_BEDTIME_START_MIN = "bedtime_start_min"
        private const val KEY_BEDTIME_END_MIN = "bedtime_end_min"
        private const val KEY_AUTO_LIMITS_ENABLED = "auto_limits_enabled"
        private const val KEY_AUTO_LIMIT_CUT_PCT = "auto_limit_cut_pct"
        private const val KEY_LAST_AUTO_LIMIT_DAY = "last_auto_limit_day"
        private const val KEY_LAST_AUTO_REDUCE_ROLLOVER_DAY = "last_auto_reduce_rollover_day"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_MATERIAL_YOU = "material_you"
        private const val KEY_ACCENT_COLOR = "accent_color"
        private const val KEY_DEBUG_UNLOCK_UNTIL = "debug_unlock_until"
        private const val KEY_LAST_DAILY_REPORT_DAY = "last_daily_report_day"
        private const val KEY_LAST_WEEKLY_REPORT_DAY = "last_weekly_report_day"
        private const val KEY_PAUSE_BEFORE_OPEN = "pause_before_open"
        private const val KEY_PAUSE_DURATION_SEC = "pause_duration_sec"
        private const val KEY_ASK_WHY = "ask_why"
        private const val KEY_PROTECTION_CHECK = "protection_check"
        private const val KEY_SHOW_AUTO_REDUCE = "show_auto_reduce"
    }
}

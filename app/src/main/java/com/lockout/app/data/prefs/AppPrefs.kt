package com.lockout.app.data.prefs

import android.content.Context
import java.time.DayOfWeek

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

enum class ThemePreset(val label: String) {
    ELECTRIC_LIME("Electric Lime"),
    NEON_VIOLET("Neon Violet"),
    SOLAR_EMBER("Solar Ember"),
    OCEAN_CYAN("Ocean Cyan"),
    ROSE_PULSE("Rose Pulse"),
    OLED_MONO("Pure OLED")
}

enum class CardBorderStyle(val label: String) {
    HAIRLINE("Hairline"),
    FLAT("Flat"),
    GLOW("Accent glow")
}

enum class CardCornerStyle(val label: String, val dpValue: Int) {
    COMPACT("Compact", 14),
    STANDARD("Standard", 22),
    SOFT("Soft", 28)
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

    var clockTampered: Boolean
        get() = prefs.getBoolean(KEY_CLOCK_TAMPERED, false)
        set(value) = prefs.edit().putBoolean(KEY_CLOCK_TAMPERED, value).apply()

    var clockTamperedEpochDay: Long
        get() = prefs.getLong(KEY_CLOCK_TAMPERED_DAY, -1L)
        set(value) = prefs.edit().putLong(KEY_CLOCK_TAMPERED_DAY, value).apply()

    var clockSpoofOffsetMs: Long
        get() = prefs.getLong(KEY_CLOCK_SPOOF_OFFSET, 0L)
        set(value) = prefs.edit().putLong(KEY_CLOCK_SPOOF_OFFSET, value).apply()

    // TEMP testing mode (tracked in CLEANUP_LIST.md; remove before final lock-down)
    var tempDevMenuUnlocked: Boolean
        get() = prefs.getBoolean(KEY_TEMP_DEV_MENU, false)
        set(value) = prefs.edit().putBoolean(KEY_TEMP_DEV_MENU, value).apply()
    // Fake day offset for testing
    var debugDayOffset: Int
        get() = prefs.getInt(KEY_DEBUG_DAY_OFFSET, 0)
        set(value) = prefs.edit().putInt(KEY_DEBUG_DAY_OFFSET, value).apply()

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

    var themePreset: ThemePreset
        get() {
            val raw = prefs.getString(KEY_THEME_PRESET, ThemePreset.ELECTRIC_LIME.name)
            return runCatching { ThemePreset.valueOf(raw ?: ThemePreset.ELECTRIC_LIME.name) }
                .getOrDefault(ThemePreset.ELECTRIC_LIME)
        }
        set(value) = prefs.edit().putString(KEY_THEME_PRESET, value.name).apply()

    var cardBorderStyle: CardBorderStyle
        get() {
            val raw = prefs.getString(KEY_CARD_BORDER_STYLE, CardBorderStyle.HAIRLINE.name)
            return runCatching { CardBorderStyle.valueOf(raw ?: CardBorderStyle.HAIRLINE.name) }
                .getOrDefault(CardBorderStyle.HAIRLINE)
        }
        set(value) = prefs.edit().putString(KEY_CARD_BORDER_STYLE, value.name).apply()

    var cardCornerStyle: CardCornerStyle
        get() {
            val raw = prefs.getString(KEY_CARD_CORNER_STYLE, CardCornerStyle.STANDARD.name)
            return runCatching { CardCornerStyle.valueOf(raw ?: CardCornerStyle.STANDARD.name) }
                .getOrDefault(CardCornerStyle.STANDARD)
        }
        set(value) = prefs.edit().putString(KEY_CARD_CORNER_STYLE, value.name).apply()

    var use24HourClock: Boolean
        get() = prefs.getBoolean(KEY_USE_24H_CLOCK, false)
        set(value) = prefs.edit().putBoolean(KEY_USE_24H_CLOCK, value).apply()

    var usageReplaySchemaVersion: Int
        get() = prefs.getInt(KEY_USAGE_REPLAY_VERSION, 1)
        set(value) = prefs.edit().putInt(KEY_USAGE_REPLAY_VERSION, value).apply()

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

    // R4: Health screen telemetry
    var lastHeartbeatElapsedMs: Long
        get() = prefs.getLong(KEY_LAST_HEARTBEAT_ELAPSED, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_HEARTBEAT_ELAPSED, value).apply()

    var lastHeartbeatEpochMs: Long
        get() = prefs.getLong(KEY_LAST_HEARTBEAT_EPOCH, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_HEARTBEAT_EPOCH, value).apply()

    var lastLockFiredEpochMs: Long
        get() = prefs.getLong(KEY_LAST_LOCK_FIRED_EPOCH, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_LOCK_FIRED_EPOCH, value).apply()

    var lastLockFiredPkg: String
        get() = prefs.getString(KEY_LAST_LOCK_FIRED_PKG, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_LAST_LOCK_FIRED_PKG, value).apply()

    // A2–A9: Device Owner & Friend Code
    var doWarningAcknowledged: Boolean
        get() = prefs.getBoolean(KEY_DO_WARNING_ACK, false)
        set(value) = prefs.edit().putBoolean(KEY_DO_WARNING_ACK, value).apply()

    var doRestrictionsEnabled: Boolean
        get() = prefs.getBoolean(KEY_DO_RESTRICTIONS, false)
        set(value) = prefs.edit().putBoolean(KEY_DO_RESTRICTIONS, value).apply()

    var doBlockDebuggingEnabled: Boolean
        get() = prefs.getBoolean(KEY_DO_BLOCK_DEBUG, false)
        set(value) = prefs.edit().putBoolean(KEY_DO_BLOCK_DEBUG, value).apply()

    var friendCodeSaltHex: String
        get() = prefs.getString(KEY_FRIEND_SALT, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_FRIEND_SALT, value).apply()

    var friendCodeHashHex: String
        get() = prefs.getString(KEY_FRIEND_HASH, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_FRIEND_HASH, value).apply()

    // F1: Focus Now (non-cancellable)
    var focusActiveUntilElapsedMs: Long
        get() = prefs.getLong(KEY_FOCUS_UNTIL_ELAPSED, 0L)
        set(value) = prefs.edit().putLong(KEY_FOCUS_UNTIL_ELAPSED, value).apply()

    var focusActiveUntilWallMs: Long
        get() = prefs.getLong(KEY_FOCUS_UNTIL_WALL, 0L)
        set(value) = prefs.edit().putLong(KEY_FOCUS_UNTIL_WALL, value).apply()

    var focusGroupIdsCsv: String
        get() = prefs.getString(KEY_FOCUS_GROUPS, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_FOCUS_GROUPS, value).apply()

    var focusLabel: String
        get() = prefs.getString(KEY_FOCUS_LABEL, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_FOCUS_LABEL, value).apply()

    // F3: Morning lock (after first unlock of day)
    var morningLockEnabled: Boolean
        get() = prefs.getBoolean(KEY_MORNING_LOCK_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_MORNING_LOCK_ENABLED, value).apply()

    var morningLockMinutes: Int
        get() = prefs.getInt(KEY_MORNING_LOCK_MINUTES, 45).coerceIn(5, 180)
        set(value) = prefs.edit().putInt(KEY_MORNING_LOCK_MINUTES, value.coerceIn(5, 180)).apply()

    var morningLockPackagesCsv: String
        get() = prefs.getString(KEY_MORNING_LOCK_PKGS, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_MORNING_LOCK_PKGS, value).apply()

    var firstUnlockEpochDay: Long
        get() = prefs.getLong(KEY_FIRST_UNLOCK_DAY, -1L)
        set(value) = prefs.edit().putLong(KEY_FIRST_UNLOCK_DAY, value).apply()

    var firstUnlockElapsedMs: Long
        get() = prefs.getLong(KEY_FIRST_UNLOCK_ELAPSED, 0L)
        set(value) = prefs.edit().putLong(KEY_FIRST_UNLOCK_ELAPSED, value).apply()

    var firstUnlockWallMs: Long
        get() = prefs.getLong(KEY_FIRST_UNLOCK_WALL, 0L)
        set(value) = prefs.edit().putLong(KEY_FIRST_UNLOCK_WALL, value).apply()

    // F4: Total daily budget across all limited apps (0 = off)
    var totalDailyBudgetMinutes: Int
        get() = prefs.getInt(KEY_TOTAL_BUDGET_MIN, 0).coerceAtLeast(0)
        set(value) = prefs.edit().putInt(KEY_TOTAL_BUDGET_MIN, value.coerceAtLeast(0)).apply()

    // F5/F6: Growing pause & Pick-your-time
    var growingPauseEnabled: Boolean
        get() = prefs.getBoolean(KEY_GROWING_PAUSE, false)
        set(value) = prefs.edit().putBoolean(KEY_GROWING_PAUSE, value).apply()

    var pickYourTimeEnabled: Boolean
        get() = prefs.getBoolean(KEY_PICK_YOUR_TIME, false)
        set(value) = prefs.edit().putBoolean(KEY_PICK_YOUR_TIME, value).apply()

    var pauseOpenCountDay: Long
        get() = prefs.getLong(KEY_PAUSE_COUNT_DAY, -1L)
        set(value) = prefs.edit().putLong(KEY_PAUSE_COUNT_DAY, value).apply()

    var pauseOpenCountsCsv: String
        get() = prefs.getString(KEY_PAUSE_COUNTS_CSV, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_PAUSE_COUNTS_CSV, value).apply()

    var pickTimePkg: String
        get() = prefs.getString(KEY_PICK_TIME_PKG, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_PICK_TIME_PKG, value).apply()

    var pickTimeExpiresElapsedMs: Long
        get() = prefs.getLong(KEY_PICK_TIME_UNTIL_ELAPSED, 0L)
        set(value) = prefs.edit().putLong(KEY_PICK_TIME_UNTIL_ELAPSED, value).apply()

    // F7: New app quarantine until Settings Day
    var newAppQuarantineEnabled: Boolean
        get() = prefs.getBoolean(KEY_NEW_APP_QUARANTINE, false)
        set(value) = prefs.edit().putBoolean(KEY_NEW_APP_QUARANTINE, value).apply()

    // F9: Grayscale near limit (needs WRITE_SECURE_SETTINGS via ADB)
    var grayscaleNearLimitEnabled: Boolean
        get() = prefs.getBoolean(KEY_GRAYSCALE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_GRAYSCALE_ENABLED, value).apply()

    var grayscaleActiveByUs: Boolean
        get() = prefs.getBoolean(KEY_GRAYSCALE_ACTIVE_BY_US, false)
        set(value) = prefs.edit().putBoolean(KEY_GRAYSCALE_ACTIVE_BY_US, value).apply()

    var grayscalePrevEnabled: Int
        get() = prefs.getInt(KEY_GRAYSCALE_PREV_ENABLED, -1)
        set(value) = prefs.edit().putInt(KEY_GRAYSCALE_PREV_ENABLED, value).apply()

    var grayscalePrevMode: Int
        get() = prefs.getInt(KEY_GRAYSCALE_PREV_MODE, -1)
        set(value) = prefs.edit().putInt(KEY_GRAYSCALE_PREV_MODE, value).apply()

    // D2: Daily screen time goal (0 = unset)
    var dailyGoalMinutes: Int
        get() = prefs.getInt(KEY_DAILY_GOAL_MIN, 0).coerceAtLeast(0)
        set(value) = prefs.edit().putInt(KEY_DAILY_GOAL_MIN, value.coerceAtLeast(0)).apply()

    companion object {
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_SETTINGS_DAY = "settings_day"
        private const val KEY_LAST_PRUNE_DAY = "last_prune_day"
        private const val KEY_EFFECTIVE_EPOCH_DAY = "effective_epoch_day"
        private const val KEY_ANCHOR_WALL_MS = "anchor_wall_ms"
        private const val KEY_ANCHOR_ELAPSED_MS = "anchor_elapsed_ms"
        private const val KEY_ANCHOR_ZONE_ID = "anchor_zone_id"
        private const val KEY_CLOCK_TAMPERED = "clock_tampered"
        private const val KEY_CLOCK_TAMPERED_DAY = "clock_tampered_day"
        private const val KEY_CLOCK_SPOOF_OFFSET = "clock_spoof_offset"
        private const val KEY_DEBUG_DAY_OFFSET = "debug_day_offset"
        private const val KEY_TEMP_DEV_MENU = "temp_dev_menu"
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
        private const val KEY_THEME_PRESET = "theme_preset"
        private const val KEY_CARD_BORDER_STYLE = "card_border_style"
        private const val KEY_CARD_CORNER_STYLE = "card_corner_style"
        private const val KEY_USE_24H_CLOCK = "use_24h_clock"
        private const val KEY_USAGE_REPLAY_VERSION = "usage_replay_version"
        private const val KEY_DEBUG_UNLOCK_UNTIL = "debug_unlock_until"
        private const val KEY_LAST_DAILY_REPORT_DAY = "last_daily_report_day"
        private const val KEY_LAST_WEEKLY_REPORT_DAY = "last_weekly_report_day"
        private const val KEY_PAUSE_BEFORE_OPEN = "pause_before_open"
        private const val KEY_PAUSE_DURATION_SEC = "pause_duration_sec"
        private const val KEY_ASK_WHY = "ask_why"
        private const val KEY_PROTECTION_CHECK = "protection_check"
        private const val KEY_SHOW_AUTO_REDUCE = "show_auto_reduce"
        private const val KEY_LAST_HEARTBEAT_ELAPSED = "last_hb_elapsed"
        private const val KEY_LAST_HEARTBEAT_EPOCH = "last_hb_epoch"
        private const val KEY_LAST_LOCK_FIRED_EPOCH = "last_lock_epoch"
        private const val KEY_LAST_LOCK_FIRED_PKG = "last_lock_pkg"
        private const val KEY_DO_WARNING_ACK = "do_warning_ack"
        private const val KEY_DO_RESTRICTIONS = "do_restrictions"
        private const val KEY_DO_BLOCK_DEBUG = "do_block_debug"
        private const val KEY_FRIEND_SALT = "friend_salt"
        private const val KEY_FRIEND_HASH = "friend_hash"
        private const val KEY_FOCUS_UNTIL_ELAPSED = "focus_until_elapsed"
        private const val KEY_FOCUS_UNTIL_WALL = "focus_until_wall"
        private const val KEY_FOCUS_GROUPS = "focus_groups"
        private const val KEY_FOCUS_LABEL = "focus_label"
        private const val KEY_MORNING_LOCK_ENABLED = "morning_lock_enabled"
        private const val KEY_MORNING_LOCK_MINUTES = "morning_lock_minutes"
        private const val KEY_MORNING_LOCK_PKGS = "morning_lock_pkgs"
        private const val KEY_FIRST_UNLOCK_DAY = "first_unlock_day"
        private const val KEY_FIRST_UNLOCK_ELAPSED = "first_unlock_elapsed"
        private const val KEY_FIRST_UNLOCK_WALL = "first_unlock_wall"
        private const val KEY_TOTAL_BUDGET_MIN = "total_budget_min"
        private const val KEY_GROWING_PAUSE = "growing_pause"
        private const val KEY_PICK_YOUR_TIME = "pick_your_time"
        private const val KEY_PAUSE_COUNT_DAY = "pause_count_day"
        private const val KEY_PAUSE_COUNTS_CSV = "pause_counts_csv"
        private const val KEY_PICK_TIME_PKG = "pick_time_pkg"
        private const val KEY_PICK_TIME_UNTIL_ELAPSED = "pick_time_until_elapsed"
        private const val KEY_NEW_APP_QUARANTINE = "new_app_quarantine"
        private const val KEY_GRAYSCALE_ENABLED = "grayscale_enabled"
        private const val KEY_GRAYSCALE_ACTIVE_BY_US = "grayscale_active_by_us"
        private const val KEY_GRAYSCALE_PREV_ENABLED = "grayscale_prev_enabled"
        private const val KEY_GRAYSCALE_PREV_MODE = "grayscale_prev_mode"
        private const val KEY_DAILY_GOAL_MIN = "daily_goal_min"
    }
}

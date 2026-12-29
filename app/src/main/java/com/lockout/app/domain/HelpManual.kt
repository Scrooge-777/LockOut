package com.lockout.app.domain

data class HelpEntry(
    val id: String,
    val category: String,
    val title: String,
    val summary: String,
    val details: String
)

/**
 * Fully offline User manual covering all 9 required topics.
 * Always readable in Settings > User manual even when Settings Day is locked.
 */
object HelpManual {

    val categories: List<String> = listOf(
        "All",
        "Setup",
        "Limits",
        "Locking",
        "Stats",
        "Help"
    )

    val entries: List<HelpEntry> = listOf(
        HelpEntry(
            id = "permissions_setup",
            category = "Setup",
            title = "Permissions setup",
            summary = "Grant Usage Access, Overlay, Accessibility, Notifications, Admin & OEM Battery.",
            details = "Usage Access tracks on-screen time (required). Display Over Apps draws the 30s warning countdown. Accessibility enforces instant lock, website blocking, multi-window checks, and anti-bypass across Samsung, Xiaomi, Oppo/Realme, OnePlus, Vivo, Huawei, and stock Android. Notification Access hides locked-app alerts. Device Admin makes uninstalling harder. On MIUI/HyperOS, ColorOS, FuntouchOS, and EMUI also allow Autostart, Unrestricted battery, and Display pop-up windows in background."
        ),
        HelpEntry(
            id = "app_group_limits",
            category = "Limits",
            title = "App and group limits",
            summary = "Single-app daily limits and shared group pools — whichever hits first locks.",
            details = "Set daily limits per app with presets, -5/+5 (long-press to repeat), or tap-to-type. Group apps like Social or Video under one shared daily timer. Today, Limits, Edit all limits, the Limit sheet, and the widget all read one source of truth (EffectiveLimitResolver)."
        ),
        HelpEntry(
            id = "pass_15_min",
            category = "Locking",
            title = "15-minute pass",
            summary = "One 15-minute pass per app per day; no second pass or bedtime override.",
            details = "When locked by a time, group, open, or session limit (never during bedtime), you can use one 15-minute pass per app per day. It uses monotonic elapsedRealtime so changing the clock or rebooting cannot extend it. Foreground usage during the pass is still counted honestly in today's total."
        ),
        HelpEntry(
            id = "lock_screen",
            category = "Locking",
            title = "Lock screen",
            summary = "Full-screen block showing unlock countdown and today's usage.",
            details = "The 30-second warning starts 30s BEFORE the limit (or counts down only what remains if less than 30s is left), then locks right at the limit with zero extra grace. The lock screen blocks screenshots (FLAG_SECURE) and Back, and shows a live HH:MM:SS unlock countdown. Tap Close app to go home."
        ),
        HelpEntry(
            id = "loosening_day",
            category = "Limits",
            title = "Loosening day",
            summary = "Loosening, removing limits, and restoring backups open once a week.",
            details = "Tightening or adding any restriction works any day — including daily limit, open limit, session, cooldown, bedtime, websites, and Auto reduce. Raising a limit, turning off a restriction, deleting a group, or restoring a backup only works on your chosen loosening day (Settings Day), and looser limits take effect the next day."
        ),
        HelpEntry(
            id = "auto_reduce_limits",
            category = "Limits",
            title = "Auto reduce and auto limits",
            summary = "Steps down daily limits automatically at midnight down to a minimum.",
            details = "Enable Auto reduce per app or group, pick Daily or Weekly, choose a step (1m, 5m, or 10m), and set a minimum floor. Reductions apply once at midnight (never mid-day), even if the phone was off for days. You get a reminder notification the day before."
        ),
        HelpEntry(
            id = "open_cooldown_bedtime",
            category = "Limits",
            title = "Open limit, cooldown and bedtime",
            summary = "Cap daily opens, enforce sitting breaks, and lock apps overnight.",
            details = "In More options on any app sheet, set a daily open limit (merged across 3s quick returns and ignoring keyboards/overlays), a per-sitting session limit + cooldown, a bedtime switch, and blocked websites (Chrome, Brave, Samsung Internet, Firefox, Edge, Opera, DuckDuckGo). Bedtime disables the 15-minute pass."
        ),
        HelpEntry(
            id = "streaks_reports_backup",
            category = "Stats",
            title = "Streaks, reports and backup",
            summary = "13-month totals, 30-day hourly detail, Time Saved, streaks & JSON backup.",
            details = "Daily totals are kept for 13 months (395 days). Per-app hourly detail for the 7×24 heatmap is kept for 30 days. Stats compares limited apps against their prior 7-day average baseline to calculate Saved (negative values count as 0m). Export JSON backups anytime; restore opens only on Settings Day."
        ),
        HelpEntry(
            id = "breakdown_page",
            category = "Stats",
            title = "Screen time breakdown",
            summary = "Tap the Today ring card for weekly bars, goal gauge, heatmap & insights.",
            details = "Tapping a ring slice or legend row previews that app inside the ring. Tapping the ring card itself opens Breakdown: week selector, daily goal half-circle gauge, 7×24 hourly heatmap (0, 1–15, 15–30, 30–45, 45–60 min), top 3 apps, biggest category shift vs 3-week average, monthly trend line (shown only once 14+ real days exist), and weakest hour shortcut to create a schedule."
        ),
        HelpEntry(
            id = "focus_and_rules",
            category = "Limits",
            title = "Focus Now, schedules & friction",
            summary = "Non-cancellable Focus Now, Exam week templates, Morning lock, Budget, Pause & Quarantine.",
            details = "Open Settings → Focus & extra rules (or Today → Focus & rules): Focus Now locks chosen groups for 15–120m with no cancel. Schedules add weekday blocks including Class, Study, and Exam week. Morning lock holds limited apps for 45m after first unlock. Total daily budget caps combined limited-app time. Growing pause escalates 10s → 20s → 40s → 60s with Close app as the main button. Pick-your-time lets you choose 2, 5, or 10m on open. New app quarantine locks new non-essential apps until Settings Day. Do this instead tasks show on Lock and Pause screens. Grayscale near limit requires optional ADB permission WRITE_SECURE_SETTINGS and always restores colour on exit, crash, and reboot."
        ),
        HelpEntry(
            id = "device_owner_protection",
            category = "Help",
            title = "Device Owner, Friend Code & remaining bypasses",
            summary = "Optional OS-level uninstall lock, safe removal & honest limits.",
            details = "In Settings → Strict protection, you can optionally enable Device Owner via ADB (no factory reset required, but remove Google/Samsung accounts temporarily and re-add right after). Back up your release signing key (.jks) first — without it you cannot update LockOut while Device Owner is active. Samsung Secure Folder, Dual Messenger, Samsung Pass, and Find My Mobile may be affected. When active, LockOut blocks uninstall, force-stop/clear data (API 30+), Safe Mode, Settings factory reset, and date/time change; USB debugging block is OFF by default. Remove Device Owner works on Settings Day or with an optional Friend Code (stored only as a salted SHA-256 hash). Remaining bypasses: recovery-mode factory reset, ADB when debugging is allowed, separately created Knox/Secure Folder profiles, and OS-level bugs."
        ),
        HelpEntry(
            id = "health_screen",
            category = "Help",
            title = "Protection health",
            summary = "Live heartbeat, last lock fired, OEM battery/Autostart & Fix buttons.",
            details = "Open Settings → Protection health (or tap Fix on Today's warning card) to see every permission, last engine heartbeat timestamp, last lock fired, phone-specific battery & Autostart status, notification permission, Device Owner state, and one-tap Fix links."
        ),
        HelpEntry(
            id = "troubleshooting",
            category = "Help",
            title = "Troubleshooting",
            summary = "Restricted settings, Samsung/MIUI/ColorOS battery sleep, force-stop & OS limits.",
            details = "If Accessibility or Notification Access is greyed out on Android 13+, open App Info → 3-dot menu → Allow restricted settings. Keep Battery set to Unrestricted on Samsung Device Care / Android, and on Xiaomi (MIUI/HyperOS), Oppo/Realme (ColorOS), OnePlus, Vivo, or Huawei also enable Autostart, Display pop-up windows in background, and lock LockOut in Recents. Note: Android disables non-root services after an OS force-stop until LockOut is reopened; Safe Mode, ADB force-stop/uninstall, Secure Folder, and Dual Messenger cannot be blocked without Device Owner (DPC)."
        )
    )

    fun filter(query: String, category: String = "All"): List<HelpEntry> {
        val catFiltered = if (category == "All") entries else entries.filter { it.category.equals(category, ignoreCase = true) }
        val terms = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (terms.isEmpty()) return catFiltered
        return catFiltered.filter { entry ->
            val haystack = "${entry.title} ${entry.category} ${entry.summary} ${entry.details}".lowercase()
            terms.all { it in haystack }
        }
    }
}

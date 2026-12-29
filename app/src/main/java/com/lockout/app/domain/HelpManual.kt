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
            summary = "Turn on Usage Access, Overlay, Accessibility, Battery, Notifications & Admin.",
            details = "Usage Access measures screen time (required). Display Over Apps shows the 30s warning countdown. Accessibility enforces instant lock, website blocking, split-screen detection, and Settings protection across phones. Notification Access hides alerts from locked apps. Device Admin makes uninstalling harder. On Xiaomi, Oppo, OnePlus, Vivo, or Huawei phones, also turn on Autostart, Unrestricted battery, and background pop-ups."
        ),
        HelpEntry(
            id = "app_group_limits",
            category = "Limits",
            title = "App and group limits",
            summary = "Limit individual apps or group them under one shared timer.",
            details = "Pick a daily limit with presets, -5/+5 buttons, or tap the time to type it. Groups like Social or Video share one daily pool — whichever limit hits first locks the app."
        ),
        HelpEntry(
            id = "pass_15_min",
            category = "Locking",
            title = "15-minute pass",
            summary = "One 15-minute pass per app per day (off during bedtime).",
            details = "When an app hits its daily, group, open, or session limit (never during 15-minute bedtime lock), you can take one 15-minute pass per app per day. Usage during the pass still counts toward your daily total."
        ),
        HelpEntry(
            id = "lock_screen",
            category = "Locking",
            title = "Lock screen",
            summary = "Full-screen lock with unlock countdown and today's usage.",
            details = "The 30-second countdown starts right before your limit hits. Once locked, Back and screenshots are blocked until unlock time. Tap Close app to go home."
        ),
        HelpEntry(
            id = "loosening_day",
            category = "Limits",
            title = "Loosening day",
            summary = "Loosening, deleting limits, and restoring backups open once a week.",
            details = "You can tighten or add rules any day. Raising a limit, turning a rule off, deleting a group, or restoring a backup only works on your chosen loosening day (Settings day), and takes effect tomorrow."
        ),
        HelpEntry(
            id = "auto_reduce_limits",
            category = "Limits",
            title = "Auto reduce and auto limits",
            summary = "Lowers daily limits automatically at midnight until your target floor.",
            details = "Turn on Show Auto reduce in Settings → Limits to see it on app and group sheets. Pick Daily or Weekly, step size (1m, 5m, or 10m), and a minimum limit. Changes happen auto at midnight with a reminder the day before."
        ),
        HelpEntry(
            id = "open_cooldown_bedtime",
            category = "Limits",
            title = "Open limit, cooldown and bedtime",
            summary = "Cap daily opens, force breaks between sessions, and block overnight.",
            details = "Inside More options on an app sheet, set a daily open cap, a per-sitting timer + cooldown break, bedtime overnight lock, and websites to block inside browsers like Chrome, Samsung Internet, Brave, and Firefox."
        ),
        HelpEntry(
            id = "streaks_reports_backup",
            category = "Stats",
            title = "Streaks, reports and backup",
            summary = "Long-term daily history, Time Saved, streaks & JSON backup.",
            details = "Daily totals stay saved for 13 months and hourly details for 30 days. Stats compares limited apps against your past 7-day average for Time Saved. Export backups anytime; Restore opens on Settings day."
        ),
        HelpEntry(
            id = "breakdown_page",
            category = "Stats",
            title = "Screen time breakdown",
            summary = "Tap the Today ring card for weekly bars, day details & hourly heatmap.",
            details = "Tap a ring slice or legend item to preview that app. Tap the center or card to open Breakdown: tap any day bar to inspect its unlocks, opens, 24h chart, categories, and full app list."
        ),
        HelpEntry(
            id = "focus_and_rules",
            category = "Limits",
            title = "Focus Now, schedules & friction",
            summary = "Focus Now blocks, schedules, Morning lock, daily budget & pause screen.",
            details = "Open Settings → Focus & extra rules: Focus Now locks groups for 15–120m with no early stop. Schedules add weekday blocks like Class, Study, and Exam week. Morning lock holds limited apps 45m after first unlock. Daily budget caps combined limited-app time."
        ),
        HelpEntry(
            id = "device_owner_protection",
            category = "Help",
            title = "Device Owner, Friend Code & remaining bypasses",
            summary = "Optional OS uninstall lock, emergency Friend Code & known limits.",
            details = "Enable Device Owner in Settings → Strict protection via ADB (temporarily remove accounts during setup, then add them back; back up your signing key). It blocks uninstall, force-stop, Safe Mode, and clock tampering. Remove it on Settings day or via Friend Code."
        ),
        HelpEntry(
            id = "health_screen",
            category = "Help",
            title = "Protection health",
            summary = "Check engine status, last lock, battery & quick Fix links.",
            details = "Open Settings → Protection health (or tap Fix on Today) to see every permission status, monitor heartbeat, last lock fired, and phone battery settings."
        ),
        HelpEntry(
            id = "troubleshooting",
            category = "Help",
            title = "Troubleshooting",
            summary = "Restricted settings, battery sleep & force-stop notes.",
            details = "If Accessibility or Notification Access is greyed out on Android 13+, open App Info → 3-dot menu → Allow restricted settings. Keep Battery set to Unrestricted. Force-stopping LockOut pauses background checks until reopened unless Device Owner is active."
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

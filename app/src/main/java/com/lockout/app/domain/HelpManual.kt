package com.lockout.app.domain

data class HelpEntry(
    val id: String,
    val category: String,
    val title: String,
    val summary: String,
    val details: String
)

/**
 * Fully offline user manual covering every LockOut screen, setting, and rule.
 * Pure Kotlin so search can be unit-tested cleanly.
 */
object HelpManual {

    val categories: List<String> = listOf(
        "All",
        "Screens",
        "Limits",
        "Focus",
        "Bedtime",
        "Look",
        "Backup",
        "Permissions",
        "Security"
    )

    val entries: List<HelpEntry> = listOf(
        // Screens
        HelpEntry(
            id = "screen_today",
            category = "Screens",
            title = "Today screen",
            summary = "Daily usage ring, streak, live app timers, and protection alerts.",
            details = "Shows today's total foreground screen time (excluding LockOut and your launcher), a multi-colour legend, yesterday comparison, and cards for limited apps with live HH:MM:SS timers that pause when the app isn't active. Tap any app to open its 7-day chart and limit dial."
        ),
        HelpEntry(
            id = "screen_limits",
            category = "Screens",
            title = "Limits screen",
            summary = "Search apps, manage groups, and check pending changes.",
            details = "Use the Apps and Groups tabs to set daily limits, shared group limits (Social, Video, Games), or long-press multiple apps to bulk-edit. The Settings Day chip shows whether loosening is unlocked and opens any queued changes for tomorrow."
        ),
        HelpEntry(
            id = "screen_stats",
            category = "Screens",
            title = "Stats screen",
            summary = "Hourly/weekly charts, unlocks, Time Saved, and streak.",
            details = "Switch between Day (0–23 hourly bars) and Week (7 daily bars). Tiles show phone unlocks, Time Saved compared with your 7-day baseline, and your current streak of days spent within limits."
        ),
        HelpEntry(
            id = "screen_lock",
            category = "Screens",
            title = "Lock screen",
            summary = "Full-screen block showing time left until unlock.",
            details = "Appears immediately when a locked app opens or after a 30-second mid-session countdown. Back is blocked and screenshots are hidden. Tap Close app to return home, or Use 15-min pass once per app per day (never during bedtime)."
        ),
        HelpEntry(
            id = "screen_settings",
            category = "Screens",
            title = "Settings screen",
            summary = "Grouped into Look, Limits, Focus, Bedtime, Backup, Permissions, and Help.",
            details = "Open Settings from the gear icon on Today. Every option includes a one-line explanation. Debug builds also include a Developer card with a timed Unlock Everything pause button."
        ),

        // Limits
        HelpEntry(
            id = "limit_daily",
            category = "Limits",
            title = "Daily time limit & dial",
            summary = "Set a daily cap with presets or the circular drag dial.",
            details = "Pick Strict 15m, Medium 30m, Light 1h, drag the dial (snaps every 5 min), use -5/+5, or tap the time to type a custom value. Tightening applies right away; loosening only works on Settings Day and starts tomorrow."
        ),
        HelpEntry(
            id = "limit_groups",
            category = "Limits",
            title = "Shared app groups",
            summary = "One shared timer for multiple apps (whichever hits first locks).",
            details = "Group apps like Social or Video under one daily pool. If either the app's own limit or the group's shared limit runs out first, the app locks. Deleting a group is allowed only on Settings Day and applies tomorrow."
        ),
        HelpEntry(
            id = "limit_auto_reduce",
            category = "Limits",
            title = "Auto Reduce",
            summary = "Gradually lowers a limit at midnight down to a minimum.",
            details = "Turn Auto Reduce on per app or group, choose a step (1m, 5m, or 10m), frequency (Daily or Weekly), and minimum floor. Changes apply only once at midnight (never mid-day), even if the phone was off for days. A notification reminds you the day before."
        ),
        HelpEntry(
            id = "limit_more_options",
            category = "Limits",
            title = "Open limit, sessions & websites",
            summary = "Cap opens, enforce cooldowns, and block matching browser sites.",
            details = "Open More options on an app sheet to set a daily open limit, per-sitting session + cooldown, bedtime switch, or websites. LockOut blocks listed domains in Chrome, Brave, Samsung Internet, Firefox, Edge, Opera, and DuckDuckGo."
        ),
        HelpEntry(
            id = "limit_settings_day",
            category = "Limits",
            title = "Settings Day rule",
            summary = "Loosening or removing limits only opens once a week.",
            details = "Adding or tightening limits is allowed any day. Raising a limit, lowering cooldowns, removing blocked domains, deleting groups, or restoring backups is allowed only on your chosen Settings Day, and looser limits take effect the next day."
        ),
        HelpEntry(
            id = "limit_pass",
            category = "Limits",
            title = "15-minute pass",
            summary = "One emergency 15-min break per app per day.",
            details = "Available on the lock screen once per app per day when time/group/session limits trigger. It cannot be used during bedtime and does not survive a reboot reset unfairly."
        ),

        // Focus
        HelpEntry(
            id = "focus_pause",
            category = "Focus",
            title = "Pause before opening",
            summary = "Shows a short breathing screen before opening limited apps.",
            details = "Off by default. Choose 3 to 60 seconds in Settings → Focus to create a mindful pause with Open and Close app buttons before entering limited apps."
        ),
        HelpEntry(
            id = "focus_ask_why",
            category = "Focus",
            title = "Ask why",
            summary = "Logs why you opened a limited app (Bored, Reply, Work, Other).",
            details = "When enabled alongside Pause before opening, pick a reason before entering the app so you can see patterns in your opening habits."
        ),
        HelpEntry(
            id = "focus_protection_check",
            category = "Focus",
            title = "Protection check on Today",
            summary = "Warns if a permission or battery setting was turned off.",
            details = "Displays an amber warning card at the top of Today whenever Usage Access, Overlay, Battery, Accessibility, Notifications, or Device Admin is missing."
        ),

        // Bedtime
        HelpEntry(
            id = "bedtime_hours",
            category = "Bedtime",
            title = "Bedtime block & hours",
            summary = "Locks selected apps overnight between your start and end time.",
            details = "Enable bedtime in Settings → Bedtime and set start/end times using the 24-hour clock picker. Choose which apps obey bedtime inside each app's More options. Passes are disabled during bedtime."
        ),

        // Look
        HelpEntry(
            id = "look_theme",
            category = "Look",
            title = "Theme, Material You & accent",
            summary = "Follow phone theme or pick Light/Dark with custom accent colour.",
            details = "Choose System, Light, or Dark mode. Toggle Material You to match your wallpaper colours, or pick one of the Electric accent swatches (Lime, Violet, Coral, Cyan, Amber)."
        ),

        // Backup
        HelpEntry(
            id = "backup_export_restore",
            category = "Backup",
            title = "Export & restore JSON backup",
            summary = "Save rules/settings offline; restore only on Settings Day.",
            details = "Export creates a validated local JSON file containing rules, groups, Focus options, and Auto Reduce schedules. Restore is locked until Settings Day and checks the file format before modifying the database."
        ),

        // Permissions
        HelpEntry(
            id = "perm_overview",
            category = "Permissions",
            title = "Required & optional permissions",
            summary = "Usage Access, Overlay, Accessibility, Notifications, Admin, Battery.",
            details = "Usage Access tracks screen time (required). Overlay draws the 30s countdown. Accessibility enforces instant lock, website blocking, multi-window checks, and anti-bypass. Notification Access hides locked-app alerts. Device Admin makes uninstalling harder. Unrestricted battery keeps LockOut alive on Samsung."
        ),

        // Security
        HelpEntry(
            id = "sec_tamper",
            category = "Security",
            title = "Anti-bypass & tamper guard",
            summary = "Blocks disabling LockOut, force stop, clear data, sleep, and uninstall.",
            details = "After onboarding, LockOut watches Settings, Package Installer, Permission Controller, and Samsung Device Care for screens targeting LockOut and sends Back + Home immediately. Normal Settings pages and LockOut's Unrestricted battery screen remain accessible."
        ),
        HelpEntry(
            id = "sec_limits",
            category = "Security",
            title = "Android & Samsung limits",
            summary = "Safe Mode, ADB, Secure Folder, and Dual Messenger limits.",
            details = "Without Device Owner or root, Android cannot block Safe Mode, ADB force-stop/uninstall, or factory reset. Samsung Secure Folder and Dual Messenger run in isolated user profiles outside main-profile tracking."
        ),
        HelpEntry(
            id = "sec_allowlist",
            category = "Security",
            title = "Apps that are never locked",
            summary = "Phone, Messages, WhatsApp, payment apps, launcher, emergency calls.",
            details = "LockOut enforces a strict allowlist so critical communication, emergency dialling, banking/payment apps, and your launcher always stay accessible."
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

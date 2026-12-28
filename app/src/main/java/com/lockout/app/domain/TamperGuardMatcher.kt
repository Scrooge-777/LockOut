package com.lockout.app.domain

/**
 * Pure, unit-testable detector for dangerous Android/Samsung settings screens
 * that attempt to disable, revoke, clear data, force stop, sleep, archive, or uninstall LockOut.
 *
 * Guarantees normal Settings pages (Wi-Fi, Display, Bluetooth, other apps) and
 * LockOut's own "Unrestricted" battery option are NEVER blocked.
 */
object TamperGuardMatcher {

    val GUARDED_SYSTEM_PACKAGES = setOf(
        "com.android.settings",
        "com.samsung.android.settings",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.samsung.android.lool", // Samsung Device Care
        "com.samsung.android.sm"    // Samsung Smart Manager
    )

    private val LOCKOUT_MARKERS = listOf(
        "lockout",
        "com.lockout.app",
        "lockout app guard",
        "lockout notification hider",
        "lockout uninstall protection"
    )

    private val DANGER_KEYWORDS = listOf(
        // Uninstall / disable / archive / force stop
        "uninstall",
        "force stop",
        "deactivate",
        "deactivate and uninstall",
        "disable",
        "archive app",
        "remove active admin",
        "remove admin",
        "device admin",
        "device administrators",
        "special access",
        "admin apps",
        // Clear data / storage bypass
        "clear data",
        "clear storage",
        "delete data",
        "manage space",
        // Revoke core permissions
        "turn off",
        "don't allow",
        "pause app activity",
        "remove permissions",
        "allow usage tracking",
        "usage access",
        "appear on top",
        "display over",
        "notification access",
        "device and app notifications",
        "turn off notifications",
        "block notifications",
        "restricted settings",
        // Accessibility disable screen
        "lockout app guard",
        "use lockout",
        // Samsung battery / deep sleep kill
        "deep sleeping",
        "put to sleep",
        "sleeping apps",
        "optimize battery"
    )

    // Matches standalone "restricted" without matching "unrestricted"
    private val RESTRICTED_WORD_REGEX = Regex("\\brestricted\\b")

    fun isDangerousTamperScreen(packageName: String, visibleText: String): Boolean {
        if (packageName !in GUARDED_SYSTEM_PACKAGES) return false
        if (visibleText.isBlank()) return false
        val lower = visibleText.lowercase()

        val mentionsLockOut = LOCKOUT_MARKERS.any { it in lower }
        if (!mentionsLockOut) return false

        return DANGER_KEYWORDS.any { it in lower } || RESTRICTED_WORD_REGEX.containsMatchIn(lower)
    }
}

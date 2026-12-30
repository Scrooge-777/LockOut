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
        // AOSP / Google Android
        "com.android.settings",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        // Samsung One UI
        "com.samsung.android.settings",
        "com.samsung.android.packageinstaller",
        "com.samsung.android.lool", // Samsung Device Care
        "com.samsung.android.sm",   // Samsung Smart Manager
        // Xiaomi / Redmi / POCO (MIUI / HyperOS)
        "com.miui.securitycenter",
        "com.miui.packageinstaller",
        "com.miui.powerkeeper",
        // Oppo / Realme / OnePlus (ColorOS / OxygenOS)
        "com.coloros.safecenter",
        "com.oplus.safecenter",
        "com.oplus.appdetail",
        "com.coloros.appmanager",
        "com.oneplus.security",
        "com.oplus.battery",
        // Vivo / iQOO (FuntouchOS / OriginOS)
        "com.iqoo.secure",
        "com.vivo.permissionmanager",
        "com.vivo.abe",
        // Huawei / Honor (EMUI / MagicOS)
        "com.huawei.systemmanager",
        "com.hihonor.systemmanager"
    )

    val LAUNCHER_UNINSTALL_PACKAGES = setOf(
        "com.sec.android.app.launcher",
        "com.google.android.apps.nexuslauncher",
        "com.android.launcher3",
        "com.miui.home",
        "com.mi.android.globallauncher",
        "com.oppo.launcher",
        "com.oneplus.launcher",
        "net.oneplus.launcher",
        "com.vivo.launcher",
        "com.huawei.android.launcher"
    )

    private val LAUNCHER_UNINSTALL_PHRASES = listOf(
        "uninstall lockout",
        "do you want to uninstall",
        "uninstall this app",
        "remove lockout",
        "wants to uninstall"
    )

    fun shouldCheckPackage(packageName: String): Boolean =
        packageName in GUARDED_SYSTEM_PACKAGES || packageName in LAUNCHER_UNINSTALL_PACKAGES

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
        if (!shouldCheckPackage(packageName)) return false
        if (visibleText.isBlank()) return false
        val lower = visibleText.lowercase()

        val mentionsLockOut = LOCKOUT_MARKERS.any { it in lower }
        if (!mentionsLockOut) return false

        if (packageName in LAUNCHER_UNINSTALL_PACKAGES) {
            // Only trigger on explicit confirmation dialogs, never normal home screen browsing
            return LAUNCHER_UNINSTALL_PHRASES.any { it in lower }
        }

        return DANGER_KEYWORDS.any { it in lower } || RESTRICTED_WORD_REGEX.containsMatchIn(lower)
    }
}

package com.lockout.app.domain

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import com.lockout.app.data.prefs.AppPrefs

/**
 * F9: Grayscale near limit using WRITE_SECURE_SETTINGS (granted once via ADB, zero INTERNET).
 * Always saves the previous daltonizer state and restores colour on exit, crash, service destroy, and reboot.
 */
object GrayscaleController {
    const val GRANT_ADB_COMMAND =
        "adb shell pm grant com.lockout.app android.permission.WRITE_SECURE_SETTINGS"

    private const val SETTING_ENABLED = "accessibility_display_daltonizer_enabled"
    private const val SETTING_MODE = "accessibility_display_daltonizer"
    private const val MODE_GRAYSCALE = 0

    fun hasPermission(context: Context): Boolean {
        return context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun enableIfAllowed(context: Context, prefs: AppPrefs): Boolean {
        if (!prefs.grayscaleNearLimitEnabled || !hasPermission(context)) return false
        if (prefs.grayscaleActiveByUs) return true
        return runCatching {
            val cr = context.contentResolver
            prefs.grayscalePrevEnabled = Settings.Secure.getInt(cr, SETTING_ENABLED, 0)
            prefs.grayscalePrevMode = Settings.Secure.getInt(cr, SETTING_MODE, -1)
            Settings.Secure.putInt(cr, SETTING_MODE, MODE_GRAYSCALE)
            Settings.Secure.putInt(cr, SETTING_ENABLED, 1)
            prefs.grayscaleActiveByUs = true
            true
        }.getOrDefault(false)
    }

    fun restoreIfOwned(context: Context, prefs: AppPrefs) {
        if (!prefs.grayscaleActiveByUs || !hasPermission(context)) return
        runCatching {
            val cr = context.contentResolver
            val prevEn = if (prefs.grayscalePrevEnabled >= 0) prefs.grayscalePrevEnabled else 0
            Settings.Secure.putInt(cr, SETTING_ENABLED, prevEn)
            if (prefs.grayscalePrevMode >= 0) {
                Settings.Secure.putInt(cr, SETTING_MODE, prefs.grayscalePrevMode)
            }
        }
        prefs.grayscaleActiveByUs = false
    }
}

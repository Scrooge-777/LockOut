package com.lockout.app.domain

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.UserManager
import com.lockout.app.data.prefs.AppPrefs
import com.lockout.app.service.LockOutDeviceAdminReceiver

/**
 * Optional Device Owner wrapper (A1–A5):
 * - NEVER marked testOnly
 * - Applies strict OS-level anti-bypass locks ONLY when user explicitly enables them
 * - Safety removal clears all restrictions FIRST before calling clearDeviceOwnerApp()
 */
object DeviceOwnerManager {

    const val SETUP_ADB_COMMAND =
        "adb shell dpm set-device-owner com.lockout.app/.service.LockOutDeviceAdminReceiver"

    fun adminComponent(context: Context): ComponentName =
        ComponentName(context, LockOutDeviceAdminReceiver::class.java)

    fun isDeviceOwner(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        return runCatching { dpm.isDeviceOwnerApp(context.packageName) }.getOrDefault(false)
    }

    /**
     * Applies OS-level restrictions when Device Owner is active.
     * DISALLOW_DEBUGGING_FEATURES is controlled separately and defaults to OFF.
     */
    fun applyStrictRestrictions(context: Context, prefs: AppPrefs): Result<Unit> = runCatching {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = adminComponent(context)
        require(dpm.isDeviceOwnerApp(context.packageName)) { "LockOut is not Device Owner" }

        dpm.setUninstallBlocked(admin, context.packageName, true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            dpm.setUserControlDisabledPackages(admin, listOf(context.packageName))
        }
        dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
        dpm.addUserRestriction(admin, UserManager.DISALLOW_FACTORY_RESET)
        dpm.addUserRestriction(admin, UserManager.DISALLOW_CONFIG_DATE_TIME)

        if (prefs.doBlockDebuggingEnabled) {
            dpm.addUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES)
        } else {
            dpm.clearUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES)
        }
        prefs.doRestrictionsEnabled = true
    }

    fun setDebuggingBlocked(context: Context, prefs: AppPrefs, blocked: Boolean): Result<Unit> = runCatching {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = adminComponent(context)
        if (!dpm.isDeviceOwnerApp(context.packageName)) {
            prefs.doBlockDebuggingEnabled = blocked
            return@runCatching
        }
        if (blocked) {
            dpm.addUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES)
        } else {
            dpm.clearUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES)
        }
        prefs.doBlockDebuggingEnabled = blocked
    }

    /**
     * Safely clears EVERY restriction BEFORE relinquishing Device Owner status.
     * Always call only after Settings Day or valid Friend Code check.
     */
    @Suppress("DEPRECATION")
    fun removeDeviceOwnerSafely(context: Context, prefs: AppPrefs): Result<Unit> = runCatching {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = adminComponent(context)
        require(dpm.isDeviceOwnerApp(context.packageName)) { "LockOut is not Device Owner" }

        runCatching { dpm.setUninstallBlocked(admin, context.packageName, false) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { dpm.setUserControlDisabledPackages(admin, emptyList()) }
        }
        runCatching { dpm.clearUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT) }
        runCatching { dpm.clearUserRestriction(admin, UserManager.DISALLOW_FACTORY_RESET) }
        runCatching { dpm.clearUserRestriction(admin, UserManager.DISALLOW_CONFIG_DATE_TIME) }
        runCatching { dpm.clearUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES) }

        prefs.doRestrictionsEnabled = false
        prefs.doBlockDebuggingEnabled = false
        dpm.clearDeviceOwnerApp(context.packageName)
    }

    fun reassertOnBootIfActive(context: Context, prefs: AppPrefs) {
        if (isDeviceOwner(context) && prefs.doRestrictionsEnabled) {
            applyStrictRestrictions(context, prefs)
        }
    }
}

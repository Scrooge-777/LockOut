package com.lockout.app.domain

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.util.Locale

enum class OemFamily {
    SAMSUNG,
    XIAOMI,
    OPPO_REALME,
    ONEPLUS,
    VIVO,
    HUAWEI_HONOR,
    ASUS,
    NOKIA_HMD,
    GENERIC_ANDROID
}

data class OemProfile(
    val family: OemFamily,
    val displayName: String,
    val requiresAutoStart: Boolean,
    val requiresBackgroundPopup: Boolean,
    val batteryTitle: String,
    val batteryReason: String,
    val autoStartTip: String?,
    val recentsLockTip: String
)

/**
 * Cross-OEM background survival & permission helper inspired by GitHub patterns
 * (AutoStarter, Don't Kill My App, Mindful, TimeLimit) so LockOut works reliably across
 * Samsung, Xiaomi/Redmi/POCO (MIUI/HyperOS), Oppo/Realme, OnePlus, Vivo/iQOO, Huawei/Honor,
 * Pixel, Motorola, Nothing, and other Android 10–15 devices.
 */
object OemCompatibilityHelper {

    fun detectFamily(manufacturer: String = Build.MANUFACTURER, brand: String = Build.BRAND): OemFamily {
        val m = "${manufacturer.lowercase(Locale.ROOT)} ${brand.lowercase(Locale.ROOT)}"
        return when {
            "samsung" in m -> OemFamily.SAMSUNG
            "xiaomi" in m || "redmi" in m || "poco" in m || "blackshark" in m -> OemFamily.XIAOMI
            "oneplus" in m -> OemFamily.ONEPLUS
            "oppo" in m || "realme" in m -> OemFamily.OPPO_REALME
            "vivo" in m || "iqoo" in m -> OemFamily.VIVO
            "huawei" in m || "honor" in m -> OemFamily.HUAWEI_HONOR
            "asus" in m -> OemFamily.ASUS
            "nokia" in m || "hmd" in m -> OemFamily.NOKIA_HMD
            else -> OemFamily.GENERIC_ANDROID
        }
    }

    fun profileFor(manufacturer: String = Build.MANUFACTURER, brand: String = Build.BRAND): OemProfile {
        return when (detectFamily(manufacturer, brand)) {
            OemFamily.SAMSUNG -> OemProfile(
                family = OemFamily.SAMSUNG,
                displayName = "Samsung One UI",
                requiresAutoStart = false,
                requiresBackgroundPopup = false,
                batteryTitle = "Unrestricted Battery",
                batteryReason = "Set Battery to Unrestricted so Samsung Device Care never sleeps LockOut.",
                autoStartTip = "Also check Settings → Battery → Background usage limits → Never auto sleeping apps.",
                recentsLockTip = "Lock LockOut in Recents so Clear All won't stop the monitor."
            )
            OemFamily.XIAOMI -> OemProfile(
                family = OemFamily.XIAOMI,
                displayName = "Xiaomi / HyperOS / MIUI",
                requiresAutoStart = true,
                requiresBackgroundPopup = true,
                batteryTitle = "No Battery Restrictions & Autostart",
                batteryReason = "MIUI/HyperOS kills background blockers unless Autostart, No restrictions, and Background pop-up are enabled.",
                autoStartTip = "Turn on Autostart, Battery saver = No restrictions, and Other permissions → Display pop-up windows while running in the background.",
                recentsLockTip = "Long-press LockOut in Recents and tap the padlock icon so MIUI keeps it alive."
            )
            OemFamily.OPPO_REALME -> OemProfile(
                family = OemFamily.OPPO_REALME,
                displayName = "Oppo / Realme ColorOS",
                requiresAutoStart = true,
                requiresBackgroundPopup = true,
                batteryTitle = "Auto-launch & Background Activity",
                batteryReason = "ColorOS stops background services unless Allow auto-launch and Allow background activity are enabled.",
                autoStartTip = "Enable Allow auto-launch and Battery → Allow background activity in App management.",
                recentsLockTip = "Open Recents → tap LockOut's menu → Lock so it stays active."
            )
            OemFamily.ONEPLUS -> OemProfile(
                family = OemFamily.ONEPLUS,
                displayName = "OnePlus OxygenOS",
                requiresAutoStart = true,
                requiresBackgroundPopup = true,
                batteryTitle = "Auto-launch & Don't Optimize",
                batteryReason = "OxygenOS/ColorOS pauses timers unless Auto-launch and Unrestricted battery usage are enabled.",
                autoStartTip = "Enable Allow auto-launch and Battery → Don't optimize / Allow background activity.",
                recentsLockTip = "Pin LockOut with the padlock icon in Recent apps."
            )
            OemFamily.VIVO -> OemProfile(
                family = OemFamily.VIVO,
                displayName = "Vivo / iQOO FuntouchOS",
                requiresAutoStart = true,
                requiresBackgroundPopup = true,
                batteryTitle = "Autostart & High Background Power",
                batteryReason = "Vivo aggressively kills background apps without Autostart and High background power consumption.",
                autoStartTip = "Turn on Autostart, Allow display over other apps, and Battery → Unrestricted / High background power.",
                recentsLockTip = "Swipe down on LockOut in Recents and lock it."
            )
            OemFamily.HUAWEI_HONOR -> OemProfile(
                family = OemFamily.HUAWEI_HONOR,
                displayName = "Huawei / Honor",
                requiresAutoStart = true,
                requiresBackgroundPopup = true,
                batteryTitle = "Manual App Launch Management",
                batteryReason = "EMUI/MagicOS stops monitors unless App launch is set to Manage manually (all 3 toggles ON).",
                autoStartTip = "Settings → Battery → App launch → LockOut → toggle OFF Automatic, keep Auto-launch, Secondary launch & Run in background ON.",
                recentsLockTip = "Pull LockOut card down in Recents to lock it."
            )
            OemFamily.ASUS -> OemProfile(
                family = OemFamily.ASUS,
                displayName = "Asus ZenUI / ROG",
                requiresAutoStart = true,
                requiresBackgroundPopup = false,
                batteryTitle = "Auto-start Manager & Unrestricted",
                batteryReason = "Enable LockOut in Asus Auto-start Manager and disable battery optimization.",
                autoStartTip = "Allow LockOut in PowerMaster → Auto-start Manager.",
                recentsLockTip = "Lock LockOut in Recent apps."
            )
            OemFamily.NOKIA_HMD -> OemProfile(
                family = OemFamily.NOKIA_HMD,
                displayName = "Nokia / HMD",
                requiresAutoStart = true,
                requiresBackgroundPopup = false,
                batteryTitle = "Unrestricted Battery",
                batteryReason = "Disable Duraspeed/battery restriction so background checks stay active.",
                autoStartTip = "Exclude LockOut from Background activity manager / Battery saver.",
                recentsLockTip = "Keep battery usage Unrestricted in App Info."
            )
            OemFamily.GENERIC_ANDROID -> OemProfile(
                family = OemFamily.GENERIC_ANDROID,
                displayName = manufacturer.ifBlank { "Android" },
                requiresAutoStart = false,
                requiresBackgroundPopup = false,
                batteryTitle = "Unrestricted Battery",
                batteryReason = "Allow LockOut to run unrestricted in the background on Android.",
                autoStartTip = "Turn off \"Pause app activity if unused\" in App Info if shown.",
                recentsLockTip = "Set Battery to Unrestricted in App Info."
            )
        }
    }

    /**
     * Returns prioritized OEM AutoStart / PowerManager intents adapted from AutoStarter patterns.
     * Pure metadata list so unit tests can verify every brand without Context.
     */
    fun autoStartComponentCandidates(family: OemFamily): List<Pair<String, String>> = when (family) {
        OemFamily.XIAOMI -> listOf(
            "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
            "com.miui.securitycenter" to "com.miui.permcenter.permissions.PermissionsEditorActivity",
            "com.miui.powerkeeper" to "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
        )
        OemFamily.OPPO_REALME -> listOf(
            "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.oplus.safecenter" to "com.oplus.safecenter.permission.startup.StartupAppListActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
            "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity"
        )
        OemFamily.ONEPLUS -> listOf(
            "com.oneplus.security" to "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
            "com.oplus.safecenter" to "com.oplus.safecenter.permission.startup.StartupAppListActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity"
        )
        OemFamily.VIVO -> listOf(
            "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
            "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManagerActivity",
            "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
        )
        OemFamily.HUAWEI_HONOR -> listOf(
            "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.huawei.systemmanager" to "com.huawei.systemmanager.optimize.process.ProtectActivity",
            "com.huawei.systemmanager" to "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"
        )
        OemFamily.ASUS -> listOf(
            "com.asus.mobilemanager" to "com.asus.mobilemanager.autostart.AutoStartActivity",
            "com.asus.mobilemanager" to "com.asus.mobilemanager.MainActivity"
        )
        OemFamily.NOKIA_HMD -> listOf(
            "com.evenwell.powersaving.g3" to "com.evenwell.powersaving.g3.exception.PowerSaverExceptionActivity"
        )
        OemFamily.SAMSUNG -> listOf(
            "com.samsung.android.lool" to "com.samsung.android.sm.battery.ui.BatteryActivity",
            "com.samsung.android.sm" to "com.samsung.android.sm.battery.ui.BatteryActivity"
        )
        OemFamily.GENERIC_ANDROID -> emptyList()
    }

    fun hasResolvableAutoStart(context: Context): Boolean {
        val family = detectFamily()
        val pm = context.packageManager
        return autoStartComponentCandidates(family).any { (pkg, cls) ->
            isResolvable(pm, Intent().setComponent(ComponentName(pkg, cls)))
        }
    }

    /**
     * Safely launches the best OEM-specific AutoStart / Background Pop-up / Battery screen,
     * falling back cleanly to App Info without ever crashing on unknown firmware.
     */
    fun openOemBackgroundSettings(context: Context): Boolean {
        val family = detectFamily()
        val pm = context.packageManager

        // On Xiaomi MIUI/HyperOS, try Other Permissions editor (Background pop-up window toggle) as well
        if (family == OemFamily.XIAOMI) {
            val miuiPerm = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                putExtra("extra_pkgname", context.packageName)
            }
            if (launchIfResolvable(context, pm, miuiPerm)) return true
        }

        for ((pkg, cls) in autoStartComponentCandidates(family)) {
            val intent = Intent().setComponent(ComponentName(pkg, cls))
            if (launchIfResolvable(context, pm, intent)) return true
        }

        // Standard Android battery optimization fallback
        val reqIgnore = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        )
        if (launchIfResolvable(context, pm, reqIgnore)) return true

        val appDetails = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
        return launchIfResolvable(context, pm, appDetails)
    }

    fun openAutoStartOnly(context: Context): Boolean {
        val family = detectFamily()
        val pm = context.packageManager
        for ((pkg, cls) in autoStartComponentCandidates(family)) {
            if (launchIfResolvable(context, pm, Intent().setComponent(ComponentName(pkg, cls)))) {
                return true
            }
        }
        return openOemBackgroundSettings(context)
    }

    private fun isResolvable(pm: PackageManager, intent: Intent): Boolean {
        return runCatching {
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).isNotEmpty()
        }.getOrDefault(false)
    }

    private fun launchIfResolvable(context: Context, pm: PackageManager, intent: Intent): Boolean {
        if (!isResolvable(pm, intent)) return false
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}

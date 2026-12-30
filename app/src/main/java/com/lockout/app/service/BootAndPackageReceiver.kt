package com.lockout.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.lockout.app.LockOutApp
import com.lockout.app.domain.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootAndPackageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val app = context.applicationContext as? LockOutApp ?: return

        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON" -> {
                app.clockGuard.currentEpochDay()
                app.prefs.debugUnlockAllUntilElapsedMs = 0L
                app.prefs.focusActiveUntilElapsedMs = 0L
                app.prefs.firstUnlockElapsedMs = 0L
                app.prefs.pickTimePkg = ""
                app.prefs.pickTimeExpiresElapsedMs = 0L
                com.lockout.app.domain.GrayscaleController.restoreIfOwned(context, app.prefs)
                com.lockout.app.domain.DeviceOwnerManager.reassertOnBootIfActive(context, app.prefs)
                CoroutineScope(Dispatchers.IO).launch {
                    for (st in app.database.sessionStateDao().getAll()) {
                        app.database.sessionStateDao().upsert(
                            st.copy(sittingStartElapsedMs = 0L, cooldownUntilElapsedMs = 0L)
                        )
                    }
                }
                if (app.prefs.onboardingCompleted) {
                    MonitorForegroundService.start(context)
                }
            }

            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                app.clockGuard.currentEpochDay()
                if (app.prefs.onboardingCompleted) {
                    MonitorForegroundService.start(context)
                }
                com.lockout.app.widget.LockOutWidgetProvider.requestUpdate(context)
            }

            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                // Evaluate immediately against monotonic elapsedRealtime so clock changes cannot reset anything
                app.clockGuard.isClockOrTimezoneTampered()
                app.clockGuard.currentEpochDay()
                if (app.prefs.onboardingCompleted) {
                    MonitorForegroundService.start(context)
                }
                com.lockout.app.widget.LockOutWidgetProvider.requestUpdate(context)
            }

            Intent.ACTION_PACKAGE_REMOVED -> {
                com.lockout.app.ui.limits.invalidateInstalledAppsCache()
            }

            Intent.ACTION_PACKAGE_ADDED -> {
                val replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                com.lockout.app.ui.limits.invalidateInstalledAppsCache()
                if (replacing) return
                val pkg = intent.data?.schemeSpecificPart ?: return
                if (pkg == context.packageName) return
                val label = runCatching {
                    val pm = context.packageManager
                    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getApplicationInfo(pkg, 0)
                    }
                    pm.getApplicationLabel(info).toString()
                }.getOrDefault(pkg)
                // F7: Quarantine newly installed non-allowlist apps until next Settings Day
                if (app.prefs.newAppQuarantineEnabled && !com.lockout.app.domain.NeverLockAllowlist.isNeverLock(context, pkg)) {
                    val todayDay = app.clockGuard.currentEpochDay()
                    val todayDate = java.time.LocalDate.ofEpochDay(todayDay)
                    var daysUntil = app.prefs.settingsDayOfWeek.value - todayDate.dayOfWeek.value
                    if (daysUntil <= 0) daysUntil += 7
                    CoroutineScope(Dispatchers.IO).launch {
                        app.database.quarantinedAppDao().upsert(
                            com.lockout.app.data.db.QuarantinedAppEntity(
                                packageName = pkg,
                                appLabel = label,
                                installedEpochDay = todayDay,
                                releaseEpochDay = todayDay + daysUntil,
                                released = false
                            )
                        )
                    }
                }
                NotificationHelper.showNewAppPrompt(context, label, pkg)
            }
        }
    }
}

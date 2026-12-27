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
            }

            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                // Evaluate against monotonic elapsedRealtime so clock changes cannot reset anything
                app.clockGuard.currentEpochDay()
            }

            Intent.ACTION_PACKAGE_ADDED -> {
                val replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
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
                NotificationHelper.showNewAppPrompt(context, label, pkg)
            }
        }
    }
}

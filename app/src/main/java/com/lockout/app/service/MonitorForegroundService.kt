package com.lockout.app.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import com.lockout.app.LockOutApp
import com.lockout.app.domain.LockEvaluation
import com.lockout.app.domain.LockReason
import com.lockout.app.domain.NotificationHelper
import com.lockout.app.ui.lock.CountdownOverlayController
import com.lockout.app.ui.lock.LockScreenActivity
import com.lockout.app.ui.lock.PauseOpenActivity
import com.lockout.app.widget.LockOutWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MonitorForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loopJob: Job? = null
    private lateinit var countdownOverlay: CountdownOverlayController

    private var countdownPkg: String? = null
    private var countdownEndsAtElapsedMs: Long = 0L
    private var lastForegroundPkg: String? = null
    private var tickCounter = 0
    private val screenStateReceiver = ScreenStateReceiver()

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        startForeground(NOTIFICATION_ID, NotificationHelper.buildMonitorNotification(this))
        countdownOverlay = CountdownOverlayController(this)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(screenStateReceiver, filter)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (loopJob?.isActive != true) {
            startMonitorLoop()
        }
        return START_STICKY
    }

    private fun startMonitorLoop() {
        val app = application as LockOutApp
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager

        loopJob = serviceScope.launch {
            while (isActive) {
                runCatching {
                    app.engine.onTickRolloverAndAutoLimits()

                    if (!pm.isInteractive) {
                        countdownOverlay.dismiss()
                        countdownPkg = null
                        app.engine.updateSessionAndWarnings(null)
                        delay(2000L)
                        return@runCatching
                    }

                    val summary = app.usageTracker.refreshTodayUsage()
                    val fgPkg = LockOutAccessibilityService.currentForegroundPackage
                        ?: summary.currentForegroundPackage

                    app.engine.updateSessionAndWarnings(fgPkg)

                    if (fgPkg != null && fgPkg != packageName) {
                        val eval = app.engine.evaluatePackage(fgPkg)
                        if (eval is LockEvaluation.Locked) {
                            val wasAlreadyUsingMidSession =
                                (lastForegroundPkg == fgPkg) &&
                                    (eval.reason == LockReason.DAILY_TIME_LIMIT ||
                                        eval.reason == LockReason.GROUP_TIME_LIMIT ||
                                        eval.reason == LockReason.SESSION_COOLDOWN)

                            if (wasAlreadyUsingMidSession) {
                                val now = SystemClock.elapsedRealtime()
                                if (countdownPkg != fgPkg) {
                                    countdownPkg = fgPkg
                                    countdownEndsAtElapsedMs = now + 30_000L
                                }
                                val secLeft = ((countdownEndsAtElapsedMs - now) / 1000L).toInt()
                                if (secLeft > 0) {
                                    countdownOverlay.showOrUpdate(resolveLabel(fgPkg), secLeft)
                                } else {
                                    countdownOverlay.dismiss()
                                    countdownPkg = null
                                    showLock(fgPkg, eval)
                                }
                            } else {
                                countdownOverlay.dismiss()
                                countdownPkg = null
                                showLock(fgPkg, eval)
                            }
                        } else {
                            if (countdownPkg != null) {
                                countdownOverlay.dismiss()
                                countdownPkg = null
                            }
                            if (lastForegroundPkg != fgPkg && app.engine.shouldShowPauseBeforeOpen(fgPkg)) {
                                PauseOpenActivity.launch(this@MonitorForegroundService, fgPkg, resolveLabel(fgPkg))
                            }
                        }
                        lastForegroundPkg = fgPkg
                    } else {
                        countdownOverlay.dismiss()
                        countdownPkg = null
                    }

                    tickCounter++
                    if (tickCounter % 15 == 0) {
                        LockOutWidgetProvider.requestUpdate(this@MonitorForegroundService)
                    }
                }
                delay(1000L)
            }
        }
    }

    private fun showLock(pkg: String, eval: LockEvaluation.Locked) {
        LockScreenActivity.launch(
            context = this,
            packageName = pkg,
            appLabel = resolveLabel(pkg),
            detail = eval.detailMessage,
            unlockInfo = eval.unlockInfo,
            todayUsageMillis = eval.todayUsageMillis,
            canUsePass = eval.canUsePass
        )
    }

    private fun resolveLabel(pkg: String): String {
        return runCatching {
            val pm = packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(pkg, 0)
            }
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(pkg)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenStateReceiver) }
        countdownOverlay.dismiss()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, MonitorForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}

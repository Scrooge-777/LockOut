package com.lockout.app.service

import android.app.AlarmManager
import android.app.PendingIntent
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

/**
 * Monitors foreground usage every 1 second while the screen is on.
 *
 * B02 fix:
 * - Shows the 30-second countdown warning 30s BEFORE the limit is reached.
 * - If less than 30s remains when the app opens, counts down only the remaining seconds.
 * - As soon as the limit hits 0 (eval is Locked), locks IMMEDIATELY — never adds extra usage.
 */
class MonitorForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loopJob: Job? = null
    private lateinit var countdownOverlay: CountdownOverlayController

    private var warningPkg: String? = null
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
        var lastRolloverCheckMs = 0L
        var lastRolloverEpochDay = -1L
        var lastInteractiveSampleElapsedMs = 0L

        loopJob = serviceScope.launch {
            while (isActive) {
                var nextDelayMs = 1000L
                runCatching {
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val nowWall = app.clockGuard.currentEpochMillis(elapsedNowMs = nowElapsed)
                    val currentDay = app.clockGuard.currentEpochDay(elapsedNowMs = nowElapsed)

                    // R4: Record live engine heartbeat
                    app.prefs.lastHeartbeatElapsedMs = nowElapsed
                    app.prefs.lastHeartbeatEpochMs = nowWall

                    // Run rollover & Auto Reduce on day change or once every 60s
                    if (currentDay != lastRolloverEpochDay || nowElapsed - lastRolloverCheckMs >= 60_000L) {
                        app.engine.onTickRolloverAndAutoLimits()
                        lastRolloverEpochDay = currentDay
                        lastRolloverCheckMs = nowElapsed
                    }

                    if (!pm.isInteractive) {
                        lastInteractiveSampleElapsedMs = 0L
                        com.lockout.app.domain.GrayscaleController.restoreIfOwned(this@MonitorForegroundService, app.prefs)
                        countdownOverlay.dismiss()
                        warningPkg = null
                        lastForegroundPkg = null
                        app.engine.updateSessionAndWarnings(null)
                        delay(2000L)
                        return@runCatching
                    }

                    // If wall clock or timezone was tampered, accrue foreground time monotonically from elapsedRealtime
                    val sampleFg = LockOutAccessibilityService.currentForegroundPackage ?: lastForegroundPkg
                    if (app.clockGuard.isClockOrTimezoneTampered(elapsedNowMs = nowElapsed) &&
                        lastInteractiveSampleElapsedMs > 0L &&
                        sampleFg != null &&
                        sampleFg != packageName
                    ) {
                        val delta = (nowElapsed - lastInteractiveSampleElapsedMs).coerceIn(0L, 5_000L)
                        app.usageTracker.accrueMonotonicDelta(sampleFg, delta)
                    }
                    lastInteractiveSampleElapsedMs = nowElapsed

                    // 1-second usage refresh while screen is interactive so limits fire accurately (<= 2s)
                    val summary = app.usageTracker.refreshTodayUsage()
                    app.engine.refreshFastLockCache()
                    val fgPkg = LockOutAccessibilityService.currentForegroundPackage
                        ?: summary.currentForegroundPackage

                    if (LockOutAccessibilityService.consumeLastLocked() != null) {
                        lastForegroundPkg = null
                    }

                    app.engine.updateSessionAndWarnings(fgPkg)

                    if (fgPkg != null && fgPkg != packageName) {
                        val eval = app.engine.evaluatePackage(fgPkg)
                        when (eval) {
                            is LockEvaluation.Locked -> {
                                // Lock IMMEDIATELY at limit — warning NEVER grants extra grace time
                                com.lockout.app.domain.GrayscaleController.restoreIfOwned(this@MonitorForegroundService, app.prefs)
                                countdownOverlay.dismiss()
                                warningPkg = null
                                lastForegroundPkg = null
                                showLock(fgPkg, eval)
                            }
                            is LockEvaluation.Allowed -> {
                                val remMs = eval.minRemainingMillis
                                // F9: Grayscale when <= 5 min left on a limited app; restore otherwise
                                if (remMs != null && remMs in 1L..5 * 60_000L) {
                                    com.lockout.app.domain.GrayscaleController.enableIfAllowed(this@MonitorForegroundService, app.prefs)
                                } else {
                                    com.lockout.app.domain.GrayscaleController.restoreIfOwned(this@MonitorForegroundService, app.prefs)
                                }
                                if (remMs != null && remMs in 1L..WARNING_WINDOW_MS) {
                                    // Early 30s warning BEFORE reaching the limit (counts down remaining time only)
                                    val secLeft = ((remMs + 999L) / 1000L).toInt().coerceIn(1, 30)
                                    warningPkg = fgPkg
                                    countdownOverlay.showOrUpdate(resolveLabel(fgPkg), secLeft)
                                } else if (warningPkg != null) {
                                    countdownOverlay.dismiss()
                                    warningPkg = null
                                }

                                if (lastForegroundPkg != fgPkg && app.engine.shouldShowPauseBeforeOpen(fgPkg)) {
                                    PauseOpenActivity.launch(this@MonitorForegroundService, fgPkg, resolveLabel(fgPkg))
                                }
                                lastForegroundPkg = fgPkg
                            }
                        }
                    } else {
                        com.lockout.app.domain.GrayscaleController.restoreIfOwned(this@MonitorForegroundService, app.prefs)
                        countdownOverlay.dismiss()
                        warningPkg = null
                    }

                    tickCounter++
                    if (tickCounter % 15 == 0) {
                        LockOutWidgetProvider.requestUpdate(this@MonitorForegroundService)
                    }
                    // Faster 300ms poll right before limit hits so mid-session cutoff is near-instant
                    val urgentRemaining = if (fgPkg != null && fgPkg != packageName) {
                        (app.engine.evaluatePackage(fgPkg) as? LockEvaluation.Allowed)?.minRemainingMillis
                    } else null
                    nextDelayMs = if (urgentRemaining != null && urgentRemaining <= 5_000L) 300L else 1000L
                }
                delay(nextDelayMs)
            }
        }
    }

    private fun showLock(pkg: String, eval: LockEvaluation.Locked) {
        LockOutAccessibilityService.onLockScreenShown(pkg)
        (application as? LockOutApp)?.let { app ->
            app.prefs.lastLockFiredEpochMs = app.clockGuard.currentEpochMillis()
            app.prefs.lastLockFiredPkg = resolveLabel(pkg)
        }
        LockOutNotificationListenerService.cancelLockedNow()
        LockScreenActivity.launch(
            context = this,
            packageName = pkg,
            appLabel = resolveLabel(pkg),
            detail = eval.detailMessage,
            unlockInfo = eval.unlockInfo,
            todayUsageMillis = eval.todayUsageMillis,
            canUsePass = eval.canUsePass,
            unlockTargetElapsedMs = eval.unlockTargetElapsedMs ?: 0L,
            unlockWindowMs = eval.unlockWindowMs ?: 0L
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

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Revive immediately if LockOut is swiped away from Recents
        val restartIntent = Intent(applicationContext, MonitorForegroundService::class.java)
        val pi = PendingIntent.getService(
            applicationContext,
            1002,
            restartIntent,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )
        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 500L, pi)
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        (application as? LockOutApp)?.prefs?.let {
            com.lockout.app.domain.GrayscaleController.restoreIfOwned(this, it)
        }
        runCatching { unregisterReceiver(screenStateReceiver) }
        countdownOverlay.dismiss()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 1001
        const val WARNING_WINDOW_MS = 30_000L

        fun start(context: Context) {
            val intent = Intent(context, MonitorForegroundService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }
}

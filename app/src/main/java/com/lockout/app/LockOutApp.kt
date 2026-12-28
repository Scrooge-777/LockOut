package com.lockout.app

import android.app.Application
import com.lockout.app.data.db.LockOutDatabase
import com.lockout.app.data.prefs.AppPrefs
import com.lockout.app.domain.ClockTamperGuard
import com.lockout.app.domain.LockOutEngine
import com.lockout.app.domain.NotificationHelper
import com.lockout.app.domain.UsageTracker
import com.lockout.app.service.MonitorForegroundService
import com.lockout.app.service.SummaryReportWorker

class LockOutApp : Application() {
    lateinit var database: LockOutDatabase
        private set
    lateinit var prefs: AppPrefs
        private set
    lateinit var clockGuard: ClockTamperGuard
        private set
    lateinit var usageTracker: UsageTracker
        private set
    lateinit var engine: LockOutEngine
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        database = LockOutDatabase.getInstance(this)
        prefs = AppPrefs(this)
        clockGuard = ClockTamperGuard(prefs)
        usageTracker = UsageTracker(this, database, prefs, clockGuard)
        engine = LockOutEngine(this, database, prefs, clockGuard, usageTracker)

        SummaryReportWorker.schedule(this)
        // F9: Crash-safe grayscale colour restoration
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { com.lockout.app.domain.GrayscaleController.restoreIfOwned(this, prefs) }
            prevHandler?.uncaughtException(t, e)
        }
        // Also restore if app restarted after a previous crash while grayscale was active
        com.lockout.app.domain.GrayscaleController.restoreIfOwned(this, prefs)
        if (prefs.onboardingCompleted) {
            MonitorForegroundService.start(this)
        }
    }
}

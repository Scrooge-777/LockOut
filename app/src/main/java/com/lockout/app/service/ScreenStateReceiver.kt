package com.lockout.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lockout.app.LockOutApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScreenStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val app = context.applicationContext as? LockOutApp ?: return
        if (action == Intent.ACTION_USER_PRESENT) {
            // F3: Record first unlock of the day for Morning Lock
            val todayDay = app.clockGuard.currentEpochDay()
            if (app.prefs.firstUnlockEpochDay != todayDay) {
                app.prefs.firstUnlockEpochDay = todayDay
                app.prefs.firstUnlockElapsedMs = android.os.SystemClock.elapsedRealtime()
                app.prefs.firstUnlockWallMs = app.clockGuard.currentEpochMillis()
            }
            CoroutineScope(Dispatchers.IO).launch {
                app.usageTracker.incrementPhoneUnlock()
            }
        }
    }
}

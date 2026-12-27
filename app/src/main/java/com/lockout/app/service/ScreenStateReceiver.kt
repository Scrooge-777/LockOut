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
            CoroutineScope(Dispatchers.IO).launch {
                app.usageTracker.incrementPhoneUnlock()
            }
        }
    }
}

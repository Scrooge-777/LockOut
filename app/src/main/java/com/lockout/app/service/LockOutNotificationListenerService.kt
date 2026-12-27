package com.lockout.app.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.lockout.app.LockOutApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LockOutNotificationListenerService : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        val app = application as? LockOutApp ?: return

        scope.launch {
            if (app.engine.isCurrentlyLocked(pkg)) {
                runCatching { cancelNotification(sbn.key) }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

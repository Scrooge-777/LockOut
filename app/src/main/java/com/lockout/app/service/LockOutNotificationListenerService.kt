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

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        suppressExistingLockedNotifications()
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if (com.lockout.app.domain.NeverLockAllowlist.isNeverLock(this, pkg)) return
        val app = application as? LockOutApp ?: return

        scope.launch {
            if (app.engine.isCurrentlyLocked(pkg)) {
                runCatching { cancelNotification(sbn.key) }
            }
        }
    }

    fun suppressExistingLockedNotifications() {
        val app = application as? LockOutApp ?: return
        scope.launch {
            val active = runCatching { activeNotifications }.getOrNull() ?: return@launch
            for (sbn in active) {
                val pkg = sbn.packageName ?: continue
                if (pkg == packageName) continue
                if (app.engine.isCurrentlyLocked(pkg)) {
                    runCatching { cancelNotification(sbn.key) }
                }
            }
        }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var instance: LockOutNotificationListenerService? = null

        fun cancelLockedNow() {
            instance?.suppressExistingLockedNotifications()
        }
    }
}

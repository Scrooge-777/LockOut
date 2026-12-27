package com.lockout.app.service

import android.accessibilityservice.AccessibilityService
import android.content.pm.PackageManager
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.lockout.app.LockOutApp
import com.lockout.app.domain.LockEvaluation
import com.lockout.app.ui.lock.LockScreenActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LockOutAccessibilityService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var lastCheckedUrlAtMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        val app = application as? LockOutApp ?: return
        if (app.prefs.onboardingCompleted) {
            MonitorForegroundService.start(this)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        val app = application as? LockOutApp ?: return

        val previousPkg = currentForegroundPackage
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (pkg != packageName && pkg != "com.android.systemui") {
                currentForegroundPackage = pkg
            }
        }

        scope.launch {
            if (app.engine.isDebugUnlockedNow()) return@launch

            // 0. Instant lock ONLY on app switch/reopen (prevents skipping the 30s mid-session countdown)
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                pkg != previousPkg &&
                pkg != packageName && pkg != "com.android.systemui" && pkg !in SETTINGS_PACKAGES
            ) {
                val eval = app.engine.evaluatePackage(pkg)
                if (eval is LockEvaluation.Locked) {
                    launchLockScreen(pkg, eval, null)
                    return@launch
                }
            }

            // 1. Anti-bypass Tamper Guard inside Settings (only specific disable/force-stop screens)
            if (pkg in SETTINGS_PACKAGES) {
                if (isTamperScreenVisible(rootInActiveWindow)) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    return@launch
                }
            }

            // 2. Multi-window & Samsung Pop-up View blocking
            if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
                event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            ) {
                val lockedWindowPkg = findLockedVisibleWindow(app)
                if (lockedWindowPkg != null) {
                    val eval = app.engine.evaluatePackage(lockedWindowPkg)
                    if (eval is LockEvaluation.Locked) {
                        performGlobalAction(GLOBAL_ACTION_HOME)
                        launchLockScreen(lockedWindowPkg, eval, null)
                        return@launch
                    }
                }
            }

            // 3. Browser website blocking in Chrome & Brave
            if (pkg in BROWSER_PACKAGES) {
                val now = System.currentTimeMillis()
                if (now - lastCheckedUrlAtMs >= 350L) {
                    lastCheckedUrlAtMs = now
                    val urlText = extractBrowserUrl(rootInActiveWindow, pkg)
                    if (urlText != null) {
                        val matchedLockedPkg = app.engine.findLockedAppForDomain(urlText)
                        if (matchedLockedPkg != null) {
                            val eval = app.engine.evaluatePackage(matchedLockedPkg)
                            if (eval is LockEvaluation.Locked) {
                                performGlobalAction(GLOBAL_ACTION_BACK)
                                launchLockScreen(matchedLockedPkg, eval, urlText)
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun findLockedVisibleWindow(app: LockOutApp): String? {
        val windowList = windows ?: return null
        for (win in windowList) {
            if (win.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val root = win.root ?: continue
            val pkg = root.packageName?.toString() ?: continue
            if (pkg == packageName || pkg == "com.android.systemui" || pkg in SETTINGS_PACKAGES) continue
            if (com.lockout.app.domain.NeverLockAllowlist.isNeverLock(this, pkg)) continue
            val eval = app.engine.evaluatePackage(pkg)
            if (eval is LockEvaluation.Locked) {
                return pkg
            }
        }
        return null
    }

    private fun extractBrowserUrl(root: AccessibilityNodeInfo?, browserPkg: String): String? {
        if (root == null) return null
        val candidateIds = when (browserPkg) {
            "com.android.chrome" -> listOf("com.android.chrome:id/url_bar")
            "com.brave.browser" -> listOf("com.brave.browser:id/url_bar")
            else -> listOf("$browserPkg:id/url_bar", "$browserPkg:id/location_bar")
        }
        for (id in candidateIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            if (!nodes.isNullOrEmpty()) {
                val txt = nodes[0].text?.toString()
                if (!txt.isNullOrBlank()) return txt
            }
        }
        return null
    }

    private fun isTamperScreenVisible(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val collected = StringBuilder()
        collectText(root, collected, maxNodes = 80)
        val text = collected.toString().lowercase()

        val mentionsLockOut = "lockout" in text
        if (!mentionsLockOut) return false

        val isAdminScreen = ("device admin" in text || "deactivate" in text) && ("remove" in text || "deactivate" in text || "uninstall" in text)
        val isAccessibilityDisable = ("accessibility" in text || "lockout app guard" in text) && ("turn off" in text || "installed apps" in text || "shortcut" in text)
        val isAppInfoForceStop = ("force stop" in text || "uninstall" in text) && ("app info" in text || "storage" in text || "battery" in text)

        return isAdminScreen || isAccessibilityDisable || isAppInfoForceStop
    }

    private fun collectText(node: AccessibilityNodeInfo?, sb: StringBuilder, maxNodes: Int, depth: Int = 0) {
        if (node == null || depth > 8 || sb.length > 2000) return
        node.text?.let { sb.append(it).append(' ') }
        node.contentDescription?.let { sb.append(it).append(' ') }
        for (i in 0 until node.childCount) {
            if (i >= maxNodes) break
            collectText(node.getChild(i), sb, maxNodes, depth + 1)
        }
    }

    private fun launchLockScreen(pkg: String, eval: LockEvaluation.Locked, blockedUrl: String?) {
        LockScreenActivity.launch(
            context = this,
            packageName = pkg,
            appLabel = resolveLabel(pkg),
            detail = eval.detailMessage,
            unlockInfo = eval.unlockInfo,
            todayUsageMillis = eval.todayUsageMillis,
            canUsePass = eval.canUsePass,
            blockedUrl = blockedUrl
        )
    }

    private fun resolveLabel(pkg: String): String {
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(pkg, 0)
            }
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg)
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        @Volatile
        var currentForegroundPackage: String? = null
            private set

        private val BROWSER_PACKAGES = setOf(
            "com.android.chrome",
            "com.brave.browser"
        )

        private val SETTINGS_PACKAGES = setOf(
            "com.android.settings",
            "com.samsung.android.settings"
        )
    }
}

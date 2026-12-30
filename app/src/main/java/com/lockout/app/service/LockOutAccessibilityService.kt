package com.lockout.app.service

import android.accessibilityservice.AccessibilityService
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.lockout.app.LockOutApp
import com.lockout.app.domain.LockEvaluation
import com.lockout.app.domain.NeverLockAllowlist
import com.lockout.app.domain.TamperGuardMatcher
import com.lockout.app.ui.lock.LockScreenActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LockOutAccessibilityService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var lastCheckedUrlAtMs = 0L
    private var lastTamperCheckAtMs = 0L
    private var lastWindowScanAtMs = 0L
    private var instantLockOverlay: com.lockout.app.ui.lock.InstantLockOverlay? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        instantLockOverlay = com.lockout.app.ui.lock.InstantLockOverlay(this).also { it.warmUp() }
        val app = application as? LockOutApp ?: return
        if (app.prefs.onboardingCompleted) {
            MonitorForegroundService.start(this)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        val app = application as? LockOutApp ?: return
        if (app.engine.isDebugUnlockedNow()) return

        val nowElapsed = SystemClock.elapsedRealtime()
        val previousPkg = currentForegroundPackage

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (pkg != packageName && pkg != "com.android.systemui") {
                currentForegroundPackage = pkg
            }
        }

        // 0. Instant zero-flash lock shield (synchronous in-memory O(1) lookup, ZERO SQLite delay!)
        if (pkg != packageName &&
            pkg != "com.android.systemui" &&
            !NeverLockAllowlist.isNeverLock(this, pkg) &&
            (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
                (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && pkg != previousPkg))
        ) {
            val fast = app.engine.peekFastLocked(pkg)
            if (fast != null) {
                currentForegroundPackage = pkg
                instantLockOverlay?.show(fast.appLabel, fast.eval.detailMessage)
                launchLockScreen(pkg, fast.eval, null, fast.appLabel)
                return
            }
        }

        // 1. Synchronous Anti-Bypass Tamper Guard (zero coroutine delay!)
        // Only active after onboarding completes so initial setup works smoothly.
        if (app.prefs.onboardingCompleted && TamperGuardMatcher.shouldCheckPackage(pkg)) {
            val isContentEvent = event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            if (!isContentEvent || nowElapsed - lastTamperCheckAtMs >= 200L) {
                lastTamperCheckAtMs = nowElapsed
                val eventText = buildString {
                    event.text?.forEach { append(it).append(' ') }
                    event.contentDescription?.let { append(it).append(' ') }
                }
                val text = eventText + collectVisibleText(rootInActiveWindow)
                if (TamperGuardMatcher.isDangerousTamperScreen(pkg, text)) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    return
                }
            }
        }

        scope.launch {
            // 2. Instant lock on window state change for any locked app (removes pkg == previousPkg blind spot)
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                pkg != packageName &&
                pkg != "com.android.systemui" &&
                !NeverLockAllowlist.isNeverLock(this@LockOutAccessibilityService, pkg)
            ) {
                val eval = app.engine.evaluatePackage(pkg)
                if (eval is LockEvaluation.Locked) {
                    launchLockScreen(pkg, eval, null)
                    return@launch
                }
            }

            // 3. Multi-window, Samsung Pop-up View & lingering PiP window blocking
            val shouldScanWindows = event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
                event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && nowElapsed - lastWindowScanAtMs >= 1000L)
            if (shouldScanWindows) {
                lastWindowScanAtMs = nowElapsed
                val lockedWindowPkg = findLockedVisibleWindow(app)
                if (lockedWindowPkg != null) {
                    val eval = app.engine.evaluatePackage(lockedWindowPkg)
                    if (eval is LockEvaluation.Locked) {
                        performGlobalAction(GLOBAL_ACTION_HOME)
                        launchLockScreen(lockedWindowPkg, eval, null)
                        return@launch
                    }
                }
                // Split-screen / Pop-up View browser website bypass check across all visible windows
                val browserHit = findLockedBrowserWindow(app)
                if (browserHit != null && nowElapsed - lastCheckedUrlAtMs >= 300L) {
                    lastCheckedUrlAtMs = nowElapsed
                    val eval = app.engine.evaluatePackage(browserHit.first)
                    if (eval is LockEvaluation.Locked) {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                        launchLockScreen(browserHit.first, eval, browserHit.second)
                        return@launch
                    }
                }
            }

            // 4. Browser website blocking (known + dynamically discovered installed browsers — A10)
            if (isBrowserPackage(pkg) && nowElapsed - lastCheckedUrlAtMs >= 300L) {
                lastCheckedUrlAtMs = nowElapsed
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

    private suspend fun findLockedVisibleWindow(app: LockOutApp): String? {
        val windowList = windows ?: return null
        for (win in windowList) {
            if (win.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val root = win.root ?: continue
            val pkg = root.packageName?.toString() ?: continue
            if (pkg == packageName || pkg == "com.android.systemui" || TamperGuardMatcher.shouldCheckPackage(pkg)) continue
            if (NeverLockAllowlist.isNeverLock(this, pkg)) continue
            val eval = app.engine.evaluatePackage(pkg)
            if (eval is LockEvaluation.Locked) {
                return pkg
            }
        }
        return null
    }

    private suspend fun findLockedBrowserWindow(app: LockOutApp): Pair<String, String>? {
        val windowList = windows ?: return null
        for (win in windowList) {
            if (win.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val root = win.root ?: continue
            val pkg = root.packageName?.toString() ?: continue
            if (!isBrowserPackage(pkg)) continue
            val urlText = extractBrowserUrl(root, pkg) ?: continue
            val matchedLockedPkg = app.engine.findLockedAppForDomain(urlText)
            if (matchedLockedPkg != null) {
                return matchedLockedPkg to urlText
            }
        }
        return null
    }

    private fun extractBrowserUrl(root: AccessibilityNodeInfo?, browserPkg: String): String? {
        if (root == null) return null
        val candidateIds = when (browserPkg) {
            "com.android.chrome" -> listOf("com.android.chrome:id/url_bar")
            "com.brave.browser" -> listOf("com.brave.browser:id/url_bar")
            "com.sec.android.app.sbrowser" -> listOf(
                "com.sec.android.app.sbrowser:id/location_bar_edit_text",
                "com.sec.android.app.sbrowser:id/url_bar"
            )
            "org.mozilla.firefox" -> listOf(
                "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
                "org.mozilla.firefox:id/url_bar_title"
            )
            "org.mozilla.firefox_beta" -> listOf(
                "org.mozilla.firefox_beta:id/mozac_browser_toolbar_url_view",
                "org.mozilla.firefox_beta:id/url_bar_title"
            )
            "com.microsoft.emmx" -> listOf("com.microsoft.emmx:id/url_bar")
            "com.opera.browser" -> listOf("com.opera.browser:id/url_field")
            "com.duckduckgo.mobile.android" -> listOf("com.duckduckgo.mobile.android:id/omnibarTextInput")
            "com.mi.globalbrowser", "com.android.browser" -> listOf(
                "$browserPkg:id/url",
                "$browserPkg:id/url_bar",
                "$browserPkg:id/search_hint"
            )
            "com.vivo.browser" -> listOf("com.vivo.browser:id/url_bar", "com.vivo.browser:id/title_bar_url")
            "com.heytap.browser", "com.coloros.browser" -> listOf("$browserPkg:id/url_bar", "$browserPkg:id/search_url")
            "com.huawei.browser" -> listOf("com.huawei.browser:id/url_bar", "com.huawei.browser:id/search_text")
            "com.vivaldi.browser", "com.kiwibrowser.browser" -> listOf("$browserPkg:id/url_bar")
            else -> listOf("$browserPkg:id/url_bar", "$browserPkg:id/location_bar", "$browserPkg:id/url", "$browserPkg:id/omnibarTextInput")
        }
        for (id in candidateIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            if (!nodes.isNullOrEmpty()) {
                val txt = nodes[0].text?.toString()
                if (!txt.isNullOrBlank()) return txt
            }
        }
        // Heuristic fallback for unfamiliar OEM/3rd-party browsers discovered dynamically
        return findHeuristicUrlText(root)
    }

    private fun findHeuristicUrlText(root: AccessibilityNodeInfo): String? {
        var visited = 0
        fun walk(node: AccessibilityNodeInfo?, depth: Int): String? {
            if (node == null || depth > 7 || visited >= 60) return null
            visited++
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val looksLikeUrlField = node.isEditable ||
                "url" in viewId || "address" in viewId || "omnibox" in viewId || "location" in viewId
            if (looksLikeUrlField) {
                val txt = node.text?.toString()?.trim()
                if (!txt.isNullOrBlank() && "." in txt && !txt.contains('\n') && txt.length <= 250) {
                    return txt
                }
            }
            for (i in 0 until node.childCount) {
                val hit = walk(node.getChild(i), depth + 1)
                if (hit != null) return hit
            }
            return null
        }
        return walk(root, 0)
    }

    private fun collectVisibleText(root: AccessibilityNodeInfo?): String {
        if (root == null) return ""
        val sb = StringBuilder()
        var visited = 0
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 9 || visited >= 120 || sb.length > 2500) return
            visited++
            node.text?.let { sb.append(it).append(' ') }
            node.contentDescription?.let { sb.append(it).append(' ') }
            for (i in 0 until node.childCount) {
                if (visited >= 120) break
                walk(node.getChild(i), depth + 1)
            }
        }
        walk(root, 0)
        return sb.toString()
    }

    private fun launchLockScreen(pkg: String, eval: LockEvaluation.Locked, blockedUrl: String?, labelOverride: String? = null) {
        onLockScreenShown(pkg)
        val label = labelOverride ?: resolveLabel(pkg)
        instantLockOverlay?.show(label, eval.detailMessage)
        (application as? LockOutApp)?.let { app ->
            app.prefs.lastLockFiredEpochMs = app.clockGuard.currentEpochMillis()
            app.prefs.lastLockFiredPkg = label
        }
        LockOutNotificationListenerService.cancelLockedNow()
        runCatching {
            LockScreenActivity.launch(
                context = this,
                packageName = pkg,
                appLabel = label,
                detail = eval.detailMessage,
                unlockInfo = eval.unlockInfo,
                todayUsageMillis = eval.todayUsageMillis,
                canUsePass = eval.canUsePass,
                blockedUrl = blockedUrl,
                unlockTargetElapsedMs = eval.unlockTargetElapsedMs ?: 0L,
                unlockWindowMs = eval.unlockWindowMs ?: 0L
            )
        }
        // Fallback for Xiaomi MIUI / ColorOS when "Display pop-up windows in background" isn't enabled yet:
        // if LockScreenActivity hasn't resumed after 450ms, still boot user Home so the app stays blocked!
        scope.launch {
            kotlinx.coroutines.delay(450L)
            if (lastLockedPackage == pkg && currentForegroundPackage == pkg) {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }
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
        instantLockOverlay?.destroy()
        instantLockOverlay = null
        if (instance === this) instance = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var instance: LockOutAccessibilityService? = null

        fun dismissInstantOverlay() {
            instance?.instantLockOverlay?.dismiss()
        }

        @Volatile
        var currentForegroundPackage: String? = null
            private set

        @Volatile
        var lastLockedPackage: String? = null
            private set

        /**
         * Clears the cached foreground package when a lock screen is shown so reopening
         * the locked app directly via Recents or Samsung Edge Panel triggers instant relock
         * without mistakenly granting a 30-second mid-session countdown.
         */
        fun onLockScreenShown(pkg: String) {
            if (currentForegroundPackage == pkg) {
                currentForegroundPackage = null
            }
            lastLockedPackage = pkg
        }

        fun consumeLastLocked(): String? {
            val value = lastLockedPackage
            lastLockedPackage = null
            return value
        }

        @Volatile
        private var cachedDiscoveredBrowsers: Set<String> = emptySet()
        @Volatile
        private var discoveredAtMs: Long = 0L

        private val BROWSER_PACKAGES = setOf(
            "com.android.chrome",
            "com.brave.browser",
            "com.sec.android.app.sbrowser",
            "org.mozilla.firefox",
            "org.mozilla.firefox_beta",
            "com.microsoft.emmx",
            "com.opera.browser",
            "com.duckduckgo.mobile.android",
            "com.mi.globalbrowser",
            "com.android.browser",
            "com.vivo.browser",
            "com.heytap.browser",
            "com.coloros.browser",
            "com.huawei.browser",
            "com.vivaldi.browser",
            "com.kiwibrowser.browser",
            "mark.via.gp",
            "org.torproject.torbrowser"
        )
    }

    private fun isBrowserPackage(pkg: String): Boolean {
        if (pkg in BROWSER_PACKAGES) return true
        val now = SystemClock.elapsedRealtime()
        if (now - discoveredAtMs > 60_000L || cachedDiscoveredBrowsers.isEmpty()) {
            discoveredAtMs = now
            val intent = android.content.Intent(
                android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse("https://example.com")
            ).addCategory(android.content.Intent.CATEGORY_BROWSABLE)
            val resolved = runCatching {
                packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                    .mapNotNull { it.activityInfo?.packageName }
                    .toSet()
            }.getOrDefault(emptySet())
            cachedDiscoveredBrowsers = resolved
        }
        return pkg in cachedDiscoveredBrowsers
    }
}

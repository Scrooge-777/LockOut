package com.lockout.app.domain

/**
 * Pure, unit-testable app-open counter that prevents inflated open counts:
 * - Ignores activity changes inside the same app.
 * - Ignores transient system overlays (keyboards, SystemUI, permission/share dialogs).
 * - Merges rapid returns to the same app within [mergeWindowMs] (default 3s).
 * Used identically for both Stats and daily open-count limit enforcement.
 */
class OpenCountTracker(
    private val mergeWindowMs: Long = 3_000L
) {
    private var activeAppPkg: String? = null
    private var lastClosedAtMs: MutableMap<String, Long> = mutableMapOf()
    val counts: MutableMap<String, Int> = mutableMapOf()

    fun onAppResumed(packageName: String, timestampMs: Long, isTransientOverlay: Boolean) {
        if (isTransientOverlay) return
        if (packageName == activeAppPkg) return

        val lastClosed = lastClosedAtMs[packageName]
        val isQuickReturn = lastClosed != null && timestampMs >= lastClosed && (timestampMs - lastClosed) < mergeWindowMs
        if (!isQuickReturn) {
            counts[packageName] = (counts[packageName] ?: 0) + 1
        }
        activeAppPkg = packageName
    }

    fun onAppLeft(packageName: String, timestampMs: Long) {
        if (activeAppPkg == packageName) {
            lastClosedAtMs[packageName] = timestampMs
        }
    }

    fun onExcludedHomeOrLockOut(timestampMs: Long) {
        activeAppPkg?.let { lastClosedAtMs[it] = timestampMs }
        activeAppPkg = null
    }

    fun onScreenOff(timestampMs: Long) {
        activeAppPkg?.let { lastClosedAtMs[it] = timestampMs }
        activeAppPkg = null
        // After screen off, next open should count cleanly as a fresh open
        lastClosedAtMs.clear()
    }
}

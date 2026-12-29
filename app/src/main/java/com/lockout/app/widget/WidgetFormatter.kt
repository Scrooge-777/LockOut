package com.lockout.app.widget

enum class WidgetTier {
    LIME,
    AMBER,
    RED
}

data class WidgetAppRowData(
    val label: String,
    val statusText: String,
    val progressPercent: Int, // 0..100
    val tier: WidgetTier
)

/**
 * Pure formatting & color-tier calculator for LockOut's Home Screen Widget.
 */
object WidgetFormatter {

    fun formatCompactDuration(millis: Long): String {
        val totalMinutes = (millis.coerceAtLeast(0L)) / 60_000L
        val h = totalMinutes / 60L
        val m = totalMinutes % 60L
        return if (h > 0L) "${h}h ${m}m" else "${m}m"
    }

    fun buildRow(
        appLabel: String,
        isLocked: Boolean,
        remainingMillis: Long?,
        limitMinutes: Int?,
        badgeFallback: String
    ): WidgetAppRowData {
        val limitMs = (limitMinutes ?: 0) * 60_000L
        val rem = remainingMillis?.coerceAtLeast(0L)
        val tier = when {
            isLocked || (rem != null && rem <= 0L) -> WidgetTier.RED
            rem != null && rem < 5 * 60_000L -> WidgetTier.AMBER
            else -> WidgetTier.LIME
        }
        val statusText = when {
            isLocked || (rem != null && rem <= 0L) -> "Locked"
            rem != null -> {
                val mins = (rem / 60_000L).toInt().coerceAtLeast(1)
                if (mins >= 60) "${mins / 60}h ${mins % 60}m left" else "${mins}m left"
            }
            else -> badgeFallback
        }
        val progressPct = when {
            isLocked || (rem != null && rem <= 0L) -> 100
            limitMs > 0L && rem != null -> {
                val usedMs = (limitMs - rem).coerceIn(0L, limitMs)
                ((usedMs * 100L) / limitMs).toInt().coerceIn(4, 100)
            }
            else -> 12
        }
        return WidgetAppRowData(
            label = appLabel,
            statusText = statusText,
            progressPercent = progressPct,
            tier = tier
        )
    }
}

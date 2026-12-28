package com.lockout.app.domain

import kotlin.math.PI
import kotlin.math.atan2

data class RingAppInput(
    val key: String,
    val label: String,
    val usageMillis: Long
)

data class TodayRingSegmentData(
    val key: String,
    val label: String,
    val usageMillis: Long,
    val percentage: Int,
    val colorArgb: Long,
    val isOther: Boolean = false
)

data class TodayRingArcGeometry(
    val segment: TodayRingSegmentData,
    val startAngleDeg: Float, // Compose coordinates: -90f = top, clockwise
    val sweepAngleDeg: Float  // Drawn centerline sweep (excludes cap compensation so round caps never overlap)
)

/**
 * Pure, unit-testable builder and geometry engine for LockOut's TodayUsageRing.
 * Uses real usage data only — never hardcoded values.
 */
object TodayUsageRingMath {

    val TOP_COLORS = listOf(
        0xFFC6FF3DL,
        0xFF3DD6F5L,
        0xFFFFB84DL,
        0xFF7B6CFFL
    )
    const val OTHER_COLOR = 0xFF565A7AL
    const val MIN_PERCENT_THRESHOLD = 0.03f
    const val VISIBLE_GAP_DEGREES = 4f
    const val MIN_SEGMENT_DEGREES = 6f

    /**
     * Groups real usage data into top 4 apps (>= 3% of total) plus "Other"
     * (merging apps under 3% and everything beyond top 4).
     */
    fun buildSegments(apps: List<RingAppInput>): List<TodayRingSegmentData> {
        val positive = apps.filter { it.usageMillis > 0L }.sortedByDescending { it.usageMillis }
        val total = positive.sumOf { it.usageMillis }
        if (total <= 0L) return emptyList()

        val eligibleTop = mutableListOf<RingAppInput>()
        var otherMs = 0L

        for (app in positive) {
            val share = app.usageMillis.toFloat() / total.toFloat()
            if (eligibleTop.size < 4 && share >= MIN_PERCENT_THRESHOLD) {
                eligibleTop.add(app)
            } else {
                otherMs += app.usageMillis
            }
        }

        val result = mutableListOf<TodayRingSegmentData>()
        eligibleTop.forEachIndexed { idx, app ->
            val pct = ((app.usageMillis.toFloat() / total.toFloat()) * 100f).toInt().coerceIn(1, 100)
            result.add(
                TodayRingSegmentData(
                    key = app.key,
                    label = app.label,
                    usageMillis = app.usageMillis,
                    percentage = pct,
                    colorArgb = TOP_COLORS[idx],
                    isOther = false
                )
            )
        }
        if (otherMs > 0L) {
            // If every single app was under 3%, Other gets 100%
            val pct = ((otherMs.toFloat() / total.toFloat()) * 100f).toInt().coerceIn(1, 100)
            result.add(
                TodayRingSegmentData(
                    key = "__other__",
                    label = "Other",
                    usageMillis = otherMs,
                    percentage = pct,
                    colorArgb = OTHER_COLOR,
                    isOther = true
                )
            )
        }
        return result
    }

    /**
     * Computes arc start/sweep angles accounting for round stroke caps so
     * adjacent round caps leave an exact [visibleGapDeg] open space and NEVER overlap.
     *
     * Math: each round cap extends `strokePx / 2` along the centerline of diameter `D`.
     * Between two facing caps, total cap overhang = `strokePx` radians * (2 / D) = `2 * strokePx / D` rad.
     */
    fun computeArcs(
        segments: List<TodayRingSegmentData>,
        diameterPx: Float,
        strokeWidthPx: Float,
        visibleGapDeg: Float = VISIBLE_GAP_DEGREES,
        minSegmentDeg: Float = MIN_SEGMENT_DEGREES
    ): List<TodayRingArcGeometry> {
        if (segments.isEmpty()) return emptyList()
        if (segments.size == 1) {
            // Single app -> full 360° ring with NO gap
            return listOf(TodayRingArcGeometry(segments[0], startAngleDeg = -90f, sweepAngleDeg = 360f))
        }

        val safeDiameter = diameterPx.coerceAtLeast(strokeWidthPx * 2f + 1f)
        val capsOverhangDeg = Math.toDegrees((2.0 * strokeWidthPx) / safeDiameter).toFloat()
        val totalCenterGapDeg = visibleGapDeg + capsOverhangDeg

        val totalGapBudget = totalCenterGapDeg * segments.size
        val availableSweep = (360f - totalGapBudget).coerceAtLeast(segments.size * 1f)
        val effectiveMin = minSegmentDeg.coerceAtMost(availableSweep / segments.size)

        val totalUsage = segments.sumOf { it.usageMillis }.coerceAtLeast(1L).toFloat()
        val rawSweeps = segments.map { (it.usageMillis.toFloat() / totalUsage) * availableSweep }

        // Enforce minimum_segment_degrees while preserving exact sum == availableSweep
        val adjusted = rawSweeps.toMutableList()
        val smallIndices = adjusted.indices.filter { adjusted[it] < effectiveMin }
        if (smallIndices.isNotEmpty()) {
            var deficit = 0f
            for (i in smallIndices) {
                deficit += (effectiveMin - adjusted[i])
                adjusted[i] = effectiveMin
            }
            val largeIndices = adjusted.indices.filter { it !in smallIndices }
            val largeSum = largeIndices.sumOf { (adjusted[it] - effectiveMin).toDouble() }.toFloat()
            if (largeSum > 0f) {
                for (i in largeIndices) {
                    val room = adjusted[i] - effectiveMin
                    val take = (room / largeSum) * deficit
                    adjusted[i] = (adjusted[i] - take).coerceAtLeast(effectiveMin)
                }
            }
        }

        var cursorDeg = -90f + totalCenterGapDeg / 2f
        return segments.mapIndexed { idx, seg ->
            val sweep = adjusted[idx]
            val arc = TodayRingArcGeometry(
                segment = seg,
                startAngleDeg = cursorDeg,
                sweepAngleDeg = sweep
            )
            cursorDeg += sweep + totalCenterGapDeg
            arc
        }
    }

    /**
     * Maps a tap position `(dx, dy)` relative to ring center to the tapped segment index.
     */
    fun hitTestSegment(
        dx: Float,
        dy: Float,
        arcs: List<TodayRingArcGeometry>
    ): Int? {
        if (arcs.isEmpty()) return null
        if (arcs.size == 1) return 0
        var angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        // Normalize relative to -90f (top = 0, clockwise 0..360)
        angleDeg = (angleDeg + 90f) % 360f
        if (angleDeg < 0f) angleDeg += 360f

        for ((idx, arc) in arcs.withIndex()) {
            var start = (arc.startAngleDeg + 90f) % 360f
            if (start < 0f) start += 360f
            val end = start + arc.sweepAngleDeg
            if (end <= 360f) {
                if (angleDeg in start..end) return idx
            } else {
                if (angleDeg >= start || angleDeg <= (end - 360f)) return idx
            }
        }
        return null
    }
}

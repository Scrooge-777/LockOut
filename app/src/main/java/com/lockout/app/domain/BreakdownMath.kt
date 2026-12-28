package com.lockout.app.domain

import com.lockout.app.data.db.DailyUsageEntity
import com.lockout.app.data.db.HourlyUsageEntity

data class CategoryDelta(
    val categoryName: String,
    val currentWeekMillis: Long,
    val priorThreeWeekAvgMillis: Long,
    val deltaMillis: Long
)

data class HeatmapCell(
    val dayIndex: Int, // 0..6 (oldest..newest in selected week)
    val epochDay: Long,
    val hour: Int,     // 0..23
    val millis: Long,
    val bucket: Int    // 0=0m, 1=1-15m, 2=15-30m, 3=30-45m, 4=45-60m
)

/**
 * Pure analytics helper for the Screen Time Breakdown screen (D1–D7).
 * Uses ONLY real persisted Room data — never invents or estimates missing history.
 */
object BreakdownMath {

    /**
     * D3: Discrete 5-level intensity buckets: 0, 1-15, 15-30, 30-45, 45-60 min.
     */
    fun minutesToBucket(millis: Long): Int {
        val mins = millis / 60_000L
        return when {
            mins <= 0L -> 0
            mins < 15L -> 1
            mins < 30L -> 2
            mins < 45L -> 3
            else -> 4
        }
    }

    fun buildHeatmap(
        weekDays: List<Long>,
        hourlyRows: List<HourlyUsageEntity>
    ): List<HeatmapCell> {
        val byDayHour = hourlyRows
            .groupBy { it.epochDay to it.hour }
            .mapValues { (_, list) -> list.sumOf { it.foregroundMillis } }

        val out = ArrayList<HeatmapCell>(weekDays.size * 24)
        weekDays.forEachIndexed { dIdx, day ->
            for (h in 0..23) {
                val ms = byDayHour[day to h] ?: 0L
                out.add(HeatmapCell(dIdx, day, h, ms, minutesToBucket(ms)))
            }
        }
        return out
    }

    /**
     * D6: Finds the single weakest hour (highest total recorded usage across hourly rows).
     * Returns null if no positive hourly data exists yet.
     */
    fun findWeakestHour(hourlyRows: List<HourlyUsageEntity>): Pair<Int, Long>? {
        val totals = LongArray(24)
        for (row in hourlyRows) {
            if (row.hour in 0..23) totals[row.hour] += row.foregroundMillis
        }
        var bestHour = -1
        var bestMs = 0L
        for (h in 0..23) {
            if (totals[h] > bestMs) {
                bestMs = totals[h]
                bestHour = h
            }
        }
        return if (bestHour >= 0 && bestMs > 0L) bestHour to bestMs else null
    }

    /**
     * D4: Compares current week's category totals against prior 3-week average.
     * Returns null when there is no prior 3-week history (never invents baselines).
     */
    fun biggestCategoryChange(
        currentWeekRows: List<DailyUsageEntity>,
        priorThreeWeekRows: List<DailyUsageEntity>,
        categoryResolver: (String) -> String
    ): CategoryDelta? {
        if (currentWeekRows.isEmpty() || priorThreeWeekRows.isEmpty()) return null
        val curByCat = currentWeekRows.groupBy { categoryResolver(it.packageName) }
            .mapValues { (_, l) -> l.sumOf { it.foregroundMillis } }
        val priorDistinctWeeks = priorThreeWeekRows.map { it.epochDay / 7L }.distinct().size.coerceAtLeast(1)
        val priorAvgByCat = priorThreeWeekRows.groupBy { categoryResolver(it.packageName) }
            .mapValues { (_, l) -> l.sumOf { it.foregroundMillis } / priorDistinctWeeks }

        val allCats = curByCat.keys + priorAvgByCat.keys
        return allCats.map { cat ->
            val cur = curByCat[cat] ?: 0L
            val avg = priorAvgByCat[cat] ?: 0L
            CategoryDelta(cat, cur, avg, cur - avg)
        }.maxByOrNull { kotlin.math.abs(it.deltaMillis) }
    }

    /**
     * D5: Monthly trend points sorted ascending; returns empty unless >= 14 real days exist.
     */
    fun monthlyTrendPoints(dailyRows: List<DailyUsageEntity>): List<Pair<Long, Long>> {
        val grouped = dailyRows.groupBy { it.epochDay }
            .mapValues { (_, l) -> l.sumOf { it.foregroundMillis } }
            .toSortedMap()
        if (grouped.size < 14) return emptyList()
        return grouped.entries.map { it.key to it.value }
    }
}

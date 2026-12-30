package com.lockout.app.domain

import android.content.Context
import android.os.SystemClock
import com.lockout.app.BuildConfig
import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.data.db.DailyPassEntity
import com.lockout.app.data.db.DailyStatsEntity
import com.lockout.app.data.db.LimitHistoryEntity
import com.lockout.app.data.db.LockOutDatabase
import com.lockout.app.data.db.PendingGroupChangeEntity
import com.lockout.app.data.db.PendingRuleChangeEntity
import com.lockout.app.data.db.SessionStateEntity
import com.lockout.app.data.prefs.AppPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class FastLockEntry(
    val packageName: String,
    val appLabel: String,
    val eval: LockEvaluation.Locked,
    val cachedAtElapsedMs: Long,
    val cachedAtEpochDay: Long
)

class LockOutEngine(
    private val context: Context,
    private val db: LockOutDatabase,
    private val prefs: AppPrefs,
    private val clockGuard: ClockTamperGuard,
    private val usageTracker: UsageTracker
) {
    private val pauseGraceUntilElapsed = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val fastLockCache = java.util.concurrent.ConcurrentHashMap<String, FastLockEntry>()
    @Volatile
    private var cachedDomainRules: List<AppRuleEntity>? = null
    @Volatile
    private var cachedDomainRulesAtMs: Long = 0L

    fun invalidateRuleCaches() {
        cachedDomainRules = null
        cachedDomainRulesAtMs = 0L
        fastLockCache.clear()
    }

    /**
     * Zero-latency (< 0.1ms) in-memory check used synchronously by AccessibilityService
     * so locked apps are covered in ~1 frame before drawing.
     */
    fun peekFastLocked(packageName: String): FastLockEntry? {
        if (isDebugUnlockedNow()) return null
        val entry = fastLockCache[packageName] ?: return null
        val elapsedNow = SystemClock.elapsedRealtime()
        val epochDay = clockGuard.currentEpochDay()
        if (entry.cachedAtEpochDay != epochDay) {
            fastLockCache.remove(packageName)
            return null
        }
        val targetElapsed = entry.eval.unlockTargetElapsedMs
        if (targetElapsed != null && targetElapsed > 0L && elapsedNow >= targetElapsed) {
            fastLockCache.remove(packageName)
            return null
        }
        // Cache entries remain fresh for 15s (background monitor refreshes every 1s)
        if (elapsedNow - entry.cachedAtElapsedMs > 15_000L) {
            fastLockCache.remove(packageName)
            return null
        }
        return entry
    }

    suspend fun refreshFastLockCache() = withContext(Dispatchers.IO) {
        if (isDebugUnlockedNow()) {
            fastLockCache.clear()
            return@withContext
        }
        val pm = context.packageManager
        val candidates = mutableSetOf<String>()
        db.appRuleDao().getAll().filter { it.isEnabled }.forEach { candidates.add(it.packageName) }
        db.appGroupDao().getAllMembers().forEach { candidates.add(it.packageName) }
        db.quarantinedAppDao().getActive().forEach { candidates.add(it.packageName) }

        val elapsedNow = SystemClock.elapsedRealtime()
        val epochDay = clockGuard.currentEpochDay()
        for (pkg in candidates) {
            val eval = evaluatePackage(pkg)
            if (eval is LockEvaluation.Locked) {
                val label = runCatching {
                    val info = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        pm.getApplicationInfo(pkg, android.content.pm.PackageManager.ApplicationInfoFlags.of(0))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getApplicationInfo(pkg, 0)
                    }
                    pm.getApplicationLabel(info).toString()
                }.getOrDefault(pkg)
                fastLockCache[pkg] = FastLockEntry(pkg, label, eval, elapsedNow, epochDay)
            } else {
                fastLockCache.remove(pkg)
            }
        }
    }

    fun allowAfterPause(packageName: String, durationMinutes: Int = 5) {
        pauseGraceUntilElapsed[packageName] = SystemClock.elapsedRealtime() + durationMinutes * 60_000L
    }

    suspend fun shouldShowPauseBeforeOpen(packageName: String): Boolean = withContext(Dispatchers.IO) {
        if (!prefs.pauseBeforeOpenEnabled && !prefs.growingPauseEnabled && !prefs.pickYourTimeEnabled) return@withContext false
        if (isDebugUnlockedNow() || NeverLockAllowlist.isNeverLock(context, packageName)) return@withContext false
        val grace = pauseGraceUntilElapsed[packageName] ?: 0L
        if (SystemClock.elapsedRealtime() < grace) return@withContext false
        val rule = db.appRuleDao().getByPackage(packageName)
        if (rule != null && rule.isEnabled && (rule.dailyLimitMinutes != null || rule.dailyOpenLimit != null || rule.sessionLimitMinutes != null)) {
            return@withContext true
        }
        val groupIds = db.appGroupDao().getGroupIdsForPackage(packageName).toSet()
        if (groupIds.isEmpty()) return@withContext false
        db.appGroupDao().getGroups().any { it.isEnabled && it.groupId in groupIds }
    }

    fun nextGrowingPauseSeconds(packageName: String): Int {
        val todayDay = clockGuard.currentEpochDay()
        if (prefs.pauseOpenCountDay != todayDay) {
            prefs.pauseOpenCountDay = todayDay
            prefs.pauseOpenCountsCsv = ""
        }
        val map = prefs.pauseOpenCountsCsv.split(',')
            .mapNotNull { entry ->
                val parts = entry.split(':')
                if (parts.size == 2) parts[0] to (parts[1].toIntOrNull() ?: 0) else null
            }.toMap().toMutableMap()
        val prev = map[packageName] ?: 0
        map[packageName] = prev + 1
        prefs.pauseOpenCountsCsv = map.entries.joinToString(",") { "${it.key}:${it.value}" }
        return if (prefs.growingPauseEnabled) {
            BlockingFeaturesMath.growingPauseSeconds(prev)
        } else {
            prefs.pauseDurationSeconds.coerceIn(3, 60)
        }
    }

    fun allowPickYourTime(packageName: String, minutes: Int) {
        val clamped = minutes.coerceIn(1, 10)
        val expires = SystemClock.elapsedRealtime() + clamped * 60_000L
        prefs.pickTimePkg = packageName
        prefs.pickTimeExpiresElapsedMs = expires
        allowAfterPause(packageName, clamped)
    }

    private fun isDeveloperBypassAllowed(): Boolean = BuildConfig.DEBUG || prefs.tempDevMenuUnlocked

    fun isDebugUnlockedNow(): Boolean {
        if (!isDeveloperBypassAllowed()) return false
        val rem = prefs.debugUnlockAllUntilElapsedMs - SystemClock.elapsedRealtime()
        return rem in 1L..(60L * 60_000L)
    }

    fun debugUnlockRemainingMillis(): Long {
        if (!isDeveloperBypassAllowed()) return 0L
        return LiveTimerMath.debugUnlockRemainingMillis(
            untilElapsedMs = prefs.debugUnlockAllUntilElapsedMs,
            nowElapsedMs = SystemClock.elapsedRealtime()
        )
    }

    fun triggerDebugUnlockAll(minutes: Int = 30) {
        if (!isDeveloperBypassAllowed()) return
        prefs.debugUnlockAllUntilElapsedMs = SystemClock.elapsedRealtime() + minutes * 60_000L
        fastLockCache.clear()
    }

    fun clearDebugUnlockAll() {
        prefs.debugUnlockAllUntilElapsedMs = 0L
    }

    suspend fun onTickRolloverAndAutoLimits() = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val isNewDayRollover = prefs.lastAutoReduceRolloverEpochDay != epochDay

        // 0. Remove any exact duplicate schedule rows created before template dedupe
        val seenSchedules = HashSet<String>()
        val dedupeCandidates = db.scheduleDao().getAll()
            .sortedWith(compareByDescending<com.lockout.app.data.db.ScheduleEntity> { it.isEnabled }.thenBy { it.scheduleId })
        for (sched in dedupeCandidates) {
            val key = "${sched.name}|${sched.daysMask}|${sched.startMinute}|${sched.endMinute}|${sched.groupIdsCsv}|${sched.packageNamesCsv}"
            if (!seenSchedules.add(key)) {
                db.scheduleDao().deleteById(sched.scheduleId)
            }
        }

        // 1. Apply due pending rule changes (looser limits / manual raises queued for today)
        val dueRules = db.pendingChangeDao().getDueRuleChanges(epochDay)
        for (pending in dueRules) {
            val existing = db.appRuleDao().getByPackage(pending.packageName)
            if (existing != null) {
                val freq = AutoReduceFrequency.fromString(existing.autoReduceFrequency)
                val wasManualRaise = pending.newDailyLimitMinutes != null &&
                    existing.dailyLimitMinutes != null &&
                    pending.newDailyLimitMinutes > existing.dailyLimitMinutes
                val nextDue = if (existing.autoReduceEnabled && wasManualRaise) {
                    AutoReduceEngine.scheduleFrom(epochDay, freq)
                } else {
                    existing.autoReduceNextEpochDay
                }
                db.appRuleDao().upsert(
                    existing.copy(
                        dailyLimitMinutes = pending.newDailyLimitMinutes,
                        dailyOpenLimit = pending.newDailyOpenLimit,
                        sessionLimitMinutes = pending.newSessionLimitMinutes,
                        sessionCooldownMinutes = pending.newSessionCooldownMinutes,
                        bedtimeEnabled = pending.newBedtimeEnabled,
                        isEnabled = pending.newIsEnabled,
                        autoReduceNextEpochDay = nextDue,
                        autoReduceNotifiedEpochDay = if (wasManualRaise) null else existing.autoReduceNotifiedEpochDay,
                        updatedAtEpochMs = clockGuard.currentEpochMillis()
                    )
                )
                if (pending.newDailyLimitMinutes != null && pending.newDailyLimitMinutes != existing.dailyLimitMinutes) {
                    db.limitHistoryDao().insert(
                        LimitHistoryEntity(
                            targetType = "APP",
                            targetKey = existing.packageName,
                            epochDay = epochDay,
                            limitMinutes = pending.newDailyLimitMinutes,
                            source = "MANUAL"
                        )
                    )
                }
            }
            db.pendingChangeDao().deleteRuleChange(pending.packageName)
        }

        val dueGroups = db.pendingChangeDao().getDueGroupChanges(epochDay)
        for (pg in dueGroups) {
            if (pg.deleteGroup) {
                db.appGroupDao().clearMembersForGroup(pg.groupId)
                db.appGroupDao().deleteGroup(pg.groupId)
            } else {
                val grp = db.appGroupDao().getGroups().firstOrNull { it.groupId == pg.groupId }
                if (grp != null) {
                    val freq = AutoReduceFrequency.fromString(grp.autoReduceFrequency)
                    val wasRaise = pg.newSharedDailyLimitMinutes > grp.sharedDailyLimitMinutes
                    val nextDue = if (grp.autoReduceEnabled && wasRaise) {
                        AutoReduceEngine.scheduleFrom(epochDay, freq)
                    } else {
                        grp.autoReduceNextEpochDay
                    }
                    db.appGroupDao().upsertGroup(
                        grp.copy(
                            sharedDailyLimitMinutes = pg.newSharedDailyLimitMinutes,
                            isEnabled = pg.newIsEnabled,
                            autoReduceNextEpochDay = nextDue,
                            autoReduceNotifiedEpochDay = if (wasRaise) null else grp.autoReduceNotifiedEpochDay
                        )
                    )
                    if (pg.newSharedDailyLimitMinutes != grp.sharedDailyLimitMinutes) {
                        db.limitHistoryDao().insert(
                            LimitHistoryEntity(
                                targetType = "GROUP",
                                targetKey = grp.groupId.toString(),
                                epochDay = epochDay,
                                limitMinutes = pg.newSharedDailyLimitMinutes,
                                source = "MANUAL"
                            )
                        )
                    }
                }
            }
            db.pendingChangeDao().deleteGroupChange(pg.groupId)
        }

        // 2. Per-app and per-group Auto Reduce (midnight/rollover only for apply; once/day for day-before notify)
        runPerAppAndGroupAutoReduce(epochDay, isNewDayRollover)

        if (isNewDayRollover) {
            prefs.lastAutoReduceRolloverEpochDay = epochDay
            db.quarantinedAppDao().releaseDue(epochDay)
            invalidateRuleCaches()
        }

        // 3. Reset stale session_state from previous days
        for (st in db.sessionStateDao().getAll()) {
            if (st.epochDay < epochDay) {
                db.sessionStateDao().upsert(
                    SessionStateEntity(
                        packageName = st.packageName,
                        epochDay = epochDay
                    )
                )
            }
        }
    }

    private suspend fun runPerAppAndGroupAutoReduce(todayEpochDay: Long, isNewDayRollover: Boolean) {
        // Apps
        for (rule in db.appRuleDao().getAll()) {
            if (!rule.isEnabled || !rule.autoReduceEnabled || rule.dailyLimitMinutes == null) continue
            if (NeverLockAllowlist.isNeverLock(context, rule.packageName)) continue

            val config = AutoReduceConfig(
                enabled = true,
                stepMinutes = rule.autoReduceStepMinutes,
                frequency = AutoReduceFrequency.fromString(rule.autoReduceFrequency),
                minMinutes = rule.autoReduceMinMinutes,
                nextEpochDay = rule.autoReduceNextEpochDay,
                notifiedEpochDay = rule.autoReduceNotifiedEpochDay
            )
            when (val action = AutoReduceEngine.evaluate(rule.dailyLimitMinutes, config, todayEpochDay, isNewDayRollover)) {
                is AutoReduceAction.ApplyOneStep -> {
                    db.appRuleDao().upsert(
                        rule.copy(
                            dailyLimitMinutes = action.newLimitMinutes,
                            autoReduceNextEpochDay = action.nextDueEpochDay,
                            autoReduceNotifiedEpochDay = null,
                            updatedAtEpochMs = clockGuard.currentEpochMillis()
                        )
                    )
                    db.limitHistoryDao().insert(
                        LimitHistoryEntity(
                            targetType = "APP",
                            targetKey = rule.packageName,
                            epochDay = todayEpochDay,
                            limitMinutes = action.newLimitMinutes,
                            source = "AUTO_REDUCE"
                        )
                    )
                }
                is AutoReduceAction.NotifyDayBefore -> {
                    NotificationHelper.showAutoReduceTomorrow(
                        context = context,
                        name = rule.appLabel,
                        newLimitMinutes = action.upcomingLimitMinutes,
                        key = "app_${rule.packageName}"
                    )
                    db.appRuleDao().upsert(rule.copy(autoReduceNotifiedEpochDay = action.dueEpochDay))
                }
                AutoReduceAction.None -> Unit
            }
        }

        // Groups
        for (grp in db.appGroupDao().getGroups()) {
            if (!grp.isEnabled || !grp.autoReduceEnabled) continue
            val config = AutoReduceConfig(
                enabled = true,
                stepMinutes = grp.autoReduceStepMinutes,
                frequency = AutoReduceFrequency.fromString(grp.autoReduceFrequency),
                minMinutes = grp.autoReduceMinMinutes,
                nextEpochDay = grp.autoReduceNextEpochDay,
                notifiedEpochDay = grp.autoReduceNotifiedEpochDay
            )
            when (val action = AutoReduceEngine.evaluate(grp.sharedDailyLimitMinutes, config, todayEpochDay, isNewDayRollover)) {
                is AutoReduceAction.ApplyOneStep -> {
                    db.appGroupDao().upsertGroup(
                        grp.copy(
                            sharedDailyLimitMinutes = action.newLimitMinutes,
                            autoReduceNextEpochDay = action.nextDueEpochDay,
                            autoReduceNotifiedEpochDay = null
                        )
                    )
                    db.limitHistoryDao().insert(
                        LimitHistoryEntity(
                            targetType = "GROUP",
                            targetKey = grp.groupId.toString(),
                            epochDay = todayEpochDay,
                            limitMinutes = action.newLimitMinutes,
                            source = "AUTO_REDUCE"
                        )
                    )
                }
                is AutoReduceAction.NotifyDayBefore -> {
                    NotificationHelper.showAutoReduceTomorrow(
                        context = context,
                        name = grp.name,
                        newLimitMinutes = action.upcomingLimitMinutes,
                        key = "grp_${grp.groupId}"
                    )
                    db.appGroupDao().upsertGroup(grp.copy(autoReduceNotifiedEpochDay = action.dueEpochDay))
                }
                AutoReduceAction.None -> Unit
            }
        }
    }

    suspend fun evaluatePackage(packageName: String): LockEvaluation = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val elapsedNow = SystemClock.elapsedRealtime()
        val isNeverLock = NeverLockAllowlist.isNeverLock(context, packageName)
        val debugUnlocked = isDebugUnlockedNow()

        if (isNeverLock || debugUnlocked) {
            return@withContext LockEvaluation.Allowed()
        }

        val rule = db.appRuleDao().getByPackage(packageName)
        val todayUsageList = db.dailyUsageDao().getForDay(epochDay)
        val usageMap = todayUsageList.associateBy { it.packageName }
        val appUsage = usageMap[packageName]
        val nowWallMs = clockGuard.currentEpochMillis()
        val nowMinute = clockGuard.currentMinuteOfDay()
        val todayDayOfWeek = LocalDate.ofEpochDay(epochDay).dayOfWeek

        // F7: New app quarantine until Settings Day
        val quarantine = db.quarantinedAppDao().get(packageName)
        if (quarantine != null && !quarantine.released && epochDay < quarantine.releaseEpochDay) {
            return@withContext LockEvaluation.Locked(
                reason = LockReason.BEDTIME,
                detailMessage = "New app quarantined until Settings Day",
                unlockInfo = "Unlocks on Settings Day",
                todayUsageMillis = appUsage?.foregroundMillis ?: 0L,
                canUsePass = false
            )
        }

        // Build group inputs for this package
        val memberGroupIds = db.appGroupDao().getGroupIdsForPackage(packageName).toSet()
        val allGroups = db.appGroupDao().getGroups().filter { it.groupId in memberGroupIds }
        val allMembers = db.appGroupDao().getAllMembers().groupBy { it.groupId }

        // F1: Focus Now (non-cancellable block on chosen groups)
        if (BlockingFeaturesMath.isFocusNowActive(
                prefs.focusActiveUntilElapsedMs,
                prefs.focusActiveUntilWallMs,
                elapsedNow,
                nowWallMs
            )
        ) {
            val focusGroupIds = BlockingFeaturesMath.parseLongCsv(prefs.focusGroupIdsCsv)
            if (memberGroupIds.any { it in focusGroupIds }) {
                val remMs = BlockingFeaturesMath.focusRemainingMillis(
                    prefs.focusActiveUntilElapsedMs,
                    prefs.focusActiveUntilWallMs,
                    elapsedNow,
                    nowWallMs
                )
                val remMin = (remMs / 60_000L) + 1L
                return@withContext LockEvaluation.Locked(
                    reason = LockReason.GROUP_TIME_LIMIT,
                    detailMessage = prefs.focusLabel.ifBlank { "Focus Now active" },
                    unlockInfo = "Unlocks in ${remMin}m",
                    todayUsageMillis = appUsage?.foregroundMillis ?: 0L,
                    canUsePass = false,
                    unlockTargetElapsedMs = elapsedNow + remMs,
                    unlockWindowMs = remMs.coerceAtLeast(15 * 60_000L)
                )
            }
        }

        // F2: Weekday Schedules (Class, Study, Exam week templates)
        for (sched in db.scheduleDao().getAll()) {
            if (!BlockingFeaturesMath.isScheduleActive(sched, todayDayOfWeek, nowMinute)) continue
            val sGroups = BlockingFeaturesMath.parseLongCsv(sched.groupIdsCsv)
            val sPkgs = BlockingFeaturesMath.parseStringCsv(sched.packageNamesCsv)
            val hitsGroup = memberGroupIds.any { it in sGroups }
            val hitsPkg = packageName in sPkgs
            val hitsAllLimited = sGroups.isEmpty() && sPkgs.isEmpty() && rule?.isEnabled == true
            if (hitsGroup || hitsPkg || hitsAllLimited) {
                return@withContext LockEvaluation.Locked(
                    reason = LockReason.BEDTIME,
                    detailMessage = "Schedule: ${sched.name}",
                    unlockInfo = String.format("Unlocks at %02d:%02d", (sched.endMinute / 60) % 24, sched.endMinute % 60),
                    todayUsageMillis = appUsage?.foregroundMillis ?: 0L,
                    canUsePass = false
                )
            }
        }

        // F3: Morning lock (45m default after first unlock of day)
        if (BlockingFeaturesMath.isMorningLockActive(
                enabled = prefs.morningLockEnabled,
                lockMinutes = prefs.morningLockMinutes,
                firstUnlockDay = prefs.firstUnlockEpochDay,
                todayDay = epochDay,
                firstUnlockElapsedMs = prefs.firstUnlockElapsedMs,
                firstUnlockWallMs = prefs.firstUnlockWallMs,
                nowElapsedMs = elapsedNow,
                nowWallMs = nowWallMs
            )
        ) {
            val restrictedForMorning = (rule?.isEnabled == true) ||
                memberGroupIds.isNotEmpty() ||
                packageName in BlockingFeaturesMath.parseStringCsv(prefs.morningLockPackagesCsv)
            if (restrictedForMorning) {
                val remMs = BlockingFeaturesMath.morningLockRemainingMillis(
                    prefs.morningLockMinutes,
                    prefs.firstUnlockElapsedMs,
                    prefs.firstUnlockWallMs,
                    elapsedNow,
                    nowWallMs
                )
                val remMin = (remMs / 60_000L) + 1L
                return@withContext LockEvaluation.Locked(
                    reason = LockReason.BEDTIME,
                    detailMessage = "Morning lock active",
                    unlockInfo = "Unlocks in ${remMin}m",
                    todayUsageMillis = appUsage?.foregroundMillis ?: 0L,
                    canUsePass = false,
                    unlockTargetElapsedMs = elapsedNow + remMs,
                    unlockWindowMs = prefs.morningLockMinutes * 60_000L
                )
            }
        }

        // F4: Total daily budget across all limited apps (including enabled group members)
        if (prefs.totalDailyBudgetMinutes > 0) {
            val allEnabledGroups = db.appGroupDao().getGroups().filter { it.isEnabled }.map { it.groupId }.toSet()
            val allGroupMemberPkgs = allMembers
                .filterKeys { it in allEnabledGroups }
                .values
                .flatten()
                .map { it.packageName }
                .toSet()
            val limitedPkgs = db.appRuleDao().getAll()
                .filter { it.isEnabled }
                .map { it.packageName }
                .toSet() + allGroupMemberPkgs
            val isTargetLimited = packageName in limitedPkgs
            if (isTargetLimited) {
                val combinedMs = limitedPkgs.sumOf { p -> usageMap[p]?.foregroundMillis ?: 0L }
                if (BlockingFeaturesMath.isTotalBudgetExceeded(combinedMs, prefs.totalDailyBudgetMinutes)) {
                    return@withContext LockEvaluation.Locked(
                        reason = LockReason.DAILY_TIME_LIMIT,
                        detailMessage = "Total daily budget reached (${prefs.totalDailyBudgetMinutes}m)",
                        unlockInfo = "Unlocks at midnight",
                        todayUsageMillis = appUsage?.foregroundMillis ?: 0L,
                        canUsePass = false
                    )
                }
            }
        }

        // F6: Pick-your-time expiry lock
        if (prefs.pickTimePkg == packageName && prefs.pickTimeExpiresElapsedMs > 0L && elapsedNow >= prefs.pickTimeExpiresElapsedMs) {
            prefs.pickTimePkg = ""
            prefs.pickTimeExpiresElapsedMs = 0L
            return@withContext LockEvaluation.Locked(
                reason = LockReason.SESSION_COOLDOWN,
                detailMessage = "Chosen timer ended",
                unlockInfo = "Close and try again later",
                todayUsageMillis = appUsage?.foregroundMillis ?: 0L,
                canUsePass = false
            )
        }

        val groupInputs = allGroups.map { grp ->
            val pkgs = allMembers[grp.groupId].orEmpty().map { it.packageName }
            val sumMs = pkgs.sumOf { p -> usageMap[p]?.foregroundMillis ?: 0L }
            GroupUsageInput(grp, sumMs)
        }

        val sessionState = db.sessionStateDao().get(packageName)
        val pass = db.dailyPassDao().getPass(epochDay, packageName)

        val eval = LimitEvaluator.evaluate(
            rule = rule,
            todayUsageMillis = appUsage?.foregroundMillis ?: 0L,
            todayOpenCount = appUsage?.openCount ?: 0,
            groups = groupInputs,
            sessionState = sessionState,
            todayPass = pass,
            bedtimeGlobalEnabled = prefs.bedtimeEnabled,
            bedtimeStartMinute = prefs.bedtimeStartMinute,
            bedtimeEndMinute = prefs.bedtimeEndMinute,
            currentMinuteOfDay = clockGuard.currentMinuteOfDay(),
            elapsedNowMs = elapsedNow,
            isNeverLock = false,
            debugUnlocked = false
        )
        if (eval is LockEvaluation.Locked) {
            fastLockCache[packageName] = FastLockEntry(
                packageName = packageName,
                appLabel = rule?.appLabel ?: packageName,
                eval = eval,
                cachedAtElapsedMs = elapsedNow,
                cachedAtEpochDay = epochDay
            )
        }
        eval
    }

    /**
     * Checks if any locked app matches a domain visited in Chrome or Brave.
     * Returns the packageName of the locked app that owns the domain, or null.
     */
    suspend fun findLockedAppForDomain(rawUrl: String): String? = withContext(Dispatchers.IO) {
        val now = SystemClock.elapsedRealtime()
        val rules = cachedDomainRules?.takeIf { now - cachedDomainRulesAtMs < 15_000L }
            ?: db.appRuleDao().getAll()
                .filter { it.isEnabled && it.blockedDomainsCsv.isNotBlank() }
                .also {
                    cachedDomainRules = it
                    cachedDomainRulesAtMs = now
                }
        for (rule in rules) {
            if (DomainMatcher.matchesAny(rawUrl, rule.blockedDomainsCsv)) {
                val eval = evaluatePackage(rule.packageName)
                if (eval is LockEvaluation.Locked) {
                    return@withContext rule.packageName
                }
            }
        }
        null
    }

    suspend fun isCurrentlyLocked(packageName: String): Boolean {
        return evaluatePackage(packageName) is LockEvaluation.Locked
    }

    suspend fun grant15MinutePass(packageName: String): Boolean = withContext(Dispatchers.IO) {
        val eval = evaluatePackage(packageName)
        if (eval !is LockEvaluation.Locked || !eval.canUsePass) return@withContext false

        val epochDay = clockGuard.currentEpochDay()
        val existing = db.dailyPassDao().getPass(epochDay, packageName)
        if (existing != null) return@withContext false

        val now = SystemClock.elapsedRealtime()
        db.dailyPassDao().upsert(
            DailyPassEntity(
                epochDay = epochDay,
                packageName = packageName,
                grantedAtElapsedMs = now,
                expiresAtElapsedMs = now + LimitEvaluator.PASS_DURATION_MS
            )
        )
        fastLockCache.remove(packageName)
        true
    }

    suspend fun updateSessionAndWarnings(activePackage: String?) = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val now = SystemClock.elapsedRealtime()
        val allStates = db.sessionStateDao().getAll()

        // Pause any previously active sitting that is no longer foreground
        for (st in allStates) {
            if (st.packageName != activePackage && st.sittingStartElapsedMs > 0L) {
                val delta = (now - st.sittingStartElapsedMs).coerceAtLeast(0L)
                db.sessionStateDao().upsert(
                    st.copy(
                        sittingStartElapsedMs = 0L,
                        accumulatedSittingMs = st.accumulatedSittingMs + delta
                    )
                )
            }
        }

        if (activePackage == null) return@withContext
        val rule = db.appRuleDao().getByPackage(activePackage)
        val hasEnabledGroup = if (rule?.isEnabled == true) true else {
            val memberIds = db.appGroupDao().getGroupIdsForPackage(activePackage).toSet()
            memberIds.isNotEmpty() && db.appGroupDao().getGroups().any { it.isEnabled && it.groupId in memberIds }
        }
        if (!hasEnabledGroup) return@withContext

        var st = db.sessionStateDao().get(activePackage)
            ?: SessionStateEntity(packageName = activePackage, epochDay = epochDay)

        if (st.epochDay != epochDay) {
            st = SessionStateEntity(packageName = activePackage, epochDay = epochDay)
        }

        if (st.sittingStartElapsedMs == 0L && st.cooldownUntilElapsedMs <= now) {
            st = st.copy(sittingStartElapsedMs = now)
            db.sessionStateDao().upsert(st)
        }

        // Check if sitting limit just expired -> start cooldown
        if (rule != null && rule.isEnabled && rule.sessionLimitMinutes != null && st.sittingStartElapsedMs > 0L) {
            val activeSittingMs = st.accumulatedSittingMs + (now - st.sittingStartElapsedMs).coerceAtLeast(0L)
            if (activeSittingMs >= rule.sessionLimitMinutes * 60_000L && st.cooldownUntilElapsedMs <= now) {
                val cooldownMs = (rule.sessionCooldownMinutes ?: 10) * 60_000L
                st = st.copy(
                    sittingStartElapsedMs = 0L,
                    accumulatedSittingMs = 0L,
                    cooldownUntilElapsedMs = now + cooldownMs
                )
                db.sessionStateDao().upsert(st)
            }
        }

        // 5-min and 1-min warning notifications (applies to both per-app and group-limited apps)
        val eval = evaluatePackage(activePackage)
        if (eval is LockEvaluation.Allowed && eval.minRemainingMillis != null) {
            val secsLeft = eval.minRemainingMillis / 1000L
            val freshSt = db.sessionStateDao().get(activePackage) ?: st
            val warnLabel = rule?.appLabel ?: runCatching {
                val pm = context.packageManager
                val info = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    pm.getApplicationInfo(activePackage, android.content.pm.PackageManager.ApplicationInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(activePackage, 0)
                }
                pm.getApplicationLabel(info).toString()
            }.getOrDefault(activePackage)
            if (secsLeft in 61L..300L && freshSt.lastWarningMinutesSent > 5) {
                NotificationHelper.showTimeWarning(context, warnLabel, 5, activePackage)
                db.sessionStateDao().upsert(freshSt.copy(lastWarningMinutesSent = 5))
            } else if (secsLeft in 1L..60L && freshSt.lastWarningMinutesSent > 1) {
                NotificationHelper.showTimeWarning(context, warnLabel, 1, activePackage)
                db.sessionStateDao().upsert(freshSt.copy(lastWarningMinutesSent = 1))
            }
        }
    }

    suspend fun saveRuleWithPolicy(
        proposed: AppRuleEntity
    ): RuleChangeDecision = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val today = LocalDate.ofEpochDay(epochDay)
        val existing = db.appRuleDao().getByPackage(proposed.packageName)
        val effectiveSettingsDay = if (isDebugUnlockedNow()) today.dayOfWeek else prefs.settingsDayOfWeek
        val decision = SettingsDayPolicy.evaluateRuleChange(
            existing = existing,
            proposed = proposed,
            today = today,
            settingsDay = effectiveSettingsDay
        )
        when (decision) {
            RuleChangeDecision.APPLY_NOW -> {
                val freq = AutoReduceFrequency.fromString(proposed.autoReduceFrequency)
                val nextDue = if (proposed.autoReduceEnabled && proposed.dailyLimitMinutes != null) {
                    if (existing?.autoReduceEnabled == true && existing.autoReduceFrequency == proposed.autoReduceFrequency && existing.autoReduceNextEpochDay != null) {
                        existing.autoReduceNextEpochDay
                    } else {
                        AutoReduceEngine.scheduleFrom(epochDay, freq)
                    }
                } else {
                    null
                }
                val finalRule = proposed.copy(autoReduceNextEpochDay = nextDue)
                db.appRuleDao().upsert(finalRule)
                db.pendingChangeDao().deleteRuleChange(proposed.packageName)
                invalidateRuleCaches()
                if (finalRule.dailyLimitMinutes != null && finalRule.dailyLimitMinutes != existing?.dailyLimitMinutes) {
                    db.limitHistoryDao().insert(
                        LimitHistoryEntity(
                            targetType = "APP",
                            targetKey = finalRule.packageName,
                            epochDay = epochDay,
                            limitMinutes = finalRule.dailyLimitMinutes,
                            source = "MANUAL"
                        )
                    )
                }
            }
            RuleChangeDecision.QUEUE_FOR_TOMORROW -> {
                // Only update Auto Reduce immediately if the Auto Reduce edit itself isn't loosening
                if (existing != null) {
                    val autoReduceLooser = SettingsDayPolicy.isAutoReduceLooser(
                        oldEnabled = existing.autoReduceEnabled,
                        oldStep = existing.autoReduceStepMinutes,
                        oldFreq = AutoReduceFrequency.fromString(existing.autoReduceFrequency),
                        oldMin = existing.autoReduceMinMinutes,
                        newEnabled = proposed.autoReduceEnabled,
                        newStep = proposed.autoReduceStepMinutes,
                        newFreq = AutoReduceFrequency.fromString(proposed.autoReduceFrequency),
                        newMin = proposed.autoReduceMinMinutes
                    )
                    if (!autoReduceLooser) {
                        val freq = AutoReduceFrequency.fromString(proposed.autoReduceFrequency)
                        val restartedDue = if (proposed.autoReduceEnabled) {
                            AutoReduceEngine.restartScheduleAfterManualRaise(epochDay + 1L, freq)
                        } else {
                            null
                        }
                        db.appRuleDao().upsert(
                            existing.copy(
                                autoReduceEnabled = proposed.autoReduceEnabled,
                                autoReduceStepMinutes = proposed.autoReduceStepMinutes,
                                autoReduceFrequency = proposed.autoReduceFrequency,
                                autoReduceMinMinutes = proposed.autoReduceMinMinutes,
                                autoReduceNextEpochDay = restartedDue,
                                autoReduceNotifiedEpochDay = null
                            )
                        )
                    }
                }
                db.pendingChangeDao().upsertRuleChange(
                    PendingRuleChangeEntity(
                        packageName = proposed.packageName,
                        newDailyLimitMinutes = proposed.dailyLimitMinutes,
                        newDailyOpenLimit = proposed.dailyOpenLimit,
                        newSessionLimitMinutes = proposed.sessionLimitMinutes,
                        newSessionCooldownMinutes = proposed.sessionCooldownMinutes,
                        newBedtimeEnabled = proposed.bedtimeEnabled,
                        newIsEnabled = proposed.isEnabled,
                        effectiveEpochDay = epochDay + 1L
                    )
                )
            }
            RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY -> Unit
        }
        decision
    }

    suspend fun saveGroupWithPolicy(
        group: AppGroupEntity,
        memberPackages: List<String>
    ): RuleChangeDecision = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val today = LocalDate.ofEpochDay(epochDay)
        val existing = if (group.groupId > 0L) db.appGroupDao().getGroups().firstOrNull { it.groupId == group.groupId } else null
        val existingMembers = if (existing != null) {
            db.appGroupDao().getAllMembers()
                .filter { it.groupId == existing.groupId }
                .map { it.packageName }
                .toSet()
        } else emptySet()

        val freq = AutoReduceFrequency.fromString(group.autoReduceFrequency)
        val isLoosening = existing != null && SettingsDayPolicy.isGroupLooser(
            existing = existing,
            proposed = group,
            existingMembers = existingMembers,
            proposedMembers = memberPackages.toSet()
        )

        if (!isLoosening) {
            val nextDue = if (group.autoReduceEnabled) {
                if (existing?.autoReduceEnabled == true && existing.autoReduceFrequency == group.autoReduceFrequency && existing.autoReduceNextEpochDay != null) {
                    existing.autoReduceNextEpochDay
                } else {
                    AutoReduceEngine.scheduleFrom(epochDay, freq)
                }
            } else {
                null
            }
            val gid = db.appGroupDao().upsertGroup(group.copy(autoReduceNextEpochDay = nextDue))
            db.appGroupDao().clearMembersForGroup(gid)
            memberPackages.forEach { p -> db.appGroupDao().upsertMember(com.lockout.app.data.db.AppGroupMemberCrossRef(gid, p)) }
            invalidateRuleCaches()
            if (existing == null || existing.sharedDailyLimitMinutes != group.sharedDailyLimitMinutes) {
                db.limitHistoryDao().insert(
                    LimitHistoryEntity(
                        targetType = "GROUP",
                        targetKey = gid.toString(),
                        epochDay = epochDay,
                        limitMinutes = group.sharedDailyLimitMinutes,
                        source = "MANUAL"
                    )
                )
            }
            return@withContext RuleChangeDecision.APPLY_NOW
        }

        return@withContext if (isDebugUnlockedNow() || SettingsDayPolicy.isSettingsDay(today, prefs.settingsDayOfWeek)) {
            val restartedDue = if (group.autoReduceEnabled) {
                AutoReduceEngine.restartScheduleAfterManualRaise(epochDay + 1L, freq)
            } else {
                null
            }
            db.appGroupDao().upsertGroup(
                existing!!.copy(
                    name = group.name,
                    autoReduceEnabled = group.autoReduceEnabled,
                    autoReduceStepMinutes = group.autoReduceStepMinutes,
                    autoReduceFrequency = group.autoReduceFrequency,
                    autoReduceMinMinutes = group.autoReduceMinMinutes,
                    autoReduceNextEpochDay = restartedDue,
                    autoReduceNotifiedEpochDay = null
                )
            )
            db.pendingChangeDao().upsertGroupChange(
                PendingGroupChangeEntity(
                    groupId = existing.groupId,
                    newSharedDailyLimitMinutes = group.sharedDailyLimitMinutes,
                    newIsEnabled = group.isEnabled,
                    effectiveEpochDay = epochDay + 1L
                )
            )
            RuleChangeDecision.QUEUE_FOR_TOMORROW
        } else {
            RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY
        }
    }

    suspend fun deleteGroupWithPolicy(group: AppGroupEntity): RuleChangeDecision = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val today = LocalDate.ofEpochDay(epochDay)
        if (!isDebugUnlockedNow() && !SettingsDayPolicy.isSettingsDay(today, prefs.settingsDayOfWeek)) {
            return@withContext RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY
        }
        db.pendingChangeDao().upsertGroupChange(
            PendingGroupChangeEntity(
                groupId = group.groupId,
                newSharedDailyLimitMinutes = group.sharedDailyLimitMinutes,
                newIsEnabled = false,
                deleteGroup = true,
                effectiveEpochDay = epochDay + 1L
            )
        )
        RuleChangeDecision.QUEUE_FOR_TOMORROW
    }

    fun isSettingsDayOrDebugNow(): Boolean {
        if (isDebugUnlockedNow()) return true
        val epochDay = clockGuard.currentEpochDay()
        return SettingsDayPolicy.isSettingsDay(LocalDate.ofEpochDay(epochDay), prefs.settingsDayOfWeek)
    }

    suspend fun setScheduleEnabledWithPolicy(
        schedule: com.lockout.app.data.db.ScheduleEntity,
        enabled: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        if (!enabled && schedule.isEnabled && !isSettingsDayOrDebugNow()) {
            return@withContext false
        }
        db.scheduleDao().upsert(schedule.copy(isEnabled = enabled))
        invalidateRuleCaches()
        true
    }

    suspend fun deleteScheduleWithPolicy(
        schedule: com.lockout.app.data.db.ScheduleEntity
    ): Boolean = withContext(Dispatchers.IO) {
        if (schedule.isEnabled && !isSettingsDayOrDebugNow()) {
            return@withContext false
        }
        db.scheduleDao().deleteById(schedule.scheduleId)
        invalidateRuleCaches()
        true
    }

    suspend fun releaseQuarantinedWithPolicy(packageName: String): Boolean = withContext(Dispatchers.IO) {
        if (!isSettingsDayOrDebugNow()) {
            return@withContext false
        }
        db.quarantinedAppDao().release(packageName)
        invalidateRuleCaches()
        true
    }

    fun updateMorningLockWithPolicy(enabled: Boolean): Boolean {
        if (!enabled && prefs.morningLockEnabled && !isSettingsDayOrDebugNow()) return false
        prefs.morningLockEnabled = enabled
        invalidateRuleCaches()
        return true
    }

    fun updateGrowingPauseWithPolicy(enabled: Boolean): Boolean {
        if (!enabled && prefs.growingPauseEnabled && !isSettingsDayOrDebugNow()) return false
        prefs.growingPauseEnabled = enabled
        invalidateRuleCaches()
        return true
    }

    fun updatePickYourTimeWithPolicy(enabled: Boolean): Boolean {
        if (!enabled && prefs.pickYourTimeEnabled && !isSettingsDayOrDebugNow()) return false
        prefs.pickYourTimeEnabled = enabled
        invalidateRuleCaches()
        return true
    }

    fun updateQuarantineWithPolicy(enabled: Boolean): Boolean {
        if (!enabled && prefs.newAppQuarantineEnabled && !isSettingsDayOrDebugNow()) return false
        prefs.newAppQuarantineEnabled = enabled
        invalidateRuleCaches()
        return true
    }

    fun updateTotalDailyBudgetWithPolicy(newBudgetMinutes: Int): Boolean {
        val current = prefs.totalDailyBudgetMinutes
        val isLooser = current > 0 && (newBudgetMinutes == 0 || newBudgetMinutes > current)
        if (isLooser && !isSettingsDayOrDebugNow()) return false
        prefs.totalDailyBudgetMinutes = newBudgetMinutes.coerceAtLeast(0)
        invalidateRuleCaches()
        return true
    }
}

package com.lockout.app.domain

import android.content.Context
import android.os.SystemClock
import com.lockout.app.BuildConfig
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.data.db.DailyPassEntity
import com.lockout.app.data.db.DailyStatsEntity
import com.lockout.app.data.db.LockOutDatabase
import com.lockout.app.data.db.PendingRuleChangeEntity
import com.lockout.app.data.db.SessionStateEntity
import com.lockout.app.data.prefs.AppPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

class LockOutEngine(
    private val context: Context,
    private val db: LockOutDatabase,
    private val prefs: AppPrefs,
    private val clockGuard: ClockTamperGuard,
    private val usageTracker: UsageTracker
) {
    private val pauseGraceUntilElapsed = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun allowAfterPause(packageName: String, durationMinutes: Int = 5) {
        pauseGraceUntilElapsed[packageName] = SystemClock.elapsedRealtime() + durationMinutes * 60_000L
    }

    suspend fun shouldShowPauseBeforeOpen(packageName: String): Boolean = withContext(Dispatchers.IO) {
        if (!prefs.pauseBeforeOpenEnabled) return@withContext false
        if (isDebugUnlockedNow() || NeverLockAllowlist.isNeverLock(context, packageName)) return@withContext false
        val grace = pauseGraceUntilElapsed[packageName] ?: 0L
        if (SystemClock.elapsedRealtime() < grace) return@withContext false
        val rule = db.appRuleDao().getByPackage(packageName) ?: return@withContext false
        rule.isEnabled && (rule.dailyLimitMinutes != null || rule.dailyOpenLimit != null || rule.sessionLimitMinutes != null)
    }

    fun isDebugUnlockedNow(): Boolean {
        if (!BuildConfig.DEBUG) return false
        return SystemClock.elapsedRealtime() < prefs.debugUnlockAllUntilElapsedMs
    }

    fun triggerDebugUnlockAll(minutes: Int = 30) {
        if (!BuildConfig.DEBUG) return
        prefs.debugUnlockAllUntilElapsedMs = SystemClock.elapsedRealtime() + minutes * 60_000L
    }

    fun clearDebugUnlockAll() {
        prefs.debugUnlockAllUntilElapsedMs = 0L
    }

    suspend fun onTickRolloverAndAutoLimits() = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()

        // 1. Apply due pending rule changes (looser limits / auto-limit increases queued for today)
        val dueRules = db.pendingChangeDao().getDueRuleChanges(epochDay)
        for (pending in dueRules) {
            val existing = db.appRuleDao().getByPackage(pending.packageName)
            if (existing != null) {
                db.appRuleDao().upsert(
                    existing.copy(
                        dailyLimitMinutes = pending.newDailyLimitMinutes,
                        dailyOpenLimit = pending.newDailyOpenLimit,
                        sessionLimitMinutes = pending.newSessionLimitMinutes,
                        sessionCooldownMinutes = pending.newSessionCooldownMinutes,
                        bedtimeEnabled = pending.newBedtimeEnabled,
                        isEnabled = pending.newIsEnabled,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )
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
                    db.appGroupDao().upsertGroup(
                        grp.copy(
                            sharedDailyLimitMinutes = pg.newSharedDailyLimitMinutes,
                            isEnabled = pg.newIsEnabled
                        )
                    )
                }
            }
            db.pendingChangeDao().deleteGroupChange(pg.groupId)
        }

        // 2. Run Auto Limits once per day if enabled
        if (prefs.autoLimitsEnabled && prefs.lastAutoLimitEpochDay != epochDay) {
            runAutoLimits(epochDay)
            prefs.lastAutoLimitEpochDay = epochDay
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

    private suspend fun runAutoLimits(todayEpochDay: Long) {
        val history = db.dailyUsageDao().getSince(todayEpochDay - 7L)
            .filter { it.epochDay < todayEpochDay }
            .groupBy { it.packageName }

        val cutPct = prefs.autoLimitCutPercent
        val rules = db.appRuleDao().getAll()

        for (rule in rules) {
            if (!rule.isEnabled) continue
            if (NeverLockAllowlist.isNeverLock(context, rule.packageName)) continue
            val pkgHistory = history[rule.packageName].orEmpty()
            if (pkgHistory.isEmpty()) continue
            val avgMs = pkgHistory.sumOf { it.foregroundMillis } / pkgHistory.size
            val suggestion = AutoLimitCalculator.compute(avgMs, cutPct) ?: continue

            if (AutoLimitCalculator.isIncrease(rule.dailyLimitMinutes, suggestion.dailyLimitMinutes)) {
                // Automatic increases wait until the next day
                db.pendingChangeDao().upsertRuleChange(
                    PendingRuleChangeEntity(
                        packageName = rule.packageName,
                        newDailyLimitMinutes = suggestion.dailyLimitMinutes,
                        newDailyOpenLimit = rule.dailyOpenLimit,
                        newSessionLimitMinutes = suggestion.sessionLimitMinutes,
                        newSessionCooldownMinutes = suggestion.sessionCooldownMinutes,
                        newBedtimeEnabled = rule.bedtimeEnabled,
                        newIsEnabled = rule.isEnabled,
                        effectiveEpochDay = todayEpochDay + 1L
                    )
                )
            } else {
                // Decreases apply immediately without asking
                db.appRuleDao().upsert(
                    rule.copy(
                        dailyLimitMinutes = suggestion.dailyLimitMinutes,
                        sessionLimitMinutes = suggestion.sessionLimitMinutes,
                        sessionCooldownMinutes = suggestion.sessionCooldownMinutes,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )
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

        // Build group inputs for this package
        val memberGroupIds = db.appGroupDao().getGroupIdsForPackage(packageName).toSet()
        val allGroups = db.appGroupDao().getGroups().filter { it.groupId in memberGroupIds }
        val allMembers = db.appGroupDao().getAllMembers().groupBy { it.groupId }

        val groupInputs = allGroups.map { grp ->
            val pkgs = allMembers[grp.groupId].orEmpty().map { it.packageName }
            val sumMs = pkgs.sumOf { p -> usageMap[p]?.foregroundMillis ?: 0L }
            GroupUsageInput(grp, sumMs)
        }

        val sessionState = db.sessionStateDao().get(packageName)
        val pass = db.dailyPassDao().getPass(epochDay, packageName)

        LimitEvaluator.evaluate(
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
    }

    /**
     * Checks if any locked app matches a domain visited in Chrome or Brave.
     * Returns the packageName of the locked app that owns the domain, or null.
     */
    suspend fun findLockedAppForDomain(rawUrl: String): String? = withContext(Dispatchers.IO) {
        val rules = db.appRuleDao().getAll().filter { it.isEnabled && it.blockedDomainsCsv.isNotBlank() }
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
        val rule = db.appRuleDao().getByPackage(activePackage) ?: return@withContext
        if (!rule.isEnabled) return@withContext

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
        if (rule.sessionLimitMinutes != null && st.sittingStartElapsedMs > 0L) {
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

        // 5-min and 1-min warning notifications (no ongoing notification)
        val eval = evaluatePackage(activePackage)
        if (eval is LockEvaluation.Allowed && eval.minRemainingMillis != null) {
            val minsLeft = (eval.minRemainingMillis / 60_000L).toInt()
            if (minsLeft in 1..5 && minsLeft <= 5 && st.lastWarningMinutesSent > 5) {
                NotificationHelper.showTimeWarning(context, rule.appLabel, 5, activePackage)
                db.sessionStateDao().upsert(st.copy(lastWarningMinutesSent = 5))
            } else if (minsLeft <= 1 && st.lastWarningMinutesSent > 1) {
                NotificationHelper.showTimeWarning(context, rule.appLabel, 1, activePackage)
                db.sessionStateDao().upsert(st.copy(lastWarningMinutesSent = 1))
            }
        }
    }

    suspend fun saveRuleWithPolicy(
        proposed: AppRuleEntity
    ): RuleChangeDecision = withContext(Dispatchers.IO) {
        val epochDay = clockGuard.currentEpochDay()
        val today = LocalDate.ofEpochDay(epochDay)
        val existing = db.appRuleDao().getByPackage(proposed.packageName)
        val decision = SettingsDayPolicy.evaluateRuleChange(
            existing = existing,
            proposed = proposed,
            today = today,
            settingsDay = prefs.settingsDayOfWeek
        )
        when (decision) {
            RuleChangeDecision.APPLY_NOW -> {
                db.appRuleDao().upsert(proposed)
                db.pendingChangeDao().deleteRuleChange(proposed.packageName)
            }
            RuleChangeDecision.QUEUE_FOR_TOMORROW -> {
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
}

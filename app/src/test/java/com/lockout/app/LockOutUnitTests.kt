package com.lockout.app

import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.data.db.DailyPassEntity
import com.lockout.app.data.db.SessionStateEntity
import com.lockout.app.domain.AutoLimitCalculator
import com.lockout.app.domain.ClockMath
import com.lockout.app.domain.DomainMatcher
import com.lockout.app.domain.GroupUsageInput
import com.lockout.app.domain.LimitEvaluator
import com.lockout.app.domain.LockEvaluation
import com.lockout.app.domain.LockReason
import com.lockout.app.domain.RuleChangeDecision
import com.lockout.app.domain.SettingsDayPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset

class LockOutUnitTests {

    @Test
    fun groupLimitLocksBeforeIndividualLimit() {
        val rule = AppRuleEntity(packageName = "com.instagram.android", appLabel = "Instagram", dailyLimitMinutes = 60)
        val group = GroupUsageInput(
            group = AppGroupEntity(groupId = 1, name = "Social", sharedDailyLimitMinutes = 30),
            totalGroupUsageMillis = 31 * 60_000L
        )
        val eval = LimitEvaluator.evaluate(
            rule = rule,
            todayUsageMillis = 15 * 60_000L,
            todayOpenCount = 2,
            groups = listOf(group),
            sessionState = null,
            todayPass = null,
            bedtimeGlobalEnabled = false,
            bedtimeStartMinute = 22 * 60,
            bedtimeEndMinute = 7 * 60,
            currentMinuteOfDay = 14 * 60,
            elapsedNowMs = 100_000L,
            isNeverLock = false,
            debugUnlocked = false
        )
        assertTrue(eval is LockEvaluation.Locked)
        assertEquals(LockReason.GROUP_TIME_LIMIT, (eval as LockEvaluation.Locked).reason)
        assertTrue(eval.canUsePass)
    }

    @Test
    fun bedtimeBlocksPassAndLocksApp() {
        val rule = AppRuleEntity(packageName = "com.zhiliaoapp.musically", appLabel = "TikTok", bedtimeEnabled = true)
        val eval = LimitEvaluator.evaluate(
            rule = rule,
            todayUsageMillis = 5 * 60_000L,
            todayOpenCount = 1,
            groups = emptyList(),
            sessionState = null,
            todayPass = DailyPassEntity(100L, "com.zhiliaoapp.musically", 1000L, 999_999L),
            bedtimeGlobalEnabled = true,
            bedtimeStartMinute = 22 * 60,
            bedtimeEndMinute = 7 * 60,
            currentMinuteOfDay = 23 * 60 + 30, // 23:30
            elapsedNowMs = 50_000L,
            isNeverLock = false,
            debugUnlocked = false
        )
        assertTrue(eval is LockEvaluation.Locked)
        val locked = eval as LockEvaluation.Locked
        assertEquals(LockReason.BEDTIME, locked.reason)
        assertFalse(locked.canUsePass)
    }

    @Test
    fun dailyOpenLimitLocksWhenReached() {
        val rule = AppRuleEntity(packageName = "com.reddit.frontpage", appLabel = "Reddit", dailyOpenLimit = 5)
        val eval = LimitEvaluator.evaluate(
            rule = rule,
            todayUsageMillis = 2 * 60_000L,
            todayOpenCount = 5,
            groups = emptyList(),
            sessionState = null,
            todayPass = null,
            bedtimeGlobalEnabled = false,
            bedtimeStartMinute = 22 * 60,
            bedtimeEndMinute = 7 * 60,
            currentMinuteOfDay = 12 * 60,
            elapsedNowMs = 10_000L,
            isNeverLock = false,
            debugUnlocked = false
        )
        assertTrue(eval is LockEvaluation.Locked)
        assertEquals(LockReason.DAILY_OPEN_LIMIT, (eval as LockEvaluation.Locked).reason)
    }

    @Test
    fun sessionCooldownLocksUntilElapsed() {
        val rule = AppRuleEntity(
            packageName = "com.google.android.youtube",
            appLabel = "YouTube",
            sessionLimitMinutes = 15,
            sessionCooldownMinutes = 10
        )
        val session = SessionStateEntity(
            packageName = "com.google.android.youtube",
            epochDay = 20000L,
            cooldownUntilElapsedMs = 500_000L
        )
        val eval = LimitEvaluator.evaluate(
            rule = rule,
            todayUsageMillis = 15 * 60_000L,
            todayOpenCount = 1,
            groups = emptyList(),
            sessionState = session,
            todayPass = null,
            bedtimeGlobalEnabled = false,
            bedtimeStartMinute = 22 * 60,
            bedtimeEndMinute = 7 * 60,
            currentMinuteOfDay = 15 * 60,
            elapsedNowMs = 200_000L,
            isNeverLock = false,
            debugUnlocked = false
        )
        assertTrue(eval is LockEvaluation.Locked)
        assertEquals(LockReason.SESSION_COOLDOWN, (eval as LockEvaluation.Locked).reason)
    }

    @Test
    fun settingsDayPolicyAllowsTighteningAnyDayAndDelaysLoosening() {
        val existing = AppRuleEntity(packageName = "a.b", appLabel = "App", dailyLimitMinutes = 30)
        val tighter = existing.copy(dailyLimitMinutes = 20)
        val looser = existing.copy(dailyLimitMinutes = 45)

        val monday = LocalDate.of(2026, 12, 28) // Monday
        val sunday = LocalDate.of(2026, 12, 27) // Sunday

        assertEquals(
            RuleChangeDecision.APPLY_NOW,
            SettingsDayPolicy.evaluateRuleChange(existing, tighter, monday, DayOfWeek.SUNDAY)
        )
        assertEquals(
            RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY,
            SettingsDayPolicy.evaluateRuleChange(existing, looser, monday, DayOfWeek.SUNDAY)
        )
        assertEquals(
            RuleChangeDecision.QUEUE_FOR_TOMORROW,
            SettingsDayPolicy.evaluateRuleChange(existing, looser, sunday, DayOfWeek.SUNDAY)
        )
        assertFalse(SettingsDayPolicy.isBackupRestoreAllowed(monday, DayOfWeek.SUNDAY))
        assertTrue(SettingsDayPolicy.isBackupRestoreAllowed(sunday, DayOfWeek.SUNDAY))
    }

    @Test
    fun clockTamperGuardIgnoresBackwardAndForwardJumps() {
        val day0Ms = LocalDate.of(2026, 12, 27).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + 10_000L
        val anchor = ClockMath.evaluate(null, day0Ms, 100_000L, ZoneOffset.UTC)

        // User moves clock forward +2 days while only 1 minute elapsed
        val jumpedForward = ClockMath.evaluate(anchor, day0Ms + 2 * 86_400_000L, 160_000L, ZoneOffset.UTC)
        assertEquals(anchor.effectiveEpochDay, jumpedForward.effectiveEpochDay)

        // User moves clock backward -1 day
        val jumpedBack = ClockMath.evaluate(anchor, day0Ms - 86_400_000L, 200_000L, ZoneOffset.UTC)
        assertEquals(anchor.effectiveEpochDay, jumpedBack.effectiveEpochDay)

        // Reboot with clock set backward -> never goes below anchor.effectiveEpochDay
        val rebooted = ClockMath.evaluate(anchor, day0Ms - 86_400_000L, 5_000L, ZoneOffset.UTC)
        assertEquals(anchor.effectiveEpochDay, rebooted.effectiveEpochDay)
    }

    @Test
    fun autoLimitCalculatorComputesCutAndDetectsIncrease() {
        val suggestion = AutoLimitCalculator.compute(60 * 60_000L, 25)
        assertNotNull(suggestion)
        assertEquals(45, suggestion!!.dailyLimitMinutes)
        assertTrue(AutoLimitCalculator.isIncrease(30, 45))
        assertFalse(AutoLimitCalculator.isIncrease(60, 45))
    }

    @Test
    fun domainMatcherMatchesHostsAndSubdomains() {
        assertTrue(DomainMatcher.matchesAny("https://www.instagram.com/reels/", "instagram.com, x.com"))
        assertTrue(DomainMatcher.matchesAny("m.youtube.com/watch?v=123", "youtube.com"))
        assertTrue(DomainMatcher.matchesAny("https://x.com:443/home?lang=en", "x.com"))
        assertFalse(DomainMatcher.matchesAny("https://developer.android.com", "instagram.com, youtube.com"))
        assertFalse(DomainMatcher.matchesAny("not a url", "instagram.com"))
    }

    @Test
    fun activePassAllowsUntilExpiryThenLocks() {
        val rule = AppRuleEntity(packageName = "com.instagram.android", appLabel = "Instagram", dailyLimitMinutes = 10)
        val pass = DailyPassEntity(100L, "com.instagram.android", 10_000L, 10_000L + LimitEvaluator.PASS_DURATION_MS)

        val duringPass = LimitEvaluator.evaluate(
            rule = rule,
            todayUsageMillis = 15 * 60_000L,
            todayOpenCount = 3,
            groups = emptyList(),
            sessionState = null,
            todayPass = pass,
            bedtimeGlobalEnabled = false,
            bedtimeStartMinute = 22 * 60,
            bedtimeEndMinute = 7 * 60,
            currentMinuteOfDay = 14 * 60,
            elapsedNowMs = 20_000L,
            isNeverLock = false,
            debugUnlocked = false
        )
        assertTrue(duringPass is LockEvaluation.Allowed)

        val afterPass = LimitEvaluator.evaluate(
            rule = rule,
            todayUsageMillis = 15 * 60_000L,
            todayOpenCount = 3,
            groups = emptyList(),
            sessionState = null,
            todayPass = pass,
            bedtimeGlobalEnabled = false,
            bedtimeStartMinute = 22 * 60,
            bedtimeEndMinute = 7 * 60,
            currentMinuteOfDay = 14 * 60,
            elapsedNowMs = 10_000L + LimitEvaluator.PASS_DURATION_MS + 1000L,
            isNeverLock = false,
            debugUnlocked = false
        )
        assertTrue(afterPass is LockEvaluation.Locked)
        assertFalse((afterPass as LockEvaluation.Locked).canUsePass)
    }

    @Test
    fun bedtimeOvernightWrapAllowsMorningAndBlocksEarlyAM() {
        assertTrue(LimitEvaluator.isBedtimeNow(minuteOfDay = 60, startMinute = 22 * 60, endMinute = 7 * 60)) // 01:00
        assertFalse(LimitEvaluator.isBedtimeNow(minuteOfDay = 8 * 60, startMinute = 22 * 60, endMinute = 7 * 60)) // 08:00
    }

    @Test
    fun neverLockAllowlistAlwaysAllowed() {
        val rule = AppRuleEntity(packageName = "com.whatsapp", appLabel = "WhatsApp", dailyLimitMinutes = 1)
        val eval = LimitEvaluator.evaluate(
            rule = rule,
            todayUsageMillis = 60 * 60_000L,
            todayOpenCount = 50,
            groups = emptyList(),
            sessionState = null,
            todayPass = null,
            bedtimeGlobalEnabled = true,
            bedtimeStartMinute = 22 * 60,
            bedtimeEndMinute = 7 * 60,
            currentMinuteOfDay = 23 * 60,
            elapsedNowMs = 100_000L,
            isNeverLock = true,
            debugUnlocked = false
        )
        assertTrue(eval is LockEvaluation.Allowed)
    }

    @Test
    fun removingBlockedDomainCountsAsLoosening() {
        val existing = AppRuleEntity(packageName = "a.b", appLabel = "App", blockedDomainsCsv = "instagram.com, x.com")
        val removed = existing.copy(blockedDomainsCsv = "instagram.com")
        val monday = LocalDate.of(2026, 12, 28)
        assertEquals(
            RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY,
            SettingsDayPolicy.evaluateRuleChange(existing, removed, monday, DayOfWeek.SUNDAY)
        )
    }
}

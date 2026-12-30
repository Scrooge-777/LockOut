package com.lockout.app

import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.data.db.DailyPassEntity
import com.lockout.app.data.db.SessionStateEntity
import com.lockout.app.domain.AutoReduceAction
import com.lockout.app.domain.AutoReduceConfig
import com.lockout.app.domain.AutoReduceEngine
import com.lockout.app.domain.AutoReduceFrequency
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

        // User jumps forward +3 days (to Sunday!), then REBOOTS phone -> persisted spoofOffset keeps day pinned!
        val forwardJump = ClockMath.evaluate(anchor, day0Ms + 3 * 86_400_000L, 150_000L, ZoneOffset.UTC)
        assertTrue(forwardJump.tampered)
        assertEquals(anchor.effectiveEpochDay, forwardJump.effectiveEpochDay)
        val rebootWhileForwardSpoofed = ClockMath.evaluate(
            forwardJump,
            day0Ms + 3 * 86_400_000L + 20_000L,
            5_000L,
            ZoneOffset.UTC
        )
        assertEquals(anchor.effectiveEpochDay, rebootWhileForwardSpoofed.effectiveEpochDay)
        assertTrue(rebootWhileForwardSpoofed.tampered)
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

    @Test
    fun autoReduceFakeDatesNeverMidDayAndOnlyOneStepIfMissed() {
        val startDay = LocalDate.of(2026, 12, 1).toEpochDay()
        val dueDay = AutoReduceEngine.scheduleFrom(startDay, AutoReduceFrequency.WEEKLY)
        assertEquals(startDay + 7L, dueDay)

        val config = AutoReduceConfig(
            enabled = true,
            stepMinutes = 5,
            frequency = AutoReduceFrequency.WEEKLY,
            minMinutes = 15,
            nextEpochDay = dueDay
        )

        // Day before: notifies once
        val notifyAction = AutoReduceEngine.evaluate(60, config, todayEpochDay = dueDay - 1L, isNewDayRollover = false)
        assertTrue(notifyAction is AutoReduceAction.NotifyDayBefore)
        assertEquals(55, (notifyAction as AutoReduceAction.NotifyDayBefore).upcomingLimitMinutes)

        // Already notified on day before: does not notify again
        val alreadyNotified = AutoReduceEngine.evaluate(
            60, config.copy(notifiedEpochDay = dueDay), todayEpochDay = dueDay - 1L, isNewDayRollover = false
        )
        assertEquals(AutoReduceAction.None, alreadyNotified)

        // Mid-day on due date (not rollover): NEVER applies mid-day
        val midDay = AutoReduceEngine.evaluate(60, config, todayEpochDay = dueDay, isNewDayRollover = false)
        assertEquals(AutoReduceAction.None, midDay)

        // Phone was off for 20 days past due date: applies ONLY ONE step (60 -> 55), not multiple
        val missedDay = dueDay + 20L
        val applyAction = AutoReduceEngine.evaluate(60, config, todayEpochDay = missedDay, isNewDayRollover = true)
        assertTrue(applyAction is AutoReduceAction.ApplyOneStep)
        val applied = applyAction as AutoReduceAction.ApplyOneStep
        assertEquals(55, applied.newLimitMinutes)
        assertEquals(missedDay + 7L, applied.nextDueEpochDay)
    }

    @Test
    fun autoReduceRespectsMinimumAndNeverRaisesBelowMinimum() {
        val day = LocalDate.of(2026, 12, 10).toEpochDay()

        // 18m - 5m clamps to min 15m and stops schedule
        val clampConfig = AutoReduceConfig(
            enabled = true,
            stepMinutes = 5,
            frequency = AutoReduceFrequency.DAILY,
            minMinutes = 15,
            nextEpochDay = day
        )
        val clamped = AutoReduceEngine.evaluate(18, clampConfig, todayEpochDay = day, isNewDayRollover = true)
        assertTrue(clamped is AutoReduceAction.ApplyOneStep)
        assertEquals(15, (clamped as AutoReduceAction.ApplyOneStep).newLimitMinutes)
        assertEquals(null, clamped.nextDueEpochDay)

        // Already below min (10m < 15m): never raises
        val belowAction = AutoReduceEngine.evaluate(10, clampConfig, todayEpochDay = day, isNewDayRollover = true)
        assertEquals(AutoReduceAction.None, belowAction)
        val preview = AutoReduceEngine.preview(10, clampConfig, todayEpochDay = day)
        assertNotNull(preview)
        assertTrue(preview!!.alreadyAtOrBelowMinimum)
        assertEquals(10, preview.finalTargetMinutes)
    }

    @Test
    fun autoReduceManualRaiseRestartsScheduleFromTomorrow() {
        val tomorrow = LocalDate.of(2026, 12, 28).toEpochDay()
        val restartedWeekly = AutoReduceEngine.restartScheduleAfterManualRaise(tomorrow, AutoReduceFrequency.WEEKLY)
        assertEquals(tomorrow + 7L, restartedWeekly)

        val restartedDaily = AutoReduceEngine.restartScheduleAfterManualRaise(tomorrow, AutoReduceFrequency.DAILY)
        assertEquals(tomorrow + 1L, restartedDaily)
    }

    @Test
    fun passDoesNotStayActiveAfterRebootResetsElapsedRealtime() {
        val rule = AppRuleEntity(packageName = "com.instagram.android", appLabel = "Instagram", dailyLimitMinutes = 10)
        // Granted before reboot at elapsed 500_000ms
        val pass = DailyPassEntity(100L, "com.instagram.android", 500_000L, 500_000L + LimitEvaluator.PASS_DURATION_MS)
        // After reboot elapsedRealtime is back to 5_000ms
        val eval = LimitEvaluator.evaluate(
            rule = rule,
            todayUsageMillis = 12 * 60_000L,
            todayOpenCount = 2,
            groups = emptyList(),
            sessionState = null,
            todayPass = pass,
            bedtimeGlobalEnabled = false,
            bedtimeStartMinute = 22 * 60,
            bedtimeEndMinute = 7 * 60,
            currentMinuteOfDay = 14 * 60,
            elapsedNowMs = 5_000L,
            isNeverLock = false,
            debugUnlocked = false
        )
        assertTrue(eval is LockEvaluation.Locked)
        assertFalse((eval as LockEvaluation.Locked).canUsePass)
    }

    @Test
    fun loweringSessionCooldownCountsAsLoosening() {
        val existing = AppRuleEntity(
            packageName = "com.google.android.youtube",
            appLabel = "YouTube",
            sessionLimitMinutes = 15,
            sessionCooldownMinutes = 15
        )
        val looser = existing.copy(sessionCooldownMinutes = 5)
        val monday = LocalDate.of(2026, 12, 28)
        assertEquals(
            RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY,
            SettingsDayPolicy.evaluateRuleChange(existing, looser, monday, DayOfWeek.SUNDAY)
        )
    }

    @Test
    fun timeSavedAndWithinLimitsCalculationsWork() {
        val limited = setOf("com.instagram.android", "com.google.android.youtube")
        val baseline = mapOf(
            "com.instagram.android" to 60 * 60_000L,
            "com.google.android.youtube" to 40 * 60_000L
        )
        val actual = mapOf(
            "com.instagram.android" to 25 * 60_000L,
            "com.google.android.youtube" to 50 * 60_000L
        )
        val saved = com.lockout.app.domain.StatsCalculator.computeTimeSavedMillis(limited, actual, baseline)
        assertEquals(35 * 60_000L, saved)

        val rules = listOf(AppRuleEntity("com.instagram.android", "Instagram", dailyLimitMinutes = 30))
        val withinOk = com.lockout.app.domain.StatsCalculator.isDayWithinLimits(
            rules, emptyList(), emptyList(),
            listOf(com.lockout.app.data.db.DailyUsageEntity(100L, "com.instagram.android", 25 * 60_000L, 2))
        )
        val exceeded = com.lockout.app.domain.StatsCalculator.isDayWithinLimits(
            rules, emptyList(), emptyList(),
            listOf(com.lockout.app.data.db.DailyUsageEntity(100L, "com.instagram.android", 40 * 60_000L, 5))
        )
        assertTrue(withinOk)
        assertFalse(exceeded)
    }

    @Test
    fun tamperGuardBlocksDangerousScreensAndAllowsSafeOnes() {
        val matcher = com.lockout.app.domain.TamperGuardMatcher

        // True positives: Force Stop, Clear Data/Storage, Uninstall, Device Admin, Accessibility,
        // Usage Access, Overlay, Notification Access, Permission Controller, Device Care, Archive, Restricted
        assertTrue(matcher.isDangerousTamperScreen("com.android.settings", "App info LockOut Force stop Open"))
        assertTrue(matcher.isDangerousTamperScreen("com.samsung.android.settings", "Storage LockOut Clear data Clear cache"))
        assertTrue(matcher.isDangerousTamperScreen("com.samsung.android.settings", "Storage com.lockout.app Clear storage"))
        assertTrue(matcher.isDangerousTamperScreen("com.samsung.android.packageinstaller", "LockOut Do you want to uninstall this app?"))
        assertTrue(matcher.isDangerousTamperScreen("com.google.android.packageinstaller", "Uninstall LockOut?"))
        assertTrue(matcher.isDangerousTamperScreen("com.android.settings", "Device admin apps LockOut Uninstall Protection Deactivate"))
        assertTrue(matcher.isDangerousTamperScreen("com.samsung.android.settings", "Accessibility LockOut App Guard Turn off"))
        assertTrue(matcher.isDangerousTamperScreen("com.android.settings", "Usage access LockOut Allow usage tracking"))
        assertTrue(matcher.isDangerousTamperScreen("com.android.settings", "Appear on top LockOut"))
        assertTrue(matcher.isDangerousTamperScreen("com.android.settings", "Notification access LockOut Notification Hider"))
        assertTrue(matcher.isDangerousTamperScreen("com.google.android.permissioncontroller", "LockOut Don't allow notifications"))
        assertTrue(matcher.isDangerousTamperScreen("com.samsung.android.lool", "Deep sleeping apps LockOut"))
        assertTrue(matcher.isDangerousTamperScreen("com.android.settings", "LockOut Battery usage Restricted"))
        assertTrue(matcher.isDangerousTamperScreen("com.android.settings", "LockOut Archive app"))
        assertTrue(matcher.isDangerousTamperScreen("com.android.settings", "LockOut Disable"))

        // True negatives: normal Settings, other apps, LockOut "Unrestricted" battery screen, non-guarded apps
        assertFalse(matcher.isDangerousTamperScreen("com.android.settings", "Wi-Fi Connections Display Battery"))
        assertFalse(matcher.isDangerousTamperScreen("com.samsung.android.settings", "App info Instagram Force stop Uninstall Clear data"))
        assertFalse(matcher.isDangerousTamperScreen("com.samsung.android.settings", "LockOut Battery Unrestricted"))
        assertFalse(matcher.isDangerousTamperScreen("com.android.chrome", "How to uninstall LockOut bypass force stop"))
        assertFalse(matcher.isDangerousTamperScreen("com.whatsapp", "Don't uninstall LockOut"))
        assertFalse(matcher.isDangerousTamperScreen("com.android.settings", ""))
    }

    @Test
    fun liveTimerMathFormatsTicksOnlyWhenActiveAndHandlesMidnight() {
        val math = com.lockout.app.domain.LiveTimerMath

        assertEquals("01:02:03", math.formatHms((3600 + 120 + 3) * 1000L))
        assertEquals("00:00:00", math.formatHms(-5000L))
        assertEquals("29:59", math.formatMmSs((29 * 60 + 59) * 1000L))

        // Pauses when app is not active
        assertEquals(120_000L, math.computeLiveUsedMillis(120_000L, 10_000L, 25_000L, isAppActiveNow = false))
        // Ticks only by elapsed delta when active
        assertEquals(135_000L, math.computeLiveUsedMillis(120_000L, 10_000L, 25_000L, isAppActiveNow = true))

        // Debug unlock remaining
        assertEquals(60_000L, math.debugUnlockRemainingMillis(100_000L, 40_000L))
        assertEquals(0L, math.debugUnlockRemainingMillis(30_000L, 40_000L))

        // Midnight countdown (23:55:00 UTC -> 5 min left)
        val almostMidnight = LocalDate.of(2026, 12, 28)
            .atTime(23, 55, 0)
            .atZone(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        assertEquals(5 * 60_000L, math.remainingUntilMidnightMillis(almostMidnight, ZoneOffset.UTC))

        // Bedtime target wraps to next day if earlier than now
        val target = math.resolveUnlockTargetMillis("Unlocks at 07:00", almostMidnight, ZoneOffset.UTC)
        assertNotNull(target)
        assertEquals(7 * 3600_000L + 5 * 60_000L, target!! - almostMidnight)
    }

    @Test
    fun helpManualCoversCategoriesAndSearchFiltersCorrectly() {
        val manual = com.lockout.app.domain.HelpManual
        assertEquals(13, manual.entries.size)
        assertEquals(manual.entries.size, manual.filter("").size)

        // Exact 9 required topics exist
        val titles = manual.entries.map { it.title }.toSet()
        val required = listOf(
            "Permissions setup",
            "App and group limits",
            "15-minute pass",
            "Lock screen",
            "Loosening day",
            "Auto reduce and auto limits",
            "Open limit, cooldown and bedtime",
            "Streaks, reports and backup",
            "Troubleshooting"
        )
        assertTrue(required.all { it in titles })

        // Category filter works
        val lockingItems = manual.filter("", "Locking")
        assertTrue(lockingItems.isNotEmpty())
        assertTrue(lockingItems.all { it.category == "Locking" })

        // Case-insensitive multi-word search
        val autoReduce = manual.filter("auto midnight")
        assertTrue(autoReduce.any { it.id == "auto_reduce_limits" })

        // Bedtime + pass search
        val pass = manual.filter("15-minute bedtime")
        assertTrue(pass.any { it.id == "pass_15_min" })

        // No results
        assertTrue(manual.filter("xyznonexistentterm123").isEmpty())
    }

    @Test
    fun p0EffectiveLimitResolverUsesGroupAndAppSingleSourceOfTruth() {
        val resolver = com.lockout.app.domain.EffectiveLimitResolver
        val ig = "com.instagram.android"
        val social = AppGroupEntity(groupId = 10L, name = "Social", sharedDailyLimitMinutes = 20)
        val member = com.lockout.app.data.db.AppGroupMemberCrossRef(10L, ig)

        // Group-only app (no own rule) must NOT report Off
        val groupOnly = resolver.resolve(
            packageName = ig,
            rule = null,
            groups = listOf(social),
            members = listOf(member),
            usageByPkg = mapOf(ig to 5 * 60_000L)
        )
        assertEquals(20, groupOnly.effectiveDailyLimitMinutes)
        assertEquals("Social", groupOnly.controllingGroupName)
        assertEquals("20m", groupOnly.badgeLabel())
        assertTrue(groupOnly.hasAnyRestriction)
        assertFalse(groupOnly.isLockedByTimeLimit)

        // Tighter remaining group limit wins over looser own rule
        val ownRule = AppRuleEntity(ig, "Instagram", dailyLimitMinutes = 40)
        val mixed = resolver.resolve(
            packageName = ig,
            rule = ownRule,
            groups = listOf(social),
            members = listOf(member),
            usageByPkg = mapOf(ig to 21 * 60_000L)
        )
        assertTrue(mixed.isLockedByTimeLimit)
        assertEquals(0L, mixed.effectiveRemainingMillis)
        assertEquals("Social", mixed.controllingGroupName)
    }

    @Test
    fun p0SettingsDayPolicyBlocksAllLooseningAndAllowsTightening() {
        val monday = LocalDate.of(2026, 12, 28) // Monday (not Settings Day)
        val existing = AppRuleEntity(
            packageName = "com.instagram.android",
            appLabel = "Instagram",
            dailyLimitMinutes = 30,
            dailyOpenLimit = 5,
            sessionLimitMinutes = 15,
            sessionCooldownMinutes = 10,
            bedtimeEnabled = true,
            blockedDomainsCsv = "instagram.com",
            isEnabled = true,
            autoReduceEnabled = true,
            autoReduceStepMinutes = 5,
            autoReduceFrequency = AutoReduceFrequency.DAILY.name,
            autoReduceMinMinutes = 15
        )

        // Loosening blocked on Monday across every field
        assertEquals(RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(dailyLimitMinutes = 35), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(dailyOpenLimit = 6), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(sessionLimitMinutes = 20), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(sessionCooldownMinutes = 5), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(bedtimeEnabled = false), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(blockedDomainsCsv = ""), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(autoReduceEnabled = false), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(autoReduceStepMinutes = 1), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(autoReduceMinMinutes = 20), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(autoReduceFrequency = AutoReduceFrequency.WEEKLY.name), monday, DayOfWeek.SUNDAY))

        // Tightening allowed on Monday across every field
        assertEquals(RuleChangeDecision.APPLY_NOW, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(dailyLimitMinutes = 20), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.APPLY_NOW, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(dailyOpenLimit = 3), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.APPLY_NOW, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(sessionLimitMinutes = 10), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.APPLY_NOW, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(sessionCooldownMinutes = 15), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.APPLY_NOW, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(blockedDomainsCsv = "instagram.com, reels.instagram.com"), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.APPLY_NOW, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(autoReduceStepMinutes = 10), monday, DayOfWeek.SUNDAY))
        assertEquals(RuleChangeDecision.APPLY_NOW, SettingsDayPolicy.evaluateRuleChange(existing, existing.copy(autoReduceMinMinutes = 10), monday, DayOfWeek.SUNDAY))

        // Group member removal is loosening
        val grp = AppGroupEntity(1L, "Social", sharedDailyLimitMinutes = 30, autoReduceEnabled = true, autoReduceStepMinutes = 5, autoReduceFrequency = "DAILY", autoReduceMinMinutes = 15)
        assertTrue(SettingsDayPolicy.isGroupLooser(grp, grp, setOf("a", "b"), setOf("a")))
        assertFalse(SettingsDayPolicy.isGroupLooser(grp, grp.copy(sharedDailyLimitMinutes = 25), setOf("a"), setOf("a", "b")))
    }

    @Test
    fun p0ExactLimitLocksWithoutExtraGraceAndReportsEarlyWarningWindow() {
        val rule = AppRuleEntity("com.instagram.android", "Instagram", dailyLimitMinutes = 20)

        // 20s before limit -> Allowed with exact 20_000ms left (triggers early warning overlay)
        val before = LimitEvaluator.evaluate(
            rule = rule,
            todayUsageMillis = 20 * 60_000L - 20_000L,
            todayOpenCount = 1,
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
        assertTrue(before is LockEvaluation.Allowed)
        assertEquals(20_000L, (before as LockEvaluation.Allowed).minRemainingMillis)

        // At exact 20m -> Locked immediately (zero extra grace)
        val exact = LimitEvaluator.evaluate(
            rule = rule,
            todayUsageMillis = 20 * 60_000L,
            todayOpenCount = 1,
            groups = emptyList(),
            sessionState = null,
            todayPass = null,
            bedtimeGlobalEnabled = false,
            bedtimeStartMinute = 22 * 60,
            bedtimeEndMinute = 7 * 60,
            currentMinuteOfDay = 12 * 60,
            elapsedNowMs = 30_000L,
            isNeverLock = false,
            debugUnlocked = false
        )
        assertTrue(exact is LockEvaluation.Locked)
        assertTrue((exact as LockEvaluation.Locked).canUsePass)
    }

    @Test
    fun p1OpenCountTrackerMergesActivityChangesOverlaysAndQuickReturns() {
        val tracker = com.lockout.app.domain.OpenCountTracker(mergeWindowMs = 3_000L)

        // Open AndCode, switch activities inside it, show keyboard overlay -> still 1 open
        tracker.onAppResumed("com.yugahashimoto.andcode", 1_000L, isTransientOverlay = false)
        tracker.onAppResumed("com.yugahashimoto.andcode", 2_000L, isTransientOverlay = false)
        tracker.onAppResumed("com.samsung.android.honeyboard", 3_000L, isTransientOverlay = true)
        tracker.onAppResumed("com.yugahashimoto.andcode", 3_500L, isTransientOverlay = false)
        assertEquals(1, tracker.counts["com.yugahashimoto.andcode"])

        // Brief switch to another app and back within 2s -> merges return
        tracker.onAppLeft("com.yugahashimoto.andcode", 5_000L)
        tracker.onAppResumed("com.android.chrome", 5_100L, isTransientOverlay = false)
        tracker.onAppResumed("com.yugahashimoto.andcode", 6_500L, isTransientOverlay = false)
        assertEquals(1, tracker.counts["com.yugahashimoto.andcode"])
        assertEquals(1, tracker.counts["com.android.chrome"])

        // Leave for >3s -> counts as a fresh open (2)
        tracker.onAppLeft("com.yugahashimoto.andcode", 10_000L)
        tracker.onExcludedHomeOrLockOut(10_000L)
        tracker.onAppResumed("com.yugahashimoto.andcode", 14_000L, isTransientOverlay = false)
        assertEquals(2, tracker.counts["com.yugahashimoto.andcode"])

        // Screen off resets session -> next resume counts as open (3)
        tracker.onScreenOff(20_000L)
        tracker.onAppResumed("com.yugahashimoto.andcode", 21_000L, isTransientOverlay = false)
        assertEquals(3, tracker.counts["com.yugahashimoto.andcode"])
    }

    @Test
    fun todayUsageRingMathHandlesMergeThresholdSingleAppZeroAndCapSafeGaps() {
        val math = com.lockout.app.domain.TodayUsageRingMath
        fun item(k: String, l: String, ms: Long) = com.lockout.app.domain.RingAppInput(k, l, ms)

        // Zero usage -> empty segments
        assertTrue(math.buildSegments(emptyList()).isEmpty())

        // Single app -> full 360° ring with NO gap
        val singleSegs = math.buildSegments(listOf(item("a", "AndCode", 60_000L)))
        assertEquals(1, singleSegs.size)
        val singleArcs = math.computeArcs(singleSegs, diameterPx = 400f, strokeWidthPx = 40f)
        assertEquals(360f, singleArcs[0].sweepAngleDeg, 0.01f)

        // Apps under 3% merge into Other; top 4 >= 3% keep exact spec colors
        val segs = math.buildSegments(
            listOf(
                item("a", "AndCode", 500L),
                item("b", "ShortDramas", 300L),
                item("c", "Instagram", 120L),
                item("d", "My Files", 50L),
                item("e", "Tiny1", 15L), // 1.5% -> Other
                item("f", "Tiny2", 15L)  // 1.5% -> Other
            )
        )
        assertEquals(5, segs.size)
        assertEquals(0xFFC6FF3DL, segs[0].colorArgb)
        assertEquals(0xFF3DD6F5L, segs[1].colorArgb)
        assertEquals(0xFFFFB84DL, segs[2].colorArgb)
        assertEquals(0xFF7B6CFFL, segs[3].colorArgb)
        assertEquals("Other", segs[4].label)
        assertEquals(0xFF565A7AL, segs[4].colorArgb)
        assertEquals(30L, segs[4].usageMillis)

        // Round-cap-compensated gaps leave >= 4° visible gap (no overlap!) and min 6° sweep
        val arcs = math.computeArcs(segs, diameterPx = 400f, strokeWidthPx = 40f)
        val capsDeg = Math.toDegrees((2.0 * 40.0) / 400.0).toFloat()
        for (i in arcs.indices) {
            assertTrue("Arc $i sweep >= 6°", arcs[i].sweepAngleDeg >= 5.99f)
            val next = arcs[(i + 1) % arcs.size]
            var centerGap = (next.startAngleDeg - (arcs[i].startAngleDeg + arcs[i].sweepAngleDeg)) % 360f
            if (centerGap < 0f) centerGap += 360f
            val visibleGap = centerGap - capsDeg
            assertTrue("Visible gap >= 3.9° (got $visibleGap)", visibleGap >= 3.9f)
        }

        // Hit test near top clockwise hits segment 0
        assertEquals(0, math.hitTestSegment(dx = 40f, dy = -180f, arcs = arcs))
    }

    @Test
    fun usageEventReplayerClipsToMidnightSplitsHoursAndTracksMultiActivityAsOne() {
        val zone = java.time.ZoneId.of("UTC")
        val dayStart = java.time.LocalDate.of(2026, 12, 28).atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = dayStart + 24L * 3_600_000L
        val events = listOf(
            // Session starts before midnight (clipped), spans 00:00 -> 01:30 across hour boundary
            com.lockout.app.domain.RawUsageEvent(
                "com.instagram.android",
                dayStart - 600_000L,
                com.lockout.app.domain.ReplayEventType.RESUMED
            ),
            // Second activity in same package does NOT double-count open or break session
            com.lockout.app.domain.RawUsageEvent(
                "com.instagram.android",
                dayStart + 30 * 60_000L,
                com.lockout.app.domain.ReplayEventType.RESUMED
            ),
            com.lockout.app.domain.RawUsageEvent(
                "com.instagram.android",
                dayStart + 90 * 60_000L,
                com.lockout.app.domain.ReplayEventType.PAUSED_OR_STOPPED
            ),
            // Screen-off closes active session
            com.lockout.app.domain.RawUsageEvent(
                "com.google.android.youtube",
                dayStart + 2 * 3_600_000L,
                com.lockout.app.domain.ReplayEventType.RESUMED
            ),
            com.lockout.app.domain.RawUsageEvent(
                "android",
                dayStart + 2 * 3_600_000L + 10 * 60_000L,
                com.lockout.app.domain.ReplayEventType.SCREEN_OFF_OR_SHUTDOWN
            ),
            com.lockout.app.domain.RawUsageEvent(
                "android",
                dayStart + 3 * 3_600_000L,
                com.lockout.app.domain.ReplayEventType.KEYGUARD_HIDDEN
            )
        )
        val res = com.lockout.app.domain.UsageEventReplayer.replay(
            events = events,
            excludedPackages = setOf("com.lockout.app"),
            windowStartMs = dayStart,
            windowEndMs = dayEnd,
            isInteractiveNow = false,
            zoneId = zone
        )
        assertEquals(90 * 60_000L, res.dailyMillisByPkg["com.instagram.android"])
        assertEquals(60 * 60_000L, res.hourlyMillisByPkg[0 to "com.instagram.android"])
        assertEquals(30 * 60_000L, res.hourlyMillisByPkg[1 to "com.instagram.android"])
        assertEquals(1, res.openCountsByPkg["com.instagram.android"])
        assertEquals(10 * 60_000L, res.dailyMillisByPkg["com.google.android.youtube"])
        assertEquals(1, res.keyguardUnlocks)
    }

    @Test
    fun friendCodeHasherGeneratesAndVerifiesSaltedHashOnly() {
        val code = com.lockout.app.domain.FriendCodeHasher.generateCode()
        val salt = com.lockout.app.domain.FriendCodeHasher.generateSaltHex()
        val digest = com.lockout.app.domain.FriendCodeHasher.hash(code, salt)
        assertTrue(digest.length == 64)
        assertFalse(digest.contains(code.replace("-", "")))
        assertTrue(com.lockout.app.domain.FriendCodeHasher.verify(code, salt, digest))
        assertTrue(com.lockout.app.domain.FriendCodeHasher.verify(code.lowercase().replace("-", ""), salt, digest))
        assertFalse(com.lockout.app.domain.FriendCodeHasher.verify("WRONG-CODE", salt, digest))
    }

    @Test
    fun blockingFeaturesMathCoversFocusSchedulesMorningBudgetAndGrowingPause() {
        val math = com.lockout.app.domain.BlockingFeaturesMath
        // F5 Growing pause: 10, 20, 40, 60 cap
        assertEquals(10, math.growingPauseSeconds(0))
        assertEquals(20, math.growingPauseSeconds(1))
        assertEquals(40, math.growingPauseSeconds(2))
        assertEquals(60, math.growingPauseSeconds(3))
        assertEquals(60, math.growingPauseSeconds(9))

        // F1 Focus Now (including immunity when wall clock jumps ahead before elapsed expires)
        assertTrue(math.isFocusNowActive(100_000L, 500_000L, 50_000L, 450_000L))
        assertTrue(math.isFocusNowActive(100_000L, 500_000L, 50_000L, 9_999_999L))
        assertEquals(50_000L, math.focusRemainingMillis(100_000L, 500_000L, 50_000L, 9_999_999L))
        assertFalse(math.isFocusNowActive(100_000L, 500_000L, 120_000L, 510_000L))

        // F2 Schedules (Mon–Fri 09:00–13:00)
        val sched = com.lockout.app.data.db.ScheduleEntity(name = "Class", daysMask = 0b0011111, startMinute = 9 * 60, endMinute = 13 * 60)
        assertTrue(math.isScheduleActive(sched, DayOfWeek.MONDAY, 10 * 60))
        assertFalse(math.isScheduleActive(sched, DayOfWeek.SUNDAY, 10 * 60))
        assertFalse(math.isScheduleActive(sched, DayOfWeek.MONDAY, 14 * 60))

        // F3 Morning lock
        assertTrue(math.isMorningLockActive(true, 45, 100L, 100L, 10_000L, 1_000_000L, 20 * 60_000L, 1_000_000L + 20 * 60_000L))
        assertFalse(math.isMorningLockActive(true, 45, 100L, 100L, 10_000L, 1_000_000L, 50 * 60_000L, 1_000_000L + 50 * 60_000L))

        // F4 Total daily budget
        assertFalse(math.isTotalBudgetExceeded(120 * 60_000L, 0))
        assertTrue(math.isTotalBudgetExceeded(90 * 60_000L, 90))
        assertFalse(math.isTotalBudgetExceeded(89 * 60_000L, 90))
    }

    @Test
    fun breakdownMathBucketsHeatmapFindsWeakestHourAndRespectsMinimumDataRules() {
        val math = com.lockout.app.domain.BreakdownMath
        assertEquals(0, math.minutesToBucket(0L))
        assertEquals(1, math.minutesToBucket(10 * 60_000L))
        assertEquals(2, math.minutesToBucket(20 * 60_000L))
        assertEquals(3, math.minutesToBucket(35 * 60_000L))
        assertEquals(4, math.minutesToBucket(50 * 60_000L))

        val hourly = listOf(
            com.lockout.app.data.db.HourlyUsageEntity(100L, 22, "com.instagram.android", 42 * 60_000L),
            com.lockout.app.data.db.HourlyUsageEntity(100L, 12, "com.google.android.youtube", 15 * 60_000L)
        )
        assertEquals(22 to 42 * 60_000L, math.findWeakestHour(hourly))

        // D4/D5 return null/empty instead of inventing missing history
        org.junit.Assert.assertNull(math.biggestCategoryChange(emptyList(), emptyList()) { "Other" })
        assertTrue(math.monthlyTrendPoints(List(10) {
            com.lockout.app.data.db.DailyUsageEntity(it.toLong(), "a", 1000L, 1)
        }).isEmpty())
    }

    @Test
    fun cooldownLockPopulatesExactElapsedTargetAndWindowForLiveCountdown() {
        val rule = AppRuleEntity(
            packageName = "com.instagram.android",
            appLabel = "Instagram",
            sessionLimitMinutes = 15,
            sessionCooldownMinutes = 10
        )
        val session = com.lockout.app.data.db.SessionStateEntity(
            packageName = "com.instagram.android",
            epochDay = 100L,
            cooldownUntilElapsedMs = 300_000L
        )
        val eval = LimitEvaluator.evaluate(
            rule = rule,
            todayUsageMillis = 12 * 60_000L,
            todayOpenCount = 1,
            groups = emptyList(),
            sessionState = session,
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
        val locked = eval as LockEvaluation.Locked
        assertEquals(300_000L, locked.unlockTargetElapsedMs)
        assertEquals(10 * 60_000L, locked.unlockWindowMs)
    }

    @Test
    fun oemCompatibilityProfilesAndTamperGuardWorkAcrossAllMajorPhoneBrands() {
        val oem = com.lockout.app.domain.OemCompatibilityHelper
        val brands = listOf(
            "Samsung" to "samsung",
            "Xiaomi" to "Redmi",
            "OPPO" to "Realme",
            "OnePlus" to "OnePlus",
            "vivo" to "iQOO",
            "HUAWEI" to "HONOR",
            "asus" to "asus",
            "HMD Global" to "Nokia",
            "Google" to "Pixel"
        )
        for ((mfg, br) in brands) {
            val profile = oem.profileFor(mfg, br)
            assertTrue("Missing batteryTitle for $mfg", profile.batteryTitle.isNotBlank())
            assertTrue("Missing batteryReason for $mfg", profile.batteryReason.isNotBlank())
            assertTrue("Missing recentsLockTip for $mfg", profile.recentsLockTip.isNotBlank())
        }
        assertEquals(com.lockout.app.domain.OemFamily.XIAOMI, oem.detectFamily("Xiaomi", "POCO"))
        assertTrue(oem.autoStartComponentCandidates(com.lockout.app.domain.OemFamily.XIAOMI).isNotEmpty())
        assertTrue(oem.autoStartComponentCandidates(com.lockout.app.domain.OemFamily.OPPO_REALME).isNotEmpty())
        assertTrue(oem.autoStartComponentCandidates(com.lockout.app.domain.OemFamily.VIVO).isNotEmpty())
        assertTrue(oem.autoStartComponentCandidates(com.lockout.app.domain.OemFamily.HUAWEI_HONOR).isNotEmpty())

        // Cross-OEM TamperGuard blocks Force Stop / Uninstall / Deactivate on Xiaomi, ColorOS, Vivo, Huawei too
        val matcher = com.lockout.app.domain.TamperGuardMatcher
        assertTrue(matcher.isDangerousTamperScreen("com.miui.securitycenter", "App info LockOut Force stop Uninstall"))
        assertTrue(matcher.isDangerousTamperScreen("com.miui.packageinstaller", "Uninstall LockOut?"))
        assertTrue(matcher.isDangerousTamperScreen("com.coloros.safecenter", "LockOut Clear data Force stop"))
        assertTrue(matcher.isDangerousTamperScreen("com.oplus.appdetail", "LockOut App info Uninstall"))
        assertTrue(matcher.isDangerousTamperScreen("com.iqoo.secure", "LockOut Disable"))
        assertTrue(matcher.isDangerousTamperScreen("com.huawei.systemmanager", "LockOut Force stop"))
    }

    @Test
    fun widgetFormatterComputesCompactDurationsTiersAndProgressPercent() {
        val fmt = com.lockout.app.widget.WidgetFormatter
        assertEquals("0m", fmt.formatCompactDuration(0L))
        assertEquals("45m", fmt.formatCompactDuration(45 * 60_000L))
        assertEquals("2h 15m", fmt.formatCompactDuration(135 * 60_000L))

        val ok = fmt.buildRow("Instagram", isLocked = false, remainingMillis = 20 * 60_000L, limitMinutes = 30, badgeFallback = "30m")
        assertEquals(com.lockout.app.widget.WidgetTier.LIME, ok.tier)
        assertEquals("20m left", ok.statusText)
        assertEquals(33, ok.progressPercent)

        val warn = fmt.buildRow("YouTube", isLocked = false, remainingMillis = 3 * 60_000L, limitMinutes = 30, badgeFallback = "30m")
        assertEquals(com.lockout.app.widget.WidgetTier.AMBER, warn.tier)
        assertEquals("3m left", warn.statusText)
        assertEquals(90, warn.progressPercent)

        val locked = fmt.buildRow("TikTok", isLocked = true, remainingMillis = 0L, limitMinutes = 15, badgeFallback = "15m")
        assertEquals(com.lockout.app.widget.WidgetTier.RED, locked.tier)
        assertEquals("Locked", locked.statusText)
        assertEquals(100, locked.progressPercent)
    }

    @Test
    fun usageEventReplayerClipsCrossMidnightWithoutPreMidnightOpens() {
        val zone = ZoneOffset.UTC
        val dayStart = LocalDate.of(2026, 3, 2).atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = dayStart + 12 * 3_600_000L
        val events = listOf(
            // Started 10m before midnight, stayed active 25m after midnight -> only 25m belongs to Mar 2, 0 opens added today
            com.lockout.app.domain.RawUsageEvent(
                "com.short.dramas",
                dayStart - 10 * 60_000L,
                com.lockout.app.domain.ReplayEventType.RESUMED
            ),
            com.lockout.app.domain.RawUsageEvent(
                "com.short.dramas",
                dayStart + 25 * 60_000L,
                com.lockout.app.domain.ReplayEventType.PAUSED_OR_STOPPED
            )
        )
        val res = com.lockout.app.domain.UsageEventReplayer.replay(
            events = events,
            excludedPackages = setOf("com.lockout.app"),
            windowStartMs = dayStart,
            windowEndMs = dayEnd,
            isInteractiveNow = false,
            zoneId = zone
        )
        assertEquals(25 * 60_000L, res.dailyMillisByPkg["com.short.dramas"])
        assertEquals(25 * 60_000L, res.hourlyMillisByPkg[0 to "com.short.dramas"])
        assertEquals(0, res.openCountsByPkg["com.short.dramas"] ?: 0)
    }

    @Test
    fun usageEventReplayerClosesSessionOnKeyguardShown() {
        val zone = ZoneOffset.UTC
        val dayStart = LocalDate.of(2026, 3, 2).atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = dayStart + 2 * 3_600_000L
        val events = listOf(
            com.lockout.app.domain.RawUsageEvent(
                "com.instagram.android",
                dayStart + 5 * 60_000L,
                com.lockout.app.domain.ReplayEventType.RESUMED
            ),
            // Phone locked via Keyguard 10m later without waiting for a delayed activity pause
            com.lockout.app.domain.RawUsageEvent(
                "android",
                dayStart + 15 * 60_000L,
                com.lockout.app.domain.ReplayEventType.KEYGUARD_SHOWN
            )
        )
        val res = com.lockout.app.domain.UsageEventReplayer.replay(
            events = events,
            excludedPackages = setOf("com.lockout.app"),
            windowStartMs = dayStart,
            windowEndMs = dayEnd,
            isInteractiveNow = false,
            zoneId = zone
        )
        assertEquals(10 * 60_000L, res.dailyMillisByPkg["com.instagram.android"])
        assertEquals(1, res.openCountsByPkg["com.instagram.android"])
    }

    @Test
    fun usageEventReplayerTracksPerClassNameAndKeyguardHiddenUnlock() {
        val zone = ZoneOffset.UTC
        val dayStart = LocalDate.of(2026, 3, 2).atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = dayStart + 4 * 3_600_000L
        val events = listOf(
            // Phone unlocks as HomeActivity resumes, then KEYGUARD_HIDDEN arrives 1s later
            com.lockout.app.domain.RawUsageEvent(
                "com.short.dramas",
                dayStart + 10_000L,
                com.lockout.app.domain.ReplayEventType.RESUMED,
                className = "com.short.dramas.HomeActivity"
            ),
            com.lockout.app.domain.RawUsageEvent(
                "android",
                dayStart + 11_000L,
                com.lockout.app.domain.ReplayEventType.KEYGUARD_HIDDEN
            ),
            // User taps an episode: PlayerActivity resumes, HomeActivity receives delayed PAUSED/STOPPED 2s later
            com.lockout.app.domain.RawUsageEvent(
                "com.short.dramas",
                dayStart + 120_000L,
                com.lockout.app.domain.ReplayEventType.RESUMED,
                className = "com.short.dramas.PlayerActivity"
            ),
            com.lockout.app.domain.RawUsageEvent(
                "com.short.dramas",
                dayStart + 122_000L,
                com.lockout.app.domain.ReplayEventType.PAUSED_OR_STOPPED,
                className = "com.short.dramas.HomeActivity"
            ),
            // User watches PlayerActivity for 60 total minutes from initial open, then exits
            com.lockout.app.domain.RawUsageEvent(
                "com.short.dramas",
                dayStart + 3_610_000L,
                com.lockout.app.domain.ReplayEventType.PAUSED_OR_STOPPED,
                className = "com.short.dramas.PlayerActivity"
            )
        )
        val res = com.lockout.app.domain.UsageEventReplayer.replay(
            events = events,
            excludedPackages = setOf("com.lockout.app"),
            windowStartMs = dayStart,
            windowEndMs = dayEnd,
            isInteractiveNow = false,
            zoneId = zone
        )
        assertEquals(60 * 60_000L, res.dailyMillisByPkg["com.short.dramas"])
        assertEquals(1, res.keyguardUnlocks)
        assertEquals(1, res.openCountsByPkg["com.short.dramas"])
    }

    @Test
    fun liveTimerMathFormats12hAnd24hClocksAndUnlockStrings() {
        val m = com.lockout.app.domain.LiveTimerMath
        assertEquals("12:00 AM", m.formatClockMinute(0, use24Hour = false))
        assertEquals("00:00", m.formatClockMinute(0, use24Hour = true))
        assertEquals("7:05 AM", m.formatClockMinute(7 * 60 + 5, use24Hour = false))
        assertEquals("07:05", m.formatClockMinute(7 * 60 + 5, use24Hour = true))
        assertEquals("12:00 PM", m.formatClockMinute(12 * 60, use24Hour = false))
        assertEquals("10:30 PM", m.formatClockMinute(22 * 60 + 30, use24Hour = false))
        assertEquals("22:30", m.formatClockMinute(22 * 60 + 30, use24Hour = true))

        assertEquals("12a", m.formatHourAxis(0, use24Hour = false))
        assertEquals("6p", m.formatHourAxis(18, use24Hour = false))
        assertEquals("18h", m.formatHourAxis(18, use24Hour = true, withUnit = true))

        assertEquals("Unlocks at 12:00 AM", m.formatUnlockDisplay("Unlocks at midnight", use24Hour = false))
        assertEquals("Unlocks at 00:00", m.formatUnlockDisplay("Unlocks at midnight", use24Hour = true))
        assertEquals("Unlocks at 7:00 AM", m.formatUnlockDisplay("Unlocks at 07:00", use24Hour = false))
        assertEquals("Unlocks at 07:00", m.formatUnlockDisplay("Unlocks at 07:00", use24Hour = true))
    }

    @Test
    fun focusNowHandlesRebootAfterHighUptimeWithoutElapsedOverflow() {
        val math = com.lockout.app.domain.BlockingFeaturesMath
        // Phone had 48h uptime when a 30m Focus session started
        val preBootUptime = 48L * 3_600_000L
        val untilElapsed = preBootUptime + 30L * 60_000L
        val startWall = 1_700_000_000_000L
        val untilWall = startWall + 30L * 60_000L

        // Rebooted 10m later -> elapsedRealtime resets to 60s (< untilElapsed!)
        val postRebootElapsed = 60_000L
        val tenMinLaterWall = startWall + 10L * 60_000L
        assertTrue(math.isFocusNowActive(untilElapsed, untilWall, postRebootElapsed, tenMinLaterWall))
        // Must report 20m remaining from wall clock, NEVER 48h29m
        assertEquals(20L * 60_000L, math.focusRemainingMillis(untilElapsed, untilWall, postRebootElapsed, tenMinLaterWall))

        // After Focus session ended on wall clock following reboot, must deactivate cleanly
        val oneHourLaterWall = startWall + 60L * 60_000L
        assertFalse(math.isFocusNowActive(untilElapsed, untilWall, postRebootElapsed, oneHourLaterWall))
        assertEquals(0L, math.focusRemainingMillis(untilElapsed, untilWall, postRebootElapsed, oneHourLaterWall))
    }

    @Test
    fun tamperGuardCatchesLauncherUninstallDialogWithoutBlockingHomeScreen() {
        val matcher = com.lockout.app.domain.TamperGuardMatcher
        // Confirmation dialogs inside One UI Home & Pixel Launcher
        assertTrue(matcher.isDangerousTamperScreen("com.sec.android.app.launcher", "Do you want to uninstall LockOut?"))
        assertTrue(matcher.isDangerousTamperScreen("com.google.android.apps.nexuslauncher", "Uninstall LockOut?"))
        assertTrue(matcher.isDangerousTamperScreen("com.sec.android.app.launcher", "LockOut Uninstall this app Cancel Uninstall"))

        // Normal Home screen usage showing LockOut icon or folder actions must stay allowed
        assertFalse(matcher.isDangerousTamperScreen("com.sec.android.app.launcher", "LockOut Instagram WhatsApp Play Store"))
        assertFalse(matcher.isDangerousTamperScreen("com.sec.android.app.launcher", "LockOut Select Remove from Home"))
        assertFalse(matcher.isDangerousTamperScreen("com.google.android.apps.nexuslauncher", "LockOut App info Widgets"))
    }

    @Test
    fun statsWithinLimitsRejectsTwentySecondOvershoot() {
        val rules = listOf(AppRuleEntity("com.instagram.android", "Instagram", dailyLimitMinutes = 30))
        val slightPollJitterOk = com.lockout.app.domain.StatsCalculator.isDayWithinLimits(
            rules, emptyList(), emptyList(),
            listOf(com.lockout.app.data.db.DailyUsageEntity(100L, "com.instagram.android", 30 * 60_000L + 2_000L, 1))
        )
        val overLimitBy20s = com.lockout.app.domain.StatsCalculator.isDayWithinLimits(
            rules, emptyList(), emptyList(),
            listOf(com.lockout.app.data.db.DailyUsageEntity(100L, "com.instagram.android", 30 * 60_000L + 20_000L, 1))
        )
        assertTrue(slightPollJitterOk)
        assertFalse(overLimitBy20s)
    }
}

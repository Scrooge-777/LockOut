package com.lockout.app

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lockout.app.ui.components.LockOutIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lockout.app.data.db.AppGroupMemberCrossRef
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.data.db.LimitHistoryEntity
import com.lockout.app.domain.BackupManager
import com.lockout.app.domain.DailyBarPoint
import com.lockout.app.domain.EffectiveLimitResolver
import com.lockout.app.domain.LiveTimerMath
import com.lockout.app.domain.PermissionChecker
import com.lockout.app.domain.RuleChangeDecision
import com.lockout.app.domain.SettingsDayPolicy
import com.lockout.app.domain.StatsCalculator
import com.lockout.app.domain.StatsOverview
import com.lockout.app.domain.TodayUsageSummary
import com.lockout.app.service.LockOutAccessibilityService
import com.lockout.app.service.MonitorForegroundService
import com.lockout.app.ui.components.AppDetailAndLimitSheet
import com.lockout.app.ui.limits.EditAllLimitsScreen
import com.lockout.app.ui.limits.InstalledAppItem
import com.lockout.app.ui.limits.LimitsScreen
import com.lockout.app.ui.onboarding.OnboardingScreen
import com.lockout.app.ui.settings.HelpScreen
import com.lockout.app.ui.settings.SettingsScreen
import com.lockout.app.ui.stats.StatsScreen
import com.lockout.app.ui.theme.LockOutTheme
import com.lockout.app.ui.today.TodayScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private data class InspectedApp(
    val packageName: String,
    val label: String
)

class MainActivity : ComponentActivity() {
    private var openBreakdownTrigger by mutableIntStateOf(0)
    private var pendingNewAppTrigger by mutableStateOf<InspectedApp?>(null)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_BREAKDOWN, false)) {
            openBreakdownTrigger++
        }
        val pkg = intent.getStringExtra("new_app_pkg")
        if (!pkg.isNullOrBlank()) {
            val lbl = intent.getStringExtra("new_app_label") ?: pkg
            pendingNewAppTrigger = InspectedApp(pkg, lbl)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as LockOutApp
        val newAppPkg = intent?.getStringExtra("new_app_pkg")
        val newAppLabel = intent?.getStringExtra("new_app_label")
        val launchBreakdown = intent?.getBooleanExtra(EXTRA_OPEN_BREAKDOWN, false) == true

        setContent {
            var themeMode by remember { mutableStateOf(app.prefs.themeMode) }
            var useMaterialYou by remember { mutableStateOf(app.prefs.useMaterialYou) }
            var accentColorArgb by remember { mutableStateOf(app.prefs.accentColorArgb) }
            var themePreset by remember { mutableStateOf(app.prefs.themePreset) }
            var cardBorderStyle by remember { mutableStateOf(app.prefs.cardBorderStyle) }
            var cardCornerStyle by remember { mutableStateOf(app.prefs.cardCornerStyle) }
            var use24HourClock by remember { mutableStateOf(app.prefs.use24HourClock) }

            LockOutTheme(
                themeMode = themeMode,
                dynamicColor = useMaterialYou,
                accentColorArgb = accentColorArgb,
                themePreset = themePreset,
                cardBorderStyle = cardBorderStyle,
                cardCornerStyle = cardCornerStyle,
                use24HourClock = use24HourClock
            ) {
                val scope = rememberCoroutineScope()
                val snackbarHostState = remember { SnackbarHostState() }

                var showOnboarding by remember { mutableStateOf(!app.prefs.onboardingCompleted) }
                var showSettings by remember { mutableStateOf(false) }
                var showTheme by remember { mutableStateOf(false) }
                var showHelp by remember { mutableStateOf(false) }
                var showHealth by remember { mutableStateOf(false) }
                var showProtection by remember { mutableStateOf(false) }
                var showFocusRules by remember { mutableStateOf(false) }
                var showBreakdown by remember { mutableStateOf(launchBreakdown) }
                LaunchedEffect(openBreakdownTrigger) {
                    if (openBreakdownTrigger > 0) showBreakdown = true
                }
                var prefillWeakestHour by remember { mutableStateOf<Int?>(null) }
                var editAllApps by remember { mutableStateOf<List<InstalledAppItem>?>(null) }
                var selectedTab by remember { mutableIntStateOf(0) }
                var inspectedApp by remember { mutableStateOf<InspectedApp?>(null) }
                var inspectedBars by remember { mutableStateOf<List<DailyBarPoint>>(emptyList()) }
                var inspectedHistory by remember { mutableStateOf<List<LimitHistoryEntity>>(emptyList()) }

                var permissions by remember { mutableStateOf(PermissionChecker.inspect(this)) }
                var settingsDay by remember { mutableStateOf(app.prefs.settingsDayOfWeek) }
                var usageSummary by remember { mutableStateOf<TodayUsageSummary?>(null) }
                var yesterdaySameTimeMs by remember { mutableStateOf<Long?>(null) }
                var statsOverview by remember { mutableStateOf<StatsOverview?>(null) }
                var hourlyUsageToday by remember { mutableStateOf<List<Long>>(emptyList()) }
                var debugUnlocked by remember { mutableStateOf(app.engine.isDebugUnlockedNow()) }
                var debugUnlockRemainingMs by remember { mutableStateOf(app.engine.debugUnlockRemainingMillis()) }
                var usageCapturedElapsedMs by remember { mutableStateOf(0L) }
                var nowElapsedMs by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
                var nowEpochMs by remember { mutableStateOf(app.clockGuard.currentEpochMillis()) }
                var clockZoneId by remember { mutableStateOf(app.clockGuard.pinnedZoneId()) }
                var clockTampered by remember { mutableStateOf(app.clockGuard.isClockOrTimezoneTampered()) }
                var activeForegroundPkg by remember { mutableStateOf(LockOutAccessibilityService.currentForegroundPackage) }

                var bedtimeEnabled by remember { mutableStateOf(app.prefs.bedtimeEnabled) }
                var bedtimeStart by remember { mutableIntStateOf(app.prefs.bedtimeStartMinute) }
                var bedtimeEnd by remember { mutableIntStateOf(app.prefs.bedtimeEndMinute) }
                var pauseBeforeOpen by remember { mutableStateOf(app.prefs.pauseBeforeOpenEnabled) }
                var pauseDurationSec by remember { mutableIntStateOf(app.prefs.pauseDurationSeconds) }
                var growingPause by remember { mutableStateOf(app.prefs.growingPauseEnabled) }
                var pickYourTime by remember { mutableStateOf(app.prefs.pickYourTimeEnabled) }
                var askWhy by remember { mutableStateOf(app.prefs.askWhyEnabled) }
                var protectionCheck by remember { mutableStateOf(app.prefs.protectionCheckEnabled) }
                var showAutoReduceOption by remember { mutableStateOf(app.prefs.showAutoReduceOption) }
                var tempDevMenuUnlocked by remember { mutableStateOf(app.prefs.tempDevMenuUnlocked) }

                val rules by app.database.appRuleDao().observeAll().collectAsState(initial = emptyList())
                val groups by app.database.appGroupDao().observeGroups().collectAsState(initial = emptyList())
                val groupMembers by app.database.appGroupDao().observeAllMembers().collectAsState(initial = emptyList())
                val pendingRuleChanges by app.database.pendingChangeDao().observeRuleChanges().collectAsState(initial = emptyList())
                val pendingGroupChanges by app.database.pendingChangeDao().observeGroupChanges().collectAsState(initial = emptyList())

                val schedules by app.database.scheduleDao().observeAll().collectAsState(initial = emptyList())
                val quarantinedApps by app.database.quarantinedAppDao().observeActive().collectAsState(initial = emptyList())
                val replacementTasks by app.database.replacementTaskDao().observeAll().collectAsState(initial = emptyList())

                // Phone Back closes sheet -> edit-all -> sub-screens -> Settings -> review-onboarding -> Today -> exit
                BackHandler(
                    enabled = inspectedApp != null || editAllApps != null || showBreakdown || showFocusRules || showProtection || showHealth || showHelp || showTheme || showSettings || (showOnboarding && app.prefs.onboardingCompleted) || (!showOnboarding && selectedTab != 0)
                ) {
                    when {
                        inspectedApp != null -> inspectedApp = null
                        editAllApps != null -> editAllApps = null
                        showBreakdown -> showBreakdown = false
                        showFocusRules -> {
                            showFocusRules = false
                            prefillWeakestHour = null
                        }
                        showProtection -> showProtection = false
                        showHealth -> showHealth = false
                        showHelp -> showHelp = false
                        showTheme -> showTheme = false
                        showSettings -> showSettings = false
                        showOnboarding && app.prefs.onboardingCompleted -> showOnboarding = false
                        selectedTab != 0 -> selectedTab = 0
                    }
                }

                fun refreshAll() {
                    if (app.prefs.onboardingCompleted) {
                        MonitorForegroundService.start(this)
                    }
                    permissions = PermissionChecker.inspect(this)
                    debugUnlocked = app.engine.isDebugUnlockedNow()
                    debugUnlockRemainingMs = app.engine.debugUnlockRemainingMillis()
                    nowElapsedMs = SystemClock.elapsedRealtime()
                    nowEpochMs = app.clockGuard.currentEpochMillis(elapsedNowMs = nowElapsedMs)
                    clockZoneId = app.clockGuard.pinnedZoneId()
                    clockTampered = app.clockGuard.isClockOrTimezoneTampered(elapsedNowMs = nowElapsedMs)
                    activeForegroundPkg = LockOutAccessibilityService.currentForegroundPackage
                    scope.launch {
                        val epochDay = app.clockGuard.currentEpochDay()
                        usageSummary = app.usageTracker.refreshTodayUsage()
                        usageCapturedElapsedMs = SystemClock.elapsedRealtime()
                        yesterdaySameTimeMs = app.usageTracker.getYesterdaySameTimeOfDayMillis()
                        statsOverview = StatsCalculator.computeOverview(app.database, epochDay)
                        hourlyUsageToday = app.usageTracker.getHourlyUsageToday()
                        com.lockout.app.widget.LockOutWidgetProvider.requestUpdate(this@MainActivity)
                    }
                }

                fun openInspect(pkg: String, label: String) {
                    // B05: Clear previous app's graph & history immediately and guard stale async responses
                    inspectedBars = emptyList()
                    inspectedHistory = emptyList()
                    inspectedApp = InspectedApp(pkg, label)
                    scope.launch {
                        val epochDay = app.clockGuard.currentEpochDay()
                        val bars = StatsCalculator.getApp7DayBars(app.database, pkg, epochDay)
                        val hist = app.database.limitHistoryDao().getHistory("APP", pkg)
                        if (inspectedApp?.packageName == pkg) {
                            inspectedBars = bars
                            inspectedHistory = hist
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    if (!newAppPkg.isNullOrBlank()) {
                        openInspect(newAppPkg, newAppLabel ?: newAppPkg)
                    }
                }
                LaunchedEffect(pendingNewAppTrigger) {
                    val req = pendingNewAppTrigger
                    if (req != null) {
                        openInspect(req.packageName, req.label)
                        pendingNewAppTrigger = null
                    }
                }

                suspend fun saveRuleWithUndo(proposed: AppRuleEntity) {
                    val previous = app.database.appRuleDao().getByPackage(proposed.packageName)
                    when (app.engine.saveRuleWithPolicy(proposed)) {
                        RuleChangeDecision.APPLY_NOW -> {
                            com.lockout.app.widget.LockOutWidgetProvider.requestUpdate(this@MainActivity)
                            // Show Undo for 10 seconds on new/tighter limits
                            val dismissJob = scope.launch {
                                delay(10_000L)
                                snackbarHostState.currentSnackbarData?.dismiss()
                            }
                            val res = snackbarHostState.showSnackbar(
                                message = "Limit saved for ${proposed.appLabel}",
                                actionLabel = "Undo",
                                duration = SnackbarDuration.Indefinite
                            )
                            dismissJob.cancel()
                            if (res == SnackbarResult.ActionPerformed) {
                                if (previous == null) {
                                    app.database.appRuleDao().deleteByPackage(proposed.packageName)
                                } else {
                                    app.database.appRuleDao().upsert(previous)
                                }
                                app.engine.invalidateRuleCaches()
                                app.engine.refreshFastLockCache()
                                com.lockout.app.widget.LockOutWidgetProvider.requestUpdate(this@MainActivity)
                            }
                        }
                        RuleChangeDecision.QUEUE_FOR_TOMORROW -> {
                            com.lockout.app.widget.LockOutWidgetProvider.requestUpdate(this@MainActivity)
                            // No Undo for loosening
                            snackbarHostState.showSnackbar("Looser limit queued for tomorrow")
                        }
                        RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY -> {
                            snackbarHostState.showSnackbar("Loosening limits is only allowed on Settings day")
                        }
                    }
                }

                var isScreenStarted by remember { mutableStateOf(true) }
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_START -> isScreenStarted = true
                            Lifecycle.Event.ON_STOP -> isScreenStarted = false
                            Lifecycle.Event.ON_RESUME -> refreshAll()
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                LaunchedEffect(showOnboarding) {
                    refreshAll()
                }

                // 1-second live ticker; pauses automatically when app is off screen (ON_STOP) to save battery
                LaunchedEffect(showOnboarding, isScreenStarted) {
                    if (showOnboarding || !isScreenStarted) return@LaunchedEffect
                    var tick = 0
                    while (true) {
                        delay(1000L)
                        tick++
                        nowElapsedMs = SystemClock.elapsedRealtime()
                        nowEpochMs = app.clockGuard.currentEpochMillis(elapsedNowMs = nowElapsedMs)
                        clockZoneId = app.clockGuard.pinnedZoneId()
                        clockTampered = app.clockGuard.isClockOrTimezoneTampered(elapsedNowMs = nowElapsedMs)
                        debugUnlocked = app.engine.isDebugUnlockedNow()
                        debugUnlockRemainingMs = app.engine.debugUnlockRemainingMillis()
                        activeForegroundPkg = LockOutAccessibilityService.currentForegroundPackage
                        if (tick % 5 == 0 && (selectedTab == 0 || inspectedApp != null)) {
                            usageSummary = app.usageTracker.refreshTodayUsage()
                            usageCapturedElapsedMs = SystemClock.elapsedRealtime()
                        }
                    }
                }

                val epochDay = app.clockGuard.currentEpochDay()
                val isSettingsDay = ((BuildConfig.DEBUG || tempDevMenuUnlocked) && debugUnlocked) || SettingsDayPolicy.isSettingsDay(
                    LocalDate.ofEpochDay(epochDay),
                    settingsDay
                )
                val settingsDayName = settingsDay.getDisplayName(TextStyle.FULL, Locale.getDefault())

                when {
                    editAllApps != null -> EditAllLimitsScreen(
                        apps = editAllApps.orEmpty(),
                        rules = rules,
                        groups = groups,
                        groupMembers = groupMembers,
                        usageByPkg = usageSummary?.apps.orEmpty().associate { it.packageName to it.foregroundMillis },
                        settingsDay = settingsDay,
                        isSettingsDay = isSettingsDay,
                        snackbarHostState = snackbarHostState,
                        onStepLimit = { item, nextMin ->
                            val cur = app.database.appRuleDao().getByPackage(item.packageName)
                            saveRuleWithUndo(
                                (cur ?: AppRuleEntity(item.packageName, item.label)).copy(
                                    dailyLimitMinutes = nextMin,
                                    isEnabled = nextMin != null
                                )
                            )
                        },
                        onInspectApp = { pkg, lbl -> openInspect(pkg, lbl) },
                        onBack = { editAllApps = null }
                    )

                    showOnboarding -> OnboardingScreen(
                        permissions = permissions,
                        selectedSettingsDay = settingsDay,
                        onSelectSettingsDay = { day ->
                            settingsDay = day
                            app.prefs.settingsDayOfWeek = day
                        },
                        onFinishOnboarding = {
                            app.prefs.onboardingCompleted = true
                            showOnboarding = false
                            MonitorForegroundService.start(this)
                            refreshAll()
                        }
                    )

                    showHelp -> HelpScreen(onBack = { showHelp = false })

                    showHealth -> com.lockout.app.ui.settings.HealthScreen(
                        permissions = permissions,
                        lastHeartbeatElapsedMs = app.prefs.lastHeartbeatElapsedMs,
                        lastHeartbeatEpochMs = app.prefs.lastHeartbeatEpochMs,
                        lastLockFiredEpochMs = app.prefs.lastLockFiredEpochMs,
                        lastLockFiredPkg = app.prefs.lastLockFiredPkg,
                        isClockTampered = clockTampered,
                        isDeviceOwner = com.lockout.app.domain.DeviceOwnerManager.isDeviceOwner(this),
                        hasWriteSecureSettings = com.lockout.app.domain.GrayscaleController.hasPermission(this),
                        onOpenOnboarding = {
                            showHealth = false
                            showSettings = false
                            showOnboarding = true
                        },
                        onBack = { showHealth = false }
                    )

                    showProtection -> com.lockout.app.ui.settings.ProtectionScreen(
                        prefs = app.prefs,
                        settingsDay = settingsDay,
                        isSettingsDay = isSettingsDay,
                        onBack = { showProtection = false }
                    )

                    showFocusRules -> com.lockout.app.ui.limits.FocusAndSchedulesScreen(
                        prefs = app.prefs,
                        groups = groups,
                        schedules = schedules,
                        quarantinedApps = quarantinedApps,
                        tasks = replacementTasks,
                        settingsDay = settingsDay,
                        isSettingsDay = isSettingsDay,
                        nowElapsedMs = nowElapsedMs,
                        nowEpochMs = nowEpochMs,
                        prefillWeakestHour = prefillWeakestHour,
                        onAddSchedule = { sched ->
                            app.database.scheduleDao().upsert(sched)
                            app.engine.invalidateRuleCaches()
                            scope.launch { app.engine.refreshFastLockCache() }
                            com.lockout.app.widget.LockOutWidgetProvider.requestUpdate(this@MainActivity)
                        },
                        onToggleSchedule = { sched, en ->
                            val applied = app.engine.setScheduleEnabledWithPolicy(sched, en)
                            if (!applied) {
                                snackbarHostState.showSnackbar("Turning off schedules is only allowed on Settings day")
                            } else {
                                app.engine.refreshFastLockCache()
                                com.lockout.app.widget.LockOutWidgetProvider.requestUpdate(this@MainActivity)
                            }
                        },
                        onDeleteSchedule = { sched ->
                            val deleted = app.engine.deleteScheduleWithPolicy(sched)
                            if (!deleted) {
                                snackbarHostState.showSnackbar("Deleting active schedules is only allowed on Settings day")
                            } else {
                                app.engine.refreshFastLockCache()
                                com.lockout.app.widget.LockOutWidgetProvider.requestUpdate(this@MainActivity)
                            }
                        },
                        onReleaseQuarantined = { pkg ->
                            val released = app.engine.releaseQuarantinedWithPolicy(pkg)
                            if (!released) {
                                snackbarHostState.showSnackbar("Releasing new apps opens on Settings day")
                            } else {
                                app.engine.refreshFastLockCache()
                            }
                        },
                        onAddTask = { title ->
                            app.database.replacementTaskDao().upsert(
                                com.lockout.app.data.db.ReplacementTaskEntity(title = title)
                            )
                        },
                        onDeleteTask = { id -> app.database.replacementTaskDao().deleteById(id) },
                        onEngineRuleChanged = {
                            app.engine.invalidateRuleCaches()
                            scope.launch { app.engine.refreshFastLockCache() }
                            com.lockout.app.widget.LockOutWidgetProvider.requestUpdate(this@MainActivity)
                        },
                        onBack = {
                            showFocusRules = false
                            prefillWeakestHour = null
                        }
                    )

                    showBreakdown -> com.lockout.app.ui.stats.BreakdownScreen(
                        database = app.database,
                        prefs = app.prefs,
                        todayEpochDay = epochDay,
                        todayTotalMillis = usageSummary?.totalForegroundMillis ?: 0L,
                        onCreateScheduleForHour = { hr ->
                            prefillWeakestHour = hr
                            showBreakdown = false
                            showFocusRules = true
                        },
                        onInspectApp = { pkg, lbl -> openInspect(pkg, lbl) },
                        onSyncRecentHistory = { app.usageTracker.syncPastDaysNow() },
                        onBack = { showBreakdown = false }
                    )

                    showTheme -> com.lockout.app.ui.settings.ThemeScreen(
                        themeMode = themeMode,
                        useMaterialYou = useMaterialYou,
                        accentColorArgb = accentColorArgb,
                        themePreset = themePreset,
                        cardBorderStyle = cardBorderStyle,
                        cardCornerStyle = cardCornerStyle,
                        onUpdateTheme = { mode, dyn, accent, preset, border, corners ->
                            themeMode = mode
                            useMaterialYou = dyn
                            accentColorArgb = accent
                            themePreset = preset
                            cardBorderStyle = border
                            cardCornerStyle = corners
                            app.prefs.themeMode = mode
                            app.prefs.useMaterialYou = dyn
                            app.prefs.accentColorArgb = accent
                            app.prefs.themePreset = preset
                            app.prefs.cardBorderStyle = border
                            app.prefs.cardCornerStyle = corners
                        },
                        onBack = { showTheme = false }
                    )

                    showSettings -> SettingsScreen(
                        themeMode = themeMode,
                        useMaterialYou = useMaterialYou,
                        themePreset = themePreset,
                        use24HourClock = use24HourClock,
                        bedtimeEnabled = bedtimeEnabled,
                        bedtimeStartMinute = bedtimeStart,
                        bedtimeEndMinute = bedtimeEnd,
                        pauseBeforeOpenEnabled = pauseBeforeOpen,
                        pauseDurationSeconds = pauseDurationSec,
                        growingPauseEnabled = growingPause,
                        pickYourTimeEnabled = pickYourTime,
                        askWhyEnabled = askWhy,
                        protectionCheckEnabled = protectionCheck,
                        showAutoReduceOption = showAutoReduceOption,
                        settingsDay = settingsDay,
                        isSettingsDay = isSettingsDay,
                        debugUnlocked = debugUnlocked,
                        debugUnlockRemainingMillis = debugUnlockRemainingMs,
                        debugDayOffset = app.prefs.debugDayOffset,
                        tempDevMenuUnlocked = tempDevMenuUnlocked,
                        onToggleTempDevMenu = { enabled ->
                            tempDevMenuUnlocked = enabled
                            app.prefs.tempDevMenuUnlocked = enabled
                            if (!enabled) {
                                app.engine.clearDebugUnlockAll()
                                debugUnlocked = false
                                debugUnlockRemainingMs = 0L
                            }
                        },
                        onToggleDebugUnlock = {
                            if (app.engine.isDebugUnlockedNow()) app.engine.clearDebugUnlockAll()
                            else app.engine.triggerDebugUnlockAll(30)
                            debugUnlocked = app.engine.isDebugUnlockedNow()
                            debugUnlockRemainingMs = app.engine.debugUnlockRemainingMillis()
                        },
                        onShiftDebugDay = { delta ->
                            if (BuildConfig.DEBUG || tempDevMenuUnlocked) {
                                app.prefs.debugDayOffset += delta
                                refreshAll()
                            }
                        },
                        onResetDebugDateAndClock = {
                            if (BuildConfig.DEBUG || tempDevMenuUnlocked) {
                                app.clockGuard.resetDebugClockBypass()
                                refreshAll()
                            }
                        },
                        onOpenTheme = { showTheme = true },
                        onToggle24HourClock = { is24 ->
                            use24HourClock = is24
                            app.prefs.use24HourClock = is24
                        },
                        onUpdateBedtime = { en, s, e ->
                            bedtimeEnabled = en
                            bedtimeStart = s
                            bedtimeEnd = e
                            app.prefs.bedtimeEnabled = en
                            app.prefs.bedtimeStartMinute = s
                            app.prefs.bedtimeEndMinute = e
                        },
                        onUpdateNewOptions = { pEn, pSec, aWhy, prot ->
                            pauseBeforeOpen = pEn
                            pauseDurationSec = pSec
                            askWhy = aWhy
                            protectionCheck = prot
                            app.prefs.pauseBeforeOpenEnabled = pEn
                            app.prefs.pauseDurationSeconds = pSec
                            app.prefs.askWhyEnabled = aWhy
                            app.prefs.protectionCheckEnabled = prot
                        },
                        onToggleGrowingPause = { want ->
                            app.engine.updateGrowingPauseWithPolicy(want).also { ok ->
                                if (ok) {
                                    growingPause = want
                                    scope.launch { app.engine.refreshFastLockCache() }
                                }
                            }
                        },
                        onTogglePickYourTime = { want ->
                            app.engine.updatePickYourTimeWithPolicy(want).also { ok ->
                                if (ok) {
                                    pickYourTime = want
                                    scope.launch { app.engine.refreshFastLockCache() }
                                }
                            }
                        },
                        onToggleShowAutoReduce = { enabled ->
                            showAutoReduceOption = enabled
                            app.prefs.showAutoReduceOption = enabled
                        },
                        onExportBackup = { BackupManager.exportJson(app.database, app.prefs) },
                        onImportBackup = { json ->
                            BackupManager.importJson(json, app.database, app.prefs).also { res ->
                                if (res.isSuccess) {
                                    themeMode = app.prefs.themeMode
                                    useMaterialYou = app.prefs.useMaterialYou
                                    accentColorArgb = app.prefs.accentColorArgb
                                    themePreset = app.prefs.themePreset
                                    cardBorderStyle = app.prefs.cardBorderStyle
                                    cardCornerStyle = app.prefs.cardCornerStyle
                                    use24HourClock = app.prefs.use24HourClock
                                    settingsDay = app.prefs.settingsDayOfWeek
                                    bedtimeEnabled = app.prefs.bedtimeEnabled
                                    bedtimeStart = app.prefs.bedtimeStartMinute
                                    bedtimeEnd = app.prefs.bedtimeEndMinute
                                    pauseBeforeOpen = app.prefs.pauseBeforeOpenEnabled
                                    pauseDurationSec = app.prefs.pauseDurationSeconds
                                    growingPause = app.prefs.growingPauseEnabled
                                    pickYourTime = app.prefs.pickYourTimeEnabled
                                    askWhy = app.prefs.askWhyEnabled
                                    protectionCheck = app.prefs.protectionCheckEnabled
                                    showAutoReduceOption = app.prefs.showAutoReduceOption
                                    app.engine.invalidateRuleCaches()
                                    refreshAll()
                                }
                            }
                        },
                        onOpenHelp = { showHelp = true },
                        onOpenHealth = { showHealth = true },
                        onOpenProtection = { showProtection = true },
                        onOpenFocusRules = { showFocusRules = true },
                        onBack = { showSettings = false }
                    )

                    else -> Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            // Floating rounded-pill navigation bar matching v2.0 design sheet
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 44.dp, vertical = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(62.dp)
                                        .clip(RoundedCornerShape(32.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(32.dp))
                                        .padding(horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val navItems = listOf(
                                        Triple(0, Icons.Default.Home, "Today"),
                                        Triple(1, LockOutIcons.LockClock, "Limits"),
                                        Triple(2, LockOutIcons.BarChart, "Stats")
                                    )
                                    navItems.forEach { (index, icon, label) ->
                                        val selected = selectedTab == index
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(46.dp)
                                                .clip(RoundedCornerShape(24.dp))
                                                .background(
                                                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                                                    else Color.Transparent
                                                )
                                                .clickable { selectedTab = index },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = label,
                                                tint = if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        // L04: Generous bottom padding so floating pill nav bar never hides the last card
                        val bottomPad = PaddingValues(bottom = innerPadding.calculateBottomPadding() + 28.dp)
                        Crossfade(
                            targetState = selectedTab,
                            animationSpec = tween(180),
                            label = "tabTransition"
                        ) { tab ->
                            when (tab) {
                                0 -> TodayScreen(
                                    summary = usageSummary,
                                    statsOverview = statsOverview,
                                    yesterdaySameTimeMillis = yesterdaySameTimeMs,
                                    rules = rules,
                                    groups = groups,
                                    groupMembers = groupMembers,
                                    permissions = permissions,
                                    protectionCheckEnabled = protectionCheck,
                                    debugUnlocked = debugUnlocked,
                                    debugUnlockRemainingMillis = debugUnlockRemainingMs,
                                    focusRemainingMillis = com.lockout.app.domain.BlockingFeaturesMath.focusRemainingMillis(
                                        app.prefs.focusActiveUntilElapsedMs,
                                        app.prefs.focusActiveUntilWallMs,
                                        nowElapsedMs,
                                        nowEpochMs
                                    ),
                                    focusLabel = app.prefs.focusLabel,
                                    usageCapturedElapsedMs = usageCapturedElapsedMs,
                                    nowElapsedMs = nowElapsedMs,
                                    nowEpochMs = nowEpochMs,
                                    clockZoneId = clockZoneId,
                                    isClockTampered = clockTampered,
                                    activeForegroundPackage = activeForegroundPkg,
                                    onResumeFromDebug = {
                                        app.engine.clearDebugUnlockAll()
                                        debugUnlocked = false
                                        debugUnlockRemainingMs = 0L
                                    },
                                    onOpenSettings = { showSettings = true },
                                    onInspectApp = { pkg, lbl -> openInspect(pkg, lbl) },
                                    onOpenLimitsTab = { selectedTab = 1 },
                                    onFixPermissions = { showHealth = true },
                                    onOpenBreakdown = { showBreakdown = true },
                                    onOpenFocusRules = { showFocusRules = true },
                                    bottomPadding = bottomPad
                                )

                                1 -> LimitsScreen(
                                    rules = rules,
                                    groups = groups,
                                    groupMembers = groupMembers,
                                    pendingRuleChanges = pendingRuleChanges,
                                    pendingGroupChanges = pendingGroupChanges,
                                    todayApps = usageSummary?.apps.orEmpty(),
                                    settingsDay = settingsDay,
                                    isSettingsDay = isSettingsDay,
                                    todayEpochDay = epochDay,
                                    onInspectApp = { pkg, lbl -> openInspect(pkg, lbl) },
                                    onQuickSetLimit = { item, mins ->
                                        val cur = app.database.appRuleDao().getByPackage(item.packageName)
                                        saveRuleWithUndo(
                                            (cur ?: AppRuleEntity(item.packageName, item.label)).copy(
                                                dailyLimitMinutes = mins,
                                                isEnabled = true
                                            )
                                        )
                                    },
                                    onOpenEditAll = { appsList -> editAllApps = appsList },
                                    onBulkSetLimit = { targets, mins ->
                                        var applied = 0
                                        var queued = 0
                                        var blocked = 0
                                        targets.forEach { t ->
                                            val cur = app.database.appRuleDao().getByPackage(t.packageName)
                                            when (
                                                app.engine.saveRuleWithPolicy(
                                                    (cur ?: AppRuleEntity(t.packageName, t.label)).copy(
                                                        dailyLimitMinutes = mins,
                                                        isEnabled = true
                                                    )
                                                )
                                            ) {
                                                RuleChangeDecision.APPLY_NOW -> applied++
                                                RuleChangeDecision.QUEUE_FOR_TOMORROW -> queued++
                                                RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY -> blocked++
                                            }
                                        }
                                        app.engine.refreshFastLockCache()
                                        com.lockout.app.widget.LockOutWidgetProvider.requestUpdate(this@MainActivity)
                                        val msg = buildList {
                                            if (applied > 0) add("Updated $applied")
                                            if (queued > 0) add("$queued queued for tomorrow")
                                            if (blocked > 0) add("$blocked opens $settingsDayName")
                                        }.joinToString(" · ").ifBlank { "No changes applied" }
                                        snackbarHostState.showSnackbar(msg)
                                    },
                                    onSaveGroup = { grp, pkgs ->
                                        when (app.engine.saveGroupWithPolicy(grp, pkgs)) {
                                            RuleChangeDecision.APPLY_NOW -> {
                                                app.engine.refreshFastLockCache()
                                                com.lockout.app.widget.LockOutWidgetProvider.requestUpdate(this@MainActivity)
                                                snackbarHostState.showSnackbar("Group \"${grp.name}\" saved")
                                            }
                                            RuleChangeDecision.QUEUE_FOR_TOMORROW -> {
                                                com.lockout.app.widget.LockOutWidgetProvider.requestUpdate(this@MainActivity)
                                                snackbarHostState.showSnackbar("Higher group limit queued for tomorrow")
                                            }
                                            RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY ->
                                                snackbarHostState.showSnackbar("Raising or altering group is only allowed on Settings day")
                                        }
                                    },
                                    onDeleteGroup = { grp ->
                                        when (app.engine.deleteGroupWithPolicy(grp)) {
                                            RuleChangeDecision.QUEUE_FOR_TOMORROW -> {
                                                com.lockout.app.widget.LockOutWidgetProvider.requestUpdate(this@MainActivity)
                                                snackbarHostState.showSnackbar("Group \"${grp.name}\" queued to delete tomorrow")
                                            }
                                            else ->
                                                snackbarHostState.showSnackbar("Deleting groups is only allowed on Settings day")
                                        }
                                    },
                                    onLoadGroupHistory = { gid ->
                                        app.database.limitHistoryDao().getHistory("GROUP", gid.toString())
                                    },
                                    bottomPadding = bottomPad
                                )

                                2 -> StatsScreen(
                                    todaySummary = usageSummary,
                                    overview = statsOverview,
                                    hourlyUsageToday = hourlyUsageToday,
                                    onInspectApp = { pkg, lbl -> openInspect(pkg, lbl) },
                                    bottomPadding = bottomPad
                                )
                            }
                        }
                    }
                }

                inspectedApp?.let { target ->
                    val existing = rules.firstOrNull { it.packageName == target.packageName }
                    val baseUsed = usageSummary?.apps?.firstOrNull { it.packageName == target.packageName }?.foregroundMillis ?: 0L
                    val isAppActive = activeForegroundPkg == target.packageName
                    val todayUsed = LiveTimerMath.computeLiveUsedMillis(
                        baseUsedMillis = baseUsed,
                        baseCapturedElapsedMs = usageCapturedElapsedMs,
                        nowElapsedMs = nowElapsedMs,
                        isAppActiveNow = isAppActive
                    )
                    val usageMapForEff = usageSummary?.apps.orEmpty().associate { it.packageName to it.foregroundMillis }.toMutableMap().apply {
                        put(target.packageName, todayUsed)
                    }
                    val effLimit = EffectiveLimitResolver.resolve(
                        packageName = target.packageName,
                        rule = existing,
                        groups = groups,
                        members = groupMembers,
                        usageByPkg = usageMapForEff,
                        pendingChange = pendingRuleChanges.firstOrNull { it.packageName == target.packageName }
                    )
                    AppDetailAndLimitSheet(
                        packageName = target.packageName,
                        appLabel = target.label,
                        todayUsageMillis = todayUsed,
                        bars7Day = inspectedBars,
                        existing = existing,
                        effectiveLimit = effLimit,
                        todayEpochDay = epochDay,
                        nowEpochMs = nowEpochMs,
                        clockZoneId = clockZoneId,
                        isAppActiveNow = isAppActive,
                        limitHistory = inspectedHistory,
                        isSettingsDay = isSettingsDay,
                        settingsDayName = settingsDayName,
                        showAutoReduceOption = showAutoReduceOption,
                                onDismiss = { inspectedApp = null },
                        onSave = { proposed ->
                            inspectedApp = null
                            scope.launch { saveRuleWithUndo(proposed) }
                        }
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_BREAKDOWN = "open_breakdown"
    }
}

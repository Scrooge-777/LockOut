package com.lockout.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lockout.app.data.db.AppGroupMemberCrossRef
import com.lockout.app.domain.BackupManager
import com.lockout.app.domain.PermissionChecker
import com.lockout.app.domain.SettingsDayPolicy
import com.lockout.app.domain.StatsCalculator
import com.lockout.app.domain.StatsOverview
import com.lockout.app.domain.TodayUsageSummary
import com.lockout.app.service.MonitorForegroundService
import com.lockout.app.ui.home.HomeScreen
import com.lockout.app.ui.limits.LimitsScreen
import com.lockout.app.ui.onboarding.OnboardingScreen
import com.lockout.app.ui.settings.SettingsScreen
import com.lockout.app.ui.stats.StatsScreen
import com.lockout.app.ui.theme.LockOutTheme
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as LockOutApp
        val newAppPkg = intent?.getStringExtra("new_app_pkg")

        setContent {
            var themeMode by remember { mutableStateOf(app.prefs.themeMode) }
            var useMaterialYou by remember { mutableStateOf(app.prefs.useMaterialYou) }
            var accentColorArgb by remember { mutableStateOf(app.prefs.accentColorArgb) }

            LockOutTheme(
                themeMode = themeMode,
                dynamicColor = useMaterialYou,
                accentColorArgb = accentColorArgb
            ) {
                val scope = rememberCoroutineScope()
                var showOnboarding by remember { mutableStateOf(!app.prefs.onboardingCompleted) }
                var selectedTab by remember { mutableIntStateOf(if (newAppPkg != null) 1 else 0) }
                var permissions by remember { mutableStateOf(PermissionChecker.inspect(this)) }
                var settingsDay by remember { mutableStateOf(app.prefs.settingsDayOfWeek) }
                var usageSummary by remember { mutableStateOf<TodayUsageSummary?>(null) }
                var statsOverview by remember { mutableStateOf<StatsOverview?>(null) }
                var debugUnlocked by remember { mutableStateOf(app.engine.isDebugUnlockedNow()) }

                var bedtimeEnabled by remember { mutableStateOf(app.prefs.bedtimeEnabled) }
                var bedtimeStart by remember { mutableIntStateOf(app.prefs.bedtimeStartMinute) }
                var bedtimeEnd by remember { mutableIntStateOf(app.prefs.bedtimeEndMinute) }
                var autoLimitsEnabled by remember { mutableStateOf(app.prefs.autoLimitsEnabled) }
                var autoLimitCut by remember { mutableIntStateOf(app.prefs.autoLimitCutPercent) }

                val rules by app.database.appRuleDao().observeAll().collectAsState(initial = emptyList())
                val groups by app.database.appGroupDao().observeGroups().collectAsState(initial = emptyList())
                val groupMembers by app.database.appGroupDao().observeAllMembers().collectAsState(initial = emptyList())

                fun refreshAll() {
                    permissions = PermissionChecker.inspect(this)
                    debugUnlocked = app.engine.isDebugUnlockedNow()
                    scope.launch {
                        val epochDay = app.clockGuard.currentEpochDay()
                        usageSummary = app.usageTracker.refreshTodayUsage()
                        statsOverview = StatsCalculator.computeOverview(app.database, epochDay)
                    }
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            refreshAll()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                LaunchedEffect(showOnboarding) {
                    refreshAll()
                }

                if (showOnboarding) {
                    OnboardingScreen(
                        permissions = permissions,
                        selectedSettingsDay = settingsDay,
                        onSelectSettingsDay = { day ->
                            settingsDay = day
                            app.prefs.settingsDayOfWeek = day
                        },
                        onRefreshPermissions = {
                            permissions = PermissionChecker.inspect(this)
                        },
                        onFinishOnboarding = {
                            app.prefs.onboardingCompleted = true
                            showOnboarding = false
                            MonitorForegroundService.start(this)
                            refreshAll()
                        }
                    )
                } else {
                    val epochDay = app.clockGuard.currentEpochDay()
                    val isSettingsDay = SettingsDayPolicy.isSettingsDay(
                        LocalDate.ofEpochDay(epochDay),
                        settingsDay
                    )
                    var preselectedPkg by remember { mutableStateOf(newAppPkg) }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        when (selectedTab) {
                            0 -> HomeScreen(
                                summary = usageSummary,
                                statsOverview = statsOverview,
                                rules = rules,
                                groups = groups,
                                groupMembers = groupMembers,
                                permissions = permissions,
                                settingsDay = settingsDay,
                                debugUnlocked = debugUnlocked,
                                onToggleDebugUnlock = {
                                    if (app.engine.isDebugUnlockedNow()) {
                                        app.engine.clearDebugUnlockAll()
                                    } else {
                                        app.engine.triggerDebugUnlockAll(30)
                                    }
                                    debugUnlocked = app.engine.isDebugUnlockedNow()
                                },
                                onRefresh = { refreshAll() },
                                onOpenStats = { selectedTab = 2 },
                                onOpenLimits = { pkg ->
                                    preselectedPkg = pkg
                                    selectedTab = 1
                                },
                                onOpenSettings = { selectedTab = 3 },
                                onOpenPermissions = { showOnboarding = true }
                            )

                            1 -> LimitsScreen(
                                rules = rules,
                                groups = groups,
                                groupMembers = groupMembers,
                                isSettingsDay = isSettingsDay,
                                preselectedPackage = preselectedPkg,
                                onSaveRule = { proposed -> app.engine.saveRuleWithPolicy(proposed) },
                                onSaveGroup = { grp, pkgs ->
                                    val gid = app.database.appGroupDao().upsertGroup(grp)
                                    app.database.appGroupDao().clearMembersForGroup(gid)
                                    pkgs.forEach { p ->
                                        app.database.appGroupDao().upsertMember(AppGroupMemberCrossRef(gid, p))
                                    }
                                }
                            )

                            2 -> StatsScreen(
                                todaySummary = usageSummary,
                                overview = statsOverview
                            )

                            3 -> SettingsScreen(
                                themeMode = themeMode,
                                useMaterialYou = useMaterialYou,
                                accentColorArgb = accentColorArgb,
                                bedtimeEnabled = bedtimeEnabled,
                                bedtimeStartMinute = bedtimeStart,
                                bedtimeEndMinute = bedtimeEnd,
                                autoLimitsEnabled = autoLimitsEnabled,
                                autoLimitCutPercent = autoLimitCut,
                                settingsDay = settingsDay,
                                isSettingsDay = isSettingsDay,
                                onUpdateTheme = { mode, dyn, accent ->
                                    themeMode = mode
                                    useMaterialYou = dyn
                                    accentColorArgb = accent
                                    app.prefs.themeMode = mode
                                    app.prefs.useMaterialYou = dyn
                                    app.prefs.accentColorArgb = accent
                                },
                                onUpdateBedtime = { en, s, e ->
                                    bedtimeEnabled = en
                                    bedtimeStart = s
                                    bedtimeEnd = e
                                    app.prefs.bedtimeEnabled = en
                                    app.prefs.bedtimeStartMinute = s
                                    app.prefs.bedtimeEndMinute = e
                                },
                                onUpdateAutoLimits = { en, pct ->
                                    autoLimitsEnabled = en
                                    autoLimitCut = pct
                                    app.prefs.autoLimitsEnabled = en
                                    app.prefs.autoLimitCutPercent = pct
                                },
                                onExportBackup = { BackupManager.exportJson(app.database, app.prefs) },
                                onImportBackup = { json -> BackupManager.importJson(json, app.database, app.prefs) },
                                onOpenPermissions = { showOnboarding = true }
                            )
                        }

                        // Floating Glassmorphic Navigation Pill
                        val navShape = RoundedCornerShape(32.dp)
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                                .fillMaxWidth()
                                .clip(navShape)
                                .border(
                                    width = 1.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.25f),
                                            Color.White.copy(alpha = 0.06f)
                                        )
                                    ),
                                    shape = navShape
                                ),
                            shape = navShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f),
                            shadowElevation = 12.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FloatingNavItem("Home", Icons.Default.Home, selectedTab == 0) { selectedTab = 0 }
                                FloatingNavItem("Limits", Icons.Default.LockClock, selectedTab == 1) { selectedTab = 1 }
                                FloatingNavItem("Stats", Icons.Default.BarChart, selectedTab == 2) { selectedTab = 2 }
                                FloatingNavItem("Settings", Icons.Default.Settings, selectedTab == 3) { selectedTab = 3 }
                            }
                        }
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun FloatingNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint)
        if (selected) {
            Text(text = label, color = tint, style = MaterialTheme.typography.labelLarge)
        }
    }
}

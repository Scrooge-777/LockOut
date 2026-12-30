package com.lockout.app.ui.limits

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.lockout.app.data.db.LimitHistoryEntity
import com.lockout.app.data.db.PendingGroupChangeEntity
import com.lockout.app.data.db.PendingRuleChangeEntity
import com.lockout.app.domain.AutoReduceConfig
import com.lockout.app.domain.AutoReduceFrequency
import com.lockout.app.domain.EffectiveLimitResolver
import com.lockout.app.ui.components.AutoReduceSection
import com.lockout.app.ui.components.LockOutIcons
import com.lockout.app.ui.components.LockOutSwitch
import com.lockout.app.ui.components.V2SegmentedPill
import com.lockout.app.ui.components.v2Card
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppGroupMemberCrossRef
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.domain.AppUsageSnapshot
import com.lockout.app.domain.NeverLockAllowlist
import com.lockout.app.ui.components.AppIconImage
import com.lockout.app.ui.components.formatQuietDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

data class InstalledAppItem(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun LimitsScreen(
    rules: List<AppRuleEntity>,
    groups: List<AppGroupEntity>,
    groupMembers: List<AppGroupMemberCrossRef>,
    pendingRuleChanges: List<PendingRuleChangeEntity>,
    pendingGroupChanges: List<PendingGroupChangeEntity>,
    todayApps: List<AppUsageSnapshot>,
    settingsDay: DayOfWeek,
    isSettingsDay: Boolean,
    todayEpochDay: Long,
    onInspectApp: (String, String) -> Unit,
    onQuickSetLimit: suspend (InstalledAppItem, Int) -> Unit,
    onOpenEditAll: (List<InstalledAppItem>) -> Unit,
    onBulkSetLimit: suspend (List<InstalledAppItem>, Int) -> Unit,
    onSaveGroup: suspend (AppGroupEntity, List<String>) -> Unit,
    onDeleteGroup: suspend (AppGroupEntity) -> Unit,
    onLoadGroupHistory: suspend (Long) -> List<LimitHistoryEntity>,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showSystemApps by remember { mutableStateOf(false) }
    var installedApps by remember { mutableStateOf(cachedInstalledApps.orEmpty()) }
    var isLoadingApps by remember { mutableStateOf(cachedInstalledApps == null) }
    val appsCacheGen by installedAppsCacheGenerationFlow.collectAsState()

    // Multi-select state
    var selectedPackages by remember { mutableStateOf(setOf<String>()) }
    var quickMenuApp by remember { mutableStateOf<InstalledAppItem?>(null) }
    var showBulkLimitDialog by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<AppGroupEntity?>(null) }
    var editingGroupHistory by remember { mutableStateOf<List<LimitHistoryEntity>>(emptyList()) }
    var prefilledGroupName by remember { mutableStateOf("Social") }
    var prefilledGroupLimit by remember { mutableStateOf("45") }
    var prefilledGroupPackages by remember { mutableStateOf<List<String>>(emptyList()) }
    var showSettingsDayDetails by remember { mutableStateOf(false) }
    var showPendingViewer by remember { mutableStateOf(false) }

    LaunchedEffect(appsCacheGen) {
        val loaded = withContext(Dispatchers.IO) { loadInstalledApps(context) }
        cachedInstalledApps = loaded
        installedApps = loaded
        isLoadingApps = false
    }

    val rulesMap = rules.associateBy { it.packageName }
    val usageMap = todayApps.associateBy { it.packageName }
    val usageMillisMap = todayApps.associate { it.packageName to it.foregroundMillis }
    val effectiveMap = remember(installedApps, rules, groups, groupMembers, usageMillisMap, pendingRuleChanges) {
        EffectiveLimitResolver.resolveAll(
            packageNames = installedApps.map { it.packageName },
            rules = rules,
            groups = groups,
            members = groupMembers,
            usageByPkg = usageMillisMap,
            pendingChanges = pendingRuleChanges
        )
    }

    val sortedFilteredApps = remember(installedApps, rulesMap, usageMap, searchQuery, showSystemApps) {
        installedApps
            .filter { app ->
                (showSystemApps || !app.isSystemApp) &&
                    (searchQuery.isBlank() || app.label.contains(searchQuery, ignoreCase = true))
            }
            .sortedWith(
                compareByDescending<InstalledAppItem> { rulesMap[it.packageName]?.isEnabled == true && rulesMap[it.packageName]?.dailyLimitMinutes != null }
                    .thenByDescending { usageMap[it.packageName]?.foregroundMillis ?: 0L }
                    .thenBy { it.label.lowercase() }
            )
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Text("Limits", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                },
                actions = {
                    if (selectedPackages.isEmpty()) {
                        val dayName = settingsDay.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                        val pendingCount = pendingRuleChanges.size + pendingGroupChanges.size
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
                                .clickable { showSettingsDayDetails = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = LockOutIcons.LockClock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = buildString {
                                    append(if (isSettingsDay) "Open · $dayName" else "Locked · $dayName")
                                    if (pendingCount > 0) append(" ($pendingCount)")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(onClick = { onOpenEditAll(sortedFilteredApps) }) {
                            Text("Edit all", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 1) {
                FloatingActionButton(
                    onClick = {
                        editingGroup = null
                        editingGroupHistory = emptyList()
                        prefilledGroupName = "Social"
                        prefilledGroupLimit = "45"
                        prefilledGroupPackages = emptyList()
                        showGroupDialog = true
                    },
                    modifier = Modifier.padding(bottom = bottomPadding.calculateBottomPadding())
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add group")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            if (selectedPackages.isNotEmpty()) {
                // Multi-select contextual action bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .v2Card(20.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${selectedPackages.size} selected", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { showBulkLimitDialog = true }) { Text("Set limit") }
                        TextButton(onClick = {
                            editingGroup = null
                            editingGroupHistory = emptyList()
                            prefilledGroupName = "Custom"
                            prefilledGroupLimit = "45"
                            prefilledGroupPackages = selectedPackages.toList()
                            showGroupDialog = true
                        }) { Text("Group") }
                        TextButton(onClick = { selectedPackages = emptySet() }) { Text("Cancel") }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search apps...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            )

            Spacer(Modifier.height(10.dp))

            V2SegmentedPill(
                options = listOf("Apps", "Groups"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            )

            Spacer(Modifier.height(8.dp))

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 6.dp,
                        bottom = bottomPadding.calculateBottomPadding() + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Show system apps",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LockOutSwitch(checked = showSystemApps, onCheckedChange = { showSystemApps = it })
                        }
                    }

                    if (isLoadingApps && installedApps.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    }

                    if (sortedFilteredApps.isEmpty() && searchQuery.isNotBlank()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "No apps match \"$searchQuery\"",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = { searchQuery = "" }) { Text("Clear search") }
                            }
                        }
                    }

                    items(sortedFilteredApps, key = { it.packageName }) { appItem ->
                        val rule = rulesMap[appItem.packageName]
                        val eff = effectiveMap[appItem.packageName]
                        val usedMs = usageMap[appItem.packageName]?.foregroundMillis ?: 0L
                        val isSelected = appItem.packageName in selectedPackages
                        val limitMin = eff?.effectiveDailyLimitMinutes
                        val isAutoReduce = rule?.isEnabled == true && rule.autoReduceEnabled

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .v2Card(20.dp)
                                .combinedClickable(
                                    onClick = {
                                        if (selectedPackages.isNotEmpty()) {
                                            selectedPackages = if (isSelected) selectedPackages - appItem.packageName
                                            else selectedPackages + appItem.packageName
                                        } else {
                                            onInspectApp(appItem.packageName, appItem.label)
                                        }
                                    },
                                    onLongClick = {
                                        if (selectedPackages.isNotEmpty()) {
                                            selectedPackages = if (isSelected) selectedPackages - appItem.packageName
                                            else selectedPackages + appItem.packageName
                                        } else {
                                            quickMenuApp = appItem
                                        }
                                    }
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 10.dp)
                                )
                            }
                            AppIconImage(
                                packageName = appItem.packageName,
                                contentDescription = appItem.label,
                                size = 38.dp,
                                cornerRadius = 11.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = appItem.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(buildRuleCaption(rule, usedMs))
                                        if (eff?.controllingGroupName != null && eff.controllingGroupLimitMinutes != null) {
                                            append(" · ${eff.controllingGroupLimitMinutes}m (${eff.controllingGroupName})")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            // Right-side limit pill matching v2.0 design sheet
                            val pillBg = when {
                                limitMin == null -> MaterialTheme.colorScheme.surfaceVariant
                                isAutoReduce -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.secondary
                            }
                            val pillFg = when {
                                limitMin == null -> MaterialTheme.colorScheme.onSurfaceVariant
                                isAutoReduce -> MaterialTheme.colorScheme.onPrimary
                                else -> MaterialTheme.colorScheme.onSecondary
                            }
                            val pillText = eff?.badgeLabel() ?: "Off"
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(pillBg)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = pillText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = pillFg
                                )
                            }
                        }
                    }
                }
            } else {
                val membersByGroup = groupMembers.groupBy { it.groupId }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 24.dp,
                        end = 24.dp,
                        top = 16.dp,
                        bottom = bottomPadding.calculateBottomPadding() + 88.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Ready-made groups: Social, Video, Games
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Ready-made groups", style = MaterialTheme.typography.titleLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("Social", "Video", "Games").forEach { presetName ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            editingGroup = null
                                            editingGroupHistory = emptyList()
                                            prefilledGroupName = presetName
                                            prefilledGroupLimit = "45"
                                            prefilledGroupPackages = matchReadyMadePackages(presetName, installedApps)
                                            showGroupDialog = true
                                        },
                                        label = { Text("+ $presetName") }
                                    )
                                }
                            }
                        }
                    }

                    if (groups.isEmpty()) {
                        item {
                            Text(
                                text = "No groups yet. Pick a preset or tap +.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(groups, key = { it.groupId }) { grp ->
                            val count = membersByGroup[grp.groupId]?.size ?: 0
                            val arSuffix = if (grp.autoReduceEnabled) {
                                " · Auto -${grp.autoReduceStepMinutes}m ${AutoReduceFrequency.fromString(grp.autoReduceFrequency).label.lowercase()}"
                            } else ""
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .v2Card(20.dp)
                                    .clickable {
                                        editingGroup = grp
                                        prefilledGroupName = grp.name
                                        prefilledGroupLimit = grp.sharedDailyLimitMinutes.toString()
                                        prefilledGroupPackages = membersByGroup[grp.groupId].orEmpty().map { it.packageName }
                                        scope.launch {
                                            editingGroupHistory = onLoadGroupHistory(grp.groupId)
                                        }
                                        showGroupDialog = true
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(grp.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "$count apps$arSuffix",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (grp.autoReduceEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary)
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "${grp.sharedDailyLimitMinutes}m",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (grp.autoReduceEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    quickMenuApp?.let { target ->
        AlertDialog(
            onDismissRequest = { quickMenuApp = null },
            title = { Text(target.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15 to "15m", 30 to "30m", 60 to "1h").forEach { (mins, lbl) ->
                            OutlinedButton(
                                onClick = {
                                    quickMenuApp = null
                                    scope.launch { onQuickSetLimit(target, mins) }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text(lbl) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                quickMenuApp = null
                                onInspectApp(target.packageName, target.label)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Custom") }
                        TextButton(
                            onClick = {
                                selectedPackages = selectedPackages + target.packageName
                                quickMenuApp = null
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Multi-select") }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { quickMenuApp = null }) { Text("Cancel") }
            }
        )
    }

    if (showSettingsDayDetails) {
        val dayName = settingsDay.getDisplayName(TextStyle.FULL, Locale.getDefault())
        val pendingCount = pendingRuleChanges.size + pendingGroupChanges.size
        AlertDialog(
            onDismissRequest = { showSettingsDayDetails = false },
            title = { Text("Settings day: $dayName") },
            text = {
                Text(
                    buildString {
                        append(
                            if (isSettingsDay) "Looser limits can be set today and apply tomorrow."
                            else "Tighter limits work anytime. Loosening opens on $dayName."
                        )
                        if (pendingCount > 0) {
                            append("\n\n$pendingCount change${if (pendingCount == 1) "" else "s"} waiting for tomorrow.")
                        }
                    }
                )
            },
            confirmButton = {
                if (pendingCount > 0) {
                    TextButton(onClick = {
                        showSettingsDayDetails = false
                        showPendingViewer = true
                    }) { Text("View pending") }
                } else {
                    TextButton(onClick = { showSettingsDayDetails = false }) { Text("OK") }
                }
            },
            dismissButton = {
                if (pendingCount > 0) {
                    TextButton(onClick = { showSettingsDayDetails = false }) { Text("Close") }
                }
            }
        )
    }

    if (showPendingViewer) {
        val groupsById = groups.associateBy { it.groupId }
        val dateFmt = java.time.format.DateTimeFormatter.ofPattern("MMM d")
        AlertDialog(
            onDismissRequest = { showPendingViewer = false },
            title = { Text("Pending changes") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pendingRuleChanges.isEmpty() && pendingGroupChanges.isEmpty()) {
                        Text("No pending changes queued.")
                    }
                    pendingRuleChanges.forEach { pc ->
                        val label = rulesMap[pc.packageName]?.appLabel ?: pc.packageName
                        val whenStr = java.time.LocalDate.ofEpochDay(pc.effectiveEpochDay).format(dateFmt)
                        val detail = if (!pc.newIsEnabled) "Remove limit" else "New limit: ${pc.newDailyLimitMinutes?.let { "${it}m" } ?: "Off"}"
                        Text("$label — $detail ($whenStr)", style = MaterialTheme.typography.bodySmall)
                    }
                    pendingGroupChanges.forEach { pg ->
                        val label = groupsById[pg.groupId]?.name ?: "Group #${pg.groupId}"
                        val whenStr = java.time.LocalDate.ofEpochDay(pg.effectiveEpochDay).format(dateFmt)
                        val detail = if (pg.deleteGroup) "Delete group" else "New limit: ${pg.newSharedDailyLimitMinutes}m"
                        Text("$label — $detail ($whenStr)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPendingViewer = false }) { Text("OK") }
            }
        )
    }

    if (showBulkLimitDialog) {
        var bulkMin by remember { mutableStateOf("30") }
        val parsedBulk = bulkMin.toIntOrNull()?.coerceIn(1, 600)
        val dayFull = settingsDay.getDisplayName(TextStyle.FULL, Locale.getDefault())
        AlertDialog(
            onDismissRequest = { showBulkLimitDialog = false },
            title = { Text("Set limit for ${selectedPackages.size} apps") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bulkMin,
                        onValueChange = { bulkMin = it.filter(Char::isDigit) },
                        label = { Text("Daily limit (minutes)") },
                        placeholder = { Text("e.g. 30") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    if (!isSettingsDay) {
                        Text(
                            text = "Tightening applies now; raising limits opens $dayFull.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = parsedBulk != null,
                    onClick = {
                        val m = parsedBulk ?: return@Button
                        val targets = installedApps.filter { it.packageName in selectedPackages }
                        showBulkLimitDialog = false
                        selectedPackages = emptySet()
                        scope.launch { onBulkSetLimit(targets, m) }
                    }
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkLimitDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showGroupDialog) {
        val currentEditing = editingGroup
        CreateGroupDialog(
            existingGroup = currentEditing,
            initialName = prefilledGroupName,
            initialLimit = prefilledGroupLimit,
            initialSelected = prefilledGroupPackages.toSet(),
            todayEpochDay = todayEpochDay,
            isSettingsDay = isSettingsDay,
            settingsDayName = settingsDay.getDisplayName(TextStyle.FULL, Locale.getDefault()),
            groupHistory = if (currentEditing != null) editingGroupHistory else emptyList(),
            installedApps = installedApps.filter { !it.isSystemApp },
            onDismiss = {
                showGroupDialog = false
                editingGroup = null
                editingGroupHistory = emptyList()
            },
            onCreate = { savedGroup, selectedPkgs ->
                showGroupDialog = false
                editingGroup = null
                editingGroupHistory = emptyList()
                selectedPackages = emptySet()
                scope.launch { onSaveGroup(savedGroup, selectedPkgs) }
            },
            onDelete = if (currentEditing != null) {
                {
                    showGroupDialog = false
                    editingGroup = null
                    editingGroupHistory = emptyList()
                    scope.launch { onDeleteGroup(currentEditing) }
                }
            } else null
        )
    }
}

@Composable
private fun CreateGroupDialog(
    existingGroup: AppGroupEntity?,
    initialName: String,
    initialLimit: String,
    initialSelected: Set<String>,
    todayEpochDay: Long,
    isSettingsDay: Boolean,
    settingsDayName: String,
    groupHistory: List<LimitHistoryEntity>,
    installedApps: List<InstalledAppItem>,
    onDismiss: () -> Unit,
    onCreate: (AppGroupEntity, List<String>) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember(existingGroup, initialName) { mutableStateOf(initialName) }
    var limitMin by remember(existingGroup, initialLimit) { mutableStateOf(initialLimit) }
    var selected by remember(existingGroup, initialSelected) { mutableStateOf(initialSelected) }
    var autoReduceConfig by remember(existingGroup) {
        mutableStateOf(
            AutoReduceConfig(
                enabled = existingGroup?.autoReduceEnabled ?: false,
                stepMinutes = existingGroup?.autoReduceStepMinutes ?: 5,
                frequency = AutoReduceFrequency.fromString(existingGroup?.autoReduceFrequency),
                minMinutes = existingGroup?.autoReduceMinMinutes ?: 15,
                nextEpochDay = existingGroup?.autoReduceNextEpochDay,
                notifiedEpochDay = existingGroup?.autoReduceNotifiedEpochDay
            )
        )
    }
    val existingGroupAutoReduce = remember(existingGroup) {
        existingGroup?.let {
            AutoReduceConfig(
                enabled = it.autoReduceEnabled,
                stepMinutes = it.autoReduceStepMinutes,
                frequency = AutoReduceFrequency.fromString(it.autoReduceFrequency),
                minMinutes = it.autoReduceMinMinutes,
                nextEpochDay = it.autoReduceNextEpochDay,
                notifiedEpochDay = it.autoReduceNotifiedEpochDay
            )
        }
    }
    val parsedLimit = limitMin.toIntOrNull()?.coerceIn(1, 600)
    val isBlockedLoosening = existingGroup != null && !isSettingsDay && parsedLimit != null &&
        com.lockout.app.domain.SettingsDayPolicy.isGroupLooser(
            existing = existingGroup,
            proposed = AppGroupEntity(
                groupId = existingGroup.groupId,
                name = name.trim(),
                sharedDailyLimitMinutes = parsedLimit,
                isEnabled = existingGroup.isEnabled,
                autoReduceEnabled = autoReduceConfig.enabled,
                autoReduceStepMinutes = autoReduceConfig.stepMinutes,
                autoReduceFrequency = autoReduceConfig.frequency.name,
                autoReduceMinMinutes = autoReduceConfig.minMinutes
            ),
            existingMembers = initialSelected,
            proposedMembers = selected
        )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existingGroup == null) "Confirm group" else "Edit group") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Group name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = limitMin,
                    onValueChange = { limitMin = it.filter(Char::isDigit) },
                    label = { Text("Shared daily limit (min)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                AutoReduceSection(
                    currentLimitMinutes = parsedLimit,
                    config = autoReduceConfig,
                    existingConfig = existingGroupAutoReduce,
                    isSettingsDay = isSettingsDay,
                    settingsDayName = settingsDayName,
                    todayEpochDay = todayEpochDay,
                    history = groupHistory,
                    onConfigChange = { autoReduceConfig = it }
                )
                Text("Apps in group", style = MaterialTheme.typography.titleMedium)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    installedApps.forEach { app ->
                        val isLockedMember = existingGroup != null && !isSettingsDay && app.packageName in initialSelected
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = app.packageName in selected,
                                enabled = !isLockedMember || app.packageName !in selected,
                                onCheckedChange = { checked ->
                                    if (!checked && isLockedMember) return@Checkbox
                                    selected = if (checked) selected + app.packageName else selected - app.packageName
                                }
                            )
                            Text(app.label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (isBlockedLoosening) {
                    Text(
                        text = "Raising group limit or removing apps opens $settingsDayName.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        enabled = isSettingsDay,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isSettingsDay) "Delete group (applies tomorrow)"
                            else "Delete group (opens $settingsDayName)",
                            color = if (isSettingsDay) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && selected.isNotEmpty() && parsedLimit != null && !isBlockedLoosening,
                onClick = {
                    val m = parsedLimit ?: return@Button
                    onCreate(
                        AppGroupEntity(
                            groupId = existingGroup?.groupId ?: 0L,
                            name = name.trim(),
                            sharedDailyLimitMinutes = m,
                            isEnabled = existingGroup?.isEnabled ?: true,
                            autoReduceEnabled = autoReduceConfig.enabled,
                            autoReduceStepMinutes = autoReduceConfig.stepMinutes,
                            autoReduceFrequency = autoReduceConfig.frequency.name,
                            autoReduceMinMinutes = autoReduceConfig.minMinutes,
                            autoReduceNextEpochDay = autoReduceConfig.nextEpochDay,
                            autoReduceNotifiedEpochDay = autoReduceConfig.notifiedEpochDay
                        ),
                        selected.toList()
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun matchReadyMadePackages(category: String, apps: List<InstalledAppItem>): List<String> {
    val keywords = when (category) {
        "Social" -> listOf("instagram", "facebook", "twitter", "x.com", "musically", "tiktok", "snapchat", "reddit", "discord", "threads", "linkedin")
        "Video" -> listOf("youtube", "netflix", "prime", "disney", "hotstar", "twitch", "vimeo", "vlc", "mxplayer")
        else -> listOf("game", "pubg", "bgmi", "roblox", "minecraft", "clash", "brawl", "chess", "candy")
    }
    return apps.filter { app ->
        val hay = "${app.packageName} ${app.label}".lowercase()
        keywords.any { kw -> kw in hay }
    }.map { it.packageName }
}

private fun buildRuleCaption(rule: AppRuleEntity?, usedMs: Long): String {
    val parts = buildList {
        if (usedMs >= 60_000L) add("Today ${formatQuietDuration(usedMs)}")
        if (rule != null && rule.isEnabled) {
            rule.dailyLimitMinutes?.let { add("${it}m limit") }
            if (rule.autoReduceEnabled) {
                add("Auto -${rule.autoReduceStepMinutes}m ${AutoReduceFrequency.fromString(rule.autoReduceFrequency).label.lowercase()}")
            }
            rule.dailyOpenLimit?.let { add("$it opens") }
            if (rule.bedtimeEnabled) add("Bedtime")
            if (rule.blockedDomainsCsv.isNotBlank()) add("Web")
        }
    }
    return if (parts.isEmpty()) "No limit" else parts.joinToString(" · ")
}

@Volatile
private var cachedInstalledApps: List<InstalledAppItem>? = null

private val installedAppsCacheGenerationFlow = MutableStateFlow(0)

internal fun invalidateInstalledAppsCache() {
    cachedInstalledApps = null
    installedAppsCacheGenerationFlow.value = installedAppsCacheGenerationFlow.value + 1
}

private fun loadInstalledApps(context: Context): List<InstalledAppItem> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(intent, 0)
    }
    return resolved
        .mapNotNull { ri ->
            val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
            if (NeverLockAllowlist.isNeverLock(context, pkg)) return@mapNotNull null
            val appInfo = ri.activityInfo?.applicationInfo
            val isSystem = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            InstalledAppItem(
                packageName = pkg,
                label = ri.loadLabel(pm).toString(),
                isSystemApp = isSystem
            )
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}

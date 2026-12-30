package com.lockout.app.ui.limits

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppGroupMemberCrossRef
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.domain.EffectiveLimitResolver
import com.lockout.app.ui.components.AppIconImage
import com.lockout.app.ui.components.formatQuietDuration
import com.lockout.app.ui.components.v2Card
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditAllLimitsScreen(
    apps: List<InstalledAppItem>,
    rules: List<AppRuleEntity>,
    groups: List<AppGroupEntity> = emptyList(),
    groupMembers: List<AppGroupMemberCrossRef> = emptyList(),
    usageByPkg: Map<String, Long> = emptyMap(),
    settingsDay: DayOfWeek,
    isSettingsDay: Boolean,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onStepLimit: suspend (InstalledAppItem, Int?) -> Unit,
    onInspectApp: (String, String) -> Unit = { _, _ -> },
    onBack: () -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var searchQuery by remember { mutableStateOf("") }

    val rulesMap = rules.associateBy { it.packageName }
    val effectiveMap = EffectiveLimitResolver.resolveAll(
        packageNames = apps.map { it.packageName },
        rules = rules,
        groups = groups,
        members = groupMembers,
        usageByPkg = usageByPkg
    )
    val dayName = settingsDay.getDisplayName(TextStyle.FULL, Locale.getDefault())

    // Limited apps first, then most used, then alphabetical
    val filteredSortedApps = remember(apps, searchQuery, usageByPkg, effectiveMap) {
        apps.filter { searchQuery.isBlank() || it.label.contains(searchQuery, ignoreCase = true) }
            .sortedWith(
                compareByDescending<InstalledAppItem> { effectiveMap[it.packageName]?.hasAnyRestriction == true }
                    .thenByDescending { usageByPkg[it.packageName] ?: 0L }
                    .thenBy { it.label.lowercase() }
            )
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                ),
                title = { Text("Edit all limits", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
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
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!isSettingsDay) {
                item {
                    Text(
                        text = "Loosening opens $dayName · tightening works today",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            items(filteredSortedApps, key = { it.packageName }) { app ->
                val rule = rulesMap[app.packageName]
                val eff = effectiveMap[app.packageName]
                val usedMs = usageByPkg[app.packageName] ?: 0L
                val currentMin = if (rule?.isEnabled == true) rule.dailyLimitMinutes else null
                val hasEffective = eff?.hasAnyRestriction == true
                val canDecrease = currentMin != null && currentMin > 5
                val canIncrease = isSettingsDay || currentMin == null

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .v2Card(20.dp)
                        .clickable { onInspectApp(app.packageName, app.label) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIconImage(packageName = app.packageName, contentDescription = app.label, size = 36.dp, cornerRadius = 10.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = buildString {
                            if (usedMs >= 60_000L) {
                                append("Today: ${formatQuietDuration(usedMs)}")
                            } else if (!hasEffective) {
                                append("No usage today")
                            }
                            if (hasEffective) {
                                if (isNotEmpty()) append(" · ")
                                append(eff?.summaryLabel())
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (hasEffective) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (hasEffective) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (currentMin == null) {
                        TextButton(
                            onClick = { onInspectApp(app.packageName, app.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (hasEffective) "Manage" else "Set limit")
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val next = (currentMin - 5).coerceAtLeast(5)
                                    scope.launch { onStepLimit(app, next) }
                                },
                                enabled = canDecrease,
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) { Text("-5") }

                            FilledTonalButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val next = (currentMin + 5).coerceAtMost(600)
                                    scope.launch { onStepLimit(app, next) }
                                },
                                enabled = canIncrease,
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) { Text("+5") }
                        }
                    }
                }
            }
        }
    }
}

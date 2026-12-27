package com.lockout.app.ui.limits

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.lockout.app.ui.components.AppIconImage
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lockout.app.data.db.AppGroupEntity
import com.lockout.app.data.db.AppGroupMemberCrossRef
import com.lockout.app.data.db.AppRuleEntity
import com.lockout.app.domain.NeverLockAllowlist
import com.lockout.app.domain.RuleChangeDecision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LaunchableApp(
    val packageName: String,
    val label: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LimitsScreen(
    rules: List<AppRuleEntity>,
    groups: List<AppGroupEntity>,
    groupMembers: List<AppGroupMemberCrossRef>,
    isSettingsDay: Boolean,
    preselectedPackage: String? = null,
    onSaveRule: suspend (AppRuleEntity) -> RuleChangeDecision,
    onSaveGroup: suspend (AppGroupEntity, List<String>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var installedApps by remember { mutableStateOf<List<LaunchableApp>>(emptyList()) }
    var editingApp by remember { mutableStateOf<LaunchableApp?>(null) }
    var showGroupDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        installedApps = withContext(Dispatchers.IO) { loadLaunchableApps(context) }
        if (preselectedPackage != null) {
            val match = installedApps.firstOrNull { it.packageName == preselectedPackage }
            if (match != null) editingApp = match
        }
    }

    val rulesMap = rules.associateBy { it.packageName }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Limits & Groups") })
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (selectedTab == 1) {
                FloatingActionButton(onClick = { showGroupDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Add Group")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Apps") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Groups") })
            }

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = if (isSettingsDay) "Settings Day: You can tighten or loosen limits (looser limits apply tomorrow)."
                                    else "Locked Day: You can add or tighten limits anytime. Loosening is locked until Settings Day.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Note: Samsung Secure Folder & Dual Apps run in isolated Android profiles; apps inside Secure Folder cannot be tracked from outside.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    items(installedApps, key = { it.packageName }) { appItem ->
                        val rule = rulesMap[appItem.packageName]
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                AppIconImage(
                                    packageName = appItem.packageName,
                                    contentDescription = appItem.label,
                                    size = 32.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = appItem.label, style = MaterialTheme.typography.titleSmall)
                                    val desc = buildRuleSummary(rule)
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { editingApp = appItem }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit limit")
                                }
                            }
                        }
                    }
                }
            } else {
                val membersByGroup = groupMembers.groupBy { it.groupId }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (groups.isEmpty()) {
                        item {
                            Text(
                                text = "No groups yet. Tap + to create a shared limit group (e.g. Social).",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    } else {
                        items(groups, key = { it.groupId }) { grp ->
                            val count = membersByGroup[grp.groupId]?.size ?: 0
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(text = grp.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Shared limit: ${grp.sharedDailyLimitMinutes}m/day · $count apps",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingApp?.let { target ->
        EditAppRuleDialog(
            app = target,
            existing = rulesMap[target.packageName],
            onDismiss = { editingApp = null },
            onSave = { proposed ->
                editingApp = null
                scope.launch {
                    when (onSaveRule(proposed)) {
                        RuleChangeDecision.APPLY_NOW ->
                            snackbarHostState.showSnackbar("Limit saved for ${target.label}")
                        RuleChangeDecision.QUEUE_FOR_TOMORROW ->
                            snackbarHostState.showSnackbar("Looser limit queued to apply tomorrow")
                        RuleChangeDecision.BLOCKED_NOT_SETTINGS_DAY ->
                            snackbarHostState.showSnackbar("Loosening limits is only allowed on Settings Day")
                    }
                }
            }
        )
    }

    if (showGroupDialog) {
        CreateGroupDialog(
            installedApps = installedApps,
            onDismiss = { showGroupDialog = false },
            onCreate = { name, limitMin, selectedPkgs ->
                showGroupDialog = false
                scope.launch {
                    onSaveGroup(
                        AppGroupEntity(name = name, sharedDailyLimitMinutes = limitMin),
                        selectedPkgs
                    )
                    snackbarHostState.showSnackbar("Group \"$name\" saved")
                }
            }
        )
    }
}

@Composable
private fun EditAppRuleDialog(
    app: LaunchableApp,
    existing: AppRuleEntity?,
    onDismiss: () -> Unit,
    onSave: (AppRuleEntity) -> Unit
) {
    var dailyMin by remember { mutableStateOf(existing?.dailyLimitMinutes?.toString() ?: "") }
    var openLimit by remember { mutableStateOf(existing?.dailyOpenLimit?.toString() ?: "") }
    var sessionMin by remember { mutableStateOf(existing?.sessionLimitMinutes?.toString() ?: "") }
    var cooldownMin by remember { mutableStateOf(existing?.sessionCooldownMinutes?.toString() ?: "") }
    var domains by remember { mutableStateOf(existing?.blockedDomainsCsv ?: "") }
    var bedtime by remember { mutableStateOf(existing?.bedtimeEnabled ?: false) }
    var enabled by remember { mutableStateOf(existing?.isEnabled ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = dailyMin,
                    onValueChange = { dailyMin = it.filter(Char::isDigit) },
                    label = { Text("Daily time limit (minutes)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                OutlinedTextField(
                    value = openLimit,
                    onValueChange = { openLimit = it.filter(Char::isDigit) },
                    label = { Text("Daily open limit (count)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sessionMin,
                        onValueChange = { sessionMin = it.filter(Char::isDigit) },
                        label = { Text("Sitting (m)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = cooldownMin,
                        onValueChange = { cooldownMin = it.filter(Char::isDigit) },
                        label = { Text("Cooldown (m)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = domains,
                    onValueChange = { domains = it },
                    label = { Text("Blocked domains (e.g. instagram.com)") },
                    singleLine = true
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Bedtime block")
                    Switch(checked = bedtime, onCheckedChange = { bedtime = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Rule enabled")
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    AppRuleEntity(
                        packageName = app.packageName,
                        appLabel = app.label,
                        dailyLimitMinutes = dailyMin.toIntOrNull(),
                        dailyOpenLimit = openLimit.toIntOrNull(),
                        sessionLimitMinutes = sessionMin.toIntOrNull(),
                        sessionCooldownMinutes = cooldownMin.toIntOrNull(),
                        bedtimeEnabled = bedtime,
                        blockedDomainsCsv = domains.trim(),
                        isEnabled = enabled
                    )
                )
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CreateGroupDialog(
    installedApps: List<LaunchableApp>,
    onDismiss: () -> Unit,
    onCreate: (String, Int, List<String>) -> Unit
) {
    var name by remember { mutableStateOf("Social") }
    var limitMin by remember { mutableStateOf("45") }
    var selected by remember { mutableStateOf(setOf<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New App Group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Group name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = limitMin,
                    onValueChange = { limitMin = it.filter(Char::isDigit) },
                    label = { Text("Shared daily limit (minutes)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Text("Select apps:", style = MaterialTheme.typography.labelMedium)
                LazyColumn(modifier = Modifier.height(180.dp)) {
                    items(installedApps, key = { it.packageName }) { app ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = app.packageName in selected,
                                onCheckedChange = { checked ->
                                    selected = if (checked) selected + app.packageName else selected - app.packageName
                                }
                            )
                            Text(app.label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val m = limitMin.toIntOrNull() ?: 30
                    if (name.isNotBlank() && selected.isNotEmpty()) {
                        onCreate(name.trim(), m, selected.toList())
                    }
                }
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun buildRuleSummary(rule: AppRuleEntity?): String {
    if (rule == null || !rule.isEnabled) return "No limit set"
    val parts = buildList {
        rule.dailyLimitMinutes?.let { add("${it}m/day") }
        rule.dailyOpenLimit?.let { add("$it opens") }
        rule.sessionLimitMinutes?.let { add("${it}m sitting") }
        if (rule.bedtimeEnabled) add("Bedtime")
        if (rule.blockedDomainsCsv.isNotBlank()) add("Web")
    }
    return if (parts.isEmpty()) "No limit set" else parts.joinToString(" · ")
}

private fun loadLaunchableApps(context: Context): List<LaunchableApp> {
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
            LaunchableApp(
                packageName = pkg,
                label = ri.loadLabel(pm).toString()
            )
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}

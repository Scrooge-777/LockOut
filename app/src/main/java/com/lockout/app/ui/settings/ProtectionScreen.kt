package com.lockout.app.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lockout.app.data.prefs.AppPrefs
import com.lockout.app.domain.DeviceOwnerManager
import com.lockout.app.domain.FriendCodeHasher
import com.lockout.app.ui.components.v2Card
import com.lockout.app.ui.theme.ElectricAmber
import com.lockout.app.ui.theme.ElectricLime
import com.lockout.app.ui.theme.ElectricLocked
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProtectionScreen(
    prefs: AppPrefs,
    settingsDay: DayOfWeek,
    isSettingsDay: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val dayName = settingsDay.getDisplayName(TextStyle.FULL, Locale.getDefault())

    var isDeviceOwner by remember { mutableStateOf(DeviceOwnerManager.isDeviceOwner(context)) }
    var warningAck by remember { mutableStateOf(prefs.doWarningAcknowledged) }
    var restrictionsOn by remember { mutableStateOf(prefs.doRestrictionsEnabled) }
    var blockDebugOn by remember { mutableStateOf(prefs.doBlockDebuggingEnabled) }
    var hasFriendCode by remember { mutableStateOf(prefs.friendCodeHashHex.isNotBlank()) }

    var generatedCodeToShow by remember { mutableStateOf<String?>(null) }
    var showRemoveConfirm by remember { mutableStateOf(false) }
    var friendCodeInput by remember { mutableStateOf("") }
    var showFriendVerifyForRemove by remember { mutableStateOf(false) }

    fun refreshState() {
        isDeviceOwner = DeviceOwnerManager.isDeviceOwner(context)
        restrictionsOn = prefs.doRestrictionsEnabled
        blockDebugOn = prefs.doBlockDebuggingEnabled
        hasFriendCode = prefs.friendCodeHashHex.isNotBlank()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Strict protection", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) },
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
                bottom = innerPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Current status banner (A8 honest status)
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(20.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isDeviceOwner) "Device Owner: ACTIVE" else "Standard protection (weaker)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isDeviceOwner) ElectricLime else ElectricAmber
                    )
                    Text(
                        text = if (isDeviceOwner) {
                            "OS-level protection is available. Always keep your release signing key backed up."
                        } else {
                            "Without Device Owner, Accessibility tamper guard helps block Settings, " +
                                "but Safe Mode, ADB, or a missed One UI dialog can still disable Device Admin."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // A2 + A6: Pre-setup warning & Samsung trade-offs
            if (!isDeviceOwner) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().v2Card(20.dp).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Before enabling Device Owner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "• No factory reset needed, but Android usually requires removing Google/Samsung accounts temporarily during setup.\n" +
                                "• On Samsung One UI, Secure Folder, Dual Messenger, Samsung Pass, and Find My Mobile may be limited.\n" +
                                "• Re-add your accounts right after setup succeeds.\n" +
                                "• BACK UP your release signing key (.jks + passwords). Without it you cannot update LockOut while Device Owner is active.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = warningAck,
                                onCheckedChange = {
                                    warningAck = it
                                    prefs.doWarningAcknowledged = it
                                }
                            )
                            Text(
                                text = "I understand the Samsung impacts and backed up my signing key.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (warningAck) {
                            Text(
                                text = DeviceOwnerManager.SETUP_ADB_COMMAND,
                                style = MaterialTheme.typography.bodySmall,
                                color = ElectricLime
                            )
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("LockOut ADB", DeviceOwnerManager.SETUP_ADB_COMMAND))
                                    scope.launch { snackbar.showSnackbar("ADB command copied") }
                                },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Copy ADB setup command")
                            }
                        }
                    }
                }
            }

            // A3 + A4 + A5: Controls when Device Owner is active
            if (isDeviceOwner) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().v2Card(20.dp).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Device Owner locks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Applies: block uninstall, block force-stop & clear data (API 30+), block Safe Mode, block Settings factory reset, block date/time change.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                val res = DeviceOwnerManager.applyStrictRestrictions(context, prefs)
                                refreshState()
                                scope.launch {
                                    snackbar.showSnackbar(
                                        if (res.isSuccess) "Strict Device Owner locks active"
                                        else "Failed: ${res.exceptionOrNull()?.message}"
                                    )
                                }
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(if (restrictionsOn) "Re-apply strict locks" else "Enable strict locks")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Block USB / Wireless Debugging", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "Off by default. Turning off opens on $dayName.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = blockDebugOn,
                                enabled = !blockDebugOn || isSettingsDay,
                                onCheckedChange = { wantBlock ->
                                    if (!wantBlock && !isSettingsDay) return@Switch
                                    val res = DeviceOwnerManager.setDebuggingBlocked(context, prefs, wantBlock)
                                    refreshState()
                                    scope.launch {
                                        snackbar.showSnackbar(
                                            if (res.isSuccess) {
                                                if (wantBlock) "Debugging blocked" else "Debugging allowed"
                                            } else "Failed: ${res.exceptionOrNull()?.message}"
                                        )
                                    }
                                }
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                if (isSettingsDay) showRemoveConfirm = true
                                else if (hasFriendCode) showFriendVerifyForRemove = true
                                else scope.launch { snackbar.showSnackbar("Removing Device Owner opens every $dayName") }
                            },
                            enabled = isSettingsDay || hasFriendCode,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricLocked),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text(
                                when {
                                    isSettingsDay -> "Remove Device Owner"
                                    hasFriendCode -> "Remove with Friend Code"
                                    else -> "Remove Device Owner (opens $dayName)"
                                }
                            )
                        }
                    }
                }
            }

            // A9: Optional Friend Code (salted SHA-256 hash only)
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(20.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Emergency Friend Code", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (hasFriendCode) {
                            "Set (stored only as a salted SHA-256 hash). Give it to a trusted friend for emergency Device Owner removal outside $dayName."
                        } else {
                            "Optional: generate a one-time code to share with a friend. Only a salted hash is saved — never the plaintext code."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            val code = FriendCodeHasher.generateCode()
                            val salt = FriendCodeHasher.generateSaltHex()
                            val digest = FriendCodeHasher.hash(code, salt)
                            prefs.friendCodeSaltHex = salt
                            prefs.friendCodeHashHex = digest
                            hasFriendCode = true
                            generatedCodeToShow = code
                        },
                        enabled = !hasFriendCode || isSettingsDay,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(if (hasFriendCode) "Regenerate Friend Code ($dayName)" else "Generate Friend Code")
                    }
                }
            }

            // A11: Honest remaining bypasses list
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(20.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Remaining bypasses", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "• Hardware recovery-mode factory reset (cannot be stopped by any app).\n" +
                            "• ADB commands if \"Block USB / Wireless Debugging\" is left OFF.\n" +
                            "• Samsung Secure Folder / Dual Messenger profiles created separately.\n" +
                            "• OS-level bugs or flashing firmware via PC.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    generatedCodeToShow?.let { code ->
        AlertDialog(
            onDismissRequest = { generatedCodeToShow = null },
            title = { Text("Save this Friend Code now") },
            text = {
                Text(
                    "Write this down or send it to a trusted friend — LockOut only saves a salted hash and will never show it again:\n\n$code"
                )
            },
            confirmButton = {
                TextButton(onClick = { generatedCodeToShow = null }) { Text("Done") }
            }
        )
    }

    if (showRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            title = { Text("Remove Device Owner?") },
            text = {
                Text("This clears uninstall block, force-stop block, safe mode, factory reset, and date/time restrictions first, then removes Device Owner safely.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showRemoveConfirm = false
                    val res = DeviceOwnerManager.removeDeviceOwnerSafely(context, prefs)
                    refreshState()
                    scope.launch {
                        snackbar.showSnackbar(
                            if (res.isSuccess) "Device Owner removed safely"
                            else "Failed: ${res.exceptionOrNull()?.message}"
                        )
                    }
                }) { Text("Remove", color = ElectricLocked) }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showFriendVerifyForRemove) {
        AlertDialog(
            onDismissRequest = {
                showFriendVerifyForRemove = false
                friendCodeInput = ""
            },
            title = { Text("Enter Friend Code") },
            text = {
                OutlinedTextField(
                    value = friendCodeInput,
                    onValueChange = { friendCodeInput = it },
                    label = { Text("XXXX-XXXX") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val ok = FriendCodeHasher.verify(
                        friendCodeInput,
                        prefs.friendCodeSaltHex,
                        prefs.friendCodeHashHex
                    )
                    if (ok) {
                        showFriendVerifyForRemove = false
                        friendCodeInput = ""
                        showRemoveConfirm = true
                    } else {
                        scope.launch { snackbar.showSnackbar("Wrong Friend Code") }
                    }
                }) { Text("Verify") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showFriendVerifyForRemove = false
                    friendCodeInput = ""
                }) { Text("Cancel") }
            }
        )
    }
}

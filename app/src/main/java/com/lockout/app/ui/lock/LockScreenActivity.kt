package com.lockout.app.ui.lock

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lockout.app.LockOutApp
import com.lockout.app.ui.theme.LockOutTheme
import kotlinx.coroutines.launch

class LockScreenActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                goHome()
            }
        })

        val app = application as LockOutApp
        val lockedPkg = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        val appLabel = intent.getStringExtra(EXTRA_APP_LABEL).orEmpty().ifBlank { lockedPkg }
        val detail = intent.getStringExtra(EXTRA_DETAIL).orEmpty()
        val unlockInfo = intent.getStringExtra(EXTRA_UNLOCK_INFO).orEmpty()
        val todayUsageMs = intent.getLongExtra(EXTRA_USAGE_MS, 0L)
        val canUsePass = intent.getBooleanExtra(EXTRA_CAN_USE_PASS, false)
        val blockedUrl = intent.getStringExtra(EXTRA_BLOCKED_URL)

        setContent {
            LockOutTheme(
                themeMode = app.prefs.themeMode,
                dynamicColor = app.prefs.useMaterialYou,
                accentColorArgb = app.prefs.accentColorArgb
            ) {
                val scope = rememberCoroutineScope()
                var passUsedMessage by remember { mutableStateOf<String?>(null) }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Locked",
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "$appLabel is locked",
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (blockedUrl != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Blocked site: $blockedUrl",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Spacer(Modifier.height(20.dp))

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = unlockInfo,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Today's usage: ${formatDuration(todayUsageMs)}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }

                        Spacer(Modifier.height(24.dp))

                        if (canUsePass && passUsedMessage == null) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val granted = app.engine.grant15MinutePass(lockedPkg)
                                        if (granted) {
                                            passUsedMessage = "15-minute pass active"
                                            finish()
                                        } else {
                                            passUsedMessage = "Pass not available right now"
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Use 15-Minute Pass (1/day)")
                            }
                            Spacer(Modifier.height(10.dp))
                        }

                        if (passUsedMessage != null) {
                            Text(
                                text = passUsedMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(10.dp))
                        }

                        Button(
                            onClick = { goHome() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Go to Home Screen")
                        }
                    }
                }
            }
        }
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(home)
        finish()
    }

    companion object {
        private const val EXTRA_PACKAGE_NAME = "pkg"
        private const val EXTRA_APP_LABEL = "label"
        private const val EXTRA_DETAIL = "detail"
        private const val EXTRA_UNLOCK_INFO = "unlock_info"
        private const val EXTRA_USAGE_MS = "usage_ms"
        private const val EXTRA_CAN_USE_PASS = "can_pass"
        private const val EXTRA_BLOCKED_URL = "blocked_url"

        fun launch(
            context: Context,
            packageName: String,
            appLabel: String,
            detail: String,
            unlockInfo: String,
            todayUsageMillis: Long,
            canUsePass: Boolean,
            blockedUrl: String? = null
        ) {
            val intent = Intent(context, LockScreenActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_PACKAGE_NAME, packageName)
                putExtra(EXTRA_APP_LABEL, appLabel)
                putExtra(EXTRA_DETAIL, detail)
                putExtra(EXTRA_UNLOCK_INFO, unlockInfo)
                putExtra(EXTRA_USAGE_MS, todayUsageMillis)
                putExtra(EXTRA_CAN_USE_PASS, canUsePass)
                if (blockedUrl != null) putExtra(EXTRA_BLOCKED_URL, blockedUrl)
            }
            context.startActivity(intent)
        }

        private fun formatDuration(millis: Long): String {
            val totalSeconds = millis / 1000L
            val h = totalSeconds / 3600L
            val m = (totalSeconds % 3600L) / 60L
            val s = totalSeconds % 60L
            return when {
                h > 0 -> "${h}h ${m}m"
                m > 0 -> "${m}m ${s}s"
                else -> "${s}s"
            }
        }
    }
}

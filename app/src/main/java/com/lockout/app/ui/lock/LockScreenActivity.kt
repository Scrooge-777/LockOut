package com.lockout.app.ui.lock

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockout.app.LockOutApp
import com.lockout.app.domain.LiveTimerMath
import com.lockout.app.service.LockOutAccessibilityService
import com.lockout.app.ui.components.AppIconImage
import com.lockout.app.ui.components.ClosingLockAnimation
import com.lockout.app.ui.components.DrainingTimerRing
import com.lockout.app.ui.components.RollingTimeText
import com.lockout.app.ui.components.formatQuietDuration
import com.lockout.app.ui.theme.ElectricBg
import com.lockout.app.ui.theme.ElectricLime
import com.lockout.app.ui.theme.ElectricLockViolet
import com.lockout.app.ui.theme.ElectricText
import com.lockout.app.ui.theme.LockOutTheme
import kotlinx.coroutines.launch

class LockScreenActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Prevent screenshots & hide content preview in Recents
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        enableEdgeToEdge()

        // Keep the lock screen locked on Back press instead of closing/exposing the locked app
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Intentionally keep locked screen visible; user can tap "Close app" to go Home
            }
        })

        val app = application as LockOutApp
        val lockedPkg = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        if (lockedPkg.isNotBlank()) {
            LockOutAccessibilityService.onLockScreenShown(lockedPkg)
        }
        val appLabel = intent.getStringExtra(EXTRA_APP_LABEL).orEmpty().ifBlank { lockedPkg }
        val unlockInfo = intent.getStringExtra(EXTRA_UNLOCK_INFO).orEmpty()
        val todayUsageMs = intent.getLongExtra(EXTRA_USAGE_MS, 0L)
        val canUsePass = intent.getBooleanExtra(EXTRA_CAN_USE_PASS, false)

        setContent {
            LockOutTheme(
                themeMode = app.prefs.themeMode,
                dynamicColor = app.prefs.useMaterialYou,
                accentColorArgb = app.prefs.accentColorArgb
            ) {
                val scope = rememberCoroutineScope()
                var passUsed by remember { mutableStateOf(false) }
                var liveCountdownText by remember { mutableStateOf(unlockInfo) }
                var ringProgress by remember { mutableStateOf(1f) }

                LaunchedEffect(unlockInfo) {
                    val zone = ZoneId.systemDefault()
                    while (true) {
                        val nowMs = System.currentTimeMillis()
                        val targetMs = LiveTimerMath.resolveUnlockTargetMillis(unlockInfo, nowMs, zone)
                        liveCountdownText = if (targetMs != null) {
                            LiveTimerMath.formatHms((targetMs - nowMs).coerceAtLeast(0L))
                        } else {
                            unlockInfo
                        }
                        ringProgress = LiveTimerMath.unlockCountdownProgress(unlockInfo, nowMs, zone) ?: 0f
                        delay(1000L)
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ElectricLockViolet
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AppIconImage(packageName = lockedPkg, contentDescription = appLabel, size = 44.dp)
                        Spacer(Modifier.height(16.dp))
                        DrainingTimerRing(
                            progress = ringProgress,
                            modifier = Modifier.size(164.dp),
                            strokeWidth = 10.dp
                        ) {
                            ClosingLockAnimation(
                                modifier = Modifier.size(128.dp),
                                lockColor = ElectricLime,
                                cutoutColor = ElectricLockViolet
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Locked",
                            style = MaterialTheme.typography.headlineMedium,
                            color = ElectricLime
                        )
                        Spacer(Modifier.height(8.dp))
                        RollingTimeText(
                            text = liveCountdownText,
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = 40.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = ElectricText
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "$appLabel · Today: ${formatQuietDuration(todayUsageMs)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.8f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(36.dp))

                        Button(
                            onClick = { goHome() },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricLime,
                                contentColor = ElectricBg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            Text("Close app", style = MaterialTheme.typography.labelLarge)
                        }

                        if (canUsePass && !passUsed) {
                            Spacer(Modifier.height(12.dp))
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        if (app.engine.grant15MinutePass(lockedPkg)) {
                                            passUsed = true
                                            finish()
                                        }
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = "Use 15-min pass",
                                    color = Color.White.copy(alpha = 0.9f),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val lockedPkg = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        if (lockedPkg.isNotBlank()) {
            LockOutAccessibilityService.onLockScreenShown(lockedPkg)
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
    }
}

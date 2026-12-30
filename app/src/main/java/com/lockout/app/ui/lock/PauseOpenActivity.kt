package com.lockout.app.ui.lock

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockout.app.LockOutApp
import com.lockout.app.domain.StatsCalculator
import com.lockout.app.ui.components.AppIconImage
import com.lockout.app.ui.components.DrainingTimerRing
import com.lockout.app.ui.components.RollingTimeText
import com.lockout.app.ui.theme.ElectricLockMid
import com.lockout.app.ui.theme.ElectricLockTop
import com.lockout.app.ui.theme.ElectricLockViolet
import com.lockout.app.ui.theme.LockOutTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PauseOpenActivity : ComponentActivity() {
    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                closeAppToHome()
            }
        })

        val app = application as LockOutApp
        val targetPkg = intent.getStringExtra(EXTRA_PKG).orEmpty()
        val appLabel = intent.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { targetPkg }
        val durationSec = if (app.prefs.growingPauseEnabled) {
            app.engine.nextGrowingPauseSeconds(targetPkg)
        } else {
            app.prefs.pauseDurationSeconds.coerceIn(3, 60)
        }
        val askWhy = app.prefs.askWhyEnabled
        val pickYourTime = app.prefs.pickYourTimeEnabled

        setContent {
            LockOutTheme(
                themeMode = app.prefs.themeMode,
                dynamicColor = app.prefs.useMaterialYou,
                accentColorArgb = app.prefs.accentColorArgb,
                themePreset = app.prefs.themePreset,
                cardBorderStyle = app.prefs.cardBorderStyle,
                cardCornerStyle = app.prefs.cardCornerStyle,
                use24HourClock = app.prefs.use24HourClock
            ) {
                val scope = rememberCoroutineScope()
                val appearance = com.lockout.app.ui.theme.LocalLockOutAppearance.current
                var secondsLeft by remember { mutableIntStateOf(durationSec) }
                var selectedReason by remember { mutableStateOf<String?>(null) }
                var chosenMinutes by remember { mutableIntStateOf(5) }
                val tasks = androidx.compose.runtime.produceState(initialValue = emptyList<com.lockout.app.data.db.ReplacementTaskEntity>()) {
                    value = app.database.replacementTaskDao().getAll()
                }.value

                LaunchedEffect(Unit) {
                    while (secondsLeft > 0) {
                        delay(1000L)
                        secondsLeft--
                    }
                }

                val canOpen = secondsLeft == 0 && (!askWhy || selectedReason != null)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(appearance.lockTop, appearance.lockMid, appearance.lockBottom)
                            )
                        )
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
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White)
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AppIconImage(packageName = targetPkg, contentDescription = appLabel, size = 50.dp, cornerRadius = 12.dp)
                        }
                        val lockPrimary = Color(com.lockout.app.ui.theme.themeSpecFor(app.prefs.themePreset).darkPrimaryArgb)
                        val lockPrimaryText = com.lockout.app.ui.theme.contrastOn(lockPrimary)
                        val darkChipColors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.White.copy(alpha = 0.08f),
                            labelColor = Color.White.copy(alpha = 0.88f),
                            selectedContainerColor = lockPrimary,
                            selectedLabelColor = lockPrimaryText
                        )

                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Take a breath",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Opening $appLabel",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.72f)
                        )

                        Spacer(Modifier.height(28.dp))

                        DrainingTimerRing(
                            progress = secondsLeft.toFloat() / durationSec.toFloat(),
                            modifier = Modifier.size(160.dp),
                            strokeWidth = 12.dp
                        ) {
                            RollingTimeText(
                                text = "${secondsLeft}s",
                                style = MaterialTheme.typography.displayLarge.copy(fontSize = 40.sp),
                                color = Color.White
                            )
                        }

                        if (askWhy) {
                            Spacer(Modifier.height(24.dp))
                            Text(
                                text = "Why are you opening this?",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.76f)
                            )
                            Spacer(Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("Bored", "Reply", "Work", "Other").forEach { reason ->
                                    FilterChip(
                                        selected = selectedReason == reason,
                                        onClick = { selectedReason = reason },
                                        colors = darkChipColors,
                                        label = { Text(reason) }
                                    )
                                }
                            }
                        }

                        if (pickYourTime) {
                            Spacer(Modifier.height(18.dp))
                            Text(
                                text = "How long do you want?",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.76f)
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                com.lockout.app.domain.BlockingFeaturesMath.PICK_TIME_OPTIONS_MIN.forEach { m ->
                                    FilterChip(
                                        selected = chosenMinutes == m,
                                        onClick = { chosenMinutes = m },
                                        colors = darkChipColors,
                                        label = { Text("${m}m") }
                                    )
                                }
                            }
                        }

                        if (tasks.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = "Do this instead: ${tasks.first().title}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.80f)
                            )
                        }

                        Spacer(Modifier.height(28.dp))

                        // F5: Always keep "Close app" as the main primary choice
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = { closeAppToHome() },
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = lockPrimary,
                                    contentColor = lockPrimaryText
                                ),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .heightIn(min = 52.dp)
                            ) {
                                Text("Close app", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val r = selectedReason
                                        if (askWhy && r != null) {
                                            val day = app.clockGuard.currentEpochDay()
                                            StatsCalculator.recordOpenReason(app.database, day, r)
                                        }
                                        if (pickYourTime) {
                                            app.engine.allowPickYourTime(targetPkg, chosenMinutes)
                                        } else {
                                            app.engine.allowAfterPause(targetPkg)
                                        }
                                        finish()
                                    }
                                },
                                enabled = canOpen,
                                shape = RoundedCornerShape(24.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (canOpen) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.22f)
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = Color.White,
                                    disabledContentColor = Color.White.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier
                                    .weight(0.8f)
                                    .heightIn(min = 52.dp)
                            ) {
                                Text(if (pickYourTime) "Open ${chosenMinutes}m" else "Open")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun closeAppToHome() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(home)
        finish()
    }

    companion object {
        private const val EXTRA_PKG = "pkg"
        private const val EXTRA_LABEL = "label"

        fun launch(context: Context, packageName: String, appLabel: String) {
            val intent = Intent(context, PauseOpenActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_PKG, packageName)
                putExtra(EXTRA_LABEL, appLabel)
            }
            context.startActivity(intent)
        }
    }
}

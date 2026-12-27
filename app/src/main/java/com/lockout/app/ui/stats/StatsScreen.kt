package com.lockout.app.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lockout.app.domain.StatsOverview
import com.lockout.app.domain.TodayUsageSummary
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    todaySummary: TodayUsageSummary?,
    overview: StatsOverview?
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Stats & Reports") }) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Daily Summary", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Screen time: ${formatMin(todaySummary?.totalForegroundMillis ?: 0L)}")
                            Text("Unlocks: ${todaySummary?.phoneUnlocks ?: 0}")
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Time saved today: ${formatMin(overview?.todayTimeSavedMillis ?: 0L)}")
                        Text("Streak: ${overview?.currentStreakDays ?: 0} days within limits")
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("7-Day Weekly Report", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text("Total screen time: ${formatMin(overview?.weeklyTotalForegroundMillis ?: 0L)}")
                        Text("Total phone unlocks: ${overview?.weeklyUnlocks ?: 0}")
                        Text("Estimated time saved: ${formatMin(overview?.weeklyTimeSavedMillis ?: 0L)}")
                    }
                }
            }

            item {
                Text("Per-App Opens & Time Today", style = MaterialTheme.typography.titleMedium)
            }

            items(todaySummary?.apps.orEmpty().take(15), key = { it.packageName }) { app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${app.appLabel} (${app.openCount} opens)",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatMin(app.foregroundMillis),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            item {
                Spacer(Modifier.height(8.dp))
                Text("30-Day History", style = MaterialTheme.typography.titleMedium)
            }

            items(overview?.dailyHistory.orEmpty(), key = { it.epochDay }) { day ->
                val dateStr = LocalDate.ofEpochDay(day.epochDay).toString()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(dateStr, style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "${day.phoneUnlocks} unlocks · ${if (day.withinLimits) "Within limits" else "Exceeded"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

private fun formatMin(ms: Long): String {
    val totalMin = ms / 60_000L
    val h = totalMin / 60L
    val m = totalMin % 60L
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

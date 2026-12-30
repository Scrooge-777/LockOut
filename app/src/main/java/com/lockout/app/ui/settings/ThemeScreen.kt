package com.lockout.app.ui.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockout.app.data.prefs.CardBorderStyle
import com.lockout.app.data.prefs.CardCornerStyle
import com.lockout.app.data.prefs.ThemeMode
import com.lockout.app.data.prefs.ThemePreset
import com.lockout.app.ui.components.LockOutSwitch
import com.lockout.app.ui.components.V2SegmentedPill
import com.lockout.app.ui.components.v2Card
import com.lockout.app.ui.theme.LocalLockOutAppearance
import com.lockout.app.ui.theme.themeSpecFor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeScreen(
    themeMode: ThemeMode,
    useMaterialYou: Boolean,
    accentColorArgb: Long,
    themePreset: ThemePreset,
    cardBorderStyle: CardBorderStyle,
    cardCornerStyle: CardCornerStyle,
    onUpdateTheme: (ThemeMode, Boolean, Long, ThemePreset, CardBorderStyle, CardCornerStyle) -> Unit,
    onBack: () -> Unit
) {
    val appearance = LocalLockOutAppearance.current
    val accent = MaterialTheme.colorScheme.primary

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Theme", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) },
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
                top = innerPadding.calculateTopPadding() + 6.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live interactive preview card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .v2Card(22.dp)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Preview",
                                style = MaterialTheme.typography.labelMedium,
                                color = accent
                            )
                            Text(
                                text = if (useMaterialYou) "Material You" else themePreset.label,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(accent)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Active",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }

                    // Mini ring swatch strip + gradient bar
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        appearance.ringPalette.take(4).forEach { col ->
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(col)
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Brush.horizontalGradient(listOf(accent, MaterialTheme.colorScheme.secondary)))
                            )
                        }
                    }
                }
            }

            // Brightness mode
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(22.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent)
                    V2SegmentedPill(
                        options = ThemeMode.entries.map { it.name.lowercase().replaceFirstChar { c -> c.uppercase() } },
                        selectedIndex = ThemeMode.entries.indexOf(themeMode),
                        onSelect = { idx ->
                            onUpdateTheme(
                                ThemeMode.entries[idx],
                                useMaterialYou,
                                accentColorArgb,
                                themePreset,
                                cardBorderStyle,
                                cardCornerStyle
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Full Theme Presets (2-column grid)
            item {
                val previewDark = when (themeMode) {
                    ThemeMode.DARK -> true
                    ThemeMode.LIGHT -> false
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                }
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(22.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Theme styles", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent)
                    ThemePreset.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { preset ->
                                val spec = themeSpecFor(preset)
                                val selected = !useMaterialYou && themePreset == preset
                                val tileShape = RoundedCornerShape(16.dp)
                                val tileBg = if (previewDark) spec.darkCard else spec.lightCard
                                val tileBorder = if (previewDark) spec.darkBorder else spec.lightBorder
                                val tilePrimary = Color(if (previewDark) spec.darkPrimaryArgb else spec.lightPrimaryArgb)
                                val tileSecondary = if (previewDark) spec.darkSecondary else spec.lightSecondary
                                val tileText = if (previewDark) spec.darkText else spec.lightText
                                val tileMuted = if (previewDark) spec.darkMuted else spec.lightMuted
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(tileShape)
                                        .background(tileBg)
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) tilePrimary else tileBorder,
                                            shape = tileShape
                                        )
                                        .clickable {
                                            onUpdateTheme(
                                                themeMode,
                                                false,
                                                spec.darkPrimaryArgb,
                                                preset,
                                                cardBorderStyle,
                                                cardCornerStyle
                                            )
                                        }
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(16.dp).clip(CircleShape).background(tilePrimary))
                                        Box(Modifier.size(14.dp).clip(CircleShape).background(tileSecondary))
                                        Box(Modifier.size(14.dp).clip(CircleShape).background(spec.darkTertiary))
                                    }
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = tileText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = spec.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tileMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // Card Style & Corner Radius
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(22.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Cards & shape", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent)

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Borders", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CardBorderStyle.entries.forEach { st ->
                                FilterChip(
                                    selected = cardBorderStyle == st,
                                    onClick = {
                                        onUpdateTheme(themeMode, useMaterialYou, accentColorArgb, themePreset, st, cardCornerStyle)
                                    },
                                    label = { Text(st.label, maxLines = 1) }
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Corners", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CardCornerStyle.entries.forEach { cs ->
                                FilterChip(
                                    selected = cardCornerStyle == cs,
                                    onClick = {
                                        onUpdateTheme(themeMode, useMaterialYou, accentColorArgb, themePreset, cardBorderStyle, cs)
                                    },
                                    label = { Text(cs.label, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            }

            // Custom accent & Material You
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().v2Card(22.dp).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Accent", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    onUpdateTheme(
                                        themeMode,
                                        !useMaterialYou,
                                        accentColorArgb,
                                        themePreset,
                                        cardBorderStyle,
                                        cardCornerStyle
                                    )
                                },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Material You", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = "Use phone wallpaper colours",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LockOutSwitch(
                                checked = useMaterialYou,
                                onCheckedChange = {
                                    onUpdateTheme(
                                        themeMode,
                                        it,
                                        accentColorArgb,
                                        themePreset,
                                        cardBorderStyle,
                                        cardCornerStyle
                                    )
                                }
                            )
                        }
                    }

                    if (!useMaterialYou) {
                        val swatches = listOf(
                            0xFFC6FF3DL,
                            0xFF9D8CFFL,
                            0xFFFF7849L,
                            0xFF3DD6F5L,
                            0xFFFF5CA8L,
                            0xFFFFB84DL,
                            0xFFF4F5FFL
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            swatches.forEach { argb ->
                                val active = argb == accentColorArgb
                                Box(
                                    modifier = Modifier
                                        .size(if (active) 38.dp else 30.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(
                                            width = if (active) 2.dp else 1.dp,
                                            color = if (active) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            onUpdateTheme(
                                                themeMode,
                                                false,
                                                argb,
                                                themePreset,
                                                cardBorderStyle,
                                                cardCornerStyle
                                            )
                                        }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

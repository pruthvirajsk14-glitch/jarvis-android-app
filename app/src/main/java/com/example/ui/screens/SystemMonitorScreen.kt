package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.JarvisViewModel
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisElectricBlue
import com.example.ui.theme.JarvisEmerald
import com.example.ui.theme.JarvisOutlineBlue
import com.example.ui.theme.JarvisSurfaceElevated
import com.example.ui.theme.JarvisSurfaceNavy
import java.util.Locale

@Composable
fun SystemMonitorScreen(
    viewModel: JarvisViewModel,
    modifier: Modifier = Modifier
) {
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activeProvider by viewModel.voiceEngine.activeProviderLabel.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                Text(
                    text = "SYSTEM & AUTOMATION",
                    style = MaterialTheme.typography.headlineSmall,
                    color = JarvisCyan
                )
                Text(
                    text = "${telemetry.deviceModel} • ${telemetry.androidVersion}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // CPU & RAM Telemetry Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = JarvisSurfaceNavy),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .border(1.dp, JarvisOutlineBlue, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "LIVE DEVICE TELEMETRY",
                        style = MaterialTheme.typography.titleSmall,
                        color = JarvisCyan
                    )

                    TelemetryGaugeRow(
                        icon = Icons.Default.Speed,
                        label = "CPU Load (${telemetry.cpuCores} Cores)",
                        valueText = "${telemetry.cpuLoadPercent}%",
                        progress = telemetry.cpuLoadPercent / 100f,
                        accent = JarvisCyan
                    )

                    TelemetryGaugeRow(
                        icon = Icons.Default.Memory,
                        label = "System RAM",
                        valueText = "${telemetry.ramUsedMb} / ${telemetry.ramTotalMb} MB (${telemetry.ramPercent}%)",
                        progress = telemetry.ramPercent / 100f,
                        accent = JarvisElectricBlue
                    )

                    val storageUsedGb = (telemetry.storageTotalGb - telemetry.storageFreeGb).coerceAtLeast(0.0)
                    val storageFrac = (storageUsedGb / telemetry.storageTotalGb).toFloat().coerceIn(0f, 1f)
                    TelemetryGaugeRow(
                        icon = Icons.Default.Storage,
                        label = "Internal Storage",
                        valueText = String.format(Locale.US, "%.1f GB Free / %.1f GB", telemetry.storageFreeGb, telemetry.storageTotalGb),
                        progress = storageFrac,
                        accent = JarvisEmerald
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatusMiniTile(
                            icon = Icons.Default.BatteryChargingFull,
                            title = "Battery",
                            value = "${telemetry.batteryPercent}% ${if (telemetry.isCharging) "⚡" else ""}",
                            accent = if (telemetry.batteryPercent > 20) JarvisEmerald else JarvisAmber,
                            modifier = Modifier.weight(1f)
                        )
                        StatusMiniTile(
                            icon = Icons.Default.Wifi,
                            title = "Network",
                            value = telemetry.networkStatus,
                            accent = JarvisCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Voice & AI Status Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = JarvisSurfaceNavy),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .border(1.dp, JarvisOutlineBlue, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ACTIVE NEURAL & VOICE PIPELINE", style = MaterialTheme.typography.titleSmall, color = JarvisCyan)
                    Text("AI Engine: Firebase AI Logic (${settings.aiModelName})", style = MaterialTheme.typography.bodyMedium)
                    Text("Voice Provider: $activeProvider", style = MaterialTheme.typography.bodyMedium)
                    Text("Configured Voice ID: ${settings.voiceId}", style = MaterialTheme.typography.labelMedium, color = JarvisCyan)
                    Text("App Heap Used: ${telemetry.appHeapUsedMb} MB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Media Playback Controls
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = JarvisSurfaceNavy),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .border(1.dp, JarvisOutlineBlue, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("MEDIA & DEVICE CONTROLS", style = MaterialTheme.typography.titleSmall, color = JarvisCyan)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { viewModel.proposeShortcutAction("MEDIA_CONTROL", "previous") },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous track", tint = JarvisCyan)
                        }
                        IconButton(
                            onClick = { viewModel.proposeShortcutAction("MEDIA_CONTROL", "play_pause") },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Play or pause media", tint = JarvisEmerald)
                        }
                        IconButton(
                            onClick = { viewModel.proposeShortcutAction("MEDIA_CONTROL", "pause") },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = "Pause media", tint = JarvisAmber)
                        }
                        IconButton(
                            onClick = { viewModel.proposeShortcutAction("MEDIA_CONTROL", "next") },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next track", tint = JarvisCyan)
                        }
                        FilledTonalButton(
                            onClick = { viewModel.proposeShortcutAction("OPEN_SETTINGS") },
                            modifier = Modifier.testTag("open_android_settings_button")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Settings")
                        }
                    }
                }
            }
        }

        // Installed Applications Launcher
        item {
            Row(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Apps, contentDescription = null, tint = JarvisCyan)
                Text(
                    text = "INSTALLED APPS (${installedApps.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = JarvisCyan
                )
            }
        }

        items(installedApps.chunked(2)) { pair ->
            Row(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { app ->
                    Surface(
                        color = JarvisSurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                viewModel.proposeShortcutAction("OPEN_APP", app.appName)
                            }
                            .border(1.dp, JarvisOutlineBlue, RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = app.appName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = app.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TelemetryGaugeRow(
    icon: ImageVector,
    label: String,
    valueText: String,
    progress: Float,
    accent: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text(label, style = MaterialTheme.typography.bodyMedium)
            }
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = accent)
        }
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = accent,
            trackColor = JarvisSurfaceElevated,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun StatusMiniTile(
    icon: ImageVector,
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = JarvisSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, JarvisOutlineBlue, RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Column {
                Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.labelMedium, color = accent, maxLines = 1)
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AppSettingsState
import com.example.model.CreatorProfile
import com.example.model.ExportResolution
import com.example.ui.theme.CarbonSurfaceHigh
import com.example.ui.theme.CyberMagenta
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HudBadge
import com.example.ui.theme.JarvisSubScreenTopBar
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonOutlineButton
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    settings: AppSettingsState,
    profile: CreatorProfile,
    isOnline: Boolean,
    cacheSizeMb: Float,
    onToggleAutoSave: (Boolean) -> Unit,
    onToggleLowMemory: (Boolean) -> Unit,
    onToggleBeatSnap: (Boolean) -> Unit,
    onSelectDefaultResolution: (ExportResolution) -> Unit,
    onSelectDefaultFps: (Int) -> Unit,
    onClearCache: () -> Unit,
    onOpenAuth: () -> Unit,
    onOpenPremium: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        JarvisSubScreenTopBar(
            title = "Studio Settings",
            subtitle = "Performance, Export Defaults & Offline Storage",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ObsidianCard(
                    borderColor = ElectricBlue.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(profile.displayName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(profile.handle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        HudBadge(
                            label = if (profile.isProPreviewEnabled) "PRO PREVIEW" else "LOCAL STUDIO",
                            color = if (profile.isProPreviewEnabled) CyberMagenta else NeonEmerald
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NeonOutlineButton(
                            text = "Account",
                            icon = Icons.Filled.Person,
                            onClick = onOpenAuth,
                            modifier = Modifier.weight(1f)
                        )
                        NeonOutlineButton(
                            text = "Membership",
                            icon = Icons.Filled.Diamond,
                            accentColor = CyberMagenta,
                            onClick = onOpenPremium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item {
                ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Editing & Reliability", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(modifier = Modifier.height(8.dp))

                    SettingsSwitchRow(
                        title = "Auto-Save Drafts",
                        subtitle = "Automatically persist timeline changes to local Room database",
                        checked = settings.autoSaveEnabled,
                        onCheckedChange = onToggleAutoSave
                    )
                    SettingsSwitchRow(
                        title = "Low-Memory Safe Mode",
                        subtitle = "Caps 4K exports to 1080p and reduces codec buffer pressure",
                        checked = settings.lowMemorySafeMode,
                        onCheckedChange = onToggleLowMemory
                    )
                    SettingsSwitchRow(
                        title = "Beat Marker Snap",
                        subtitle = "Align timeline cuts with placed BPM beat markers",
                        checked = settings.beatSnapEnabled,
                        onCheckedChange = onToggleBeatSnap
                    )
                }
            }

            item {
                ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Default Export Configuration", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExportResolution.entries.forEach { res ->
                            val active = settings.defaultResolution == res
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) ElectricBlue.copy(alpha = 0.2f) else CarbonSurfaceHigh)
                                    .border(1.dp, if (active) ElectricBlue else HairlineBorder, RoundedCornerShape(10.dp))
                                    .clickable { onSelectDefaultResolution(res) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(res.id.uppercase(), style = MaterialTheme.typography.labelLarge, color = if (active) ElectricBlue else TextPrimary)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(24, 30, 60).forEach { fps ->
                            val active = settings.defaultFps == fps
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) NeonPurple.copy(alpha = 0.22f) else CarbonSurfaceHigh)
                                    .border(1.dp, if (active) NeonPurple else HairlineBorder, RoundedCornerShape(10.dp))
                                    .clickable { onSelectDefaultFps(fps) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("$fps FPS", style = MaterialTheme.typography.labelMedium, color = if (active) ElectricBlue else TextPrimary)
                            }
                        }
                    }
                }
            }

            item {
                ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Temporary Audio & Render Cache", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = "${"%.2f".format(cacheSizeMb)} MB currently used in cache",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    NeonOutlineButton(
                        text = "Clear Cache",
                        icon = Icons.Filled.CleaningServices,
                        accentColor = NeonAmber,
                        onClick = onClearCache,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "settings_clear_cache_button"
                    )
                }
            }

            item {
                ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Engine Diagnostics", style = MaterialTheme.typography.titleSmall, color = ElectricBlue)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "• Network Status: ${if (isOnline) "Online" else "Offline Studio Mode"}\n• Video Engine: AndroidX Media3 1.6.1 (ExoPlayer + Transformer)\n• Persistence: Room SQLite + DataStore Preferences\n• Cloud Backend: Firebase declined (local-first mode active)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBlack,
                checkedTrackColor = ElectricBlue
            )
        )
    }
}

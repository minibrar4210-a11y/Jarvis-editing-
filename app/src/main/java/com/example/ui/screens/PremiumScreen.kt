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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.CreatorProfile
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CarbonSurfaceHigh
import com.example.ui.theme.CyberMagenta
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HudBadge
import com.example.ui.theme.JarvisMagentaGradient
import com.example.ui.theme.JarvisSubScreenTopBar
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonGlowButton
import com.example.ui.theme.NeonOutlineButton
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PremiumScreen(
    profile: CreatorProfile,
    onToggleProPreview: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    var annualSelected by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        JarvisSubScreenTopBar(
            title = "Jarvis Pro Membership",
            subtitle = "Unlock Studio Power Features",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    NeonPurple.copy(alpha = 0.35f),
                                    CyberMagenta.copy(alpha = 0.22f),
                                    CarbonSurface
                                )
                            )
                        )
                        .border(1.5.dp, Brush.horizontalGradient(listOf(ElectricBlue, CyberMagenta)), RoundedCornerShape(22.dp))
                        .padding(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Diamond, null, tint = CyberMagenta, modifier = Modifier.size(32.dp))
                            HudBadge(
                                label = if (profile.isProPreviewEnabled) "PRO PREVIEW ACTIVE" else "FREE LOCAL STUDIO",
                                color = if (profile.isProPreviewEnabled) NeonEmerald else ElectricBlue
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("JARVIS PRO STUDIO", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "4K 60fps HEVC Cinema Export, Full Cyberpunk LUT Pack, Priority Cloud Sync & Gemini AI Studio Suite.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Billing Cycle Toggle
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CarbonSurface)
                        .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
                        .padding(4.dp)
                ) {
                    listOf(false to "Monthly • $7.99/mo", true to "Annual • $4.99/mo").forEach { (isAnnual, label) ->
                        val active = annualSelected == isAnnual
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) NeonPurple.copy(alpha = 0.28f) else CarbonSurface)
                                .clickable { annualSelected = isAnnual }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) ElectricBlue else TextSecondary
                            )
                        }
                    }
                }
            }

            // Feature Comparison
            item {
                ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Included in Jarvis Pro", style = MaterialTheme.typography.titleMedium, color = ElectricBlue)
                    Spacer(modifier = Modifier.height(10.dp))
                    val perks = listOf(
                        "4K UHD & 60fps HEVC Hardware Export",
                        "Zero-Watermark Multi-Clip Cinema Rendering",
                        "All 6 Custom Studio Fonts & Futuristic HUD Stickers",
                        "Unlimited Local Room Drafts & History Checkpoints",
                        "Cloud Backup & Live Gemini AI (when Firebase is connected)"
                    )
                    perks.forEach { perk ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 5.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, null, tint = NeonEmerald, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(perk, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        }
                    }
                }
            }

            item {
                ObsidianCard(
                    backgroundColor = CarbonSurfaceHigh,
                    borderColor = NeonPurple.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Local Preview Activation",
                        style = MaterialTheme.typography.titleSmall,
                        color = ElectricBlue
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Play Billing is not connected in this local build. Toggle Pro Preview mode locally to test the Pro badge and studio workspace.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    if (profile.isProPreviewEnabled) {
                        NeonOutlineButton(
                            text = "Switch Back to Free Studio",
                            accentColor = ElectricBlue,
                            onClick = { onToggleProPreview(false) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "premium_toggle_button"
                        )
                    } else {
                        NeonGlowButton(
                            text = "Activate Local Pro Preview",
                            icon = Icons.Filled.Diamond,
                            gradient = JarvisMagentaGradient,
                            onClick = { onToggleProPreview(true) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "premium_toggle_button"
                        )
                    }
                }
            }
        }
    }
}

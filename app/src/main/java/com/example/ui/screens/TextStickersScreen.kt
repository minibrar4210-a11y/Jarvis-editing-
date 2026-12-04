package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.StickerOverlayItem
import com.example.model.StudioCatalog
import com.example.model.TextOverlayItem
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CarbonSurfaceHigh
import com.example.ui.theme.CyberMagenta
import com.example.ui.theme.EditorFontChoice
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HudBadge
import com.example.ui.theme.JarvisSubScreenTopBar
import com.example.ui.theme.NeonGlowButton
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun TextStickersScreen(
    onAddTextToProject: (TextOverlayItem) -> Unit,
    onAddStickerToProject: (StickerOverlayItem) -> Unit,
    onBack: () -> Unit
) {
    var customText by remember { mutableStateOf("JARVIS CYBER CUT") }
    var selectedFont by remember { mutableStateOf(EditorFontChoice.ORBITRON) }
    var selectedColorHex by remember { mutableStateOf(0xFF00E5FFL) }
    var isSubtitleStyle by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        JarvisSubScreenTopBar(
            title = "Text & Stickers Studio",
            subtitle = "6 Bundled Fonts & Futuristic HUD Stickers",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Live Typography Preview Box
            item {
                ObsidianCard(
                    borderColor = Color(selectedColorHex).copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianBlack)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xBB0B0D16))
                                .border(1.dp, Color(selectedColorHex).copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = customText.ifBlank { "PREVIEW" },
                                fontFamily = selectedFont.fontFamily,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(selectedColorHex)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = customText,
                        onValueChange = { customText = it },
                        label = { Text("Overlay Text") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricBlue,
                            unfocusedBorderColor = HairlineBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = CarbonSurfaceHigh,
                            unfocusedContainerColor = CarbonSurfaceHigh
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Bundled Google Fonts Selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EditorFontChoice.entries.forEach { font ->
                            val active = font == selectedFont
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) ElectricBlue.copy(alpha = 0.2f) else CarbonSurfaceHigh)
                                    .border(1.dp, if (active) ElectricBlue else HairlineBorder, RoundedCornerShape(10.dp))
                                    .clickable { selectedFont = font }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = font.displayName,
                                    fontFamily = font.fontFamily,
                                    fontSize = 13.sp,
                                    color = if (active) ElectricBlue else TextPrimary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf(0xFF00E5FFL, 0xFF9B5DE5L, 0xFFFF2E93L, 0xFF00F5A0L, 0xFFFFB703L, 0xFFFFFFFFL).forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (selectedColorHex == hex) 2.5.dp else 1.dp,
                                            color = if (selectedColorHex == hex) Color.White else HairlineBorder,
                                            shape = CircleShape
                                        )
                                        .clickable { selectedColorHex = hex }
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSubtitleStyle) CyberMagenta.copy(alpha = 0.2f) else CarbonSurfaceHigh)
                                .border(1.dp, if (isSubtitleStyle) CyberMagenta else HairlineBorder, RoundedCornerShape(10.dp))
                                .clickable { isSubtitleStyle = !isSubtitleStyle }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isSubtitleStyle) "Subtitle" else "Headline",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSubtitleStyle) CyberMagenta else TextPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    NeonGlowButton(
                        text = "Add Text to Active Timeline",
                        icon = Icons.Filled.TextFields,
                        onClick = {
                            if (customText.isNotBlank()) {
                                onAddTextToProject(
                                    TextOverlayItem(
                                        text = customText.trim(),
                                        fontId = selectedFont.id,
                                        colorHex = selectedColorHex,
                                        startMs = 0L,
                                        endMs = 4500L,
                                        normalizedY = if (isSubtitleStyle) 0.84f else 0.26f,
                                        isSubtitle = isSubtitleStyle,
                                        hasGlow = true
                                    )
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "text_studio_add_button"
                    )
                }
            }

            // Kinetic Presets
            item {
                Text(
                    text = "Quick Text Style Presets",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioCatalog.textStylePresets.forEach { preset ->
                        val font = EditorFontChoice.fromId(preset.fontId).fontFamily
                        ObsidianCard(
                            onClick = {
                                onAddTextToProject(
                                    TextOverlayItem(
                                        text = preset.sampleText,
                                        fontId = preset.fontId,
                                        colorHex = preset.colorHex,
                                        backgroundHex = preset.backgroundHex,
                                        startMs = 0L,
                                        endMs = 4000L,
                                        isSubtitle = preset.isSubtitle,
                                        hasGlow = preset.hasGlow
                                    )
                                )
                            },
                            borderColor = Color(preset.colorHex).copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = preset.sampleText,
                                        fontFamily = font,
                                        fontSize = 18.sp,
                                        color = Color(preset.colorHex)
                                    )
                                    Text(
                                        text = "${preset.name} • ${EditorFontChoice.fromId(preset.fontId).displayName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                HudBadge(label = "+ ADD", color = ElectricBlue)
                            }
                        }
                    }
                }
            }

            // HUD Stickers Grid
            item {
                Text(
                    text = "Futuristic HUD Stickers",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioCatalog.stickers.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { sticker ->
                                val accent = Color(sticker.accentHex)
                                ObsidianCard(
                                    onClick = {
                                        onAddStickerToProject(
                                            StickerOverlayItem(
                                                symbol = sticker.symbol,
                                                label = sticker.label,
                                                accentHex = sticker.accentHex,
                                                startMs = 0L,
                                                endMs = 4500L
                                            )
                                        )
                                    },
                                    borderColor = accent.copy(alpha = 0.55f),
                                    backgroundColor = CarbonSurface,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = sticker.symbol,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = accent
                                            )
                                            Text(
                                                text = sticker.label,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                        }
                                        HudBadge(label = "+", color = accent, icon = Icons.Filled.Add)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

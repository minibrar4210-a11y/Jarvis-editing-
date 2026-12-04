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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.model.AiLanguage
import com.example.model.AiToolType
import com.example.model.TextOverlayItem
import com.example.model.VideoProject
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CarbonSurfaceHigh
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HudBadge
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonGlowButton
import com.example.ui.theme.NeonOutlineButton
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.OfflineStatusBanner
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AiUiState

@Composable
fun AiStudioScreen(
    aiState: AiUiState,
    activeProject: VideoProject?,
    isOnline: Boolean,
    onRunAiTool: (AiToolType, String, AiLanguage) -> Unit,
    onApplySubtitles: (List<TextOverlayItem>) -> Unit,
    onSpeakTts: (String, Float, Float, AiLanguage) -> Unit,
    onStopTts: () -> Unit,
    onSynthesizeTtsToTimeline: (String, Float, Float, AiLanguage) -> Unit
) {
    var selectedTool by remember { mutableStateOf(AiToolType.VIDEO_SCRIPTS) }
    var selectedLanguage by remember { mutableStateOf(AiLanguage.ENGLISH) }
    var promptText by remember(selectedTool) { mutableStateOf(selectedTool.defaultPrompt) }
    var ttsRate by remember { mutableFloatStateOf(1.0f) }
    var ttsPitch by remember { mutableFloatStateOf(1.0f) }
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        OfflineStatusBanner(isOnline = isOnline)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AI STUDIO",
                            style = MaterialTheme.typography.headlineLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "Live Gemini AI (Firebase AI Logic) • English & Hindi + Offline TTS",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    HudBadge(
                        label = if (isOnline) "GEMINI LIVE" else "OFFLINE",
                        color = if (isOnline) NeonEmerald else NeonAmber
                    )
                }
            }

            // Language Selector Row (English / Hindi / Hinglish)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Translate,
                        contentDescription = "Output Language",
                        tint = ElectricBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    AiLanguage.entries.forEach { lang ->
                        val active = lang == selectedLanguage
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) ElectricBlue.copy(alpha = 0.2f) else CarbonSurface)
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) ElectricBlue else HairlineBorder,
                                    shape = RoundedCornerShape(50)
                                )
                                .clickable { selectedLanguage = lang }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                                .testTag("ai_lang_${lang.id}")
                        ) {
                            Text(
                                text = lang.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) ElectricBlue else TextSecondary
                            )
                        }
                    }
                }
            }

            // Horizontal Tool Selector Chips (Reel Scripts, Captions, Titles, Hashtags, Editing Suggestions, Voiceover, etc.)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiToolType.entries.forEach { tool ->
                        val active = tool == selectedTool
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (active) NeonPurple.copy(alpha = 0.25f) else CarbonSurface
                                )
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) ElectricBlue else HairlineBorder,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { selectedTool = tool }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("ai_tool_${tool.id}")
                        ) {
                            Text(
                                text = tool.shortTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) ElectricBlue else TextPrimary
                            )
                        }
                    }
                }
            }

            // Active Tool Input Card
            item {
                ObsidianCard(
                    borderColor = ElectricBlue.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedTool.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = ElectricBlue
                        )
                        if (activeProject != null) {
                            HudBadge(label = activeProject.name.take(14), color = NeonPurple)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = selectedTool.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        label = { Text("Prompt / Topic / Script (${selectedLanguage.label})") },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricBlue,
                            unfocusedBorderColor = HairlineBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = CarbonSurfaceHigh,
                            unfocusedContainerColor = CarbonSurfaceHigh
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_studio_prompt_input")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    if (selectedTool == AiToolType.TEXT_TO_SPEECH) {
                        Text(
                            text = "Voice Speed: ${"%.2fx".format(ttsRate)} • Pitch: ${"%.2f".format(ttsPitch)} • ${selectedLanguage.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlue
                        )
                        Slider(
                            value = ttsRate,
                            onValueChange = { ttsRate = it },
                            valueRange = 0.6f..1.8f,
                            colors = SliderDefaults.colors(thumbColor = ElectricBlue, activeTrackColor = ElectricBlue)
                        )
                        Slider(
                            value = ttsPitch,
                            onValueChange = { ttsPitch = it },
                            valueRange = 0.6f..1.6f,
                            colors = SliderDefaults.colors(thumbColor = NeonPurple, activeTrackColor = NeonPurple)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NeonOutlineButton(
                                text = "Speak",
                                icon = Icons.Filled.PlayArrow,
                                onClick = { onSpeakTts(promptText, ttsRate, ttsPitch, selectedLanguage) },
                                modifier = Modifier.weight(1f),
                                testTag = "ai_tts_speak_button"
                            )
                            NeonOutlineButton(
                                text = "Stop",
                                icon = Icons.Filled.Stop,
                                accentColor = CrimsonError,
                                onClick = onStopTts,
                                modifier = Modifier.weight(0.7f)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        NeonGlowButton(
                            text = "Synthesize WAV & Add to Timeline",
                            icon = Icons.Filled.GraphicEq,
                            onClick = { onSynthesizeTtsToTimeline(promptText, ttsRate, ttsPitch, selectedLanguage) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "ai_tts_synthesize_button"
                        )
                    } else {
                        NeonGlowButton(
                            text = if (isOnline) {
                                "Generate ${selectedTool.shortTitle} (${selectedLanguage.id.uppercase()})"
                            } else {
                                "Requires Internet Connection"
                            },
                            icon = Icons.Filled.AutoAwesome,
                            enabled = isOnline && aiState !is AiUiState.Loading,
                            onClick = { onRunAiTool(selectedTool, promptText, selectedLanguage) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "ai_studio_generate_button"
                        )
                    }
                }
            }

            // Output Card
            item {
                when (aiState) {
                    AiUiState.Idle -> {
                        ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Choose English, Hindi, or Hinglish above and tap Generate to run live Gemini AI via Firebase AI Logic — or switch to TTS Studio for offline voiceover synthesis.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    AiUiState.Loading -> {
                        ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = ElectricBlue,
                                    strokeWidth = 2.5.dp
                                )
                                Text(
                                    text = "Generating with Gemini AI (${selectedLanguage.label})...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ElectricBlue
                                )
                            }
                        }
                    }

                    is AiUiState.Error -> {
                        ObsidianCard(borderColor = CrimsonError, modifier = Modifier.fillMaxWidth()) {
                            Text(aiState.message, style = MaterialTheme.typography.bodyMedium, color = CrimsonError)
                        }
                    }

                    is AiUiState.Success -> {
                        val resp = aiState.response
                        ObsidianCard(
                            borderColor = NeonPurple.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = resp.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ElectricBlue,
                                    modifier = Modifier.weight(1f)
                                )
                                if (resp.isLiveCloudResponse) {
                                    HudBadge(label = "GEMINI", color = NeonEmerald)
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = resp.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                NeonOutlineButton(
                                    text = "Copy Output",
                                    icon = Icons.Filled.ContentCopy,
                                    onClick = { clipboard.setText(AnnotatedString(resp.body)) },
                                    modifier = Modifier.weight(1f)
                                )
                                if (resp.generatedSubtitles.isNotEmpty()) {
                                    NeonGlowButton(
                                        text = "Apply Captions",
                                        icon = Icons.Filled.Subtitles,
                                        onClick = { onApplySubtitles(resp.generatedSubtitles) },
                                        modifier = Modifier.weight(1f),
                                        testTag = "ai_apply_captions_button"
                                    )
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

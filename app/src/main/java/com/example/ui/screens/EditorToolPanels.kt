package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AspectRatioPreset
import com.example.model.ColorAdjustments
import com.example.model.CropMode
import com.example.model.FilterPreset
import com.example.model.MediaClip
import com.example.model.MediaType
import com.example.model.StickerOverlayItem
import com.example.model.StudioCatalog
import com.example.model.TextAnimationStyle
import com.example.model.TextOverlayItem
import com.example.model.TransitionType
import com.example.model.VideoProject
import com.example.model.formatTimecode
import com.example.model.interpolateClipKeyframes
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CarbonSurfaceHigh
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyberMagenta
import com.example.ui.theme.EditorFontChoice
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonGlowButton
import com.example.ui.theme.NeonOutlineButton
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

enum class EditorToolTab(val label: String, val icon: ImageVector) {
    EDIT("Trim/Split", Icons.Filled.ContentCut),
    TRANSFORM("Crop/Rot", Icons.Filled.Crop),
    SPEED("Speed/Rev", Icons.Filled.Speed),
    KEYFRAMES("Keyframes", Icons.Filled.Animation),
    FILTER("Filters", Icons.Filled.Palette),
    TRANSITION("Trans", Icons.Filled.SwapHoriz),
    TEXT("Text", Icons.Filled.TextFields),
    STICKERS("Stickers", Icons.Filled.EmojiEmotions),
    AUDIO("Audio", Icons.Filled.MusicNote),
    BEATS("Beats", Icons.Filled.GraphicEq),
    CANVAS("Ratio", Icons.Filled.AspectRatio)
}

@Composable
fun EditorToolInspectorPanel(
    activeTab: EditorToolTab,
    project: VideoProject,
    selectedClip: MediaClip?,
    playheadMs: Long,
    activeClipLocalTimeMs: Long = 0L,
    reverseProgress: Int? = null,
    onImportClips: () -> Unit,
    onTrimClip: (Long, Long) -> Unit,
    onSetPhotoDuration: (Long) -> Unit = {},
    onSplitClip: () -> Unit,
    onMergeClip: () -> Unit,
    onMoveClip: (Int) -> Unit,
    onDeleteClip: () -> Unit,
    onRotateClip: () -> Unit,
    onFlipClip: () -> Unit,
    onSetCrop: (CropMode) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onToggleReverseClip: () -> Unit = {},
    onToggleClipMute: () -> Unit,
    onSetClipVolume: (Float) -> Unit,
    onSetClipAudioFades: (Long, Long) -> Unit = { _, _ -> },
    onUpsertKeyframe: (Float, Float, Float, Float, Float) -> Unit = { _, _, _, _, _ -> },
    onRemoveKeyframeAtPlayhead: () -> Unit = {},
    onApplyKeyframePreset: (String) -> Unit = {},
    onSetFilter: (FilterPreset) -> Unit,
    onUpdateColor: (ColorAdjustments) -> Unit,
    onSetTransition: (TransitionType) -> Unit,
    onAddText: (TextOverlayItem) -> Unit,
    onUpdateTextAnimation: (String, TextAnimationStyle) -> Unit = { _, _ -> },
    onRemoveText: (String) -> Unit,
    onAddSticker: (StickerOverlayItem) -> Unit,
    onRemoveSticker: (String) -> Unit,
    onImportLocalAudio: () -> Unit,
    onOpenMusicLibrary: () -> Unit,
    onUpdateAudioVolume: (String, Float) -> Unit,
    onUpdateAudioFades: (String, Long, Long) -> Unit = { _, _, _ -> },
    onToggleAudioMute: (String) -> Unit,
    onRemoveAudio: (String) -> Unit,
    onToggleBeatAtPlayhead: () -> Unit,
    onAutoGenerateBeats: (Int) -> Unit,
    onSetAspectRatio: (AspectRatioPreset) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CarbonSurface)
            .border(0.5.dp, HairlineBorder)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (activeTab) {
            EditorToolTab.EDIT -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactActionChip(
                        label = "Import",
                        icon = Icons.Filled.AddPhotoAlternate,
                        accent = ElectricBlue,
                        onClick = onImportClips,
                        modifier = Modifier.weight(1f).testTag("editor_import_clip_button")
                    )
                    CompactActionChip(
                        label = "Split",
                        icon = Icons.Filled.ContentCut,
                        accent = NeonPurple,
                        enabled = selectedClip != null,
                        onClick = onSplitClip,
                        modifier = Modifier.weight(1f).testTag("editor_split_button")
                    )
                    CompactActionChip(
                        label = "Merge",
                        icon = Icons.AutoMirrored.Filled.MergeType,
                        accent = NeonEmerald,
                        enabled = project.clips.size >= 2,
                        onClick = onMergeClip,
                        modifier = Modifier.weight(1f).testTag("editor_merge_button")
                    )
                }

                if (selectedClip != null) {
                    val maxDur = selectedClip.originalDurationMs.coerceAtLeast(1000L).toFloat()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Trim: ${formatTimecode(selectedClip.trimStartMs)} – ${formatTimecode(selectedClip.trimEndMs)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricBlue
                            )
                            val meta = buildString {
                                if (selectedClip.resolutionLabel.isNotBlank()) {
                                    append(selectedClip.resolutionLabel)
                                    append(" • ")
                                }
                                append("Clip ${formatTimecode(selectedClip.effectiveDurationMs)} / Src ${formatTimecode(selectedClip.originalDurationMs)}")
                            }
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { onMoveClip(-1) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Move left", tint = TextPrimary, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { onMoveClip(1) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, "Move right", tint = TextPrimary, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = onDeleteClip,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Filled.Delete, "Delete clip", tint = CrimsonError, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    if (selectedClip.mediaType == MediaType.PHOTO) {
                        CompactSliderRow(
                            label = "Photo s",
                            value = (selectedClip.effectiveDurationMs / 1000f).coerceIn(1f, 15f),
                            range = 1f..15f
                        ) { secs ->
                            onSetPhotoDuration((secs * 1000f).toLong())
                        }
                    } else {
                        RangeSlider(
                            value = selectedClip.trimStartMs.toFloat().coerceIn(0f, maxDur)..selectedClip.trimEndMs.toFloat().coerceIn(0f, maxDur),
                            onValueChange = { range ->
                                onTrimClip(range.start.toLong(), range.endInclusive.toLong())
                            },
                            valueRange = 0f..maxDur,
                            colors = SliderDefaults.colors(
                                thumbColor = ElectricBlue,
                                activeTrackColor = NeonPurple,
                                inactiveTrackColor = CarbonSurfaceHigh
                            ),
                            modifier = Modifier.height(28.dp)
                        )
                    }
                    if (project.clips.size > 1) {
                        Text(
                            text = "Tip: Long-press & drag any clip on V1 timeline to reorder",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                } else {
                    Text(
                        text = "Import videos or photos to activate trim, split & merge tools.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            EditorToolTab.TRANSFORM -> {
                if (selectedClip == null) {
                    Text("Select a clip to rotate, flip, or crop.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactActionChip(
                            label = "Rotate (${selectedClip.rotationDegrees}°)",
                            icon = Icons.Filled.RotateRight,
                            accent = ElectricBlue,
                            onClick = onRotateClip,
                            modifier = Modifier.weight(1f)
                        )
                        CompactActionChip(
                            label = if (selectedClip.flipHorizontal) "Flipped H" else "Flip H",
                            icon = Icons.Filled.Flip,
                            accent = NeonPurple,
                            onClick = onFlipClip,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CropMode.entries.forEach { mode ->
                            val active = selectedClip.cropMode == mode
                            SelectablePill(
                                label = mode.label,
                                selected = active,
                                accent = ElectricBlue,
                                onClick = { onSetCrop(mode) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            EditorToolTab.SPEED -> {
                if (selectedClip == null) {
                    Text("Select a clip to adjust speed, reverse video, volume, and fades.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 4.0f).forEach { spd ->
                            val active = kotlin.math.abs(selectedClip.speed - spd) < 0.05f
                            SelectablePill(
                                label = "${spd}x",
                                selected = active,
                                accent = ElectricBlue,
                                onClick = { onSetSpeed(spd) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Reverse Video Processing Control
                    if (reverseProgress != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Reversing video frames via MediaCodec... $reverseProgress%",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlue
                            )
                            LinearProgressIndicator(
                                progress = { (reverseProgress / 100f).coerceIn(0f, 1f) },
                                color = ElectricBlue,
                                trackColor = CarbonSurfaceHigh,
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                            )
                        }
                    } else {
                        CompactActionChip(
                            label = when {
                                selectedClip.mediaType != MediaType.VIDEO -> "Reverse (Video Clips Only)"
                                selectedClip.isReversed -> "Reversed ✓ (Tap to Restore Forward)"
                                else -> "Reverse Video Clip"
                            },
                            icon = Icons.Filled.FastRewind,
                            accent = if (selectedClip.isReversed) NeonEmerald else NeonPurple,
                            enabled = selectedClip.mediaType == MediaType.VIDEO,
                            onClick = onToggleReverseClip,
                            modifier = Modifier.fillMaxWidth().testTag("editor_reverse_clip_button")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val isMuted = selectedClip.volume <= 0.01f
                        SelectablePill(
                            label = if (isMuted) "Clip Muted" else "Clip Audio ON",
                            selected = isMuted,
                            accent = if (isMuted) CrimsonError else NeonEmerald,
                            onClick = onToggleClipMute
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(start = 10.dp)
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                                contentDescription = "Clip volume",
                                tint = if (isMuted) TextMuted else ElectricBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Slider(
                                value = selectedClip.volume,
                                onValueChange = onSetClipVolume,
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(thumbColor = ElectricBlue, activeTrackColor = ElectricBlue),
                                modifier = Modifier.weight(1f).height(26.dp)
                            )
                            Text(
                                text = "${(selectedClip.volume * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlue,
                                modifier = Modifier.width(34.dp)
                            )
                        }
                    }

                    // Clip Audio Fade In / Fade Out
                    if (selectedClip.mediaType == MediaType.VIDEO && selectedClip.volume > 0.01f) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Fade In:", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            listOf(0L, 500L, 1000L, 2000L).forEach { ms ->
                                SelectablePill(
                                    label = if (ms == 0L) "Off" else "${ms / 1000f}s",
                                    selected = selectedClip.audioFadeInMs == ms,
                                    accent = NeonEmerald,
                                    onClick = { onSetClipAudioFades(ms, selectedClip.audioFadeOutMs) }
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Out:", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            listOf(0L, 500L, 1000L, 2000L).forEach { ms ->
                                SelectablePill(
                                    label = if (ms == 0L) "Off" else "${ms / 1000f}s",
                                    selected = selectedClip.audioFadeOutMs == ms,
                                    accent = NeonAmber,
                                    onClick = { onSetClipAudioFades(selectedClip.audioFadeInMs, ms) }
                                )
                            }
                        }
                    }
                }
            }

            EditorToolTab.KEYFRAMES -> {
                if (selectedClip == null) {
                    Text("Select a clip to animate scale, pan, rotation & opacity keyframes.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                } else {
                    val currentEval = remember(selectedClip.keyframes, activeClipLocalTimeMs) {
                        interpolateClipKeyframes(selectedClip.keyframes, activeClipLocalTimeMs)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactActionChip(
                            label = "Set Keyframe (${selectedClip.keyframes.size}) @ ${formatTimecode(activeClipLocalTimeMs)}",
                            icon = Icons.Filled.Animation,
                            accent = NeonAmber,
                            onClick = {
                                onUpsertKeyframe(
                                    currentEval.scale,
                                    currentEval.translationX,
                                    currentEval.translationY,
                                    currentEval.rotationDegrees,
                                    currentEval.opacity
                                )
                            },
                            modifier = Modifier.weight(1f).testTag("editor_add_keyframe_button")
                        )
                        if (selectedClip.keyframes.isNotEmpty()) {
                            IconButton(
                                onClick = onRemoveKeyframeAtPlayhead,
                                modifier = Modifier.size(38.dp).testTag("editor_delete_keyframe_button")
                            ) {
                                Icon(Icons.Filled.Delete, "Delete nearest keyframe", tint = CrimsonError, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "zoom_in" to "Zoom In",
                            "zoom_out" to "Zoom Out",
                            "pan_right" to "Pan Right",
                            "spin_pop" to "Spin Pop",
                            "clear" to "Clear"
                        ).forEach { (presetId, label) ->
                            SelectablePill(
                                label = label,
                                selected = false,
                                accent = if (presetId == "clear") CrimsonError else ElectricBlue,
                                onClick = { onApplyKeyframePreset(presetId) }
                            )
                        }
                    }
                    CompactSliderRow("Scale", currentEval.scale, 0.5f..2.2f) { s ->
                        onUpsertKeyframe(s, currentEval.translationX, currentEval.translationY, currentEval.rotationDegrees, currentEval.opacity)
                    }
                    CompactSliderRow("Pan X", currentEval.translationX, -0.4f..0.4f) { tx ->
                        onUpsertKeyframe(currentEval.scale, tx, currentEval.translationY, currentEval.rotationDegrees, currentEval.opacity)
                    }
                    CompactSliderRow("Pan Y", currentEval.translationY, -0.4f..0.4f) { ty ->
                        onUpsertKeyframe(currentEval.scale, currentEval.translationX, ty, currentEval.rotationDegrees, currentEval.opacity)
                    }
                    CompactSliderRow("Rotate", currentEval.rotationDegrees, -180f..180f) { rot ->
                        onUpsertKeyframe(currentEval.scale, currentEval.translationX, currentEval.translationY, rot, currentEval.opacity)
                    }
                }
            }

            EditorToolTab.FILTER -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPreset.entries.forEach { preset ->
                        SelectablePill(
                            label = preset.displayName,
                            selected = project.filterPreset == preset,
                            accent = NeonPurple,
                            onClick = { onSetFilter(preset) }
                        )
                    }
                }
                val adj = project.colorAdjustments
                CompactSliderRow("Bright", adj.brightness, -0.4f..0.4f) {
                    onUpdateColor(adj.copy(brightness = it))
                }
                CompactSliderRow("Contrast", adj.contrast, 0.6f..1.6f) {
                    onUpdateColor(adj.copy(contrast = it))
                }
                CompactSliderRow("Saturate", adj.saturation, 0f..2f) {
                    onUpdateColor(adj.copy(saturation = it))
                }
                if (adj != ColorAdjustments() || project.filterPreset != FilterPreset.ORIGINAL) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        SelectablePill(
                            label = "Reset Grade",
                            selected = false,
                            accent = ElectricBlue,
                            onClick = {
                                onSetFilter(FilterPreset.ORIGINAL)
                                onUpdateColor(ColorAdjustments())
                            }
                        )
                    }
                }
            }

            EditorToolTab.TRANSITION -> {
                if (selectedClip == null) {
                    Text("Select a clip to configure its outgoing transition.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                } else {
                    Text(
                        text = "Transition after '${selectedClip.displayName}'",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TransitionType.entries.forEach { tr ->
                            SelectablePill(
                                label = tr.displayName,
                                selected = selectedClip.transitionAfter == tr,
                                accent = ElectricBlue,
                                onClick = { onSetTransition(tr) }
                            )
                        }
                    }
                }
            }

            EditorToolTab.TEXT -> {
                var textDraft by remember { mutableStateOf("") }
                var selectedFont by remember { mutableStateOf(EditorFontChoice.ORBITRON) }
                var selectedColorHex by remember { mutableStateOf(0xFF00E5FFL) }
                var selectedAnimation by remember { mutableStateOf(TextAnimationStyle.FADE_IN_OUT) }
                var isSubtitle by remember { mutableStateOf(false) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = textDraft,
                        onValueChange = { textDraft = it },
                        placeholder = { Text("Enter animated title or subtitle...", style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricBlue,
                            unfocusedBorderColor = HairlineBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    NeonGlowButton(
                        text = "Add",
                        icon = Icons.Filled.Add,
                        onClick = {
                            if (textDraft.isNotBlank()) {
                                onAddText(
                                    TextOverlayItem(
                                        text = textDraft.trim(),
                                        fontId = selectedFont.id,
                                        colorHex = selectedColorHex,
                                        startMs = playheadMs,
                                        endMs = playheadMs + 3500L,
                                        normalizedY = if (isSubtitle) 0.84f else 0.28f,
                                        isSubtitle = isSubtitle,
                                        hasGlow = true,
                                        animation = selectedAnimation
                                    )
                                )
                                textDraft = ""
                            }
                        }
                    )
                }

                // Animated Title Style Selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Anim:", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    TextAnimationStyle.entries.forEach { style ->
                        SelectablePill(
                            label = style.displayName,
                            selected = selectedAnimation == style,
                            accent = NeonAmber,
                            onClick = { selectedAnimation = style }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SelectablePill(
                        label = if (isSubtitle) "Subtitle" else "Title",
                        selected = isSubtitle,
                        accent = CyberMagenta,
                        onClick = { isSubtitle = !isSubtitle }
                    )
                    EditorFontChoice.entries.forEach { font ->
                        SelectablePill(
                            label = font.displayName,
                            selected = selectedFont == font,
                            accent = ElectricBlue,
                            onClick = { selectedFont = font }
                        )
                    }
                    listOf(0xFF00E5FFL, 0xFF9B5DE5L, 0xFFFF2E93L, 0xFF00F5A0L, 0xFFFFFFFFL).forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (selectedColorHex == hex) 2.dp else 1.dp,
                                    color = if (selectedColorHex == hex) Color.White else HairlineBorder,
                                    shape = CircleShape
                                )
                                .clickable { selectedColorHex = hex }
                        )
                    }
                }

                if (project.textOverlays.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        project.textOverlays.forEach { overlay ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(CarbonSurfaceHigh)
                                    .clickable {
                                        val styles = TextAnimationStyle.entries
                                        val nextIdx = (styles.indexOf(overlay.animation) + 1) % styles.size
                                        onUpdateTextAnimation(overlay.id, styles[nextIdx])
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${overlay.text.take(12)} [${overlay.animation.displayName}]",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Delete text",
                                    tint = CrimsonError,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { onRemoveText(overlay.id) }
                                )
                            }
                        }
                    }
                }
            }

            EditorToolTab.STICKERS -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioCatalog.stickers.forEach { preset ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(preset.accentHex).copy(alpha = 0.16f))
                                .border(1.dp, Color(preset.accentHex).copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                .clickable {
                                    onAddSticker(
                                        StickerOverlayItem(
                                            symbol = preset.symbol,
                                            label = preset.label,
                                            accentHex = preset.accentHex,
                                            startMs = playheadMs,
                                            endMs = playheadMs + 4000L
                                        )
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = preset.symbol,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(preset.accentHex)
                            )
                        }
                    }
                }
                if (project.stickers.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        project.stickers.forEach { st ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(CarbonSurfaceHigh)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(st.symbol, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Remove sticker",
                                    tint = CrimsonError,
                                    modifier = Modifier.size(14.dp).clickable { onRemoveSticker(st.id) }
                                )
                            }
                        }
                    }
                }
            }

            EditorToolTab.AUDIO -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NeonOutlineButton(
                        text = "Local Audio File",
                        icon = Icons.Filled.MusicNote,
                        onClick = onImportLocalAudio,
                        modifier = Modifier.weight(1f)
                    )
                    NeonOutlineButton(
                        text = "Music Lab",
                        icon = Icons.Filled.LibraryMusic,
                        accentColor = NeonEmerald,
                        onClick = onOpenMusicLibrary,
                        modifier = Modifier.weight(1f)
                    )
                }
                project.audioTracks.forEach { track ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CarbonSurfaceHigh)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { onToggleAudioMute(track.id) }, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = if (track.muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                                    contentDescription = "Toggle mute",
                                    tint = if (track.muted) TextMuted else NeonEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary,
                                modifier = Modifier.width(96.dp),
                                maxLines = 1
                            )
                            Slider(
                                value = track.volume,
                                onValueChange = { onUpdateAudioVolume(track.id, it) },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(thumbColor = NeonEmerald, activeTrackColor = NeonEmerald),
                                modifier = Modifier.weight(1f).height(24.dp)
                            )
                            IconButton(onClick = { onRemoveAudio(track.id) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Filled.Delete, "Remove audio", tint = CrimsonError, modifier = Modifier.size(16.dp))
                            }
                        }
                        // Per-Track Audio Fade In / Fade Out Controls
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Fade In:", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            listOf(0L, 1000L, 2000L, 3000L).forEach { ms ->
                                SelectablePill(
                                    label = if (ms == 0L) "Off" else "${ms / 1000}s",
                                    selected = track.fadeInMs == ms,
                                    accent = NeonEmerald,
                                    onClick = { onUpdateAudioFades(track.id, ms, track.fadeOutMs) }
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Out:", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            listOf(0L, 1000L, 2000L, 3000L).forEach { ms ->
                                SelectablePill(
                                    label = if (ms == 0L) "Off" else "${ms / 1000}s",
                                    selected = track.fadeOutMs == ms,
                                    accent = NeonAmber,
                                    onClick = { onUpdateAudioFades(track.id, track.fadeInMs, ms) }
                                )
                            }
                        }
                    }
                }
            }

            EditorToolTab.BEATS -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactActionChip(
                        label = "Mark Beat @ ${formatTimecode(playheadMs)}",
                        icon = Icons.Filled.GraphicEq,
                        accent = NeonAmber,
                        onClick = onToggleBeatAtPlayhead,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(96, 120, 128, 140).forEach { bpm ->
                        SelectablePill(
                            label = "$bpm BPM",
                            selected = false,
                            accent = ElectricBlue,
                            onClick = { onAutoGenerateBeats(bpm) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            EditorToolTab.CANVAS -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AspectRatioPreset.entries.forEach { preset ->
                        SelectablePill(
                            label = "${preset.label} ${preset.platformHint.substringBefore(" /")}",
                            selected = project.aspectRatio == preset,
                            accent = ElectricBlue,
                            onClick = { onSetAspectRatio(preset) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            modifier = Modifier.width(60.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ElectricBlue,
                activeTrackColor = NeonPurple,
                inactiveTrackColor = CarbonSurfaceHigh
            ),
            modifier = Modifier.weight(1f).height(24.dp)
        )
        Text(
            text = "%.2f".format(value),
            style = MaterialTheme.typography.labelSmall,
            color = ElectricBlue,
            modifier = Modifier.width(38.dp)
        )
    }
}

@Composable
private fun CompactActionChip(
    label: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Row(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (enabled) accent.copy(alpha = 0.16f) else CarbonSurfaceHigh)
            .border(1.dp, if (enabled) accent.copy(alpha = 0.6f) else HairlineBorder, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) accent else TextMuted,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) TextPrimary else TextMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun SelectablePill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else CarbonSurfaceHigh)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else HairlineBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) accent else TextPrimary,
            maxLines = 1
        )
    }
}

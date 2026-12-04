package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.model.MediaType
import com.example.model.TextAnimationStyle
import com.example.model.TransitionType
import com.example.model.VideoProject
import com.example.model.formatTimecode
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CarbonSurfaceHigh
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyberMagenta
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File
import kotlin.math.ceil

@Composable
fun MultiTrackTimeline(
    project: VideoProject,
    selectedClipId: String?,
    playheadMs: Long,
    onSeek: (Long) -> Unit,
    onSelectClip: (String) -> Unit,
    onReorderClip: (Int, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val totalMs = project.totalDurationMs.coerceAtLeast(1000L)
    val scrollState = rememberScrollState()
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var draggingClipIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val pxPerSecDp = 56f * zoomScale
    val trackLabelWidthDp = 46.dp
    val timelineContentWidthDp = (((totalMs / 1000f) * pxPerSecDp).coerceAtLeast(240f)).dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianDeep)
            .border(0.5.dp, HairlineBorder)
            .padding(vertical = 6.dp)
    ) {
        // Playhead Scrubber + Timecode HUD + Timeline Zoom Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = formatTimecode(playheadMs),
                style = MaterialTheme.typography.labelMedium,
                color = ElectricBlue
            )
            Slider(
                value = playheadMs.toFloat().coerceIn(0f, totalMs.toFloat()),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..totalMs.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = ElectricBlue,
                    activeTrackColor = ElectricBlue,
                    inactiveTrackColor = CarbonSurfaceHigh
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
                    .testTag("timeline_playhead_slider")
            )
            Text(
                text = formatTimecode(totalMs),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )

            // Zoom Controls (0.5x to 4.0x)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(CarbonSurface)
                    .border(0.5.dp, HairlineBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { zoomScale = (zoomScale - 0.5f).coerceAtLeast(0.5f) },
                    enabled = zoomScale > 0.5f,
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("timeline_zoom_out_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ZoomOut,
                        contentDescription = "Zoom out timeline",
                        tint = if (zoomScale > 0.5f) ElectricBlue else TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = "${"%.1fx".format(zoomScale)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary,
                    modifier = Modifier
                        .clickable { zoomScale = 1.0f }
                        .padding(horizontal = 3.dp)
                )
                IconButton(
                    onClick = { zoomScale = (zoomScale + 0.5f).coerceAtMost(4.0f) },
                    enabled = zoomScale < 4.0f,
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("timeline_zoom_in_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ZoomIn,
                        contentDescription = "Zoom in timeline",
                        tint = if (zoomScale < 4.0f) ElectricBlue else TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Beat Markers Strip
        if (project.beatMarkersMs.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp)
                    .height(12.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                    drawLine(
                        color = HairlineBorder,
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = 1.dp.toPx()
                    )
                    project.beatMarkersMs.forEach { beatMs ->
                        val fraction = (beatMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                        val x = size.width * fraction
                        drawCircle(
                            color = NeonAmber,
                            radius = 2.5.dp.toPx(),
                            center = Offset(x, size.height / 2f)
                        )
                    }
                    val playX = size.width * (playheadMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                    drawLine(
                        color = ElectricBlue,
                        start = Offset(playX, 0f),
                        end = Offset(playX, size.height),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(3.dp))

        // Scrollable Multi-Track Lanes with Timecode Ruler & Playhead Line
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(horizontal = 12.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Timecode Ruler Row
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(trackLabelWidthDp))
                    val totalSeconds = ceil(totalMs / 1000.0).toInt().coerceAtLeast(5)
                    val stepSec = when {
                        zoomScale >= 2.0f -> 1
                        zoomScale >= 1.0f -> 2
                        else -> 4
                    }
                    Box(
                        modifier = Modifier
                            .width(timelineContentWidthDp)
                            .height(16.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val secPx = pxPerSecDp.dp.toPx()
                            for (sec in 0..totalSeconds) {
                                val x = sec * secPx
                                if (x <= size.width + 2f) {
                                    val isMajor = sec % stepSec == 0
                                    drawLine(
                                        color = if (isMajor) TextSecondary else HairlineBorder,
                                        start = Offset(x, if (isMajor) 2.dp.toPx() else 8.dp.toPx()),
                                        end = Offset(x, size.height),
                                        strokeWidth = if (isMajor) 1.2.dp.toPx() else 0.8.dp.toPx()
                                    )
                                }
                            }
                        }
                        for (sec in 0..totalSeconds step stepSec) {
                            Text(
                                text = "${sec}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                modifier = Modifier.offset(x = (sec * pxPerSecDp + 3f).dp)
                            )
                        }
                    }
                }

                // Track 1: Video / Photo Clips with Real Thumbnails
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TrackLabelChip(icon = Icons.Filled.Videocam, color = ElectricBlue, label = "V1")
                    if (project.clips.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .width(240.dp)
                                .height(50.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(CarbonSurface)
                                .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Tap Import below to add clips",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    } else {
                        val clipWidthsPx = project.clips.map { clip ->
                            with(density) {
                                (((clip.effectiveDurationMs / 1000f) * pxPerSecDp).coerceIn(76f, 480f).dp + 26.dp).toPx()
                            }
                        }

                        project.clips.forEachIndexed { idx, clip ->
                            val selected = clip.id == selectedClipId
                            val isDragging = draggingClipIndex == idx
                            val widthDp = ((clip.effectiveDurationMs / 1000f) * pxPerSecDp)
                                .coerceIn(76f, 480f).dp
                            val thumbModel: Any = remember(clip.thumbnailPath, clip.uriString) {
                                val file = clip.thumbnailPath?.let { File(it) }
                                if (file != null && file.exists()) file else Uri.parse(clip.uriString)
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .zIndex(if (isDragging) 10f else 0f)
                                    .graphicsLayer {
                                        if (isDragging) {
                                            translationX = dragOffsetPx
                                            scaleX = 1.04f
                                            scaleY = 1.04f
                                        }
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(widthDp)
                                        .height(54.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(CarbonSurfaceHigh)
                                        .border(
                                            width = if (isDragging || selected) 2.dp else 1.dp,
                                            color = when {
                                                isDragging -> CyberMagenta
                                                selected -> ElectricBlue
                                                else -> HairlineBorder
                                            },
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable { onSelectClip(clip.id) }
                                        .pointerInput(project.clips, idx, zoomScale) {
                                            if (project.clips.size > 1) {
                                                detectDragGesturesAfterLongPress(
                                                    onDragStart = {
                                                        draggingClipIndex = idx
                                                        dragOffsetPx = 0f
                                                        onSelectClip(clip.id)
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        dragOffsetPx += dragAmount.x
                                                    },
                                                    onDragCancel = {
                                                        draggingClipIndex = null
                                                        dragOffsetPx = 0f
                                                    },
                                                    onDragEnd = {
                                                        val from = draggingClipIndex ?: idx
                                                        val currentCenter = clipWidthsPx.take(from).sum() +
                                                            (clipWidthsPx.getOrElse(from) { 100f } / 2f) +
                                                            dragOffsetPx
                                                        var acc = 0f
                                                        var targetIdx = project.clips.lastIndex
                                                        for (i in clipWidthsPx.indices) {
                                                            val w = clipWidthsPx[i]
                                                            if (currentCenter < acc + w) {
                                                                targetIdx = i
                                                                break
                                                            }
                                                            acc += w
                                                        }
                                                        targetIdx = targetIdx.coerceIn(0, project.clips.lastIndex)
                                                        draggingClipIndex = null
                                                        dragOffsetPx = 0f
                                                        if (targetIdx != from) {
                                                            onReorderClip(from, targetIdx)
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                        .testTag("timeline_clip_$idx")
                                ) {
                                    // Real video/photo thumbnail backdrop
                                    AsyncImage(
                                        model = thumbModel,
                                        contentDescription = "Clip thumbnail ${clip.displayName}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    // High-contrast legibility scrim
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                if (selected) {
                                                    Brush.horizontalGradient(
                                                        listOf(
                                                            ObsidianBlack.copy(alpha = 0.72f),
                                                            NeonPurple.copy(alpha = 0.42f)
                                                        )
                                                    )
                                                } else {
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            ObsidianBlack.copy(alpha = 0.65f),
                                                            ObsidianBlack.copy(alpha = 0.78f)
                                                        )
                                                    )
                                                }
                                            )
                                    )
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 7.dp, vertical = 4.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = if (clip.mediaType == MediaType.PHOTO) Icons.Filled.Image else Icons.Filled.Videocam,
                                                contentDescription = null,
                                                tint = if (selected) ElectricBlue else TextSecondary,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = clip.displayName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (clip.isReversed) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "REV",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ObsidianBlack,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(ElectricBlue)
                                                        .padding(horizontal = 3.dp)
                                                )
                                            }
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = formatTimecode(clip.effectiveDurationMs),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ElectricBlue
                                            )
                                            if (clip.resolutionLabel.isNotBlank() && widthDp >= 120.dp) {
                                                Text(
                                                    text = clip.resolutionLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary,
                                                    maxLines = 1
                                                )
                                            }
                                            if (clip.speed != 1.0f) {
                                                Text(
                                                    text = "${"%.1fx".format(clip.speed)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = NeonAmber
                                                )
                                            }
                                            if (clip.audioFadeInMs > 0L || clip.audioFadeOutMs > 0L) {
                                                Text(
                                                    text = "FADE",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = NeonEmerald
                                                )
                                            }
                                            if (clip.mediaType == MediaType.VIDEO && clip.volume <= 0.01f) {
                                                Icon(
                                                    imageVector = Icons.Filled.VolumeOff,
                                                    contentDescription = "Clip muted",
                                                    tint = CrimsonError,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                            }
                                        }
                                    }

                                    // Golden Keyframe Diamond Markers plotted proportionally along clip bottom
                                    if (clip.keyframes.isNotEmpty()) {
                                        Canvas(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(10.dp)
                                                .align(Alignment.BottomCenter)
                                        ) {
                                            val clipDur = clip.effectiveDurationMs.coerceAtLeast(300L).toFloat()
                                            val r = 3.5.dp.toPx()
                                            clip.keyframes.forEach { kf ->
                                                val frac = (kf.timeOffsetMs.toFloat() / clipDur).coerceIn(0.04f, 0.96f)
                                                val cx = size.width * frac
                                                val cy = size.height / 2f
                                                val diamond = Path().apply {
                                                    moveTo(cx, cy - r)
                                                    lineTo(cx + r, cy)
                                                    lineTo(cx, cy + r)
                                                    lineTo(cx - r, cy)
                                                    close()
                                                }
                                                drawPath(diamond, color = NeonAmber)
                                            }
                                        }
                                    }
                                }

                                if (idx < project.clips.lastIndex) {
                                    val hasTransition = clip.transitionAfter != TransitionType.NONE
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 3.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(if (hasTransition) NeonPurple else CarbonSurface)
                                            .border(
                                                1.dp,
                                                if (hasTransition) ElectricBlue else HairlineBorder,
                                                CircleShape
                                            )
                                            .clickable { onSelectClip(clip.id) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (hasTransition) "FX" else "+",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (hasTransition) Color.White else TextMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Track 2: Text & Animated Subtitles + Stickers
                if (project.textOverlays.isNotEmpty() || project.stickers.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TrackLabelChip(icon = Icons.Filled.TextFields, color = CyberMagenta, label = "TX")
                        project.textOverlays.forEach { textItem ->
                            val animTag = if (textItem.animation != TextAnimationStyle.NONE) "✦ " else ""
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(CyberMagenta.copy(alpha = 0.18f))
                                    .border(1.dp, CyberMagenta.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "$animTag${textItem.text} (${formatTimecode(textItem.startMs)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        project.stickers.forEach { sticker ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NeonPurple.copy(alpha = 0.2f))
                                    .border(1.dp, NeonPurple.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = ElectricBlue,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = sticker.symbol,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }

                // Track 3: Audio / Music Track with Fade In/Out Visual Ramps
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TrackLabelChip(icon = Icons.Filled.MusicNote, color = NeonEmerald, label = "A1")
                    if (project.audioTracks.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .width(200.dp)
                                .height(26.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(CarbonSurface.copy(alpha = 0.7f))
                                .border(0.5.dp, HairlineBorder, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "No background music track",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    } else {
                        project.audioTracks.forEach { track ->
                            Box(
                                modifier = Modifier
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (track.muted) CarbonSurface else NeonEmerald.copy(alpha = 0.16f)
                                    )
                                    .border(
                                        1.dp,
                                        if (track.muted) HairlineBorder else NeonEmerald.copy(alpha = 0.55f),
                                        RoundedCornerShape(8.dp)
                                    )
                            ) {
                                if (!track.muted && (track.fadeInMs > 0L || track.fadeOutMs > 0L)) {
                                    Canvas(modifier = Modifier.matchParentSize()) {
                                        if (track.fadeInMs > 0L) {
                                            val rampW = (size.width * 0.22f).coerceAtLeast(16f)
                                            val path = Path().apply {
                                                moveTo(0f, size.height)
                                                lineTo(rampW, 0f)
                                                lineTo(0f, 0f)
                                                close()
                                            }
                                            drawPath(path, color = ObsidianBlack.copy(alpha = 0.55f))
                                            drawLine(
                                                color = NeonAmber,
                                                start = Offset(0f, size.height),
                                                end = Offset(rampW, 0f),
                                                strokeWidth = 1.5.dp.toPx()
                                            )
                                        }
                                        if (track.fadeOutMs > 0L) {
                                            val rampW = (size.width * 0.22f).coerceAtLeast(16f)
                                            val path = Path().apply {
                                                moveTo(size.width - rampW, 0f)
                                                lineTo(size.width, 0f)
                                                lineTo(size.width, size.height)
                                                close()
                                            }
                                            drawPath(path, color = ObsidianBlack.copy(alpha = 0.55f))
                                            drawLine(
                                                color = NeonAmber,
                                                start = Offset(size.width - rampW, 0f),
                                                end = Offset(size.width, size.height),
                                                strokeWidth = 1.5.dp.toPx()
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.GraphicEq,
                                        contentDescription = null,
                                        tint = if (track.muted) TextMuted else NeonEmerald,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    val fadeSuffix = buildString {
                                        if (track.fadeInMs > 0L) append(" ↗${track.fadeInMs / 1000}s")
                                        if (track.fadeOutMs > 0L) append(" ↘${track.fadeOutMs / 1000}s")
                                    }
                                    Text(
                                        text = "${track.title} (${(track.volume * 100).toInt()}%)$fadeSuffix",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (track.muted) TextMuted else TextPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Vertical Neon Cyan Playhead Needle aligned over scrollable tracks
            val needleOffsetDp = trackLabelWidthDp + ((playheadMs / 1000f) * pxPerSecDp).dp
            Box(
                modifier = Modifier
                    .offset(x = needleOffsetDp)
                    .width(2.dp)
                    .height(if (project.textOverlays.isNotEmpty() || project.stickers.isNotEmpty()) 134.dp else 104.dp)
                    .background(ElectricBlue)
            )
        }
    }
}

@Composable
private fun TrackLabelChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    label: String
) {
    Row(
        modifier = Modifier
            .width(42.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(ObsidianBlack)
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            .padding(horizontal = 5.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(11.dp)
        )
        Spacer(modifier = Modifier.width(2.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

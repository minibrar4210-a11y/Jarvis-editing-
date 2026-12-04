package com.example.ui.screens

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.media.VideoPreviewController
import com.example.model.CropMode
import com.example.model.HistoryCheckpoint
import com.example.model.MediaType
import com.example.model.TransitionType
import com.example.model.VideoProject
import com.example.model.evaluateClipTransitionMotion
import com.example.model.evaluateTextAnimation
import com.example.model.interpolateClipKeyframes
import com.example.model.resolveClipAtTimelineMs
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CarbonSurfaceHigh
import com.example.ui.theme.EditorFontChoice
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HudBadge
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonGlowButton
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.OfflineStatusBanner
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.JarvisAppViewModel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoEditorScreen(
    project: VideoProject?,
    selectedClipId: String?,
    playheadMs: Long,
    canUndo: Boolean,
    canRedo: Boolean,
    history: List<HistoryCheckpoint>,
    isOnline: Boolean,
    viewModel: JarvisAppViewModel,
    onOpenExport: (String) -> Unit,
    onOpenMusicLibrary: () -> Unit,
    onBack: () -> Unit
) {
    if (project == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack),
            contentAlignment = Alignment.Center
        ) {
            Text("Loading project timeline...", color = ElectricBlue)
        }
        return
    }

    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(EditorToolTab.EDIT) }
    var isPlaying by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    val reverseProgress by viewModel.reverseProgress.collectAsStateWithLifecycle()

    // Clip currently under the playhead (drives multi-clip sequential preview!)
    val activeTimelineClip = remember(project.clips, playheadMs) {
        resolveClipAtTimelineMs(project.clips, playheadMs)
    }
    val previewClip = activeTimelineClip?.clip

    // Clip selected for tool editing (trim, crop, speed, keyframes, transitions)
    val selectedClip = remember(project.clips, selectedClipId, previewClip) {
        project.clips.firstOrNull { it.id == selectedClipId } ?: previewClip ?: project.clips.firstOrNull()
    }
    val selectedClipLocalTimeMs = remember(project.clips, selectedClip?.id, playheadMs) {
        if (selectedClip == null) 0L
        else {
            val idx = project.clips.indexOfFirst { it.id == selectedClip.id }
            if (idx < 0) 0L
            else {
                val before = project.clips.take(idx).sumOf { it.effectiveDurationMs }
                (playheadMs - before).coerceIn(0L, selectedClip.effectiveDurationMs)
            }
        }
    }

    val latestPlayheadMs by rememberUpdatedState(playheadMs)
    val latestProject by rememberUpdatedState(project)

    // Zero-permission Android Photo Picker for videos & photos
    val visualPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importMediaToActiveProject(uris)
        }
    }

    // Storage Access Framework local audio picker (works 100% offline, zero storage permission)
    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importLocalAudioUri(uri)
        }
    }

    // Dedicated Media3 ExoPlayer playback controller (strictly separated from Media3 Transformer export)
    val previewController = remember { VideoPreviewController(context) }
    var previewError by remember { mutableStateOf<String?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, previewController) {
        val errListener = previewController.setVideoErrorListener { msg ->
            previewError = msg
            isPlaying = false
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                isPlaying = false
                previewController.pauseAll()
                viewModel.flushPendingAutoSave()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            viewModel.flushPendingAutoSave()
            previewController.removeVideoListener(errListener)
            previewController.release()
        }
    }

    // Load active video clip (original or pre-rendered reversed file) into ExoPlayer
    LaunchedEffect(
        previewClip?.id,
        previewClip?.uriString,
        previewClip?.isReversed,
        previewClip?.reversedUriString,
        previewClip?.trimStartMs,
        previewClip?.trimEndMs,
        previewClip?.mediaType
    ) {
        previewError = null
        previewController.bindVideoClip(
            clip = previewClip,
            offsetWithinClipMs = activeTimelineClip?.offsetWithinClipMs ?: 0L,
            filterPreset = latestProject.filterPreset,
            colorAdjustments = latestProject.colorAdjustments,
            shouldPlay = isPlaying
        )
    }

    // Apply live Media3 brightness/contrast/saturation/filter VideoEffects onto ExoPlayer (debounced)
    LaunchedEffect(project.filterPreset, project.colorAdjustments) {
        if (previewClip?.mediaType == MediaType.VIDEO) {
            delay(140L)
            previewController.applyLiveColorEffects(
                clip = previewClip,
                filterPreset = project.filterPreset,
                colorAdjustments = project.colorAdjustments,
                shouldPlay = isPlaying
            )
        }
    }

    // Sync playback speed & clip volume live
    LaunchedEffect(previewClip?.speed, previewClip?.volume) {
        previewController.updateClipPlaybackParams(previewClip)
    }

    // Sync background music track into secondary ExoPlayer
    val firstAudio = project.audioTracks.firstOrNull { !it.muted }
    LaunchedEffect(firstAudio?.id, firstAudio?.uriString, firstAudio?.muted) {
        previewController.bindBackgroundAudio(
            audioTrack = firstAudio,
            playheadMs = latestPlayheadMs,
            shouldPlay = isPlaying
        )
    }

    LaunchedEffect(firstAudio?.volume) {
        previewController.updateBackgroundAudioVolume(firstAudio)
    }

    // Multi-clip sequential play/pause loop advancing seamlessly across all videos & photos
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            previewController.bindBackgroundAudio(
                audioTrack = firstAudio,
                playheadMs = latestPlayheadMs,
                shouldPlay = true
            )
            var lastTickNs = System.nanoTime()
            while (isPlaying) {
                delay(50L)
                val nowNs = System.nanoTime()
                val deltaMs = ((nowNs - lastTickNs) / 1_000_000L).coerceIn(16L, 120L)
                lastTickNs = nowNs

                val currentProject = latestProject
                val total = currentProject.totalDurationMs.coerceAtLeast(1000L)
                val active = resolveClipAtTimelineMs(currentProject.clips, latestPlayheadMs)

                val nextMs = if (active != null &&
                    active.clip.mediaType == MediaType.VIDEO &&
                    previewController.isVideoReadyAndPlaying()
                ) {
                    val speed = active.clip.speed.coerceIn(0.25f, 4f)
                    val effectivePosInClip = (previewController.currentVideoPositionMs() / speed).toLong()
                    val candidate = active.clipStartOnTimelineMs + effectivePosInClip
                    if (candidate <= latestPlayheadMs) latestPlayheadMs + deltaMs else candidate
                } else {
                    if (active?.clip?.mediaType == MediaType.VIDEO) {
                        previewController.ensureVideoPlayingIfReady()
                    }
                    latestPlayheadMs + deltaMs
                }

                if (nextMs >= total) {
                    viewModel.updatePlayhead(0L)
                    currentProject.clips.firstOrNull()?.let { viewModel.selectClip(it.id) }
                    isPlaying = false
                    previewController.resetToStart()
                } else {
                    viewModel.updatePlayhead(nextMs)
                    val nextActive = resolveClipAtTimelineMs(currentProject.clips, nextMs)
                    val activeAudioTrack = currentProject.audioTracks.firstOrNull { !it.muted }
                    previewController.applyRealtimeAudioEnvelopes(
                        activeClip = nextActive?.clip,
                        offsetWithinClipMs = nextActive?.offsetWithinClipMs ?: 0L,
                        audioTrack = activeAudioTrack,
                        playheadMs = nextMs,
                        totalTimelineMs = total
                    )
                    if (nextActive != null && nextActive.clip.id != active?.clip?.id) {
                        viewModel.selectClip(nextActive.clip.id)
                    }
                }
            }
        } else {
            previewController.pauseAll()
        }
    }

    // Build live Compose color matrix preview for photos matching filter preset + manual adjustments
    val combinedColorMatrix = remember(project.filterPreset, project.colorAdjustments) {
        val sat = (project.filterPreset.saturation * project.colorAdjustments.saturation).coerceIn(0f, 2.5f)
        val contrast = (project.filterPreset.contrast * project.colorAdjustments.contrast).coerceIn(0.4f, 2f)
        val brightness = ((project.filterPreset.brightness + project.colorAdjustments.brightness) * 255f)
            .coerceIn(-120f, 120f)
        ColorMatrix().apply {
            setToSaturation(sat)
            val translate = (1f - contrast) * 128f + brightness
            val cm = ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, translate,
                    0f, contrast, 0f, 0f, translate,
                    0f, 0f, contrast, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            timesAssign(cm)
        }
    }

    // Live clip-boundary transition flash/fade preview matching Media3 export overlay
    val transitionOverlayColor = remember(project.clips, playheadMs) {
        var cursor = 0L
        var overlayColor = Color.Transparent
        for (i in 0 until project.clips.lastIndex) {
            val c = project.clips[i]
            cursor += c.effectiveDurationMs
            if (c.transitionAfter != TransitionType.NONE) {
                val halfDur = (c.transitionAfter.durationMs / 2L).coerceAtLeast(100L)
                val dist = abs(playheadMs - cursor)
                if (dist < halfDur) {
                    val alpha = (1f - (dist.toFloat() / halfDur.toFloat())).coerceIn(0f, 0.85f)
                    overlayColor = when (c.transitionAfter) {
                        TransitionType.NEON_FLASH -> ElectricBlue.copy(alpha = alpha)
                        TransitionType.GLITCH_CUT -> NeonPurple.copy(alpha = alpha)
                        else -> Color.Black.copy(alpha = alpha)
                    }
                    break
                }
            }
        }
        overlayColor
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        OfflineStatusBanner(isOnline = isOnline)

        // Editor Top Command Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianDeep)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    isPlaying = false
                    viewModel.flushPendingAutoSave()
                    onBack()
                },
                modifier = Modifier.size(44.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to studio", tint = ElectricBlue)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${project.aspectRatio.label} • ${project.targetFps}fps • Auto-Saved",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonEmerald
                )
            }

            IconButton(
                onClick = { viewModel.undo() },
                enabled = canUndo,
                modifier = Modifier.size(40.dp).testTag("editor_undo_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) TextPrimary else TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = { viewModel.redo() },
                enabled = canRedo,
                modifier = Modifier.size(40.dp).testTag("editor_redo_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) TextPrimary else TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = { showHistorySheet = true },
                modifier = Modifier.size(40.dp).testTag("editor_history_button")
            ) {
                Icon(Icons.Filled.History, "Editing history", tint = NeonPurple, modifier = Modifier.size(20.dp))
            }
            IconButton(
                onClick = { viewModel.saveActiveProjectManually() },
                modifier = Modifier.size(40.dp).testTag("editor_save_button")
            ) {
                Icon(Icons.Filled.Save, "Save project", tint = ElectricBlue, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ElectricBlue)
                    .clickable {
                        isPlaying = false
                        viewModel.flushPendingAutoSave()
                        onOpenExport(project.id)
                    }
                    .padding(horizontal = 12.dp)
                    .testTag("editor_export_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.FileUpload, "Export", tint = ObsidianBlack, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Export",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = ObsidianBlack
                    )
                }
            }
        }

        // Video Preview Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(ObsidianBlack)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            val scaleFactor = when (previewClip?.cropMode) {
                CropMode.CENTER_ZOOM -> 1.24f
                CropMode.FILL -> 1.12f
                else -> 1f
            }

            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(project.aspectRatio.ratio, matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(16.dp))
                    .background(CarbonSurface)
                    .border(1.5.dp, ElectricBlue.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (previewClip == null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = null,
                            tint = ElectricBlue,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No Clips on Timeline",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        NeonGlowButton(
                            text = "Import Media",
                            icon = Icons.Filled.AddPhotoAlternate,
                            onClick = {
                                visualPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            }
                        )
                    }
                } else {
                    val localOffsetMs = activeTimelineClip?.offsetWithinClipMs ?: 0L
                    val clipIdx = activeTimelineClip?.index ?: 0
                    val incomingTransition = if (clipIdx > 0) {
                        project.clips[clipIdx - 1].transitionAfter
                    } else TransitionType.NONE
                    val outgoingTransition = if (clipIdx < project.clips.lastIndex) {
                        previewClip.transitionAfter
                    } else TransitionType.NONE
                    val kfEval = remember(previewClip.keyframes, localOffsetMs) {
                        interpolateClipKeyframes(previewClip.keyframes, localOffsetMs)
                    }
                    val trEval = remember(incomingTransition, outgoingTransition, localOffsetMs, previewClip.effectiveDurationMs) {
                        evaluateClipTransitionMotion(
                            incomingTransition = incomingTransition,
                            outgoingTransition = outgoingTransition,
                            localTimeMs = localOffsetMs,
                            clipDurationMs = previewClip.effectiveDurationMs
                        )
                    }

                    val transformMod = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val combinedScale = scaleFactor * kfEval.scale * trEval.scale
                            rotationZ = previewClip.rotationDegrees.toFloat() + kfEval.rotationDegrees
                            scaleX = (if (previewClip.flipHorizontal) -1f else 1f) * combinedScale
                            scaleY = combinedScale
                            translationX = (kfEval.translationX + trEval.translationX) * size.width
                            translationY = (kfEval.translationY + trEval.translationY) * size.height
                            alpha = (kfEval.opacity * trEval.opacity).coerceIn(0.1f, 1f)
                        }

                    if (previewClip.mediaType == MediaType.PHOTO) {
                        AsyncImage(
                            model = Uri.parse(previewClip.uriString),
                            contentDescription = previewClip.displayName,
                            contentScale = ContentScale.Crop,
                            colorFilter = ColorFilter.colorMatrix(combinedColorMatrix),
                            modifier = transformMod
                        )
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    player = previewController.videoPlayer
                                    layoutParams = FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                            },
                            update = { view ->
                                if (view.player !== previewController.videoPlayer) {
                                    view.player = previewController.videoPlayer
                                }
                            },
                            modifier = transformMod
                        )
                    }

                    // Show real ExoPlayer error overlay if a clip fails decoding
                    if (previewError != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(12.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianBlack.copy(alpha = 0.86f))
                                .border(1.dp, com.example.ui.theme.CrimsonError, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = previewError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = com.example.ui.theme.CrimsonError
                            )
                        }
                    }

                    // Filter Visual Tint Overlay
                    if (project.filterPreset.tintHex != 0L) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(project.filterPreset.tintHex))
                        )
                    }

                    // Transition Dip / Neon Flash Live Preview
                    if (transitionOverlayColor != Color.Transparent) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(transitionOverlayColor)
                        )
                    }

                    // Active Clip Index & Resolution HUD Badge (top-left)
                    if (activeTimelineClip != null) {
                        val badgeLabel = buildString {
                            append("CLIP ${activeTimelineClip.index + 1}/${project.clips.size}")
                            if (previewClip.resolutionLabel.isNotBlank()) {
                                append(" • ")
                                append(previewClip.resolutionLabel)
                            }
                        }
                        HudBadge(
                            label = badgeLabel,
                            color = ElectricBlue,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                        )
                    }
                }

                // Live Timed Animated Text & Subtitle Overlays
                project.textOverlays
                    .filter { playheadMs in it.startMs..it.endMs || project.clips.isEmpty() }
                    .forEach { overlay ->
                        val font = EditorFontChoice.fromId(overlay.fontId).fontFamily
                        val align = if (overlay.isSubtitle) Alignment.BottomCenter else Alignment.TopCenter
                        val anim = evaluateTextAnimation(
                            text = overlay.text,
                            style = overlay.animation,
                            localMs = (playheadMs - overlay.startMs).coerceAtLeast(0L),
                            durationMs = (overlay.endMs - overlay.startMs).coerceAtLeast(300L)
                        )
                        val renderedText = if (anim.visibleCharCount < overlay.text.length) {
                            overlay.text.take(anim.visibleCharCount.coerceAtLeast(1))
                        } else {
                            overlay.text
                        }
                        Box(
                            modifier = Modifier
                                .align(align)
                                .padding(horizontal = 14.dp, vertical = if (overlay.isSubtitle) 16.dp else 36.dp)
                                .graphicsLayer {
                                    alpha = anim.alpha
                                    scaleX = anim.scale
                                    scaleY = anim.scale
                                    translationY = anim.offsetYFraction * 320f
                                }
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(overlay.backgroundHex))
                                .border(
                                    width = if (overlay.hasGlow) 1.dp else 0.dp,
                                    color = if (overlay.hasGlow) {
                                        Color(overlay.colorHex).copy(alpha = (0.7f * anim.glowMultiplier).coerceIn(0.2f, 1f))
                                    } else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = renderedText,
                                fontFamily = font,
                                fontSize = overlay.fontSizeSp.coerceIn(14f, 30f).sp,
                                color = Color(overlay.colorHex),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                // Live Timed Stickers
                project.stickers
                    .filter { playheadMs in it.startMs..it.endMs || project.clips.isEmpty() }
                    .forEach { sticker ->
                        HudBadge(
                            label = sticker.symbol,
                            color = Color(sticker.accentHex),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                        )
                    }

                // Play/Pause Floating Control
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(ObsidianBlack.copy(alpha = 0.78f))
                        .border(1.5.dp, ElectricBlue, CircleShape)
                        .clickable { isPlaying = !isPlaying }
                        .testTag("editor_play_pause_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                        tint = ElectricBlue,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // Multi-Track Timeline with Zoom Controls, Ruler & Real Clip Thumbnails
        MultiTrackTimeline(
            project = project,
            selectedClipId = selectedClip?.id,
            playheadMs = playheadMs,
            onSeek = { targetMs ->
                viewModel.updatePlayhead(targetMs)
                val targetActive = resolveClipAtTimelineMs(project.clips, targetMs)
                if (targetActive != null) {
                    if (targetActive.clip.id != selectedClip?.id) {
                        viewModel.selectClip(targetActive.clip.id)
                    }
                    if (targetActive.clip.id == previewClip?.id && targetActive.clip.mediaType == MediaType.VIDEO) {
                        previewController.seekVideoWithinActiveClip(
                            targetActive.offsetWithinClipMs,
                            targetActive.clip.speed
                        )
                    }
                }
                previewController.seekBackgroundAudio(targetMs, firstAudio)
            },
            onSelectClip = { clipId ->
                viewModel.selectClip(clipId)
                // Jump playhead to start of clicked clip if playhead is outside that clip's range
                var startCursor = 0L
                for (clip in project.clips) {
                    val endCursor = startCursor + clip.effectiveDurationMs
                    if (clip.id == clipId) {
                        if (playheadMs !in startCursor until endCursor) {
                            viewModel.updatePlayhead(startCursor)
                            previewController.seekBackgroundAudio(startCursor, firstAudio)
                        }
                        break
                    }
                    startCursor = endCursor
                }
            },
            onReorderClip = { from, to -> viewModel.reorderClip(from, to) }
        )

        // Contextual Tool Inspector
        EditorToolInspectorPanel(
            activeTab = activeTab,
            project = project,
            selectedClip = selectedClip,
            playheadMs = playheadMs,
            activeClipLocalTimeMs = selectedClipLocalTimeMs,
            reverseProgress = reverseProgress,
            onImportClips = {
                visualPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            },
            onTrimClip = { s, e -> viewModel.trimSelectedClip(s, e) },
            onSetPhotoDuration = { dur -> viewModel.setPhotoClipDuration(dur) },
            onSplitClip = { viewModel.splitSelectedClipAtPlayhead() },
            onMergeClip = { viewModel.mergeSelectedWithNextClip() },
            onMoveClip = { dir -> viewModel.moveSelectedClip(dir) },
            onDeleteClip = { viewModel.deleteSelectedClip() },
            onRotateClip = { viewModel.rotateSelectedClip90() },
            onFlipClip = { viewModel.toggleFlipSelectedClip() },
            onSetCrop = { viewModel.setSelectedClipCrop(it) },
            onSetSpeed = { viewModel.setSelectedClipSpeed(it) },
            onToggleReverseClip = {
                isPlaying = false
                viewModel.toggleReverseSelectedClip()
            },
            onToggleClipMute = { viewModel.toggleMuteSelectedClip() },
            onSetClipVolume = { viewModel.setSelectedClipVolume(it) },
            onSetClipAudioFades = { fi, fo -> viewModel.setSelectedClipAudioFades(fi, fo) },
            onUpsertKeyframe = { s, tx, ty, rot, op ->
                viewModel.upsertKeyframeAtPlayhead(s, tx, ty, rot, op)
            },
            onRemoveKeyframeAtPlayhead = { viewModel.removeKeyframeAtPlayhead() },
            onApplyKeyframePreset = { preset -> viewModel.applyKeyframePreset(preset) },
            onSetFilter = { viewModel.setFilterPreset(it) },
            onUpdateColor = { viewModel.updateColorAdjustments(it) },
            onSetTransition = { viewModel.setSelectedClipTransition(it) },
            onAddText = { viewModel.addTextOverlay(it) },
            onUpdateTextAnimation = { id, anim -> viewModel.updateTextOverlayAnimation(id, anim) },
            onRemoveText = { viewModel.removeTextOverlay(it) },
            onAddSticker = { viewModel.addStickerOverlay(it) },
            onRemoveSticker = { viewModel.removeStickerOverlay(it) },
            onImportLocalAudio = { audioPicker.launch(arrayOf("audio/*")) },
            onOpenMusicLibrary = onOpenMusicLibrary,
            onUpdateAudioVolume = { id, v -> viewModel.updateAudioTrackVolume(id, v) },
            onUpdateAudioFades = { id, fi, fo -> viewModel.updateAudioTrackFades(id, fi, fo) },
            onToggleAudioMute = { viewModel.toggleAudioTrackMute(it) },
            onRemoveAudio = { viewModel.removeAudioTrack(it) },
            onToggleBeatAtPlayhead = { viewModel.toggleBeatMarkerAtPlayhead() },
            onAutoGenerateBeats = { viewModel.generateAutoBeatMarkers(it) },
            onSetAspectRatio = { viewModel.setAspectRatio(it) }
        )

        // Bottom Futuristic Tool Dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianDeep)
                .navigationBarsPadding()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EditorToolTab.entries.forEach { tab ->
                val selected = tab == activeTab
                Column(
                    modifier = Modifier
                        .width(66.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) ElectricBlue.copy(alpha = 0.16f) else Color.Transparent)
                        .border(
                            width = if (selected) 1.dp else 0.dp,
                            color = if (selected) ElectricBlue else Color.Transparent,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { activeTab = tab }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected) ElectricBlue else TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) ElectricBlue else TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }

    // Editing History & Checkpoint Recovery Bottom Sheet
    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            containerColor = ObsidianDeep
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Editing History & Recovery",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Tap any checkpoint to restore that exact timeline snapshot",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))
                if (history.isEmpty()) {
                    Text(
                        text = "No checkpoints saved yet. Major edits and manual saves appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    val fmt = remember { SimpleDateFormat("HH:mm:ss • MMM d", Locale.US) }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(280.dp)
                    ) {
                        items(history, key = { it.id }) { cp ->
                            ObsidianCard(
                                onClick = {
                                    viewModel.restoreCheckpoint(cp)
                                    showHistorySheet = false
                                },
                                backgroundColor = CarbonSurfaceHigh,
                                borderColor = NeonPurple.copy(alpha = 0.45f)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cp.actionLabel, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                        Text(fmt.format(Date(cp.timestampMs)), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    }
                                    Text("RESTORE", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }
}

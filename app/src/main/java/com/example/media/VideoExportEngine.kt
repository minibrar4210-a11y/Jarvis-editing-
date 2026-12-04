package com.example.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.model.AspectRatioPreset
import com.example.model.CropMode
import com.example.model.ExportResolution
import com.example.model.MediaClip
import com.example.model.MediaType
import com.example.model.TransitionType
import com.example.model.VideoProject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(val progressPercent: Int, val stageLabel: String) : ExportUiState
    data class Completed(
        val outputFilePath: String,
        val mediaStoreUri: String?,
        val fileSizeBytes: Long,
        val durationMs: Long,
        val verifiedWidth: Int = 0,
        val verifiedHeight: Int = 0,
        val hasVideoTrack: Boolean = true,
        val hasAudioTrack: Boolean = false,
        val pipelineMode: String = "Media3 Transformer"
    ) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

/**
 * Pure, testable export plan describing how a [VideoProject] maps to Media3 Transformer.
 */
data class ExportPipelinePlan(
    val targetWidth: Int,
    val targetHeight: Int,
    val effectiveResolution: ExportResolution,
    val fps: Int,
    val useSingleEditedMediaItemFastPath: Boolean,
    val enableTrimOptimization: Boolean,
    val hasBackgroundAudio: Boolean,
    val activeAudioTrackCount: Int = 0,
    val hasCompositionOverlays: Boolean,
    val hasKeyframesOrMotion: Boolean = false,
    val hasAudioFades: Boolean = false,
    val expectedDurationMs: Long
)

object Media3ExportPlanner {

    private val geometricTransitions = setOf(
        TransitionType.ZOOM_PUNCH,
        TransitionType.SLIDE_LEFT,
        TransitionType.GLITCH_CUT
    )

    fun isGeometricTransition(type: TransitionType): Boolean = type in geometricTransitions

    fun resolveOutputDimensions(
        aspectRatio: AspectRatioPreset,
        resolution: ExportResolution
    ): Pair<Int, Int> {
        val shortEdge = resolution.shortEdge
        val longEdge = (shortEdge * 16) / 9
        return when (aspectRatio) {
            AspectRatioPreset.PORTRAIT_9_16 -> shortEdge to longEdge
            AspectRatioPreset.LANDSCAPE_16_9 -> longEdge to shortEdge
            AspectRatioPreset.SQUARE_1_1 -> shortEdge to shortEdge
        }
    }

    fun isTrimmed(clip: MediaClip): Boolean =
        clip.mediaType == MediaType.VIDEO &&
            !(clip.isReversed && !clip.reversedUriString.isNullOrBlank()) &&
            (clip.trimStartMs > 0L || clip.trimEndMs < clip.originalDurationMs)

    fun createPlan(
        project: VideoProject,
        resolution: ExportResolution,
        fps: Int,
        lowMemoryMode: Boolean,
        hasReadableBackgroundAudio: Boolean,
        readableAudioTrackCount: Int = if (hasReadableBackgroundAudio) 1 else 0
    ): ExportPipelinePlan {
        val effectiveRes = if (lowMemoryMode && resolution == ExportResolution.UHD_4K) {
            ExportResolution.FHD_1080P
        } else {
            resolution
        }
        val (w, h) = resolveOutputDimensions(project.aspectRatio, effectiveRes)
        val hasOverlays = project.textOverlays.isNotEmpty() ||
            project.stickers.isNotEmpty() ||
            project.filterPreset.tintHex != 0L ||
            project.clips.any { it.transitionAfter != TransitionType.NONE }

        val hasKeyframesOrMotion = project.clips.any {
            it.keyframes.isNotEmpty() || isGeometricTransition(it.transitionAfter)
        }
        val hasAudioFades = project.clips.any {
            it.audioFadeInMs > 0L || it.audioFadeOutMs > 0L
        } || project.audioTracks.any {
            !it.muted && (it.fadeInMs > 0L || it.fadeOutMs > 0L)
        }
        val hasReversedClip = project.clips.any {
            it.isReversed && !it.reversedUriString.isNullOrBlank()
        }

        val singleClip = project.clips.singleOrNull()
        val useSingleFastPath = singleClip != null &&
            singleClip.mediaType == MediaType.VIDEO &&
            !hasReadableBackgroundAudio &&
            readableAudioTrackCount == 0 &&
            !hasOverlays

        val hasCustomColorOrEffects = project.filterPreset != com.example.model.FilterPreset.ORIGINAL ||
            project.colorAdjustments != com.example.model.ColorAdjustments()

        val canOptimizeTrim = useSingleFastPath &&
            singleClip != null &&
            isTrimmed(singleClip) &&
            !hasCustomColorOrEffects &&
            !hasKeyframesOrMotion &&
            !hasAudioFades &&
            !hasReversedClip &&
            abs(singleClip.speed - 1.0f) < 0.02f &&
            !singleClip.flipHorizontal &&
            singleClip.cropMode == CropMode.FIT &&
            (singleClip.volume <= 0.01f || abs(singleClip.volume - 1.0f) < 0.02f)

        return ExportPipelinePlan(
            targetWidth = w,
            targetHeight = h,
            effectiveResolution = effectiveRes,
            fps = fps.coerceIn(24, 60),
            useSingleEditedMediaItemFastPath = useSingleFastPath,
            enableTrimOptimization = canOptimizeTrim,
            hasBackgroundAudio = hasReadableBackgroundAudio || readableAudioTrackCount > 0,
            activeAudioTrackCount = readableAudioTrackCount,
            hasCompositionOverlays = hasOverlays,
            hasKeyframesOrMotion = hasKeyframesOrMotion,
            hasAudioFades = hasAudioFades,
            expectedDurationMs = project.totalDurationMs.coerceAtLeast(300L)
        )
    }
}

private data class VerifiedMp4Info(
    val isPlayable: Boolean,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val hasVideo: Boolean,
    val hasAudio: Boolean,
    val errorReason: String? = null
)

/**
 * Dedicated AndroidX Media3 [Transformer] video processing & MP4 export engine.
 * Strictly separated from [VideoPreviewController] (ExoPlayer playback).
 *
 * Supports multi-clip video + photo compositions, keyframe motion, geometric + overlay transitions,
 * multi-track audio mixing with PCM Fade In/Out, reversed video clips, animated titles,
 * color grading, crop/rotate/aspect-ratio transforms, real progress polling, MP4 verification,
 * and MediaStore gallery publishing.
 */
@OptIn(UnstableApi::class)
class VideoExportEngine(private val context: Context) {

    private var activeTransformer: Transformer? = null
    private var activeOutputFile: File? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var progressRunnable: Runnable? = null
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun startExport(
        project: VideoProject,
        resolution: ExportResolution,
        fps: Int,
        useHevc: Boolean,
        lowMemoryMode: Boolean,
        onStateChanged: (ExportUiState) -> Unit
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post {
                startExport(project, resolution, fps, useHevc, lowMemoryMode, onStateChanged)
            }
            return
        }

        cancelExport()

        if (project.clips.isEmpty()) {
            onStateChanged(ExportUiState.Error("Import at least one video or photo clip before exporting."))
            return
        }

        // Pre-flight readability check for all active playback URIs (original or pre-rendered reversed)
        val unreadableClip = project.clips.firstOrNull {
            !MediaMetadataHelper.isUriReadable(context, it.activePlaybackUriString)
        }
        if (unreadableClip != null) {
            onStateChanged(
                ExportUiState.Error(
                    "Cannot read clip '${unreadableClip.displayName}'. It may have been moved, deleted, or lost permission — please re-import it."
                )
            )
            return
        }

        val activeAudioTracks = project.audioTracks.filter {
            !it.muted && it.volume > 0.01f && it.uriString.isNotBlank() &&
                MediaMetadataHelper.isUriReadable(context, it.uriString)
        }

        val plan = Media3ExportPlanner.createPlan(
            project = project,
            resolution = resolution,
            fps = fps,
            lowMemoryMode = lowMemoryMode,
            hasReadableBackgroundAudio = activeAudioTracks.isNotEmpty(),
            readableAudioTrackCount = activeAudioTracks.size
        )

        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeName = project.name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(28).ifBlank { "JarvisEdit" }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${safeName}_${timestamp}.mp4"
        val outputFile = File(exportDir, fileName)
        activeOutputFile = outputFile

        val projectColorEffects = buildMedia3ColorEffects(project.filterPreset, project.colorAdjustments)
        val presentationEffect = Presentation.createForWidthAndHeight(
            plan.targetWidth,
            plan.targetHeight,
            Presentation.LAYOUT_SCALE_TO_FIT
        )

        val editedVisualItems = project.clips.mapIndexed { idx, clip ->
            val incomingTr = if (idx > 0) project.clips[idx - 1].transitionAfter else TransitionType.NONE
            val outgoingTr = if (idx < project.clips.lastIndex) clip.transitionAfter else TransitionType.NONE
            buildEditedVisualItem(
                clip = clip,
                incomingTransition = incomingTr,
                outgoingTransition = outgoingTr,
                fps = plan.fps,
                presentationEffect = presentationEffect,
                projectColorEffects = projectColorEffects,
                applyPresentation = !plan.enableTrimOptimization
            )
        }

        val pipelineModeLabel = when {
            plan.useSingleEditedMediaItemFastPath -> "Single-Clip EditedMediaItem"
            activeAudioTracks.size > 1 -> "Multi-Clip + ${activeAudioTracks.size} Audio Tracks"
            activeAudioTracks.size == 1 -> "Multi-Clip + Audio Composition"
            else -> "Multi-Clip Composition"
        }

        val videoMime = if (useHevc) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264
        onStateChanged(
            ExportUiState.Exporting(
                progressPercent = 1,
                stageLabel = "Initializing $pipelineModeLabel (${plan.targetWidth}×${plan.targetHeight} @ ${plan.fps}fps)..."
            )
        )

        val listener = object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                stopProgressPolling()
                activeTransformer = null
                onStateChanged(
                    ExportUiState.Exporting(
                        progressPercent = 99,
                        stageLabel = "Verifying MP4 playback & saving to Movies/JarvisEditing..."
                    )
                )

                ioScope.launch {
                    val verified = verifyExportedMp4(outputFile)
                    if (!verified.isPlayable) {
                        runCatching { if (outputFile.exists()) outputFile.delete() }
                        withContext(Dispatchers.Main) {
                            activeOutputFile = null
                            onStateChanged(
                                ExportUiState.Error(
                                    verified.errorReason
                                        ?: "Exported file could not be verified as a playable MP4."
                                )
                            )
                        }
                        return@launch
                    }

                    val mediaStoreUri = saveToGalleryMediaStore(outputFile, fileName)
                    val finalDurationMs = verified.durationMs
                        .takeIf { it > 0L }
                        ?: exportResult.durationMs.coerceAtLeast(plan.expectedDurationMs)

                    withContext(Dispatchers.Main) {
                        activeOutputFile = null
                        onStateChanged(
                            ExportUiState.Completed(
                                outputFilePath = outputFile.absolutePath,
                                mediaStoreUri = mediaStoreUri?.toString(),
                                fileSizeBytes = outputFile.length(),
                                durationMs = finalDurationMs,
                                verifiedWidth = verified.width,
                                verifiedHeight = verified.height,
                                hasVideoTrack = verified.hasVideo,
                                hasAudioTrack = verified.hasAudio,
                                pipelineMode = pipelineModeLabel
                            )
                        )
                    }
                }
            }

            override fun onError(
                composition: Composition,
                exportResult: ExportResult,
                exportException: ExportException
            ) {
                stopProgressPolling()
                activeTransformer = null
                runCatching { if (outputFile.exists()) outputFile.delete() }
                activeOutputFile = null
                val hint = when {
                    useHevc -> " Switch off HEVC (use H.264) or try 1080p/720p."
                    resolution == ExportResolution.UHD_4K -> " Try 1080p or enable Low-Memory Safe Mode."
                    else -> " Try 720p H.264 and verify all imported clips are accessible."
                }
                onStateChanged(
                    ExportUiState.Error(
                        (exportException.localizedMessage
                            ?: "Transformer export failed (code ${exportException.errorCode}).") + hint
                    )
                )
            }
        }

        try {
            val transformerBuilder = Transformer.Builder(context.applicationContext)
                .setVideoMimeType(videoMime)
                .addListener(listener)

            if (plan.enableTrimOptimization) {
                transformerBuilder.experimentalSetTrimOptimizationEnabled(true)
            }

            val transformer = transformerBuilder.build()
            activeTransformer = transformer

            if (plan.useSingleEditedMediaItemFastPath) {
                transformer.start(editedVisualItems.first(), outputFile.absolutePath)
            } else {
                val sequences = mutableListOf<EditedMediaItemSequence>()
                val primarySequence = EditedMediaItemSequence.Builder(editedVisualItems).build()
                sequences.add(primarySequence)

                // Mix ALL readable unmuted audio tracks with per-track volume + Fade In/Out envelopes
                activeAudioTracks.forEach { audioTrack ->
                    val audioMediaBuilder = MediaItem.Builder()
                        .setUri(Uri.parse(audioTrack.uriString))

                    val effectiveTrackDur = plan.expectedDurationMs.coerceAtLeast(300L)
                    val shouldLoopAudio = audioTrack.durationMs < effectiveTrackDur
                    if (!shouldLoopAudio && effectiveTrackDur > 300L) {
                        audioMediaBuilder.setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder()
                                .setStartPositionMs(0L)
                                .setEndPositionMs(effectiveTrackDur)
                                .build()
                        )
                    }

                    val needsProcessor = abs(audioTrack.volume - 1.0f) > 0.02f ||
                        audioTrack.fadeInMs > 0L ||
                        audioTrack.fadeOutMs > 0L
                    val musicProcessors = if (needsProcessor) {
                        listOf<AudioProcessor>(
                            VolumeAndFadeAudioProcessor(
                                baseVolume = audioTrack.volume,
                                totalDurationMs = if (shouldLoopAudio) {
                                    audioTrack.durationMs.coerceAtLeast(300L)
                                } else {
                                    effectiveTrackDur
                                },
                                fadeInMs = audioTrack.fadeInMs,
                                fadeOutMs = audioTrack.fadeOutMs
                            )
                        )
                    } else {
                        emptyList()
                    }

                    val audioEdited = EditedMediaItem.Builder(audioMediaBuilder.build())
                        .setRemoveVideo(true)
                        .setEffects(Effects(musicProcessors, emptyList()))
                        .build()

                    sequences.add(
                        EditedMediaItemSequence.Builder(listOf(audioEdited))
                            .setIsLooping(shouldLoopAudio)
                            .build()
                    )
                }

                val compositionBuilder = Composition.Builder(sequences)
                if (plan.hasCompositionOverlays) {
                    val bitmapOverlay = TimelineOverlayBitmapOverlay(
                        context = context.applicationContext,
                        project = project,
                        frameWidth = plan.targetWidth,
                        frameHeight = plan.targetHeight
                    )
                    compositionBuilder.setEffects(
                        Effects(emptyList(), listOf(OverlayEffect(listOf(bitmapOverlay))))
                    )
                }

                transformer.start(compositionBuilder.build(), outputFile.absolutePath)
            }

            startProgressPolling(transformer, onStateChanged)
        } catch (e: Exception) {
            stopProgressPolling()
            runCatching { if (outputFile.exists()) outputFile.delete() }
            activeOutputFile = null
            onStateChanged(ExportUiState.Error(e.localizedMessage ?: "Unable to start Media3 Transformer."))
        }
    }

    private fun buildEditedVisualItem(
        clip: MediaClip,
        incomingTransition: TransitionType,
        outgoingTransition: TransitionType,
        fps: Int,
        presentationEffect: Effect,
        projectColorEffects: List<Effect>,
        applyPresentation: Boolean
    ): EditedMediaItem {
        val usingReversedFile = clip.isReversed && !clip.reversedUriString.isNullOrBlank()
        val mediaItemBuilder = MediaItem.Builder()
            .setUri(Uri.parse(clip.activePlaybackUriString))

        if (clip.mediaType == MediaType.PHOTO) {
            mediaItemBuilder.setImageDurationMs(clip.effectiveDurationMs.coerceAtLeast(500L))
        } else if (!usingReversedFile && Media3ExportPlanner.isTrimmed(clip)) {
            mediaItemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                    .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 300L))
                    .build()
            )
        }

        val clipVideoEffects = mutableListOf<Effect>()
        val audioProcessors = mutableListOf<AudioProcessor>()

        // Synchronized audio + video speed effect for videos
        if (clip.mediaType == MediaType.VIDEO && abs(clip.speed - 1.0f) > 0.02f) {
            val speedPair = Effects.createExperimentalSpeedChangingEffect(
                ConstantSpeedProvider(clip.speed)
            )
            audioProcessors.add(speedPair.first)
            clipVideoEffects.add(speedPair.second)
        }

        // Per-clip PCM audio gain + Fade In / Fade Out envelope
        val needsClipAudioProcessor = clip.mediaType == MediaType.VIDEO &&
            clip.volume > 0.01f &&
            (abs(clip.volume - 1.0f) > 0.02f || clip.audioFadeInMs > 0L || clip.audioFadeOutMs > 0L)
        if (needsClipAudioProcessor) {
            audioProcessors.add(
                VolumeAndFadeAudioProcessor(
                    baseVolume = clip.volume,
                    totalDurationMs = clip.effectiveDurationMs.coerceAtLeast(300L),
                    fadeInMs = clip.audioFadeInMs,
                    fadeOutMs = clip.audioFadeOutMs
                )
            )
        }

        if (clip.rotationDegrees != 0 || clip.flipHorizontal) {
            clipVideoEffects.add(
                ScaleAndRotateTransformation.Builder()
                    .setRotationDegrees((-clip.rotationDegrees).toFloat())
                    .setScale(if (clip.flipHorizontal) -1f else 1f, 1f)
                    .build()
            )
        }
        when (clip.cropMode) {
            CropMode.CENTER_ZOOM -> clipVideoEffects.add(Crop(-0.82f, 0.82f, -0.82f, 0.82f))
            CropMode.CINEMA_21_9 -> clipVideoEffects.add(Crop(-1f, 1f, -0.72f, 0.72f))
            CropMode.FILL -> clipVideoEffects.add(Crop(-0.92f, 0.92f, -0.92f, 0.92f))
            CropMode.FIT -> Unit
        }

        // Keyframe animation + geometric clip transitions (Zoom Punch, Hyper Slide, Glitch Cut)
        val needsMotionMatrix = clip.keyframes.isNotEmpty() ||
            Media3ExportPlanner.isGeometricTransition(incomingTransition) ||
            Media3ExportPlanner.isGeometricTransition(outgoingTransition)
        if (needsMotionMatrix) {
            clipVideoEffects.add(
                KeyframeAndTransitionMatrixTransformation(
                    keyframes = clip.keyframes,
                    incomingTransition = incomingTransition,
                    outgoingTransition = outgoingTransition,
                    clipDurationMs = clip.effectiveDurationMs.coerceAtLeast(300L)
                )
            )
        }

        if (applyPresentation) {
            clipVideoEffects.add(presentationEffect)
        }
        clipVideoEffects.addAll(projectColorEffects)

        val builder = EditedMediaItem.Builder(mediaItemBuilder.build())
            .setEffects(Effects(audioProcessors, clipVideoEffects))
            .setRemoveAudio(clip.mediaType == MediaType.PHOTO || clip.volume <= 0.01f)

        if (clip.mediaType == MediaType.PHOTO) {
            builder
                .setDurationUs(clip.effectiveDurationMs.coerceAtLeast(500L) * 1000L)
                .setFrameRate(fps.coerceIn(24, 60))
        }

        return builder.build()
    }

    fun cancelExport() {
        stopProgressPolling()
        runCatching { activeTransformer?.cancel() }
        activeTransformer = null
        activeOutputFile?.let { file ->
            runCatching { if (file.exists()) file.delete() }
        }
        activeOutputFile = null
    }

    private fun startProgressPolling(
        transformer: Transformer,
        onStateChanged: (ExportUiState) -> Unit
    ) {
        val progressHolder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                when (transformer.getProgress(progressHolder)) {
                    Transformer.PROGRESS_STATE_AVAILABLE -> {
                        val pct = progressHolder.progress.coerceIn(1, 98)
                        val label = when {
                            pct < 25 -> "Decoding timeline clips & multi-track audio..."
                            pct < 75 -> "Rendering Media3 keyframes, transitions & effects..."
                            else -> "Encoding & muxing MP4 container..."
                        }
                        onStateChanged(ExportUiState.Exporting(pct, label))
                        mainHandler.postDelayed(this, 250L)
                    }

                    Transformer.PROGRESS_STATE_WAITING_FOR_AVAILABILITY -> {
                        onStateChanged(ExportUiState.Exporting(2, "Preparing MediaCodec hardware encoder..."))
                        mainHandler.postDelayed(this, 250L)
                    }

                    Transformer.PROGRESS_STATE_UNAVAILABLE -> {
                        mainHandler.postDelayed(this, 300L)
                    }

                    Transformer.PROGRESS_STATE_NOT_STARTED -> {
                        // Transformation completed, errored, or cancelled.
                    }
                }
            }
        }
        progressRunnable = runnable
        mainHandler.postDelayed(runnable, 250L)
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    private fun verifyExportedMp4(file: File): VerifiedMp4Info {
        if (!file.exists() || file.length() <= 0L) {
            return VerifiedMp4Info(
                isPlayable = false,
                width = 0,
                height = 0,
                durationMs = 0L,
                hasVideo = false,
                hasAudio = false,
                errorReason = "Exported MP4 file is missing or empty."
            )
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
                ?.equals("yes", ignoreCase = true) == true
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                ?.equals("yes", ignoreCase = true) == true
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val (w, h) = if (rot == 90 || rot == 270) rawH to rawW else rawW to rawH

            if (!hasVideo || durationMs <= 0L) {
                VerifiedMp4Info(
                    isPlayable = false,
                    width = w,
                    height = h,
                    durationMs = durationMs,
                    hasVideo = hasVideo,
                    hasAudio = hasAudio,
                    errorReason = "Output MP4 contains no valid video stream."
                )
            } else {
                VerifiedMp4Info(
                    isPlayable = true,
                    width = w,
                    height = h,
                    durationMs = durationMs,
                    hasVideo = true,
                    hasAudio = hasAudio
                )
            }
        } catch (e: Exception) {
            VerifiedMp4Info(
                isPlayable = false,
                width = 0,
                height = 0,
                durationMs = 0L,
                hasVideo = false,
                hasAudio = false,
                errorReason = "Failed to verify exported MP4: ${e.localizedMessage ?: "Invalid container"}"
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun saveToGalleryMediaStore(file: File, displayName: String): Uri? {
        if (!file.exists()) return null
        return try {
            val resolver = context.contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/JarvisEditing")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(file).use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                val publicMovies = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    "JarvisEditing"
                )
                val destDir = if (publicMovies.exists() || publicMovies.mkdirs()) {
                    publicMovies
                } else {
                    context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: file.parentFile!!
                }
                val destFile = File(destDir, displayName)
                file.copyTo(destFile, overwrite = true)
                MediaScannerConnection.scanFile(
                    context.applicationContext,
                    arrayOf(destFile.absolutePath),
                    arrayOf("video/mp4"),
                    null
                )
                Uri.fromFile(destFile)
            }
        } catch (_: Exception) {
            null
        }
    }
}

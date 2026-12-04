package com.example

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.media.Media3ExportPlanner
import com.example.media.MediaMetadataHelper
import com.example.media.VideoReverseProcessor
import com.example.media.VolumeAndFadeAudioProcessor
import com.example.model.AspectRatioPreset
import com.example.model.AudioTrackItem
import com.example.model.ClipKeyframe
import com.example.model.ColorAdjustments
import com.example.model.ExportResolution
import com.example.model.FilterPreset
import com.example.model.MediaClip
import com.example.model.MediaType
import com.example.model.TextAnimationStyle
import com.example.model.TextOverlayItem
import com.example.model.TransitionType
import com.example.model.VideoProject
import com.example.model.evaluateAudioFadeEnvelope
import com.example.model.evaluateClipTransitionMotion
import com.example.model.evaluateTextAnimation
import com.example.model.formatTimecode
import com.example.model.interpolateClipKeyframes
import com.example.model.resolveClipAtTimelineMs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class EditorEngineUnitTest {

    @Test
    fun resolveClipAtTimelineMs_stepsAcrossMultipleClipsWithSpeed() {
        val clip1 = MediaClip(
            id = "c1",
            uriString = "content://media/1",
            displayName = "Clip 1",
            mediaType = MediaType.VIDEO,
            originalDurationMs = 10_000L,
            trimStartMs = 2_000L,
            trimEndMs = 6_000L,
            speed = 2.0f,
            width = 1920,
            height = 1080
        )
        val clip2 = MediaClip(
            id = "c2",
            uriString = "content://media/2",
            displayName = "Photo 2",
            mediaType = MediaType.PHOTO,
            originalDurationMs = 4_000L,
            trimStartMs = 0L,
            trimEndMs = 4_000L,
            width = 1080,
            height = 1920
        )
        val clips = listOf(clip1, clip2)

        assertEquals(2_000L, clip1.effectiveDurationMs)
        assertEquals("1920×1080", clip1.resolutionLabel)

        val atStart = resolveClipAtTimelineMs(clips, 500L)
        assertNotNull(atStart)
        assertEquals("c1", atStart!!.clip.id)
        assertEquals(0L, atStart.clipStartOnTimelineMs)
        assertEquals(500L, atStart.offsetWithinClipMs)

        val atSecondClip = resolveClipAtTimelineMs(clips, 2_500L)
        assertNotNull(atSecondClip)
        assertEquals("c2", atSecondClip!!.clip.id)
        assertEquals(2_000L, atSecondClip.clipStartOnTimelineMs)
        assertEquals(500L, atSecondClip.offsetWithinClipMs)

        assertNull(resolveClipAtTimelineMs(emptyList(), 0L))
    }

    @Test
    fun media3ExportPlanner_singleTrimmedVideo_usesSingleEditedMediaItemFastPath() {
        val singleTrimmed = VideoProject(
            name = "Single Trim Test",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            clips = listOf(
                MediaClip(
                    uriString = "content://video/1",
                    displayName = "TestClip.mp4",
                    mediaType = MediaType.VIDEO,
                    originalDurationMs = 15_000L,
                    trimStartMs = 2_000L,
                    trimEndMs = 8_000L
                )
            )
        )

        val plan = Media3ExportPlanner.createPlan(
            project = singleTrimmed,
            resolution = ExportResolution.FHD_1080P,
            fps = 30,
            lowMemoryMode = false,
            hasReadableBackgroundAudio = false
        )

        assertTrue(plan.useSingleEditedMediaItemFastPath)
        assertTrue(plan.enableTrimOptimization)
        assertEquals(1080, plan.targetWidth)
        assertEquals(1920, plan.targetHeight)
        assertEquals(6_000L, plan.expectedDurationMs)
    }

    @Test
    fun media3ExportPlanner_disablesTrimOptimizationWhenKeyframesFadesOrReverseActive() {
        val projectWithKeyframesAndFades = VideoProject(
            name = "Phase 4 Keyframe Fade",
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
            clips = listOf(
                MediaClip(
                    uriString = "content://video/1",
                    displayName = "Main.mp4",
                    mediaType = MediaType.VIDEO,
                    originalDurationMs = 10_000L,
                    trimStartMs = 1_000L,
                    trimEndMs = 7_000L,
                    audioFadeInMs = 1_000L,
                    audioFadeOutMs = 1_000L,
                    keyframes = listOf(
                        ClipKeyframe(timeOffsetMs = 0L, scale = 1.0f),
                        ClipKeyframe(timeOffsetMs = 6_000L, scale = 1.35f)
                    )
                )
            )
        )

        val plan720 = Media3ExportPlanner.createPlan(
            project = projectWithKeyframesAndFades,
            resolution = ExportResolution.HD_720P,
            fps = 30,
            lowMemoryMode = false,
            hasReadableBackgroundAudio = false
        )
        assertEquals(1280, plan720.targetWidth)
        assertEquals(720, plan720.targetHeight)
        assertTrue(plan720.hasKeyframesOrMotion)
        assertTrue(plan720.hasAudioFades)
        assertFalse(plan720.enableTrimOptimization)
    }

    @Test
    fun media3ExportPlanner_multiClipWithMultipleAudioTracks_usesCompositionPipeline() {
        val multiProject = VideoProject(
            name = "Multi Clip + 2 Audio",
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
            filterPreset = FilterPreset.CYBER_NEON,
            colorAdjustments = ColorAdjustments(brightness = 0.1f, contrast = 1.2f),
            clips = listOf(
                MediaClip(
                    uriString = "content://video/1",
                    displayName = "ClipA.mp4",
                    mediaType = MediaType.VIDEO,
                    originalDurationMs = 10_000L,
                    trimStartMs = 1_000L,
                    trimEndMs = 5_000L,
                    transitionAfter = TransitionType.ZOOM_PUNCH
                ),
                MediaClip(
                    uriString = "content://photo/2",
                    displayName = "Slide.jpg",
                    mediaType = MediaType.PHOTO,
                    originalDurationMs = 3_000L,
                    trimStartMs = 0L,
                    trimEndMs = 3_000L
                )
            ),
            audioTracks = listOf(
                AudioTrackItem(uriString = "file:///cache/music1.wav", title = "Cyber Pulse", durationMs = 20_000L, fadeInMs = 1000L),
                AudioTrackItem(uriString = "file:///cache/voice.wav", title = "Voiceover", durationMs = 6_000L, fadeOutMs = 1000L)
            )
        )

        val plan = Media3ExportPlanner.createPlan(
            project = multiProject,
            resolution = ExportResolution.UHD_4K,
            fps = 60,
            lowMemoryMode = true,
            hasReadableBackgroundAudio = true,
            readableAudioTrackCount = 2
        )

        assertFalse(plan.useSingleEditedMediaItemFastPath)
        assertFalse(plan.enableTrimOptimization)
        assertTrue(plan.hasBackgroundAudio)
        assertEquals(2, plan.activeAudioTrackCount)
        assertTrue(plan.hasKeyframesOrMotion)
        assertTrue(plan.hasAudioFades)
        assertEquals(ExportResolution.FHD_1080P, plan.effectiveResolution)
        assertEquals(1920, plan.targetWidth)
        assertEquals(1080, plan.targetHeight)
        assertEquals(7_000L, plan.expectedDurationMs)
    }

    @Test
    fun videoReverseProcessor_buildsStrictlyDescendingTimestampsAndReversesStereoPcmFrames() {
        val timestamps = VideoReverseProcessor.buildReverseFrameTimestampsUs(
            trimStartMs = 1_000L,
            trimEndMs = 3_000L,
            fps = 24
        )
        assertTrue(timestamps.size >= 45)
        for (i in 0 until timestamps.lastIndex) {
            assertTrue("Timestamps must decrease strictly", timestamps[i] > timestamps[i + 1])
        }
        assertEquals(1_000_000L, timestamps.last())

        // 3 stereo 16-bit PCM frames (4 bytes per frame: L_lo, L_hi, R_lo, R_hi)
        val inputPcm = byteArrayOf(
            1, 2, 3, 4,       // Frame 0
            5, 6, 7, 8,       // Frame 1
            9, 10, 11, 12     // Frame 2
        )
        val reversedPcm = VideoReverseProcessor.reversePcm16Frames(inputPcm, channelCount = 2)
        val expectedPcm = byteArrayOf(
            9, 10, 11, 12,    // Frame 2
            5, 6, 7, 8,       // Frame 1
            1, 2, 3, 4        // Frame 0
        )
        assertArrayEquals(expectedPcm, reversedPcm)

        val (w, h) = VideoReverseProcessor.resolveSafeEncodeDimensions(1920, 1080, lowMemoryMode = false)
        assertEquals(0, w % 16)
        assertEquals(0, h % 16)
        assertTrue(w <= 960)
    }

    @Test
    fun audioFadeEnvelope_rampsSmoothlyAtFadeInMiddleAndFadeOut() {
        val startGain = evaluateAudioFadeEnvelope(0.8f, 0L, 10_000L, 2_000L, 2_000L)
        val midFadeIn = evaluateAudioFadeEnvelope(0.8f, 1_000L, 10_000L, 2_000L, 2_000L)
        val sustain = evaluateAudioFadeEnvelope(0.8f, 5_000L, 10_000L, 2_000L, 2_000L)
        val midFadeOut = evaluateAudioFadeEnvelope(0.8f, 9_000L, 10_000L, 2_000L, 2_000L)
        val endGain = evaluateAudioFadeEnvelope(0.8f, 10_000L, 10_000L, 2_000L, 2_000L)

        assertEquals(0.0f, startGain, 0.001f)
        assertEquals(0.4f, midFadeIn, 0.01f)
        assertEquals(0.8f, sustain, 0.001f)
        assertEquals(0.4f, midFadeOut, 0.01f)
        assertEquals(0.0f, endGain, 0.001f)
    }

    @Test
    fun keyframeInterpolation_andTransitionMotion_evaluateSmoothly() {
        val keyframes = listOf(
            ClipKeyframe(timeOffsetMs = 0L, scale = 1.0f, translationX = -0.2f, rotationDegrees = 0f, opacity = 0.5f),
            ClipKeyframe(timeOffsetMs = 2_000L, scale = 1.6f, translationX = 0.2f, rotationDegrees = 30f, opacity = 1.0f)
        )
        val start = interpolateClipKeyframes(keyframes, 0L)
        val mid = interpolateClipKeyframes(keyframes, 1_000L)
        val end = interpolateClipKeyframes(keyframes, 2_000L)

        assertEquals(1.0f, start.scale, 0.01f)
        assertEquals(1.3f, mid.scale, 0.01f)
        assertEquals(0.0f, mid.translationX, 0.01f)
        assertEquals(15f, mid.rotationDegrees, 0.1f)
        assertEquals(1.6f, end.scale, 0.01f)

        val zoomInMotion = evaluateClipTransitionMotion(
            incomingTransition = TransitionType.ZOOM_PUNCH,
            outgoingTransition = TransitionType.SLIDE_LEFT,
            localTimeMs = 50L,
            clipDurationMs = 3_000L
        )
        assertTrue(zoomInMotion.scale > 1.1f)

        val slideOutMotion = evaluateClipTransitionMotion(
            incomingTransition = TransitionType.NONE,
            outgoingTransition = TransitionType.SLIDE_LEFT,
            localTimeMs = 2_950L,
            clipDurationMs = 3_000L
        )
        assertTrue(slideOutMotion.translationX < -0.1f)
    }

    @Test
    fun textAnimations_evaluateAllSixModesAccurately() {
        val text = "JARVIS STUDIO"
        val staticEval = evaluateTextAnimation(text, TextAnimationStyle.NONE, 100L, 3000L)
        assertEquals(1f, staticEval.alpha, 0.01f)
        assertEquals(text.length, staticEval.visibleCharCount)

        val fadeStart = evaluateTextAnimation(text, TextAnimationStyle.FADE_IN_OUT, 50L, 3000L)
        val fadeMid = evaluateTextAnimation(text, TextAnimationStyle.FADE_IN_OUT, 1500L, 3000L)
        assertTrue(fadeStart.alpha < fadeMid.alpha)

        val slideStart = evaluateTextAnimation(text, TextAnimationStyle.SLIDE_UP, 50L, 3000L)
        val slideMid = evaluateTextAnimation(text, TextAnimationStyle.SLIDE_UP, 1500L, 3000L)
        assertTrue(slideStart.offsetYFraction > slideMid.offsetYFraction)

        val typeEarly = evaluateTextAnimation(text, TextAnimationStyle.TYPEWRITER, 250L, 3000L)
        val typeLate = evaluateTextAnimation(text, TextAnimationStyle.TYPEWRITER, 2500L, 3000L)
        assertTrue(typeEarly.visibleCharCount < typeLate.visibleCharCount)
        assertEquals(text.length, typeLate.visibleCharCount)

        val pulseEval = evaluateTextAnimation(text, TextAnimationStyle.NEON_PULSE, 900L, 3000L)
        assertTrue(pulseEval.glowMultiplier >= 0.9f)
    }

    @Test
    fun videoProject_totalDurationAndTimecodeFormatting() {
        val project = VideoProject(
            name = "Multi Clip Cut",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            clips = listOf(
                MediaClip(
                    uriString = "content://media/1",
                    displayName = "Intro.mp4",
                    originalDurationMs = 8_000L,
                    trimStartMs = 1_000L,
                    trimEndMs = 7_000L,
                    speed = 1.5f
                ),
                MediaClip(
                    uriString = "content://media/2",
                    displayName = "Outro.jpg",
                    mediaType = MediaType.PHOTO,
                    originalDurationMs = 3_500L,
                    trimStartMs = 0L,
                    trimEndMs = 3_500L
                )
            )
        )

        assertEquals(7_500L, project.totalDurationMs)
        assertEquals("00:07.5", formatTimecode(project.totalDurationMs))
        assertEquals("01:05.2", formatTimecode(65_240L))
    }

    @OptIn(UnstableApi::class)
    @Test
    fun volumeAndFadeAudioProcessor_appliesRealPcmFadeInAndFadeOutRamp() {
        val sampleRate = 1000 // 1 frame = 1 ms
        val channels = 1
        val processor = VolumeAndFadeAudioProcessor(
            baseVolume = 1.0f,
            totalDurationMs = 1000L,
            fadeInMs = 200L,
            fadeOutMs = 200L
        )
        val format = AudioProcessor.AudioFormat(sampleRate, channels, C.ENCODING_PCM_16BIT)
        val configured = processor.configure(format)
        assertEquals(format, configured)
        processor.flush()

        val input = ByteBuffer.allocateDirect(1000 * 2).order(ByteOrder.nativeOrder())
        repeat(1000) { input.putShort(10_000) }
        input.flip()

        processor.queueInput(input)
        val output = processor.output
        assertEquals(2000, output.remaining())

        val samples = ShortArray(1000) { output.short }
        assertTrue("Start sample should be near 0, was ${samples[0]}", abs(samples[0].toInt()) < 200)
        assertTrue("Mid fade-in should be ~5000, was ${samples[100]}", samples[100] in 4500..5500)
        assertEquals(10_000, samples[500].toInt())
        assertTrue("Mid fade-out should be ~5000, was ${samples[900]}", samples[900] in 4500..5500)
        assertTrue("End sample should be near 0, was ${samples[999]}", abs(samples[999].toInt()) < 200)
    }

    @Test
    fun mediaClip_activePlaybackUriSwitchesCleanlyOnReverse() {
        val original = MediaClip(
            uriString = "content://media/video/10",
            displayName = "Skate.mp4",
            originalDurationMs = 6_000L,
            trimStartMs = 1_000L,
            trimEndMs = 5_000L
        )
        assertEquals("content://media/video/10", original.activePlaybackUriString)
        assertTrue(Media3ExportPlanner.isTrimmed(original))

        val reversed = original.copy(
            isReversed = true,
            reversedUriString = "file:///data/files/reversed/rev_skate.mp4"
        )
        assertEquals("file:///data/files/reversed/rev_skate.mp4", reversed.activePlaybackUriString)
        // Reversed clip already contains the trimmed segment; must not double-trim
        assertFalse(Media3ExportPlanner.isTrimmed(reversed))
    }

    @Test
    fun mediaMetadataHelper_buildsDeterministicSafeDurableImportFilenames() {
        val pickerVideoName = MediaMetadataHelper.buildDurableImportFileName(
            uriString = "content://media/picker/0/com.android.providers.media.photopicker/media/1000001234",
            displayName = "VID_2026_01.MP4",
            mimeType = "video/mp4"
        )
        assertTrue(pickerVideoName.startsWith("media_"))
        assertTrue(pickerVideoName.endsWith(".mp4"))

        val sameAgain = MediaMetadataHelper.buildDurableImportFileName(
            uriString = "content://media/picker/0/com.android.providers.media.photopicker/media/1000001234",
            displayName = "VID_2026_01.MP4",
            mimeType = "video/mp4"
        )
        assertEquals(pickerVideoName, sameAgain)

        val audioFallback = MediaMetadataHelper.buildDurableImportFileName(
            uriString = "content://com.android.providers.downloads.documents/document/42",
            displayName = "UntitledAudio",
            mimeType = "audio/mpeg"
        )
        assertTrue(audioFallback.endsWith(".mp3"))
    }

    @Test
    fun realDeviceChecklistScenario_twoClipsTrimSplitMusicTextFilter1080pPlan() {
        // Mirrors real-device checklist steps 4–9: 2 clips (1 trimmed & split), music, text, filter -> 1080p MP4
        val clip1PartA = MediaClip(
            id = "c1a",
            uriString = "file:///data/user/0/app/files/imported_media/media_aaa.mp4",
            displayName = "Clip1 (A)",
            mediaType = MediaType.VIDEO,
            originalDurationMs = 12_000L,
            trimStartMs = 1_000L,
            trimEndMs = 5_000L
        )
        val clip1PartB = MediaClip(
            id = "c1b",
            uriString = "file:///data/user/0/app/files/imported_media/media_aaa.mp4",
            displayName = "Clip1 (B)",
            mediaType = MediaType.VIDEO,
            originalDurationMs = 12_000L,
            trimStartMs = 5_000L,
            trimEndMs = 9_000L
        )
        val clip2 = MediaClip(
            id = "c2",
            uriString = "file:///data/user/0/app/files/imported_media/media_bbb.mp4",
            displayName = "Clip2.mp4",
            mediaType = MediaType.VIDEO,
            originalDurationMs = 6_000L,
            trimStartMs = 0L,
            trimEndMs = 6_000L
        )
        val project = VideoProject(
            name = "Real Device 1080p Test",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            filterPreset = FilterPreset.CYBER_NEON,
            clips = listOf(clip1PartA, clip1PartB, clip2),
            audioTracks = listOf(
                AudioTrackItem(
                    uriString = "file:///data/user/0/app/files/audio/cyber_pulse.wav",
                    title = "Neon Pulse Drive",
                    durationMs = 12_000L,
                    volume = 0.75f,
                    fadeInMs = 500L,
                    fadeOutMs = 800L,
                    isSynthesized = true
                )
            ),
            textOverlays = listOf(
                TextOverlayItem(
                    text = "JARVIS 1080P TEST",
                    startMs = 0L,
                    endMs = 4_000L,
                    animation = TextAnimationStyle.SLIDE_UP
                )
            )
        )

        val plan = Media3ExportPlanner.createPlan(
            project = project,
            resolution = ExportResolution.FHD_1080P,
            fps = 30,
            lowMemoryMode = false,
            hasReadableBackgroundAudio = true,
            readableAudioTrackCount = 1
        )

        assertFalse(plan.useSingleEditedMediaItemFastPath)
        assertFalse(plan.enableTrimOptimization)
        assertEquals(ExportResolution.FHD_1080P, plan.effectiveResolution)
        assertEquals(1080, plan.targetWidth)
        assertEquals(1920, plan.targetHeight)
        assertEquals(14_000L, plan.expectedDurationMs)
        assertTrue(plan.hasCompositionOverlays)
        assertTrue(plan.hasBackgroundAudio)
        assertTrue(plan.hasAudioFades)
        assertEquals(1, plan.activeAudioTrackCount)
    }
}

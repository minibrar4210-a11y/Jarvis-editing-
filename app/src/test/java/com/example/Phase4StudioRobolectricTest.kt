package com.example

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.data.local.ProjectJsonCodec
import com.example.media.KeyframeAndTransitionMatrixTransformation
import com.example.media.VolumeAndFadeAudioProcessor
import com.example.model.AspectRatioPreset
import com.example.model.AudioTrackItem
import com.example.model.ClipKeyframe
import com.example.model.ExportResolution
import com.example.model.FilterPreset
import com.example.model.MediaClip
import com.example.model.MediaType
import com.example.model.TextAnimationStyle
import com.example.model.TextOverlayItem
import com.example.model.TransitionType
import com.example.model.VideoProject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4StudioRobolectricTest {

    @OptIn(UnstableApi::class)
    @Test
    fun volumeAndFadeAudioProcessor_appliesRealPcmFadeInAndFadeOutRamp() {
        val sampleRate = 1000 // 1 frame = 1 ms for exact deterministic math
        val channels = 1
        val totalMs = 1000L
        val processor = VolumeAndFadeAudioProcessor(
            baseVolume = 1.0f,
            totalDurationMs = totalMs,
            fadeInMs = 200L,
            fadeOutMs = 200L
        )
        val format = AudioProcessor.AudioFormat(sampleRate, channels, C.ENCODING_PCM_16BIT)
        val configured = processor.configure(format)
        assertEquals(format, configured)
        processor.flush()

        // Feed 1000 frames (1 second) of constant amplitude 10,000
        val input = ByteBuffer.allocateDirect(1000 * 2).order(ByteOrder.nativeOrder())
        repeat(1000) { input.putShort(10_000) }
        input.flip()

        processor.queueInput(input)
        val output = processor.output
        assertEquals(2000, output.remaining())

        val samples = ShortArray(1000) { output.short }
        // Frame 0 (0ms): fade-in start -> ~0
        assertTrue("Start sample should be near 0, was ${samples[0]}", abs(samples[0].toInt()) < 200)
        // Frame 100 (100ms): halfway through 200ms fade-in -> ~5000
        assertTrue("Mid fade-in should be ~5000, was ${samples[100]}", samples[100] in 4500..5500)
        // Frame 500 (500ms): full sustain -> 10000
        assertEquals(10_000, samples[500].toInt())
        // Frame 900 (900ms): halfway through 200ms fade-out -> ~5000
        assertTrue("Mid fade-out should be ~5000, was ${samples[900]}", samples[900] in 4500..5500)
        // Frame 999 (999ms): near silence -> < 200
        assertTrue("End sample should be near 0, was ${samples[999]}", abs(samples[999].toInt()) < 200)
    }

    @OptIn(UnstableApi::class)
    @Test
    fun keyframeAndTransitionMatrixTransformation_producesNonIdentityNdcTransform() {
        val transform = KeyframeAndTransitionMatrixTransformation(
            keyframes = listOf(
                ClipKeyframe(timeOffsetMs = 0L, scale = 1.0f, translationX = 0f, rotationDegrees = 0f),
                ClipKeyframe(timeOffsetMs = 2_000L, scale = 1.5f, translationX = 0.25f, rotationDegrees = 0f)
            ),
            incomingTransition = TransitionType.NONE,
            outgoingTransition = TransitionType.NONE,
            clipDurationMs = 2_000L
        )

        val endMatrix = transform.getMatrix(2_000_000L)
        val values = FloatArray(9)
        endMatrix.getValues(values)
        assertEquals(1.5f, values[android.graphics.Matrix.MSCALE_X], 0.02f)
        assertEquals(1.5f, values[android.graphics.Matrix.MSCALE_Y], 0.02f)
        // tx = 0.25 -> OpenGL NDC translateX = 0.25 * 2 = 0.5
        assertEquals(0.5f, values[android.graphics.Matrix.MTRANS_X], 0.02f)
    }

    @Test
    fun projectJsonCodec_roundTripsAllPhase4FieldsLosslessly() {
        val original = VideoProject(
            id = "proj-phase4-1",
            name = "Phase 4 Master Edit",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetFps = 30,
            targetResolution = ExportResolution.FHD_1080P,
            filterPreset = FilterPreset.SYNTHWAVE,
            clips = listOf(
                MediaClip(
                    id = "clip-1",
                    uriString = "content://media/video/1",
                    displayName = "Hero.mp4",
                    mediaType = MediaType.VIDEO,
                    originalDurationMs = 8_000L,
                    trimStartMs = 1_000L,
                    trimEndMs = 6_000L,
                    speed = 1.5f,
                    isReversed = true,
                    reversedUriString = "file:///data/files/reversed/rev_clip1.mp4",
                    volume = 0.85f,
                    audioFadeInMs = 1_000L,
                    audioFadeOutMs = 1_500L,
                    keyframes = listOf(
                        ClipKeyframe(id = "kf1", timeOffsetMs = 0L, scale = 1.0f, translationX = -0.1f, rotationDegrees = -5f, opacity = 0.8f),
                        ClipKeyframe(id = "kf2", timeOffsetMs = 2_500L, scale = 1.4f, translationX = 0.15f, rotationDegrees = 10f, opacity = 1.0f)
                    ),
                    transitionAfter = TransitionType.ZOOM_PUNCH
                )
            ),
            audioTracks = listOf(
                AudioTrackItem(
                    id = "aud-1",
                    uriString = "file:///cache/synth.wav",
                    title = "Neon Drive",
                    durationMs = 15_000L,
                    volume = 0.7f,
                    fadeInMs = 2_000L,
                    fadeOutMs = 3_000L
                )
            ),
            textOverlays = listOf(
                TextOverlayItem(
                    id = "txt-1",
                    text = "JARVIS ONLINE",
                    animation = TextAnimationStyle.TYPEWRITER,
                    startMs = 0L,
                    endMs = 3_500L
                )
            )
        )

        val json = ProjectJsonCodec.encode(original)
        val decoded = ProjectJsonCodec.decode(json)

        assertNotNull(decoded)
        val nonNullDecoded = requireNotNull(decoded)
        assertEquals(original.id, nonNullDecoded.id)
        val clip = nonNullDecoded.clips.single()
        assertTrue(clip.isReversed)
        assertEquals("file:///data/files/reversed/rev_clip1.mp4", clip.reversedUriString)
        assertEquals("file:///data/files/reversed/rev_clip1.mp4", clip.activePlaybackUriString)
        assertEquals(1_000L, clip.audioFadeInMs)
        assertEquals(1_500L, clip.audioFadeOutMs)
        assertEquals(2, clip.keyframes.size)
        assertEquals(1.4f, clip.keyframes[1].scale, 0.001f)
        assertEquals(10f, clip.keyframes[1].rotationDegrees, 0.001f)

        val audio = decoded.audioTracks.single()
        assertEquals(2_000L, audio.fadeInMs)
        assertEquals(3_000L, audio.fadeOutMs)

        val text = decoded.textOverlays.single()
        assertEquals(TextAnimationStyle.TYPEWRITER, text.animation)
    }
}

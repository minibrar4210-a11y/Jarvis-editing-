package com.example.media

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.model.AudioTrackItem
import com.example.model.ColorAdjustments
import com.example.model.FilterPreset
import com.example.model.MediaClip
import com.example.model.MediaType
import com.example.model.evaluateAudioFadeEnvelope

/**
 * Dedicated Media3 ExoPlayer playback controller for real-time editor preview.
 * Strictly separated from Media3 Transformer export logic in [VideoExportEngine].
 */
@OptIn(UnstableApi::class)
class VideoPreviewController(context: Context) {

    val videoPlayer: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build().apply {
        repeatMode = Player.REPEAT_MODE_OFF
    }

    val musicPlayer: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build().apply {
        repeatMode = Player.REPEAT_MODE_ONE
    }

    private var loadedClipSignature: String? = null
    private var loadedAudioSignature: String? = null

    fun setVideoErrorListener(onError: (String) -> Unit): Player.Listener {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                onError(error.localizedMessage ?: "Unable to preview this video clip.")
            }
        }
        videoPlayer.addListener(listener)
        return listener
    }

    fun removeVideoListener(listener: Player.Listener) {
        videoPlayer.removeListener(listener)
    }

    /**
     * Loads the active video clip (original or pre-rendered reversed file) with Media3
     * ClippingConfiguration matching its trim range, seeks to the current timeline offset,
     * and applies live color-grading effects.
     */
    fun bindVideoClip(
        clip: MediaClip?,
        offsetWithinClipMs: Long,
        filterPreset: FilterPreset,
        colorAdjustments: ColorAdjustments,
        shouldPlay: Boolean
    ) {
        if (clip == null || clip.mediaType != MediaType.VIDEO) {
            loadedClipSignature = null
            videoPlayer.pause()
            videoPlayer.clearMediaItems()
            return
        }

        val usingReversedFile = clip.isReversed && !clip.reversedUriString.isNullOrBlank()
        val playbackUri = clip.activePlaybackUriString
        val safeStart = clip.trimStartMs.coerceAtLeast(0L)
        val safeEnd = clip.trimEndMs.coerceAtLeast(safeStart + 300L)
        val signature = "${clip.id}|$playbackUri|$usingReversedFile|$safeStart|$safeEnd"

        if (signature != loadedClipSignature) {
            loadedClipSignature = signature
            val itemBuilder = MediaItem.Builder().setUri(Uri.parse(playbackUri))
            if (!usingReversedFile) {
                itemBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(safeStart)
                        .setEndPositionMs(safeEnd)
                        .build()
                )
            }
            val item = itemBuilder.build()

            val speed = clip.speed.coerceIn(0.25f, 4f)
            val sourceOffset = (offsetWithinClipMs * speed).toLong()
            val maxSourceDur = (safeEnd - safeStart).coerceAtLeast(300L)

            videoPlayer.setMediaItem(item)
            videoPlayer.setVideoEffects(buildMedia3ColorEffects(filterPreset, colorAdjustments))
            videoPlayer.playbackParameters = PlaybackParameters(speed)
            videoPlayer.volume = evaluateAudioFadeEnvelope(
                baseVolume = clip.volume,
                positionMs = offsetWithinClipMs,
                totalDurationMs = clip.effectiveDurationMs,
                fadeInMs = clip.audioFadeInMs,
                fadeOutMs = clip.audioFadeOutMs
            ).coerceIn(0f, 1f)
            videoPlayer.prepare()
            videoPlayer.seekTo(sourceOffset.coerceIn(0L, (maxSourceDur - 50L).coerceAtLeast(0L)))
        }

        if (shouldPlay) {
            videoPlayer.play()
        } else {
            videoPlayer.pause()
        }
    }

    /**
     * Modulates live ExoPlayer volume smoothly in real time to reflect clip & music Fade In / Fade Out.
     */
    fun applyRealtimeAudioEnvelopes(
        activeClip: MediaClip?,
        offsetWithinClipMs: Long,
        audioTrack: AudioTrackItem?,
        playheadMs: Long,
        totalTimelineMs: Long
    ) {
        if (activeClip != null && activeClip.mediaType == MediaType.VIDEO) {
            val clipGain = evaluateAudioFadeEnvelope(
                baseVolume = activeClip.volume,
                positionMs = offsetWithinClipMs,
                totalDurationMs = activeClip.effectiveDurationMs.coerceAtLeast(300L),
                fadeInMs = activeClip.audioFadeInMs,
                fadeOutMs = activeClip.audioFadeOutMs
            ).coerceIn(0f, 1f)
            videoPlayer.volume = clipGain
        }
        if (audioTrack != null && !audioTrack.muted) {
            val trackGain = evaluateAudioFadeEnvelope(
                baseVolume = audioTrack.volume,
                positionMs = playheadMs,
                totalDurationMs = totalTimelineMs.coerceAtLeast(300L),
                fadeInMs = audioTrack.fadeInMs,
                fadeOutMs = audioTrack.fadeOutMs
            ).coerceIn(0f, 1f)
            musicPlayer.volume = trackGain
        }
    }

    /**
     * Applies live Media3 GL video effects (brightness, contrast, saturation, grayscale)
     * directly on ExoPlayer while preserving playback position.
     */
    fun applyLiveColorEffects(
        clip: MediaClip?,
        filterPreset: FilterPreset,
        colorAdjustments: ColorAdjustments,
        shouldPlay: Boolean
    ) {
        if (clip == null || clip.mediaType != MediaType.VIDEO) return
        val resumePos = videoPlayer.currentPosition.coerceAtLeast(0L)
        videoPlayer.setVideoEffects(buildMedia3ColorEffects(filterPreset, colorAdjustments))
        videoPlayer.prepare()
        videoPlayer.seekTo(resumePos)
        if (shouldPlay) videoPlayer.play() else videoPlayer.pause()
    }

    fun updateClipPlaybackParams(clip: MediaClip?) {
        val speed = clip?.speed?.coerceIn(0.25f, 4f) ?: 1f
        videoPlayer.playbackParameters = PlaybackParameters(speed)
        videoPlayer.volume = clip?.volume?.coerceIn(0f, 1f) ?: 1f
    }

    fun bindBackgroundAudio(
        audioTrack: AudioTrackItem?,
        playheadMs: Long,
        shouldPlay: Boolean
    ) {
        if (audioTrack == null || audioTrack.muted || audioTrack.uriString.isBlank()) {
            loadedAudioSignature = null
            musicPlayer.pause()
            musicPlayer.clearMediaItems()
            return
        }

        val signature = "${audioTrack.id}|${audioTrack.uriString}"
        if (signature != loadedAudioSignature) {
            loadedAudioSignature = signature
            musicPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(audioTrack.uriString)))
            musicPlayer.prepare()
            val dur = audioTrack.durationMs.coerceAtLeast(1000L)
            musicPlayer.seekTo(playheadMs.coerceAtLeast(0L) % dur)
        }
        musicPlayer.volume = audioTrack.volume.coerceIn(0f, 1f)
        if (shouldPlay) musicPlayer.play() else musicPlayer.pause()
    }

    fun updateBackgroundAudioVolume(audioTrack: AudioTrackItem?) {
        if (audioTrack != null && !audioTrack.muted) {
            musicPlayer.volume = audioTrack.volume.coerceIn(0f, 1f)
        }
    }

    fun seekVideoWithinActiveClip(offsetWithinClipMs: Long, speed: Float) {
        val sourceOffset = (offsetWithinClipMs * speed.coerceIn(0.25f, 4f)).toLong().coerceAtLeast(0L)
        videoPlayer.seekTo(sourceOffset)
    }

    fun seekBackgroundAudio(timelineMs: Long, audioTrack: AudioTrackItem?) {
        if (audioTrack != null && !audioTrack.muted) {
            val dur = audioTrack.durationMs.coerceAtLeast(1000L)
            musicPlayer.seekTo(timelineMs.coerceAtLeast(0L) % dur)
        }
    }

    fun pauseAll() {
        videoPlayer.pause()
        musicPlayer.pause()
    }

    fun resetToStart() {
        videoPlayer.pause()
        videoPlayer.seekTo(0L)
        musicPlayer.pause()
        musicPlayer.seekTo(0L)
    }

    fun isVideoReadyAndPlaying(): Boolean =
        videoPlayer.playbackState == Player.STATE_READY && videoPlayer.isPlaying

    fun ensureVideoPlayingIfReady() {
        if (videoPlayer.playbackState == Player.STATE_READY && !videoPlayer.isPlaying) {
            videoPlayer.play()
        }
    }

    fun currentVideoPositionMs(): Long = videoPlayer.currentPosition.coerceAtLeast(0L)

    fun release() {
        loadedClipSignature = null
        loadedAudioSignature = null
        videoPlayer.release()
        musicPlayer.release()
    }
}

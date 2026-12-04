package com.example.model

import java.util.UUID

enum class MediaType { VIDEO, PHOTO }

enum class AspectRatioPreset(
    val id: String,
    val label: String,
    val ratio: Float,
    val width: Int,
    val height: Int,
    val platformHint: String
) {
    PORTRAIT_9_16("9:16", "9:16", 9f / 16f, 1080, 1920, "Reels / Shorts / TikTok"),
    LANDSCAPE_16_9("16:9", "16:9", 16f / 9f, 1920, 1080, "YouTube / Cinema"),
    SQUARE_1_1("1:1", "1:1", 1f, 1080, 1080, "Feed / Promo");

    companion object {
        fun fromId(id: String): AspectRatioPreset =
            entries.firstOrNull { it.id == id } ?: PORTRAIT_9_16
    }
}

enum class FilterPreset(
    val id: String,
    val displayName: String,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val tintHex: Long = 0x00000000
) {
    ORIGINAL("original", "Original", 0f, 1f, 1f),
    CYBER_NEON("cyber_neon", "Cyber Neon", 0.04f, 1.28f, 1.45f, 0x2200E5FF),
    OBSIDIAN_NOIR("obsidian_noir", "Obsidian Noir", -0.05f, 1.35f, 0.0f),
    ELECTRIC_TEAL("electric_teal", "Electric Teal", 0.02f, 1.18f, 1.25f, 0x2200B4D8),
    SYNTHWAVE("synthwave", "Synthwave", 0.05f, 1.22f, 1.50f, 0x289B5DE5),
    WARM_CINEMA("warm_cinema", "Warm Cinema", 0.03f, 1.12f, 1.15f, 0x20FF8C42),
    HIGH_CONTRAST("high_contrast", "Punch HDR", 0.02f, 1.42f, 1.28f),
    VAPOR_MINT("vapor_mint", "Vapor Mint", 0.04f, 1.10f, 1.20f, 0x2000F5A0);

    companion object {
        fun fromId(id: String): FilterPreset =
            entries.firstOrNull { it.id == id } ?: ORIGINAL
    }
}

enum class TransitionType(val id: String, val displayName: String, val durationMs: Long) {
    NONE("none", "Cut", 0L),
    CROSS_DISSOLVE("cross_dissolve", "Dissolve", 500L),
    NEON_FLASH("neon_flash", "Neon Flash", 400L),
    ZOOM_PUNCH("zoom_punch", "Zoom Punch", 350L),
    GLITCH_CUT("glitch_cut", "Glitch Cut", 300L),
    SLIDE_LEFT("slide_left", "Hyper Slide", 450L);

    companion object {
        fun fromId(id: String): TransitionType =
            entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class ExportResolution(val id: String, val label: String, val shortEdge: Int, val bitrateMbps: Int) {
    HD_720P("720p", "720p HD", 720, 6),
    FHD_1080P("1080p", "1080p Full HD", 1080, 14),
    UHD_4K("4k", "4K Ultra HD", 2160, 35);

    companion object {
        fun fromId(id: String): ExportResolution =
            entries.firstOrNull { it.id == id } ?: FHD_1080P
    }
}

enum class CropMode(val id: String, val label: String) {
    FIT("fit", "Fit"),
    FILL("fill", "Fill"),
    CINEMA_21_9("21_9", "21:9"),
    CENTER_ZOOM("zoom", "1.2x");

    companion object {
        fun fromId(id: String): CropMode =
            entries.firstOrNull { it.id == id } ?: FIT
    }
}

data class ColorAdjustments(
    val brightness: Float = 0f,   // -0.5f .. 0.5f
    val contrast: Float = 1f,     // 0.5f .. 1.8f
    val saturation: Float = 1f    // 0f .. 2f
)

enum class TextAnimationStyle(val id: String, val displayName: String) {
    NONE("none", "Static"),
    FADE_IN_OUT("fade", "Fade"),
    SLIDE_UP("slide_up", "Slide Up"),
    ZOOM_POP("zoom_pop", "Zoom Pop"),
    TYPEWRITER("typewriter", "Typewriter"),
    NEON_PULSE("neon_pulse", "Neon Pulse");

    companion object {
        fun fromId(id: String): TextAnimationStyle =
            entries.firstOrNull { it.id == id } ?: NONE
    }
}

data class ClipKeyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeOffsetMs: Long,
    val scale: Float = 1.0f,
    val translationX: Float = 0f,
    val translationY: Float = 0f,
    val rotationDegrees: Float = 0f,
    val opacity: Float = 1.0f
)

data class EvaluatedKeyframeTransform(
    val scale: Float = 1.0f,
    val translationX: Float = 0f,
    val translationY: Float = 0f,
    val rotationDegrees: Float = 0f,
    val opacity: Float = 1.0f
)

data class EvaluatedTextAnimation(
    val alpha: Float = 1f,
    val scale: Float = 1f,
    val offsetYFraction: Float = 0f,
    val visibleCharCount: Int = Int.MAX_VALUE,
    val glowMultiplier: Float = 1f
)

fun interpolateClipKeyframes(
    keyframes: List<ClipKeyframe>,
    localTimeMs: Long
): EvaluatedKeyframeTransform {
    if (keyframes.isEmpty()) return EvaluatedKeyframeTransform()
    val sorted = keyframes.sortedBy { it.timeOffsetMs }
    val safeTime = localTimeMs.coerceAtLeast(0L)
    if (sorted.size == 1 || safeTime <= sorted.first().timeOffsetMs) {
        val k = sorted.first()
        return EvaluatedKeyframeTransform(k.scale, k.translationX, k.translationY, k.rotationDegrees, k.opacity)
    }
    if (safeTime >= sorted.last().timeOffsetMs) {
        val k = sorted.last()
        return EvaluatedKeyframeTransform(k.scale, k.translationX, k.translationY, k.rotationDegrees, k.opacity)
    }
    var prev = sorted.first()
    var next = sorted.last()
    for (i in 0 until sorted.lastIndex) {
        if (safeTime >= sorted[i].timeOffsetMs && safeTime <= sorted[i + 1].timeOffsetMs) {
            prev = sorted[i]
            next = sorted[i + 1]
            break
        }
    }
    val span = (next.timeOffsetMs - prev.timeOffsetMs).coerceAtLeast(1L)
    val linearT = ((safeTime - prev.timeOffsetMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    // Smoothstep ease-in-out cubic interpolation
    val t = linearT * linearT * (3f - 2f * linearT)
    fun lerp(a: Float, b: Float) = a + (b - a) * t
    return EvaluatedKeyframeTransform(
        scale = lerp(prev.scale, next.scale).coerceIn(0.4f, 3.0f),
        translationX = lerp(prev.translationX, next.translationX).coerceIn(-0.8f, 0.8f),
        translationY = lerp(prev.translationY, next.translationY).coerceIn(-0.8f, 0.8f),
        rotationDegrees = lerp(prev.rotationDegrees, next.rotationDegrees),
        opacity = lerp(prev.opacity, next.opacity).coerceIn(0.05f, 1.0f)
    )
}

fun evaluateAudioFadeEnvelope(
    baseVolume: Float,
    positionMs: Long,
    totalDurationMs: Long,
    fadeInMs: Long,
    fadeOutMs: Long
): Float {
    val clampedBase = baseVolume.coerceIn(0f, 2f)
    if (clampedBase <= 0.001f || totalDurationMs <= 0L) return 0f
    val pos = positionMs.coerceIn(0L, totalDurationMs)
    val safeFadeIn = fadeInMs.coerceIn(0L, totalDurationMs)
    val safeFadeOut = fadeOutMs.coerceIn(0L, totalDurationMs)

    var multiplier = 1.0f
    if (safeFadeIn > 0L && pos < safeFadeIn) {
        multiplier = minOf(multiplier, (pos.toFloat() / safeFadeIn.toFloat()).coerceIn(0f, 1f))
    }
    val fadeOutStart = (totalDurationMs - safeFadeOut).coerceAtLeast(0L)
    if (safeFadeOut > 0L && pos > fadeOutStart) {
        val remaining = (totalDurationMs - pos).coerceAtLeast(0L)
        multiplier = minOf(multiplier, (remaining.toFloat() / safeFadeOut.toFloat()).coerceIn(0f, 1f))
    }
    return (clampedBase * multiplier).coerceIn(0f, 2f)
}

fun evaluateTextAnimation(
    text: String,
    style: TextAnimationStyle,
    localMs: Long,
    durationMs: Long
): EvaluatedTextAnimation {
    val safeDur = durationMs.coerceAtLeast(300L)
    val t = localMs.coerceIn(0L, safeDur)
    val enterDur = minOf(550L, safeDur / 3L).coerceAtLeast(150L)
    val exitDur = minOf(450L, safeDur / 3L).coerceAtLeast(150L)
    val enterProgress = (t.toFloat() / enterDur.toFloat()).coerceIn(0f, 1f)
    val exitProgress = ((safeDur - t).toFloat() / exitDur.toFloat()).coerceIn(0f, 1f)
    val easeOut = 1f - (1f - enterProgress) * (1f - enterProgress)

    return when (style) {
        TextAnimationStyle.NONE -> EvaluatedTextAnimation(visibleCharCount = text.length)
        TextAnimationStyle.FADE_IN_OUT -> EvaluatedTextAnimation(
            alpha = minOf(enterProgress, exitProgress).coerceIn(0.05f, 1f),
            visibleCharCount = text.length
        )
        TextAnimationStyle.SLIDE_UP -> EvaluatedTextAnimation(
            alpha = minOf(enterProgress, exitProgress).coerceIn(0.05f, 1f),
            offsetYFraction = (1f - easeOut) * 0.08f,
            visibleCharCount = text.length
        )
        TextAnimationStyle.ZOOM_POP -> {
            val overshoot = if (enterProgress < 1f) {
                0.6f + 0.48f * easeOut
            } else {
                1.0f
            }
            EvaluatedTextAnimation(
                alpha = minOf(enterProgress, exitProgress).coerceIn(0.05f, 1f),
                scale = overshoot.coerceIn(0.55f, 1.15f),
                visibleCharCount = text.length
            )
        }
        TextAnimationStyle.TYPEWRITER -> {
            val typeDur = (safeDur * 0.65f).coerceIn(400f, 2400f)
            val charFraction = (t.toFloat() / typeDur).coerceIn(0.08f, 1f)
            val count = (text.length * charFraction).toInt().coerceIn(1, text.length.coerceAtLeast(1))
            EvaluatedTextAnimation(
                alpha = exitProgress.coerceIn(0.1f, 1f),
                visibleCharCount = count
            )
        }
        TextAnimationStyle.NEON_PULSE -> {
            val wave = kotlin.math.sin((t / 180.0)).toFloat()
            EvaluatedTextAnimation(
                alpha = minOf(enterProgress, exitProgress).coerceIn(0.1f, 1f),
                scale = 1.0f + wave * 0.04f,
                visibleCharCount = text.length,
                glowMultiplier = 1.0f + (wave + 1f) * 0.35f
            )
        }
    }
}

fun evaluateClipTransitionMotion(
    incomingTransition: TransitionType,
    outgoingTransition: TransitionType,
    localTimeMs: Long,
    clipDurationMs: Long
): EvaluatedKeyframeTransform {
    var scale = 1.0f
    var tx = 0f
    var ty = 0f
    var opacity = 1.0f

    if (incomingTransition != TransitionType.NONE && incomingTransition.durationMs > 0L) {
        val half = (incomingTransition.durationMs / 2L).coerceAtLeast(100L)
        if (localTimeMs in 0L until half) {
            val p = 1f - (localTimeMs.toFloat() / half.toFloat())
            when (incomingTransition) {
                TransitionType.ZOOM_PUNCH -> scale *= (1f + 0.28f * p)
                TransitionType.SLIDE_LEFT -> tx += 0.35f * p
                TransitionType.GLITCH_CUT -> {
                    tx += if ((localTimeMs / 40L) % 2L == 0L) 0.03f * p else -0.03f * p
                    ty += -0.015f * p
                }
                TransitionType.CROSS_DISSOLVE -> opacity *= (1f - 0.65f * p)
                else -> Unit
            }
        }
    }

    if (outgoingTransition != TransitionType.NONE && outgoingTransition.durationMs > 0L && clipDurationMs > 0L) {
        val half = (outgoingTransition.durationMs / 2L).coerceAtLeast(100L)
        val remaining = (clipDurationMs - localTimeMs).coerceAtLeast(0L)
        if (remaining in 0L until half) {
            val p = 1f - (remaining.toFloat() / half.toFloat())
            when (outgoingTransition) {
                TransitionType.ZOOM_PUNCH -> scale *= (1f + 0.25f * p)
                TransitionType.SLIDE_LEFT -> tx -= 0.35f * p
                TransitionType.GLITCH_CUT -> {
                    tx += if ((localTimeMs / 40L) % 2L == 0L) -0.03f * p else 0.03f * p
                    ty += 0.015f * p
                }
                TransitionType.CROSS_DISSOLVE -> opacity *= (1f - 0.65f * p)
                else -> Unit
            }
        }
    }

    return EvaluatedKeyframeTransform(
        scale = scale,
        translationX = tx,
        translationY = ty,
        rotationDegrees = 0f,
        opacity = opacity.coerceIn(0.1f, 1f)
    )
}

data class MediaClip(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val displayName: String,
    val mediaType: MediaType = MediaType.VIDEO,
    val originalDurationMs: Long = 5000L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 5000L,
    val width: Int = 0,
    val height: Int = 0,
    val thumbnailPath: String? = null,
    val speed: Float = 1.0f,
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val cropMode: CropMode = CropMode.FIT,
    val isReversed: Boolean = false,
    val reversedUriString: String? = null,
    val volume: Float = 1.0f,
    val audioFadeInMs: Long = 0L,
    val audioFadeOutMs: Long = 0L,
    val keyframes: List<ClipKeyframe> = emptyList(),
    val transitionAfter: TransitionType = TransitionType.NONE
) {
    val activePlaybackUriString: String
        get() = if (isReversed && !reversedUriString.isNullOrBlank()) reversedUriString else uriString

    val effectiveDurationMs: Long
        get() = (((trimEndMs - trimStartMs).coerceAtLeast(300L)) / speed.coerceIn(0.25f, 4f)).toLong()

    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else ""
}

data class ActiveTimelineClip(
    val clip: MediaClip,
    val index: Int,
    val clipStartOnTimelineMs: Long,
    val offsetWithinClipMs: Long
)

fun resolveClipAtTimelineMs(clips: List<MediaClip>, playheadMs: Long): ActiveTimelineClip? {
    if (clips.isEmpty()) return null
    val safePlayhead = playheadMs.coerceAtLeast(0L)
    var cursor = 0L
    clips.forEachIndexed { index, clip ->
        val dur = clip.effectiveDurationMs.coerceAtLeast(300L)
        val end = cursor + dur
        if (safePlayhead < end || index == clips.lastIndex) {
            return ActiveTimelineClip(
                clip = clip,
                index = index,
                clipStartOnTimelineMs = cursor,
                offsetWithinClipMs = (safePlayhead - cursor).coerceIn(0L, dur)
            )
        }
        cursor = end
    }
    return null
}

data class AudioTrackItem(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val title: String,
    val durationMs: Long = 15000L,
    val startOnTimelineMs: Long = 0L,
    val volume: Float = 0.8f,
    val muted: Boolean = false,
    val isSynthesized: Boolean = false,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L
)

data class TextOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val fontId: String = "orbitron",
    val colorHex: Long = 0xFF00E5FF,
    val backgroundHex: Long = 0x9906070B,
    val fontSizeSp: Float = 24f,
    val startMs: Long = 0L,
    val endMs: Long = 4000L,
    val normalizedX: Float = 0.5f,
    val normalizedY: Float = 0.78f,
    val isSubtitle: Boolean = false,
    val hasGlow: Boolean = true,
    val animation: TextAnimationStyle = TextAnimationStyle.NONE
)

data class StickerOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val symbol: String,
    val label: String,
    val accentHex: Long = 0xFF9B5DE5,
    val startMs: Long = 0L,
    val endMs: Long = 4000L,
    val normalizedX: Float = 0.82f,
    val normalizedY: Float = 0.18f,
    val scale: Float = 1.0f
)

data class VideoProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Untitled Cyber Edit",
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
    val targetFps: Int = 30,
    val targetResolution: ExportResolution = ExportResolution.FHD_1080P,
    val filterPreset: FilterPreset = FilterPreset.ORIGINAL,
    val colorAdjustments: ColorAdjustments = ColorAdjustments(),
    val clips: List<MediaClip> = emptyList(),
    val audioTracks: List<AudioTrackItem> = emptyList(),
    val textOverlays: List<TextOverlayItem> = emptyList(),
    val stickers: List<StickerOverlayItem> = emptyList(),
    val beatMarkersMs: List<Long> = emptyList(),
    val lastExportPath: String? = null,
    val isDraftAutoSaved: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val totalDurationMs: Long
        get() = clips.sumOf { it.effectiveDurationMs }.coerceAtLeast(
            (textOverlays.maxOfOrNull { it.endMs } ?: 0L).coerceAtLeast(
                if (clips.isEmpty()) 5000L else 0L
            )
        )
}

data class ExportPreset(
    val id: String,
    val name: String,
    val description: String,
    val resolution: ExportResolution,
    val fps: Int,
    val aspectRatio: AspectRatioPreset,
    val useHevc: Boolean = false
)

data class TemplatePreset(
    val id: String,
    val title: String,
    val category: String,
    val durationLabel: String,
    val aspectRatio: AspectRatioPreset,
    val filterPreset: FilterPreset,
    val transition: TransitionType,
    val starterTitle: String,
    val starterFontId: String,
    val beatBpm: Int,
    val accentHex: Long
)

data class SynthTrackPreset(
    val id: String,
    val title: String,
    val genre: String,
    val bpm: Int,
    val durationSec: Int,
    val baseFreqHz: Double,
    val accentHex: Long
)

enum class AiToolType(
    val id: String,
    val title: String,
    val shortTitle: String,
    val description: String,
    val defaultPrompt: String
) {
    EDITING_ASSISTANT(
        "assistant",
        "AI Editing Assistant",
        "Assistant",
        "Get cut pacing, color grading, and workflow tips for your active project.",
        "How should I pace a 30-second futuristic tech showcase reel?"
    ),
    CAPTIONS(
        "captions",
        "AI Auto Captions",
        "Captions",
        "Generate timed subtitle blocks and apply them directly to your timeline.",
        "Welcome to Jarvis Editing. Built for creators who edit at light speed."
    ),
    VIDEO_SCRIPTS(
        "scripts",
        "AI Video Scripts",
        "Scripts",
        "Structured hook, body, B-roll cues, and call-to-action scripts.",
        "60-second cinematic review of a next-gen electric sports car"
    ),
    REEL_IDEAS(
        "reel_ideas",
        "AI Reel Ideas",
        "Reels",
        "High-retention vertical short concepts tailored to your niche.",
        "Tech gadget unboxing & futuristic desk setup"
    ),
    TITLE_GENERATOR(
        "titles",
        "AI Title Generator",
        "Titles",
        "High-CTR titles and viral hooks tailored to your video.",
        "Nighttime cyberpunk drone footage over downtown"
    ),
    HASHTAGS(
        "hashtags",
        "AI Hashtag Generator",
        "Hashtags",
        "Reach-boosting niche, trending, and regional hashtags for Reels & Shorts.",
        "Cinematic mobile video editing transition tutorial"
    ),
    THUMBNAIL_CONCEPTS(
        "thumbnails",
        "AI Thumbnail Concepts",
        "Thumbnails",
        "Composition, focal subject, color contrast, and headline text concepts.",
        "Before & after pro color grading transformation"
    ),
    VOICEOVER(
        "voiceover",
        "AI Voiceover Script",
        "Voiceover",
        "Narration script with tone/pause cues ready for TTS synthesis.",
        "Epic futuristic product launch narration, 20 seconds"
    ),
    TEXT_TO_SPEECH(
        "tts",
        "AI Text-to-Speech",
        "TTS Studio",
        "Synthesize spoken audio directly on-device and attach to your timeline.",
        "System online. Welcome to Jarvis Editing Studio."
    ),
    SCENE_SUGGESTIONS(
        "scenes",
        "AI Scene Suggestions",
        "Scenes",
        "Shot list, camera motion, transitions, and beat-sync cues.",
        "High-energy street fashion montage with neon lights"
    ),
    BACKGROUND_REMOVAL(
        "bg_removal",
        "AI Background Removal",
        "BG Matte",
        "Subject isolation & neon backdrop replacement guidance.",
        "Isolate presenter and replace backdrop with dark obsidian cyber grid"
    )
}

enum class AiLanguage(
    val id: String,
    val label: String,
    val promptDirective: String
) {
    ENGLISH(
        "en",
        "English",
        "Respond strictly in clear, natural English."
    ),
    HINDI(
        "hi",
        "हिंदी (Hindi)",
        "Respond strictly in natural Hindi written in Devanagari script (हिंदी). Keep timestamps and technical labels easy to read for Indian creators."
    ),
    HINGLISH(
        "hinglish",
        "Hinglish",
        "Respond in energetic, creator-friendly Hinglish (Hindi written in Roman script mixed with crisp English creator terms)."
    )
}

enum class CloudSyncStatus(val label: String) {
    LOCAL_ONLY("Local Only"),
    QUEUED_OFFLINE("Queued Offline"),
    SYNCING("Syncing Cloud..."),
    SYNCED("Cloud Synced"),
    SYNC_ERROR("Sync Retry Needed")
}

data class HistoryCheckpoint(
    val id: Long = 0L,
    val projectId: String,
    val actionLabel: String,
    val timestampMs: Long,
    val snapshotJson: String
)

data class CreatorProfile(
    val displayName: String = "Local Creator",
    val handle: String = "@jarvis_editor",
    val isSignedInLocally: Boolean = true,
    val isProPreviewEnabled: Boolean = false,
    val firebaseUid: String? = null,
    val email: String? = null,
    val photoUrl: String? = null
) {
    val isCloudSignedIn: Boolean
        get() = !firebaseUid.isNullOrBlank()
}

data class AppSettingsState(
    val autoSaveEnabled: Boolean = true,
    val lowMemorySafeMode: Boolean = false,
    val beatSnapEnabled: Boolean = true,
    val defaultResolution: ExportResolution = ExportResolution.FHD_1080P,
    val defaultFps: Int = 30,
    val onboardingCompleted: Boolean = false
)

fun formatTimecode(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSeconds = safe / 1000
    val minutes = (totalSeconds / 60) % 60
    val seconds = totalSeconds % 60
    val tenths = (safe % 1000) / 100
    return "%02d:%02d.%d".format(minutes, seconds, tenths)
}

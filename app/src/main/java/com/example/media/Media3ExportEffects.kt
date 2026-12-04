package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Typeface
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.RgbFilter
import com.example.model.ClipKeyframe
import com.example.model.ColorAdjustments
import com.example.model.FilterPreset
import com.example.model.TextAnimationStyle
import com.example.model.TransitionType
import com.example.model.VideoProject
import com.example.model.evaluateAudioFadeEnvelope
import com.example.model.evaluateClipTransitionMotion
import com.example.model.evaluateTextAnimation
import com.example.model.interpolateClipKeyframes
import com.example.ui.theme.EditorFontChoice
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared Media3 color-grading effect list used identically by ExoPlayer live preview
 * and Media3 Transformer MP4 export.
 */
@OptIn(UnstableApi::class)
fun buildMedia3ColorEffects(
    filterPreset: FilterPreset,
    colorAdjustments: ColorAdjustments
): List<Effect> {
    val effects = mutableListOf<Effect>()
    val combinedBrightness = (filterPreset.brightness + colorAdjustments.brightness)
        .coerceIn(-0.8f, 0.8f)
    val combinedContrast = ((filterPreset.contrast * colorAdjustments.contrast) - 1f)
        .coerceIn(-0.9f, 0.9f)
    val combinedSaturation = ((filterPreset.saturation * colorAdjustments.saturation) - 1f) * 100f

    if (filterPreset == FilterPreset.OBSIDIAN_NOIR) {
        effects.add(RgbFilter.createGrayscaleFilter())
        if (abs(combinedBrightness) > 0.01f) {
            effects.add(Brightness(combinedBrightness))
        }
        if (abs(combinedContrast) > 0.01f) {
            effects.add(Contrast(combinedContrast))
        }
    } else {
        if (abs(combinedBrightness) > 0.01f) {
            effects.add(Brightness(combinedBrightness))
        }
        if (abs(combinedContrast) > 0.01f) {
            effects.add(Contrast(combinedContrast))
        }
        if (abs(combinedSaturation) > 2f) {
            effects.add(
                HslAdjustment.Builder()
                    .adjustSaturation(combinedSaturation.coerceIn(-100f, 100f))
                    .build()
            )
        }
    }
    return effects
}

/**
 * Constant playback speed provider for Media3 synchronized audio+video speed change.
 */
@OptIn(UnstableApi::class)
class ConstantSpeedProvider(private val targetSpeed: Float) : SpeedProvider {
    private val safeSpeed = targetSpeed.coerceIn(0.25f, 4.0f)

    override fun getSpeed(timeUs: Long): Float = safeSpeed

    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
}

/**
 * 16-bit PCM audio processor supporting both constant volume gain AND linear Fade In / Fade Out
 * envelopes for clip audio and multi-track music in Media3 Transformer export.
 */
@OptIn(UnstableApi::class)
open class VolumeAndFadeAudioProcessor(
    baseVolume: Float,
    private val totalDurationMs: Long,
    private val fadeInMs: Long = 0L,
    private val fadeOutMs: Long = 0L
) : BaseAudioProcessor() {

    private val clampedBase = baseVolume.coerceIn(0f, 2f)
    private var processedFrames: Long = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        val noGainChange = abs(clampedBase - 1f) < 0.01f
        val noFades = fadeInMs <= 0L && fadeOutMs <= 0L
        return if (noGainChange && noFades) {
            AudioProcessor.AudioFormat.NOT_SET
        } else {
            inputAudioFormat
        }
    }

    override fun onFlush() {
        processedFrames = 0L
    }

    override fun onReset() {
        processedFrames = 0L
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        val frameBytes = channels * 2
        val outputBuffer = replaceOutputBuffer(remaining)

        while (inputBuffer.remaining() >= frameBytes) {
            val frameTimeMs = (processedFrames * 1000L) / sampleRate
            val gain = evaluateAudioFadeEnvelope(
                baseVolume = clampedBase,
                positionMs = frameTimeMs,
                totalDurationMs = totalDurationMs,
                fadeInMs = fadeInMs,
                fadeOutMs = fadeOutMs
            )
            for (c in 0 until channels) {
                val sample = inputBuffer.short.toInt()
                val scaled = (sample * gain)
                    .roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
                outputBuffer.putShort(scaled)
            }
            processedFrames++
        }
        outputBuffer.flip()
    }
}

/**
 * Convenience alias for constant-gain PCM scaling without fades.
 */
@OptIn(UnstableApi::class)
class VolumeAudioProcessor(gain: Float) : VolumeAndFadeAudioProcessor(
    baseVolume = gain,
    totalDurationMs = Long.MAX_VALUE / 4L,
    fadeInMs = 0L,
    fadeOutMs = 0L
)

/**
 * Per-frame OpenGL NDC MatrixTransformation that applies interpolated clip keyframes
 * (scale, pan X/Y, rotation) AND geometric transition motion (Zoom Punch, Hyper Slide, Glitch Cut)
 * during Media3 Transformer MP4 export, matching the live Compose preview identically.
 */
@OptIn(UnstableApi::class)
class KeyframeAndTransitionMatrixTransformation(
    private val keyframes: List<ClipKeyframe>,
    private val incomingTransition: TransitionType,
    private val outgoingTransition: TransitionType,
    private val clipDurationMs: Long
) : MatrixTransformation {

    private val matrix = Matrix()

    override fun getMatrix(presentationTimeUs: Long): Matrix {
        matrix.reset()
        val timeMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
        val kf = interpolateClipKeyframes(keyframes, timeMs)
        val tr = evaluateClipTransitionMotion(
            incomingTransition = incomingTransition,
            outgoingTransition = outgoingTransition,
            localTimeMs = timeMs,
            clipDurationMs = clipDurationMs
        )

        val combinedScale = (kf.scale * tr.scale).coerceIn(0.35f, 3.5f)
        val combinedRotation = kf.rotationDegrees
        val combinedTx = (kf.translationX + tr.translationX).coerceIn(-1.2f, 1.2f)
        val combinedTy = (kf.translationY + tr.translationY).coerceIn(-1.2f, 1.2f)

        if (abs(combinedScale - 1f) > 0.001f) {
            matrix.postScale(combinedScale, combinedScale)
        }
        if (abs(combinedRotation) > 0.05f) {
            // OpenGL NDC Y-axis points up, so negate Compose clockwise rotation degrees
            matrix.postRotate(-combinedRotation)
        }
        if (abs(combinedTx) > 0.001f || abs(combinedTy) > 0.001f) {
            // OpenGL NDC spans [-1, 1] (width = 2.0), with +Y pointing upward
            matrix.postTranslate(combinedTx * 2f, -combinedTy * 2f)
        }
        return matrix
    }
}

/**
 * Composition-level BitmapOverlay that burns timed text overlays, animated titles
 * (Fade, Slide Up, Zoom Pop, Typewriter, Neon Pulse), subtitles, HUD stickers,
 * filter tint, and clip-boundary transition dips directly into exported MP4 frames.
 */
@OptIn(UnstableApi::class)
class TimelineOverlayBitmapOverlay(
    private val context: Context,
    private val project: VideoProject,
    private val frameWidth: Int,
    private val frameHeight: Int
) : BitmapOverlay() {

    private val bitmap: Bitmap = Bitmap.createBitmap(
        frameWidth.coerceAtLeast(16),
        frameHeight.coerceAtLeast(16),
        Bitmap.Config.ARGB_8888
    )
    private val canvas = Canvas(bitmap)
    private val typefaceCache = mutableMapOf<String, Typeface>()
    private var lastRenderSignature: String? = null

    private data class TransitionBoundary(
        val boundaryMs: Long,
        val transition: TransitionType
    )

    private val transitionBoundaries: List<TransitionBoundary> = buildList {
        var cursor = 0L
        project.clips.forEachIndexed { idx, clip ->
            cursor += clip.effectiveDurationMs
            if (idx < project.clips.lastIndex && clip.transitionAfter != TransitionType.NONE) {
                add(TransitionBoundary(cursor, clip.transitionAfter))
            }
        }
    }

    private fun resolveTypeface(fontId: String): Typeface {
        return typefaceCache.getOrPut(fontId) {
            val choice = EditorFontChoice.fromId(fontId)
            runCatching { ResourcesCompat.getFont(context, choice.fontResId) }
                .getOrNull() ?: Typeface.DEFAULT_BOLD
        }
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val timeMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)

        val visibleTexts = project.textOverlays.filter { timeMs in it.startMs..it.endMs }
        val visibleStickers = project.stickers.filter { timeMs in it.startMs..it.endMs }
        val hasActiveAnimatedText = visibleTexts.any { it.animation != TextAnimationStyle.NONE }

        // Compute transition overlay flash/fade alpha (quantized to ~16 steps to avoid redundant redraws)
        var transitionColor = 0
        var transitionAlphaStep = 0
        for (boundary in transitionBoundaries) {
            val halfDur = (boundary.transition.durationMs / 2L).coerceAtLeast(100L)
            val dist = abs(timeMs - boundary.boundaryMs)
            if (dist < halfDur) {
                val strength = 1f - (dist.toFloat() / halfDur.toFloat())
                transitionAlphaStep = (strength * 16f).roundToInt().coerceIn(0, 16)
                transitionColor = when (boundary.transition) {
                    TransitionType.NEON_FLASH -> Color.rgb(0, 229, 255)
                    TransitionType.GLITCH_CUT -> Color.rgb(155, 93, 229)
                    else -> Color.BLACK
                }
                break
            }
        }

        val signature = buildString {
            append(visibleTexts.joinToString(",") { "${it.id}:${it.animation.id}" })
            append('|')
            append(visibleStickers.joinToString(",") { it.id })
            append('|')
            append(transitionColor)
            append(':')
            append(transitionAlphaStep)
            if (hasActiveAnimatedText) {
                // Redraw animated titles smoothly at ~25 fps
                append("|t=")
                append(timeMs / 40L)
            }
        }

        if (signature == lastRenderSignature) {
            return bitmap
        }
        lastRenderSignature = signature

        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        // Subtle filter tint overlay if preset defines one
        if (project.filterPreset.tintHex != 0L) {
            val tintPaint = Paint().apply {
                color = project.filterPreset.tintHex.toInt()
                style = Paint.Style.FILL
            }
            canvas.drawRect(0f, 0f, frameWidth.toFloat(), frameHeight.toFloat(), tintPaint)
        }

        // Transition dip / neon flash at clip boundaries
        if (transitionAlphaStep > 0) {
            val alphaInt = ((transitionAlphaStep / 16f) * 215f).roundToInt().coerceIn(0, 220)
            val trPaint = Paint().apply {
                color = Color.argb(
                    alphaInt,
                    Color.red(transitionColor),
                    Color.green(transitionColor),
                    Color.blue(transitionColor)
                )
                style = Paint.Style.FILL
            }
            canvas.drawRect(0f, 0f, frameWidth.toFloat(), frameHeight.toFloat(), trPaint)
        }

        val minEdge = minOf(frameWidth, frameHeight).toFloat()

        // Draw active text & animated titles
        visibleTexts.forEachIndexed { idx, overlay ->
            val anim = evaluateTextAnimation(
                text = overlay.text,
                style = overlay.animation,
                localMs = timeMs - overlay.startMs,
                durationMs = (overlay.endMs - overlay.startMs).coerceAtLeast(300L)
            )
            val displayText = if (anim.visibleCharCount < overlay.text.length) {
                overlay.text.take(anim.visibleCharCount.coerceAtLeast(1))
            } else {
                overlay.text
            }
            val textSizePx = (minEdge * (overlay.fontSizeSp.coerceIn(14f, 34f) / 360f) * anim.scale)
                .coerceAtLeast(20f)
            val baseTextColor = overlay.colorHex.toInt()
            val alphaByte = (Color.alpha(baseTextColor) * anim.alpha).roundToInt().coerceIn(0, 255)
            val modulatedTextColor = Color.argb(
                alphaByte,
                Color.red(baseTextColor),
                Color.green(baseTextColor),
                Color.blue(baseTextColor)
            )

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = resolveTypeface(overlay.fontId)
                textSize = textSizePx
                color = modulatedTextColor
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
                if (overlay.hasGlow) {
                    setShadowLayer(
                        textSizePx * 0.22f * anim.glowMultiplier,
                        0f,
                        0f,
                        modulatedTextColor
                    )
                }
            }

            val maxLineWidth = frameWidth * 0.86f
            val lines = wrapTextLines(displayText, textPaint, maxLineWidth)
            val fm = textPaint.fontMetrics
            val lineHeight = (fm.descent - fm.ascent) * 1.15f
            val blockHeight = lineHeight * lines.size
            val widestLine = lines.maxOfOrNull { textPaint.measureText(it) } ?: 0f

            val padH = textSizePx * 0.65f
            val padV = textSizePx * 0.35f
            val centerX = frameWidth * overlay.normalizedX.coerceIn(0.15f, 0.85f)
            val baseYFraction = if (overlay.isSubtitle) {
                (0.84f - idx * 0.08f).coerceIn(0.62f, 0.9f)
            } else {
                (overlay.normalizedY.coerceIn(0.12f, 0.78f) + idx * 0.08f).coerceAtMost(0.84f)
            }
            val centerY = frameHeight * (baseYFraction + anim.offsetYFraction).coerceIn(0.08f, 0.92f)

            val rect = RectF(
                (centerX - widestLine / 2f - padH).coerceAtLeast(16f),
                (centerY - blockHeight / 2f - padV).coerceAtLeast(16f),
                (centerX + widestLine / 2f + padH).coerceAtMost(frameWidth - 16f),
                (centerY + blockHeight / 2f + padV).coerceAtMost(frameHeight - 16f)
            )
            val cornerRadius = textSizePx * 0.35f

            val baseBgColor = overlay.backgroundHex.toInt()
            val bgAlpha = (Color.alpha(baseBgColor) * anim.alpha).roundToInt().coerceIn(0, 255)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(bgAlpha, Color.red(baseBgColor), Color.green(baseBgColor), Color.blue(baseBgColor))
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)

            if (overlay.hasGlow) {
                val borderAlpha = (180 * anim.alpha * anim.glowMultiplier.coerceIn(0.7f, 1.3f))
                    .roundToInt()
                    .coerceIn(0, 255)
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(
                        borderAlpha,
                        Color.red(baseTextColor),
                        Color.green(baseTextColor),
                        Color.blue(baseTextColor)
                    )
                    style = Paint.Style.STROKE
                    strokeWidth = (minEdge * 0.004f).coerceAtLeast(2f)
                }
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)
            }

            var drawY = centerY - blockHeight / 2f - fm.ascent
            lines.forEach { line ->
                canvas.drawText(line, centerX, drawY, textPaint)
                drawY += lineHeight
            }
        }

        // Draw active HUD stickers
        visibleStickers.forEachIndexed { idx, sticker ->
            val stickerSizePx = (minEdge * 0.042f * sticker.scale.coerceIn(0.6f, 1.8f))
                .coerceAtLeast(22f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = resolveTypeface("orbitron")
                textSize = stickerSizePx
                color = sticker.accentHex.toInt()
                textAlign = Paint.Align.RIGHT
                isFakeBoldText = true
            }
            val textW = paint.measureText(sticker.symbol)
            val padH = stickerSizePx * 0.6f
            val padV = stickerSizePx * 0.38f
            val rightX = frameWidth * 0.94f
            val topY = frameHeight * (0.08f + idx * 0.075f)
            val rect = RectF(
                rightX - textW - padH * 2f,
                topY,
                rightX,
                topY + stickerSizePx + padV * 2f
            )
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(190, 6, 7, 11)
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = sticker.accentHex.toInt()
                style = Paint.Style.STROKE
                strokeWidth = (minEdge * 0.004f).coerceAtLeast(2f)
            }
            canvas.drawRoundRect(rect, stickerSizePx * 0.45f, stickerSizePx * 0.45f, bgPaint)
            canvas.drawRoundRect(rect, stickerSizePx * 0.45f, stickerSizePx * 0.45f, borderPaint)
            canvas.drawText(
                sticker.symbol,
                rect.right - padH,
                rect.top + padV - paint.fontMetrics.ascent,
                paint
            )
        }

        return bitmap
    }

    override fun release() {
        super.release()
        if (!bitmap.isRecycled) {
            bitmap.recycle()
        }
    }

    private fun wrapTextLines(text: String, paint: Paint, maxWidth: Float): List<String> {
        val words = text.trim().split(Regex("\\s+"))
        if (words.isEmpty()) return listOf("")
        val lines = mutableListOf<String>()
        var current = words.first()
        for (i in 1 until words.size) {
            val candidate = "$current ${words[i]}"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                lines.add(current)
                current = words[i]
            }
        }
        lines.add(current)
        return lines
    }
}

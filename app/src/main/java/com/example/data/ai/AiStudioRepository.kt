package com.example.data.ai

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.model.AiLanguage
import com.example.model.AiToolType
import com.example.model.TextOverlayItem
import com.example.model.VideoProject
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

private const val TAG = "JarvisAiStudio"
private const val MODEL_NAME = "gemini-3.8-flash"
private const val AI_TIMEOUT_MS = 60_000L

data class AiToolResponse(
    val tool: AiToolType,
    val language: AiLanguage = AiLanguage.ENGLISH,
    val title: String,
    val body: String,
    val generatedSubtitles: List<TextOverlayItem> = emptyList(),
    val isLiveCloudResponse: Boolean = true
)

interface AiStudioRepository {
    val isCloudAiConnected: Boolean
    suspend fun generate(
        tool: AiToolType,
        prompt: String,
        language: AiLanguage,
        activeProject: VideoProject?
    ): Result<AiToolResponse>
}

/**
 * Live Gemini API implementation powered by Firebase AI Logic + App Check.
 * Uses zero client-side API keys and supports English, Hindi, and Hinglish outputs.
 */
class FirebaseAiStudioRepository : AiStudioRepository {

    override val isCloudAiConnected: Boolean = true

    private val textModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            systemInstruction = content {
                text(
                    "You are JARVIS, an expert mobile video editor and viral content strategist inside the JARVIS EDITING Android app. " +
                        "Provide crisp, practical, high-retention advice tailored to mobile video creators (Reels, Shorts, YouTube). " +
                        "Format cleanly with headings, timestamps, and bullet points without raw markdown code fences unless requested."
                )
            }
        )
    }

    private val captionModel by lazy {
        val captionSchema = Schema.obj(
            properties = mapOf(
                "summary" to Schema.string("Short summary of the generated captions"),
                "captions" to Schema.array(
                    Schema.obj(
                        properties = mapOf(
                            "startMs" to Schema.integer("Start timestamp in milliseconds"),
                            "endMs" to Schema.integer("End timestamp in milliseconds"),
                            "text" to Schema.string("Short punchy caption line (3 to 8 words)")
                        )
                    )
                )
            )
        )
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = captionSchema
            }
        )
    }

    override suspend fun generate(
        tool: AiToolType,
        prompt: String,
        language: AiLanguage,
        activeProject: VideoProject?
    ): Result<AiToolResponse> {
        val cleanPrompt = prompt.trim().ifBlank { tool.defaultPrompt }

        if (tool == AiToolType.TEXT_TO_SPEECH) {
            return Result.success(
                AiToolResponse(
                    tool = tool,
                    language = language,
                    title = "On-Device Android TTS Ready",
                    body = "Use Speak Preview or Synthesize WAV below to generate spoken voiceover offline using Android TextToSpeech.",
                    isLiveCloudResponse = false
                )
            )
        }

        val projectContext = buildProjectContext(activeProject)

        return try {
            if (tool == AiToolType.CAPTIONS) {
                generateStructuredCaptions(cleanPrompt, language, projectContext)
            } else {
                generateTextToolOutput(tool, cleanPrompt, language, projectContext)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini AI request failed for ${tool.id}", e)
            val friendly = when {
                e.message?.contains("Unable to resolve host", ignoreCase = true) == true ||
                    e.message?.contains("offline", ignoreCase = true) == true ||
                    e.message?.contains("network", ignoreCase = true) == true ->
                    "You appear to be offline. Connect to the internet to run Jarvis Cloud AI (local editing & TTS still work offline)."
                e.message?.contains("timeout", ignoreCase = true) == true ->
                    "Jarvis AI timed out after 60 seconds. Please check your connection and retry."
                else -> e.localizedMessage ?: "Jarvis AI could not complete this request."
            }
            Result.failure(IllegalStateException(friendly, e))
        }
    }

    private suspend fun generateStructuredCaptions(
        cleanPrompt: String,
        language: AiLanguage,
        projectContext: String
    ): Result<AiToolResponse> {
        val fullPrompt = """
            Generate punchy, timed video captions/subtitles for a short-form video.
            Language requirement: ${language.promptDirective}
            $projectContext
            User input / script / topic: "$cleanPrompt"
            
            Rules:
            - Create 4 to 8 sequential caption blocks starting at 0ms.
            - Each block should last 1500ms to 3200ms with non-overlapping startMs < endMs.
            - Keep each line concise (3 to 7 words) for bold mobile subtitles.
        """.trimIndent()

        val rawResponse = withTimeout(AI_TIMEOUT_MS) {
            captionModel.generateContent(fullPrompt)
        }
        val jsonText = rawResponse.text?.trim()
            ?: return Result.failure(IllegalStateException("Gemini returned an empty caption payload."))

        val parsed = parseStructuredCaptions(jsonText)
        if (parsed.isEmpty()) {
            return Result.failure(IllegalStateException("Could not parse timed captions from Gemini output."))
        }

        val formattedBody = parsed.joinToString("\n") { overlay ->
            "[${"%.1f".format(overlay.startMs / 1000.0)}s – ${"%.1f".format(overlay.endMs / 1000.0)}s] ${overlay.text}"
        }

        return Result.success(
            AiToolResponse(
                tool = AiToolType.CAPTIONS,
                language = language,
                title = "Gemini Timed Captions (${parsed.size} blocks • ${language.label})",
                body = formattedBody,
                generatedSubtitles = parsed,
                isLiveCloudResponse = true
            )
        )
    }

    private fun parseStructuredCaptions(jsonText: String): List<TextOverlayItem> {
        val cleaned = jsonText
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val root = JSONObject(cleaned)
        val arr = root.optJSONArray("captions") ?: return emptyList()
        val results = mutableListOf<TextOverlayItem>()
        var cursorMs = 0L
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val text = obj.optString("text").trim()
            if (text.isBlank()) continue
            val rawStart = obj.optLong("startMs", cursorMs).coerceAtLeast(cursorMs)
            val rawEnd = obj.optLong("endMs", rawStart + 2200L)
            val safeEnd = if (rawEnd > rawStart + 500L) rawEnd else rawStart + 2000L
            results.add(
                TextOverlayItem(
                    text = text,
                    fontId = "space_grotesk",
                    colorHex = 0xFF00E5FF,
                    backgroundHex = 0xCC06070B,
                    fontSizeSp = 21f,
                    startMs = rawStart,
                    endMs = safeEnd,
                    normalizedX = 0.5f,
                    normalizedY = 0.84f,
                    isSubtitle = true,
                    hasGlow = true
                )
            )
            cursorMs = safeEnd
        }
        return results
    }

    private suspend fun generateTextToolOutput(
        tool: AiToolType,
        cleanPrompt: String,
        language: AiLanguage,
        projectContext: String
    ): Result<AiToolResponse> {
        val taskInstruction = when (tool) {
            AiToolType.EDITING_ASSISTANT ->
                "Provide actionable mobile video editing suggestions: hook pacing, beat-sync cut timings, transitions, filter/color grade tweaks, and retention overlays."
            AiToolType.VIDEO_SCRIPTS ->
                "Write a structured high-retention video/reel script with exact timestamps ([00:00-00:03] Hook, Body, Visual B-Roll cues, and Call-to-Action)."
            AiToolType.REEL_IDEAS ->
                "Generate 5 original, high-retention Reel / Shorts ideas. For each idea give: Hook line, Shot style, Editing trick, and Music vibe."
            AiToolType.TITLE_GENERATOR ->
                "Generate 8 high-CTR video titles and 3 opening hook lines optimized for Reels, Shorts, and YouTube."
            AiToolType.HASHTAGS ->
                "Generate 20 targeted hashtags grouped into 3 tiers: High-Volume Discovery (6), Niche Creator Tags (8), and Regional/Community Tags (6). Include a ready-to-copy single-line block at the bottom."
            AiToolType.THUMBNAIL_CONCEPTS ->
                "Provide 3 high-impact thumbnail concepts describing foreground focal point, background contrast, 2-to-4 word headline text, and lighting palette."
            AiToolType.VOICEOVER ->
                "Write a punchy voiceover narration script with pacing notes (e.g., [pause 0.4s], [energetic], [calm]) ready to copy into Text-to-Speech."
            AiToolType.SCENE_SUGGESTIONS ->
                "Create a shot-by-shot scene list with camera movement, clip duration, transition style, and beat-sync moments."
            AiToolType.BACKGROUND_REMOVAL ->
                "Provide a practical subject-separation and backdrop styling guide (lighting contrast, framing, matte cleanup, and dark neon background color matching)."
            AiToolType.CAPTIONS, AiToolType.TEXT_TO_SPEECH -> ""
        }

        val fullPrompt = """
            Tool: ${tool.title}
            Language requirement: ${language.promptDirective}
            $projectContext
            Creator request: "$cleanPrompt"
            
            Task: $taskInstruction
        """.trimIndent()

        val response = withTimeout(AI_TIMEOUT_MS) {
            textModel.generateContent(fullPrompt)
        }
        val text = response.text?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Gemini returned an empty response. Please try again."))

        return Result.success(
            AiToolResponse(
                tool = tool,
                language = language,
                title = "${tool.title} • ${language.label}",
                body = text,
                isLiveCloudResponse = true
            )
        )
    }

    private fun buildProjectContext(project: VideoProject?): String {
        if (project == null) return "Active Project: None selected (general creator workspace)."
        val durationSec = "%.1f".format(project.totalDurationMs / 1000.0)
        return "Active Project Context: Name='${project.name}', Canvas=${project.aspectRatio.label}, " +
            "Clips=${project.clips.size}, AudioTracks=${project.audioTracks.size}, " +
            "TextOverlays=${project.textOverlays.size}, Filter=${project.filterPreset.displayName}, Duration=${durationSec}s."
    }
}

/**
 * Genuine on-device Android TextToSpeech engine that previews speech AND synthesizes
 * real offline WAV voiceover files to attach directly onto the Video Editor timeline.
 */
class AndroidTtsEngine(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var isReady: Boolean = false

    private suspend fun ensureInitialized(): Boolean {
        if (isReady && tts != null) return true
        return suspendCancellableCoroutine { cont ->
            var engineRef: TextToSpeech? = null
            engineRef = TextToSpeech(context.applicationContext) { status ->
                val ok = status == TextToSpeech.SUCCESS
                isReady = ok
                if (ok) {
                    engineRef?.language = Locale.US
                }
                if (cont.isActive) cont.resume(ok)
            }
            tts = engineRef
        }
    }

    private fun applyLanguage(engine: TextToSpeech, language: AiLanguage) {
        val targetLocale = when (language) {
            AiLanguage.HINDI -> Locale("hi", "IN")
            AiLanguage.HINGLISH -> Locale("en", "IN")
            AiLanguage.ENGLISH -> Locale.US
        }
        val avail = engine.isLanguageAvailable(targetLocale)
        if (avail >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = targetLocale
        } else {
            engine.language = Locale.US
        }
    }

    suspend fun speakPreview(
        text: String,
        speechRate: Float,
        pitch: Float,
        language: AiLanguage = AiLanguage.ENGLISH
    ): Result<Unit> {
        if (text.isBlank()) return Result.failure(IllegalArgumentException("Enter text to speak."))
        if (!ensureInitialized()) return Result.failure(IllegalStateException("On-device TTS engine unavailable."))
        val engine = tts ?: return Result.failure(IllegalStateException("TTS not initialized."))
        applyLanguage(engine, language)
        engine.setSpeechRate(speechRate.coerceIn(0.5f, 2.0f))
        engine.setPitch(pitch.coerceIn(0.5f, 2.0f))
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_preview_${System.currentTimeMillis()}")
        return Result.success(Unit)
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
    }

    suspend fun synthesizeToWavFile(
        text: String,
        speechRate: Float,
        pitch: Float,
        language: AiLanguage = AiLanguage.ENGLISH
    ): Result<Pair<Uri, Long>> {
        if (text.isBlank()) return Result.failure(IllegalArgumentException("Enter voiceover text first."))
        if (!ensureInitialized()) return Result.failure(IllegalStateException("On-device TTS engine unavailable."))
        val engine = tts ?: return Result.failure(IllegalStateException("TTS not initialized."))

        applyLanguage(engine, language)
        val dir = File(context.filesDir, "audio").apply { mkdirs() }
        val file = File(dir, "jarvis_tts_${UUID.randomUUID().toString().take(8)}.wav")
        val utteranceId = "tts_synth_${System.currentTimeMillis()}"

        engine.setSpeechRate(speechRate.coerceIn(0.5f, 2.0f))
        engine.setPitch(pitch.coerceIn(0.5f, 2.0f))

        return suspendCancellableCoroutine { cont ->
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) {
                    if (id == utteranceId && cont.isActive) {
                        val approxMs = ((text.split(Regex("\\s+")).size * 420L) / speechRate).toLong()
                            .coerceIn(2000L, 60_000L)
                        cont.resume(Result.success(Uri.fromFile(file) to approxMs))
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId && cont.isActive) {
                        cont.resume(Result.failure(IllegalStateException("TTS synthesis failed.")))
                    }
                }

                override fun onError(id: String?, errorCode: Int) {
                    if (id == utteranceId && cont.isActive) {
                        cont.resume(Result.failure(IllegalStateException("TTS synthesis error ($errorCode).")))
                    }
                }
            })

            val params = Bundle()
            val result = engine.synthesizeToFile(text, params, file, utteranceId)
            if (result != TextToSpeech.SUCCESS && cont.isActive) {
                cont.resume(Result.failure(IllegalStateException("Unable to queue TTS audio synthesis.")))
            }
        }
    }

    fun release() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isReady = false
    }
}

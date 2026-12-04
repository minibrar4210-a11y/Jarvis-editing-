package com.example.media

import android.content.Context
import android.net.Uri
import com.example.model.SynthTrackPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object ProceduralAudioGenerator {

    val builtInPresets: List<SynthTrackPreset> = listOf(
        SynthTrackPreset(
            id = "cyber_pulse",
            title = "Neon Pulse Drive",
            genre = "Cyberpunk Synth",
            bpm = 128,
            durationSec = 12,
            baseFreqHz = 110.0,
            accentHex = 0xFF00E5FF
        ),
        SynthTrackPreset(
            id = "obsidian_drift",
            title = "Obsidian Horizon",
            genre = "Ambient Sci-Fi",
            bpm = 96,
            durationSec = 14,
            baseFreqHz = 82.41,
            accentHex = 0xFF9B5DE5
        ),
        SynthTrackPreset(
            id = "hyper_glitch",
            title = "Hypercut Bassline",
            genre = "Reel Trap Beat",
            bpm = 140,
            durationSec = 10,
            baseFreqHz = 73.42,
            accentHex = 0xFFFF2E93
        ),
        SynthTrackPreset(
            id = "quantum_spark",
            title = "Quantum Arp",
            genre = "Tech Showcase",
            bpm = 120,
            durationSec = 12,
            baseFreqHz = 130.81,
            accentHex = 0xFF00F5A0
        ),
        SynthTrackPreset(
            id = "midnight_velvet",
            title = "Midnight Lo-Fi Glow",
            genre = "Chill Vlog",
            bpm = 88,
            durationSec = 14,
            baseFreqHz = 98.0,
            accentHex = 0xFFFFB703
        )
    )

    /**
     * Synthesizes a genuine 16-bit PCM WAV file into durable app storage for offline playback and timeline mixing.
     */
    suspend fun ensureTrackFile(context: Context, preset: SynthTrackPreset): Uri =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "audio").apply { mkdirs() }
            val outFile = File(dir, "${preset.id}.wav")
            if (outFile.exists() && outFile.length() > 1024) {
                return@withContext Uri.fromFile(outFile)
            }

            val sampleRate = 22050
            val numSamples = sampleRate * preset.durationSec
            val pcmData = ByteArray(numSamples * 2)
            val beatPeriodSec = 60.0 / preset.bpm
            val arpScale = doubleArrayOf(1.0, 1.25, 1.5, 1.875, 2.0, 1.5, 1.25, 1.125)

            for (i in 0 until numSamples) {
                val t = i.toDouble() / sampleRate
                val beatPos = (t % beatPeriodSec) / beatPeriodSec
                val stepIndex = ((t / (beatPeriodSec / 2.0)).toInt()) % arpScale.size

                // Kick drum envelope on beat
                val kickFreq = 48.0 + 95.0 * exp(-beatPos * 14.0)
                val kickEnv = exp(-beatPos * 9.0)
                val kick = sin(2.0 * PI * kickFreq * (t % beatPeriodSec)) * kickEnv * 0.45

                // Warm sub-bass + harmonic synth arpeggio
                val arpFreq = preset.baseFreqHz * 2.0 * arpScale[stepIndex]
                val arpEnv = exp(-((t % (beatPeriodSec / 2.0)) / (beatPeriodSec / 2.0)) * 4.5)
                val arp = (sin(2.0 * PI * arpFreq * t) + 0.35 * sin(4.0 * PI * arpFreq * t)) * arpEnv * 0.28

                // Lush ambient pad chord
                val pad = (
                    sin(2.0 * PI * preset.baseFreqHz * t) +
                        0.6 * sin(2.0 * PI * preset.baseFreqHz * 1.5 * t)
                    ) * 0.16

                // Gentle fade-in and fade-out
                val fadeIn = (t / 0.4).coerceIn(0.0, 1.0)
                val fadeOut = ((preset.durationSec - t) / 0.5).coerceIn(0.0, 1.0)
                val sample = ((kick + arp + pad) * fadeIn * fadeOut).coerceIn(-0.95, 0.95)
                val shortSample = (sample * Short.MAX_VALUE).toInt().toShort()

                pcmData[i * 2] = (shortSample.toInt() and 0xFF).toByte()
                pcmData[i * 2 + 1] = ((shortSample.toInt() shr 8) and 0xFF).toByte()
            }

            writeWav(outFile, pcmData, sampleRate, channels = 1, bitsPerSample = 16)
            Uri.fromFile(outFile)
        }

    fun generateBeatMarkers(bpm: Int, totalDurationMs: Long): List<Long> {
        val intervalMs = (60_000L / bpm.coerceIn(60, 200)).coerceAtLeast(250L)
        val markers = mutableListOf<Long>()
        var cursor = intervalMs
        while (cursor < totalDurationMs && markers.size < 64) {
            markers.add(cursor)
            cursor += intervalMs
        }
        return markers
    }

    private fun writeWav(
        file: File,
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ) {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val dataSize = pcmData.size
        val chunkSize = 36 + dataSize

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(chunkSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(bitsPerSample.toShort())
            put("data".toByteArray())
            putInt(dataSize)
        }.array()

        FileOutputStream(file).use { out ->
            out.write(header)
            out.write(pcmData)
        }
    }
}

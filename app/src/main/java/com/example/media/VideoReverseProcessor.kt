package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import com.example.model.MediaClip
import com.example.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.min

data class ReverseVideoResult(
    val outputFile: File,
    val frameCount: Int,
    val width: Int,
    val height: Int,
    val audioReversed: Boolean
)

/**
 * Native Android reverse-video processor using MediaMetadataRetriever + MediaCodec H.264 + MediaMuxer,
 * with optional 16-bit PCM audio track reversal (for clips <= 30s to keep RAM usage safe on mobile).
 *
 * Media3 Transformer does not natively support reverse video decoding, so reversed clips are
 * pre-rendered to a real playable MP4 inside `filesDir/reversed/` while keeping the original
 * source URI intact so the user can toggle Reverse off at any time.
 */
object VideoReverseProcessor {

    private const val MAX_AUDIO_REVERSE_DURATION_MS = 30_000L
    private const val MAX_AUDIO_PCM_BYTES = 16 * 1024 * 1024 // 16 MB RAM safety cap

    /**
     * Pure, deterministic frame schedule walking strictly backwards from [trimEndMs] down to [trimStartMs].
     */
    fun buildReverseFrameTimestampsUs(
        trimStartMs: Long,
        trimEndMs: Long,
        fps: Int = 24
    ): List<Long> {
        val safeFps = fps.coerceIn(10, 30)
        val startUs = trimStartMs.coerceAtLeast(0L) * 1000L
        val endUs = (trimEndMs.coerceAtLeast(trimStartMs + 300L)) * 1000L
        val stepUs = (1_000_000L / safeFps).coerceAtLeast(33_333L)

        val timestamps = ArrayList<Long>()
        // Start slightly inside endUs so MediaMetadataRetriever doesn't return null at exact EOF
        var cursor = (endUs - stepUs / 2L).coerceAtLeast(startUs)
        while (cursor >= startUs) {
            timestamps.add(cursor)
            if (cursor == startUs) break
            cursor = (cursor - stepUs).coerceAtLeast(startUs)
            if (timestamps.size > 1800) break // 75s safety cap at 24fps
        }
        if (timestamps.isEmpty()) {
            timestamps.add(startUs)
        }
        return timestamps
    }

    /**
     * Reverses 16-bit PCM audio frames in temporal order while preserving interleaved L/R channel order.
     */
    fun reversePcm16Frames(pcmBytes: ByteArray, channelCount: Int): ByteArray {
        val safeChannels = channelCount.coerceIn(1, 8)
        val frameSizeBytes = safeChannels * 2
        val totalFrames = pcmBytes.size / frameSizeBytes
        if (totalFrames <= 1) return pcmBytes.copyOf()

        val output = ByteArray(totalFrames * frameSizeBytes)
        for (i in 0 until totalFrames) {
            val srcOffset = (totalFrames - 1 - i) * frameSizeBytes
            val dstOffset = i * frameSizeBytes
            System.arraycopy(pcmBytes, srcOffset, output, dstOffset, frameSizeBytes)
        }
        return output
    }

    /**
     * Aligns target video dimensions to multiples of 16 for universal MediaCodec H.264 compatibility.
     */
    fun resolveSafeEncodeDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        lowMemoryMode: Boolean
    ): Pair<Int, Int> {
        val rawW = sourceWidth.takeIf { it > 0 } ?: 720
        val rawH = sourceHeight.takeIf { it > 0 } ?: 1280
        val maxEdge = if (lowMemoryMode) 640 else 960
        val scale = min(1f, maxEdge.toFloat() / maxOf(rawW, rawH).toFloat())
        val alignedW = (((rawW * scale).toInt() / 16) * 16).coerceIn(160, 1280)
        val alignedH = (((rawH * scale).toInt() / 16) * 16).coerceIn(160, 1280)
        return alignedW to alignedH
    }

    suspend fun reverseVideoClip(
        context: Context,
        clip: MediaClip,
        lowMemoryMode: Boolean,
        onProgress: (Int) -> Unit
    ): Result<ReverseVideoResult> = withContext(Dispatchers.IO) {
        if (clip.mediaType != MediaType.VIDEO) {
            return@withContext Result.failure(IllegalArgumentException("Only video clips can be reversed."))
        }

        val sourceUri = Uri.parse(clip.uriString)
        val outDir = File(context.filesDir, "reversed").apply { mkdirs() }
        val outFile = File(outDir, "rev_${clip.id.take(8)}_${System.currentTimeMillis()}.mp4")

        val retriever = MediaMetadataRetriever()
        var videoEncoder: MediaCodec? = null
        var audioEncoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            onProgress(2)
            retriever.setDataSource(context, sourceUri)

            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: clip.width
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: clip.height
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val (orientedW, orientedH) = if (rot == 90 || rot == 270) rawH to rawW else rawW to rawH
            val (encW, encH) = resolveSafeEncodeDimensions(orientedW, orientedH, lowMemoryMode)

            val fps = if (lowMemoryMode) 18 else 24
            val trimStart = clip.trimStartMs.coerceAtLeast(0L)
            val trimEnd = clip.trimEndMs.coerceAtLeast(trimStart + 300L)
            val trimDurationMs = trimEnd - trimStart
            val timestampsUs = buildReverseFrameTimestampsUs(trimStart, trimEnd, fps)
            val frameDurationUs = 1_000_000L / fps

            // Attempt optional PCM audio extraction + reversal if clip duration is within mobile RAM budget
            val reversedAudio = if (trimDurationMs <= MAX_AUDIO_REVERSE_DURATION_MS && clip.volume > 0.01f) {
                extractAndReverseAudioPcm(context, sourceUri, trimStart * 1000L, trimEnd * 1000L)
            } else {
                null
            }

            // Configure H.264 video encoder
            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encW, encH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, if (lowMemoryMode) 2_500_000 else 5_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val activeVideoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            videoEncoder = activeVideoEncoder
            activeVideoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = activeVideoEncoder.createInputSurface()
            activeVideoEncoder.start()

            // Configure optional AAC audio encoder
            if (reversedAudio != null) {
                val audioFormat = MediaFormat.createAudioFormat(
                    MediaFormat.MIMETYPE_AUDIO_AAC,
                    reversedAudio.sampleRate,
                    reversedAudio.channelCount
                ).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
                }
                audioEncoder = runCatching {
                    MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                        configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                        start()
                    }
                }.getOrNull()
            }

            val activeMuxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = activeMuxer
            var videoTrackIndex = -1
            var audioTrackIndex = -1
            val expectAudioTrack = audioEncoder != null && reversedAudio != null

            // Deferred encoded packets if muxer waits for both formats
            data class PendingPacket(val isVideo: Boolean, val data: ByteArray, val ptsUs: Long, val flags: Int)
            val pendingPackets = mutableListOf<PendingPacket>()

            fun maybeStartMuxer() {
                if (muxerStarted) return
                val ready = videoTrackIndex >= 0 && (!expectAudioTrack || audioTrackIndex >= 0)
                if (ready) {
                    activeMuxer.start()
                    muxerStarted = true
                    pendingPackets.forEach { pkt ->
                        val info = MediaCodec.BufferInfo().apply {
                            offset = 0
                            size = pkt.data.size
                            presentationTimeUs = pkt.ptsUs
                            flags = pkt.flags
                        }
                        val trackIdx = if (pkt.isVideo) videoTrackIndex else audioTrackIndex
                        activeMuxer.writeSampleData(trackIdx, ByteBuffer.wrap(pkt.data), info)
                    }
                    pendingPackets.clear()
                }
            }

            var encodedVideoFrames = 0L
            val videoBufferInfo = MediaCodec.BufferInfo()
            fun drainVideoEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    activeVideoEncoder.signalEndOfInputStream()
                }
                while (true) {
                    val outIndex = activeVideoEncoder.dequeueOutputBuffer(videoBufferInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoTrackIndex = activeMuxer.addTrack(activeVideoEncoder.outputFormat)
                            maybeStartMuxer()
                        }
                        outIndex >= 0 -> {
                            val encodedData = activeVideoEncoder.getOutputBuffer(outIndex)
                            val isConfig = (videoBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                            if (encodedData != null && videoBufferInfo.size > 0 && !isConfig) {
                                encodedData.position(videoBufferInfo.offset)
                                encodedData.limit(videoBufferInfo.offset + videoBufferInfo.size)
                                val syntheticPtsUs = encodedVideoFrames * frameDurationUs
                                encodedVideoFrames++
                                if (muxerStarted) {
                                    videoBufferInfo.presentationTimeUs = syntheticPtsUs
                                    activeMuxer.writeSampleData(videoTrackIndex, encodedData, videoBufferInfo)
                                } else {
                                    val copy = ByteArray(videoBufferInfo.size)
                                    encodedData.get(copy)
                                    pendingPackets.add(PendingPacket(true, copy, syntheticPtsUs, videoBufferInfo.flags))
                                }
                            }
                            activeVideoEncoder.releaseOutputBuffer(outIndex, false)
                            if ((videoBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
            }

            val destRect = Rect(0, 0, encW, encH)
            var lastValidBitmap: Bitmap? = null
            val totalFrames = timestampsUs.size
            val videoWeightPct = if (expectAudioTrack) 80 else 94

            for (i in timestampsUs.indices) {
                val tsUs = timestampsUs[i]
                val fetched: Bitmap? = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(
                            tsUs,
                            MediaMetadataRetriever.OPTION_CLOSEST,
                            encW,
                            encH
                        ) ?: retriever.getScaledFrameAtTime(
                            tsUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            encW,
                            encH
                        )
                    } else {
                        retriever.getFrameAtTime(tsUs, MediaMetadataRetriever.OPTION_CLOSEST)
                            ?: retriever.getFrameAtTime(tsUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }
                }.getOrNull()

                val frameBitmap = fetched ?: lastValidBitmap
                if (fetched != null) {
                    if (lastValidBitmap != null && lastValidBitmap !== fetched) {
                        lastValidBitmap.recycle()
                    }
                    lastValidBitmap = fetched
                }

                val canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    inputSurface.lockHardwareCanvas()
                } else {
                    inputSurface.lockCanvas(null)
                }
                try {
                    canvas.drawColor(Color.BLACK)
                    if (frameBitmap != null && !frameBitmap.isRecycled) {
                        canvas.drawBitmap(frameBitmap, null, destRect, null)
                    }
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                drainVideoEncoder(endOfStream = false)

                val pct = 4 + ((i + 1) * videoWeightPct) / totalFrames
                onProgress(pct.coerceIn(4, 88))
            }

            lastValidBitmap?.let { if (!it.isRecycled) it.recycle() }
            drainVideoEncoder(endOfStream = true)

            // Encode reversed PCM audio if available
            var audioEncoded = false
            if (expectAudioTrack && audioEncoder != null && reversedAudio != null) {
                onProgress(89)
                val audioBufferInfo = MediaCodec.BufferInfo()
                val pcm = reversedAudio.pcmBytes
                val bytesPerSecond = reversedAudio.sampleRate * reversedAudio.channelCount * 2L
                var offset = 0
                var inputDone = false
                var outputDone = false
                var totalBytesSubmitted = 0L

                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = audioEncoder.dequeueInputBuffer(5_000L)
                        if (inIdx >= 0) {
                            val inBuf = audioEncoder.getInputBuffer(inIdx)
                            if (offset >= pcm.size) {
                                audioEncoder.queueInputBuffer(
                                    inIdx,
                                    0,
                                    0,
                                    (totalBytesSubmitted * 1_000_000L) / bytesPerSecond.coerceAtLeast(1L),
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else if (inBuf != null) {
                                inBuf.clear()
                                val chunk = min(inBuf.capacity(), pcm.size - offset)
                                inBuf.put(pcm, offset, chunk)
                                val ptsUs = (totalBytesSubmitted * 1_000_000L) / bytesPerSecond.coerceAtLeast(1L)
                                audioEncoder.queueInputBuffer(inIdx, 0, chunk, ptsUs, 0)
                                offset += chunk
                                totalBytesSubmitted += chunk
                            }
                        }
                    }

                    val outIdx = audioEncoder.dequeueOutputBuffer(audioBufferInfo, 5_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            audioTrackIndex = muxer.addTrack(audioEncoder.outputFormat)
                            maybeStartMuxer()
                        }
                        outIdx >= 0 -> {
                            val outBuf = audioEncoder.getOutputBuffer(outIdx)
                            val isConfig = (audioBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                            if (outBuf != null && audioBufferInfo.size > 0 && !isConfig) {
                                outBuf.position(audioBufferInfo.offset)
                                outBuf.limit(audioBufferInfo.offset + audioBufferInfo.size)
                                if (muxerStarted) {
                                    muxer.writeSampleData(audioTrackIndex, outBuf, audioBufferInfo)
                                } else {
                                    val copy = ByteArray(audioBufferInfo.size)
                                    outBuf.get(copy)
                                    pendingPackets.add(
                                        PendingPacket(
                                            false,
                                            copy,
                                            audioBufferInfo.presentationTimeUs,
                                            audioBufferInfo.flags
                                        )
                                    )
                                }
                                audioEncoded = true
                            }
                            audioEncoder.releaseOutputBuffer(outIdx, false)
                            if ((audioBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            }

            // If audio track never produced output format, start muxer with video only
            if (!muxerStarted && videoTrackIndex >= 0) {
                muxer.start()
                muxerStarted = true
                pendingPackets.filter { it.isVideo }.forEach { pkt ->
                    val info = MediaCodec.BufferInfo().apply {
                        offset = 0
                        size = pkt.data.size
                        presentationTimeUs = pkt.ptsUs
                        flags = pkt.flags
                    }
                    muxer.writeSampleData(videoTrackIndex, ByteBuffer.wrap(pkt.data), info)
                }
            }

            onProgress(98)

            runCatching { videoEncoder.stop() }
            runCatching { videoEncoder.release() }
            videoEncoder = null
            runCatching { audioEncoder?.stop() }
            runCatching { audioEncoder?.release() }
            audioEncoder = null
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
            muxer = null

            if (!outFile.exists() || outFile.length() <= 0L) {
                return@withContext Result.failure(IllegalStateException("Reversed video output file was empty."))
            }

            onProgress(100)
            Result.success(
                ReverseVideoResult(
                    outputFile = outFile,
                    frameCount = totalFrames,
                    width = encW,
                    height = encH,
                    audioReversed = audioEncoded
                )
            )
        } catch (e: Exception) {
            runCatching { if (outFile.exists()) outFile.delete() }
            Result.failure(e)
        } finally {
            runCatching { retriever.release() }
            runCatching { videoEncoder?.stop() }
            runCatching { videoEncoder?.release() }
            runCatching { audioEncoder?.stop() }
            runCatching { audioEncoder?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private data class ReversedPcmAudio(
        val pcmBytes: ByteArray,
        val sampleRate: Int,
        val channelCount: Int
    )

    private fun extractAndReverseAudioPcm(
        context: Context,
        uri: Uri,
        startUs: Long,
        endUs: Long
    ): ReversedPcmAudio? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        return try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIdx = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIdx < 0 || audioFormat == null) return null

            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return null
            var sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channelCount = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            extractor.selectTrack(audioTrackIdx)
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(audioFormat, null, null, 0)
            decoder.start()

            val pcmOut = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            val sampleTime = extractor.sampleTime
                            if (sampleSize < 0 || sampleTime > endUs) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, sampleSize, sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(info, 5_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = decoder.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = decoder.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && info.presentationTimeUs >= startUs) {
                            if (pcmOut.size() + info.size <= MAX_AUDIO_PCM_BYTES) {
                                val chunk = ByteArray(info.size)
                                outBuf.position(info.offset)
                                outBuf.get(chunk)
                                pcmOut.write(chunk)
                            } else {
                                outputDone = true
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            val rawPcm = pcmOut.toByteArray()
            if (rawPcm.size < channelCount * 4) return null
            val reversed = reversePcm16Frames(rawPcm, channelCount)
            ReversedPcmAudio(reversed, sampleRate, channelCount)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }
}

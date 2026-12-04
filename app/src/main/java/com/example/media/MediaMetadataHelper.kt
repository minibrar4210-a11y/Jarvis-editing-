package com.example.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.model.AudioTrackItem
import com.example.model.MediaClip
import com.example.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

object MediaMetadataHelper {

    private const val THUMB_MAX_EDGE = 320

    suspend fun inspectVisualUri(context: Context, uri: Uri): MediaClip =
        withContext(Dispatchers.IO) {
            val mimeType = context.contentResolver.getType(uri).orEmpty()
            val displayName = resolveDisplayName(context, uri) ?: "Imported Clip"
            val durableUri = ensureDurableMediaUri(context, uri, displayName, mimeType)
            val isImage = mimeType.startsWith("image/")

            if (isImage) {
                val (w, h) = extractImageDimensions(context, durableUri)
                val thumbPath = extractAndCacheImageThumbnail(context, durableUri)
                MediaClip(
                    uriString = durableUri.toString(),
                    displayName = displayName,
                    mediaType = MediaType.PHOTO,
                    originalDurationMs = 4000L,
                    trimStartMs = 0L,
                    trimEndMs = 4000L,
                    width = w,
                    height = h,
                    thumbnailPath = thumbPath
                )
            } else {
                val info = extractVideoInfoAndThumbnail(context, durableUri)
                val safeDuration = info.durationMs.coerceAtLeast(1000L)
                MediaClip(
                    uriString = durableUri.toString(),
                    displayName = displayName,
                    mediaType = MediaType.VIDEO,
                    originalDurationMs = safeDuration,
                    trimStartMs = 0L,
                    trimEndMs = safeDuration,
                    width = info.width,
                    height = info.height,
                    thumbnailPath = info.thumbnailPath
                )
            }
        }

    suspend fun ensureThumbnailForClip(context: Context, clip: MediaClip): String? =
        withContext(Dispatchers.IO) {
            val existing = clip.thumbnailPath
            if (!existing.isNullOrBlank() && File(existing).exists()) {
                return@withContext existing
            }
            val uri = runCatching { Uri.parse(clip.uriString) }.getOrNull() ?: return@withContext null
            if (clip.mediaType == MediaType.PHOTO) {
                extractAndCacheImageThumbnail(context, uri)
            } else {
                extractVideoInfoAndThumbnail(context, uri).thumbnailPath
            }
        }

    fun isUriReadable(context: Context, uriString: String): Boolean {
        if (uriString.isBlank()) return false
        return try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                val path = uri.path ?: return false
                File(path).exists() && File(path).canRead()
            } else {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun inspectAudioUri(context: Context, uri: Uri): AudioTrackItem =
        withContext(Dispatchers.IO) {
            val mimeType = context.contentResolver.getType(uri).orEmpty()
            val displayName = resolveDisplayName(context, uri) ?: "Local Audio"
            val durableUri = ensureDurableMediaUri(context, uri, displayName, mimeType)
            val durationMs = extractDurationMs(context, durableUri).coerceAtLeast(3000L)
            AudioTrackItem(
                uriString = durableUri.toString(),
                title = displayName.substringBeforeLast('.'),
                durationMs = durationMs,
                startOnTimelineMs = 0L,
                volume = 0.85f,
                muted = false,
                isSynthesized = false
            )
        }

    private data class VideoInspectionResult(
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val thumbnailPath: String?
    )

    private fun extractVideoInfoAndThumbnail(context: Context, uri: Uri): VideoInspectionResult {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 5000L
            val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val (width, height) = if (rotation == 90 || rotation == 270) {
                rawHeight to rawWidth
            } else {
                rawWidth to rawHeight
            }

            val thumbFile = thumbnailFileForUri(context, uri)
            val thumbPath = if (thumbFile.exists() && thumbFile.length() > 0L) {
                thumbFile.absolutePath
            } else {
                val frameTimeUs = if (duration > 800L) 300_000L else 0L
                val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        frameTimeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        THUMB_MAX_EDGE,
                        THUMB_MAX_EDGE
                    ) ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } else {
                    retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (bitmap != null) {
                    saveScaledThumbnail(bitmap, thumbFile)
                } else {
                    null
                }
            }

            VideoInspectionResult(
                durationMs = duration,
                width = width,
                height = height,
                thumbnailPath = thumbPath
            )
        } catch (_: Exception) {
            VideoInspectionResult(durationMs = 5000L, width = 0, height = 0, thumbnailPath = null)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractImageDimensions(context: Context, uri: Uri): Pair<Int, Int> {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
            opts.outWidth.coerceAtLeast(0) to opts.outHeight.coerceAtLeast(0)
        } catch (_: Exception) {
            0 to 0
        }
    }

    private fun extractAndCacheImageThumbnail(context: Context, uri: Uri): String? {
        val thumbFile = thumbnailFileForUri(context, uri)
        if (thumbFile.exists() && thumbFile.length() > 0L) {
            return thumbFile.absolutePath
        }
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val maxDim = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sampleSize = 1
            while (maxDim / (sampleSize * 2) >= THUMB_MAX_EDGE) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null
            saveScaledThumbnail(decoded, thumbFile)
        } catch (_: Exception) {
            null
        }
    }

    private fun saveScaledThumbnail(source: Bitmap, outFile: File): String? {
        return try {
            val maxEdge = max(source.width, source.height).coerceAtLeast(1)
            val bitmapToSave = if (maxEdge > THUMB_MAX_EDGE) {
                val scale = THUMB_MAX_EDGE.toFloat() / maxEdge.toFloat()
                val targetW = (source.width * scale).toInt().coerceAtLeast(1)
                val targetH = (source.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(source, targetW, targetH, true).also {
                    if (it !== source) source.recycle()
                }
            } else {
                source
            }
            outFile.parentFile?.mkdirs()
            FileOutputStream(outFile).use { fos ->
                bitmapToSave.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            bitmapToSave.recycle()
            outFile.absolutePath
        } catch (_: Exception) {
            runCatching { source.recycle() }
            null
        }
    }

    private fun thumbnailFileForUri(context: Context, uri: Uri): File {
        val dir = File(context.cacheDir, "thumbs").apply { mkdirs() }
        val hash = uri.toString().hashCode().toUInt().toString(16)
        return File(dir, "thumb_$hash.jpg")
    }

    private fun extractDurationMs(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 5000L
        } catch (_: Exception) {
            5000L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    internal fun buildDurableImportFileName(
        uriString: String,
        displayName: String,
        mimeType: String
    ): String {
        val hash = uriString.hashCode().toUInt().toString(16)
        val extFromName = displayName
            .substringAfterLast('.', "")
            .lowercase()
            .filter { it.isLetterOrDigit() }
            .takeIf { it.length in 2..5 }
        val ext = extFromName ?: when {
            mimeType.contains("mp4", ignoreCase = true) -> "mp4"
            mimeType.contains("quicktime", ignoreCase = true) -> "mov"
            mimeType.contains("matroska", ignoreCase = true) -> "mkv"
            mimeType.contains("webm", ignoreCase = true) -> "webm"
            mimeType.contains("jpeg", ignoreCase = true) || mimeType.contains("jpg", ignoreCase = true) -> "jpg"
            mimeType.contains("png", ignoreCase = true) -> "png"
            mimeType.contains("webp", ignoreCase = true) -> "webp"
            mimeType.contains("mpeg", ignoreCase = true) -> "mp3"
            mimeType.contains("mp4a", ignoreCase = true) || mimeType.contains("aac", ignoreCase = true) -> "m4a"
            mimeType.contains("wav", ignoreCase = true) -> "wav"
            mimeType.contains("ogg", ignoreCase = true) -> "ogg"
            mimeType.startsWith("video/", ignoreCase = true) -> "mp4"
            mimeType.startsWith("image/", ignoreCase = true) -> "jpg"
            mimeType.startsWith("audio/", ignoreCase = true) -> "m4a"
            else -> "bin"
        }
        return "media_${hash}.${ext}"
    }

    private fun ensureDurableMediaUri(
        context: Context,
        uri: Uri,
        displayName: String,
        mimeType: String
    ): Uri {
        if (uri.scheme == "file") return uri
        takePersistablePermissionSafe(context, uri)
        if (hasPersistableReadPermission(context, uri)) {
            return uri
        }
        return copyToAppPrivateMedia(context, uri, displayName, mimeType) ?: uri
    }

    private fun hasPersistableReadPermission(context: Context, uri: Uri): Boolean {
        return runCatching {
            context.contentResolver.persistedUriPermissions.any {
                it.uri == uri && it.isReadPermission
            }
        }.getOrDefault(false)
    }

    private fun copyToAppPrivateMedia(
        context: Context,
        uri: Uri,
        displayName: String,
        mimeType: String
    ): Uri? {
        return try {
            val dir = File(context.filesDir, "imported_media").apply { mkdirs() }
            val destFile = File(dir, buildDurableImportFileName(uri.toString(), displayName, mimeType))
            if (destFile.exists() && destFile.length() > 0L) {
                return Uri.fromFile(destFile)
            }
            val tmpFile = File(dir, "${destFile.name}.tmp")
            val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
                true
            } ?: false
            if (copied && tmpFile.exists() && tmpFile.length() > 0L) {
                if (destFile.exists()) destFile.delete()
                if (tmpFile.renameTo(destFile)) {
                    Uri.fromFile(destFile)
                } else {
                    tmpFile.copyTo(destFile, overwrite = true)
                    tmpFile.delete()
                    Uri.fromFile(destFile)
                }
            } else {
                tmpFile.delete()
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun takePersistablePermissionSafe(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }
}

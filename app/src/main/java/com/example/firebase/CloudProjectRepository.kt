package com.example.firebase

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.model.AspectRatioPreset
import com.example.model.AudioTrackItem
import com.example.model.ClipKeyframe
import com.example.model.ColorAdjustments
import com.example.model.CropMode
import com.example.model.ExportResolution
import com.example.model.FilterPreset
import com.example.model.MediaClip
import com.example.model.MediaType
import com.example.model.StickerOverlayItem
import com.example.model.TextAnimationStyle
import com.example.model.TextOverlayItem
import com.example.model.TransitionType
import com.example.model.VideoProject
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class CloudUserProfileDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Creator",
    val handle: String = "@jarvis_editor",
    val email: String? = null,
    val photoUrl: String? = null,
    val proPreviewEnabled: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

sealed interface CloudProjectsSnapshotState {
    data class Success(val projects: List<VideoProject>) : CloudProjectsSnapshotState
    data class Error(val message: String, val code: String? = null) : CloudProjectsSnapshotState
}

/**
 * Cloud Firestore repository for Jarvis Editing profiles and video project backups.
 * Strictly binds to the single named Firestore database ID from firebase_applet_config.xml
 * and enforces authentication checks on every read and write.
 */
class CloudProjectRepository(context: Context) {

    private val appContext = context.applicationContext

    private val db: FirebaseFirestore by lazy {
        val dbId = appContext.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(dbId)
    }

    private fun requireUserId(): String {
        val uid = Firebase.auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "Authentication required for Cloud Firestore access." }
        return uid
    }

    private fun userDocRef(uid: String) =
        db.collection("users").document(uid)

    private fun userProjectsCollection(uid: String) =
        userDocRef(uid).collection("projects")

    suspend fun upsertUserProfile(
        user: FirebaseUser,
        displayName: String,
        handle: String,
        proPreviewEnabled: Boolean
    ): Result<Unit> {
        val uid = user.uid
        if (uid.isBlank()) {
            return Result.failure(IllegalStateException("User UID is blank."))
        }
        val path = "users/$uid"
        val cleanName = displayName.trim().ifBlank { user.displayName?.trim().orEmpty() }
            .ifBlank { "Jarvis Creator" }
            .take(80)
        val normalizedHandle = handle.trim().ifBlank {
            val emailPrefix = user.email?.substringBefore("@")?.replace(Regex("[^a-zA-Z0-9_]"), "")
            if (!emailPrefix.isNullOrBlank()) "@$emailPrefix" else "@jarvis_editor"
        }.let { if (it.startsWith("@")) it else "@$it" }.take(50)
        val cleanEmail = user.email?.trim()?.take(160)?.takeIf { it.isNotBlank() }
        val cleanPhoto = user.photoUrl?.toString()?.trim()?.take(500)?.takeIf { it.isNotBlank() }

        return try {
            val docRef = userDocRef(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val createMap = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "handle" to normalizedHandle,
                    "email" to cleanEmail,
                    "photoUrl" to cleanPhoto,
                    "proPreviewEnabled" to proPreviewEnabled,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(createMap).await()
            } else {
                val updateMap = mapOf<String, Any?>(
                    "displayName" to cleanName,
                    "handle" to normalizedHandle,
                    "email" to cleanEmail,
                    "photoUrl" to cleanPhoto,
                    "proPreviewEnabled" to proPreviewEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchUserProfile(uid: String): Result<CloudUserProfileDto?> {
        if (uid.isBlank()) return Result.success(null)
        val path = "users/$uid"
        return try {
            val snap = userDocRef(uid).get().await()
            if (!snap.exists()) {
                Result.success(null)
            } else {
                val dto = snap.toObject(
                    CloudUserProfileDto::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                Result.success(dto)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    /**
     * Real-time Firestore listener for the signed-in user's backed-up projects.
     * Uses two-tier CancellationException -> FirebaseFirestoreException unwrapping so Compose
     * collection never crashes on network or permission changes.
     */
    fun observeCloudProjects(uid: String): Flow<CloudProjectsSnapshotState> {
        val path = "users/$uid/projects"
        return userProjectsCollection(uid)
            .orderBy("clientUpdatedAtMs", Query.Direction.DESCENDING)
            .snapshots()
            .map<_, CloudProjectsSnapshotState> { snapshot ->
                val decoded = snapshot.documents.mapNotNull { doc ->
                    decodeProjectDocument(doc)
                }
                CloudProjectsSnapshotState.Success(decoded)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError != null) {
                    handleFirestoreError(firestoreError, OperationType.LIST, path)
                    emit(
                        CloudProjectsSnapshotState.Error(
                            message = firestoreError.localizedMessage ?: "Cloud project sync error",
                            code = firestoreError.code.name
                        )
                    )
                } else if (error is CancellationException) {
                    throw error
                } else {
                    val asException = error as? Exception ?: Exception(error)
                    handleFirestoreError(asException, OperationType.LIST, path)
                    emit(
                        CloudProjectsSnapshotState.Error(
                            message = error.localizedMessage ?: "Unexpected cloud sync failure"
                        )
                    )
                }
            }
    }

    suspend fun backupProject(project: VideoProject): Result<Unit> {
        val pathPreview = "users/<current>/projects/${project.id}"
        return try {
            val uid = requireUserId()
            val safeProjectId = sanitizeDocumentId(project.id)
            val path = "users/$uid/projects/$safeProjectId"
            try {
                val docRef = userProjectsCollection(uid).document(safeProjectId)
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    docRef.set(toCreateProjectMap(uid, project)).await()
                } else {
                    docRef.update(toUpdateProjectMap(project)).await()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, path)
                Result.failure(e)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, pathPreview)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudProject(projectId: String): Result<Unit> {
        val safeProjectId = sanitizeDocumentId(projectId)
        val pathPreview = "users/<current>/projects/$safeProjectId"
        return try {
            val uid = requireUserId()
            val path = "users/$uid/projects/$safeProjectId"
            try {
                userProjectsCollection(uid).document(safeProjectId).delete().await()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, path)
                Result.failure(e)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, pathPreview)
            Result.failure(e)
        }
    }

    private fun sanitizeDocumentId(rawId: String): String {
        val cleaned = rawId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return cleaned.take(128).ifBlank { "project_${System.currentTimeMillis()}" }
    }

    private fun toCreateProjectMap(uid: String, project: VideoProject): Map<String, Any> {
        val mutable = toMutableProjectFields(project).toMutableMap()
        mutable["userId"] = uid
        mutable["clientCreatedAtMs"] = project.createdAtMs.coerceAtLeast(1L)
        mutable["createdAt"] = FieldValue.serverTimestamp()
        mutable["updatedAt"] = FieldValue.serverTimestamp()
        return mutable
    }

    private fun toUpdateProjectMap(project: VideoProject): Map<String, Any> {
        val mutable = toMutableProjectFields(project).toMutableMap()
        mutable["updatedAt"] = FieldValue.serverTimestamp()
        return mutable
    }

    private fun toMutableProjectFields(project: VideoProject): Map<String, Any> {
        val safeName = project.name.trim().ifBlank { "Untitled Edit" }.take(120)
        val safeFps = project.targetFps.coerceIn(24, 60)
        val safeDuration = project.totalDurationMs.coerceIn(0L, 36_000_000L)
        val safeUpdated = project.updatedAtMs.coerceAtLeast(1L)

        val colorMap = mapOf(
            "brightness" to project.colorAdjustments.brightness.coerceIn(-1f, 1f).toDouble(),
            "contrast" to project.colorAdjustments.contrast.coerceIn(0f, 3f).toDouble(),
            "saturation" to project.colorAdjustments.saturation.coerceIn(0f, 3f).toDouble()
        )

        val clipMaps = project.clips.take(50).map { clip ->
            mapOf(
                "clipId" to clip.id,
                "uriString" to clip.uriString,
                "displayName" to clip.displayName.take(120),
                "mediaType" to clip.mediaType.name,
                "originalDurationMs" to clip.originalDurationMs,
                "trimStartMs" to clip.trimStartMs,
                "trimEndMs" to clip.trimEndMs,
                "width" to clip.width,
                "height" to clip.height,
                "speed" to clip.speed.toDouble(),
                "rotationDegrees" to clip.rotationDegrees,
                "flipHorizontal" to clip.flipHorizontal,
                "cropModeId" to clip.cropMode.id,
                "reversed" to clip.isReversed,
                "volume" to clip.volume.toDouble(),
                "audioFadeInMs" to clip.audioFadeInMs,
                "audioFadeOutMs" to clip.audioFadeOutMs,
                "keyframes" to clip.keyframes.take(24).map { kf ->
                    mapOf(
                        "keyframeId" to kf.id,
                        "timeOffsetMs" to kf.timeOffsetMs,
                        "scale" to kf.scale.toDouble(),
                        "translationX" to kf.translationX.toDouble(),
                        "translationY" to kf.translationY.toDouble(),
                        "rotationDegrees" to kf.rotationDegrees.toDouble(),
                        "opacity" to kf.opacity.toDouble()
                    )
                },
                "transitionAfterId" to clip.transitionAfter.id
            )
        }

        val audioMaps = project.audioTracks.take(20).map { track ->
            mapOf(
                "trackId" to track.id,
                "uriString" to track.uriString,
                "title" to track.title.take(120),
                "durationMs" to track.durationMs,
                "startOnTimelineMs" to track.startOnTimelineMs,
                "volume" to track.volume.toDouble(),
                "muted" to track.muted,
                "synthesized" to track.isSynthesized,
                "fadeInMs" to track.fadeInMs,
                "fadeOutMs" to track.fadeOutMs
            )
        }

        val textMaps = project.textOverlays.take(60).map { overlay ->
            mapOf(
                "overlayId" to overlay.id,
                "text" to overlay.text.take(300),
                "fontId" to overlay.fontId,
                "colorHex" to overlay.colorHex,
                "backgroundHex" to overlay.backgroundHex,
                "fontSizeSp" to overlay.fontSizeSp.toDouble(),
                "startMs" to overlay.startMs,
                "endMs" to overlay.endMs,
                "normalizedX" to overlay.normalizedX.toDouble(),
                "normalizedY" to overlay.normalizedY.toDouble(),
                "subtitle" to overlay.isSubtitle,
                "hasGlow" to overlay.hasGlow,
                "animationId" to overlay.animation.id
            )
        }

        val stickerMaps = project.stickers.take(40).map { sticker ->
            mapOf(
                "stickerId" to sticker.id,
                "symbol" to sticker.symbol.take(24),
                "label" to sticker.label.take(60),
                "accentHex" to sticker.accentHex,
                "startMs" to sticker.startMs,
                "endMs" to sticker.endMs,
                "normalizedX" to sticker.normalizedX.toDouble(),
                "normalizedY" to sticker.normalizedY.toDouble(),
                "scale" to sticker.scale.toDouble()
            )
        }

        return mapOf(
            "name" to safeName,
            "aspectRatioId" to project.aspectRatio.id,
            "targetFps" to safeFps,
            "targetResolutionId" to project.targetResolution.id,
            "filterPresetId" to project.filterPreset.id.take(40),
            "colorAdjustments" to colorMap,
            "clips" to clipMaps,
            "audioTracks" to audioMaps,
            "textOverlays" to textMaps,
            "stickers" to stickerMaps,
            "beatMarkersMs" to project.beatMarkersMs.take(300),
            "totalDurationMs" to safeDuration,
            "draftAutoSaved" to project.isDraftAutoSaved,
            "clientUpdatedAtMs" to safeUpdated
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun decodeProjectDocument(doc: DocumentSnapshot): VideoProject? {
        val data = doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
        val name = (data["name"] as? String)?.takeIf { it.isNotBlank() } ?: "Synced Project"
        val aspectRatio = AspectRatioPreset.fromId(data["aspectRatioId"] as? String ?: "9:16")
        val targetFps = (data["targetFps"] as? Number)?.toInt()?.coerceIn(24, 60) ?: 30
        val targetRes = ExportResolution.fromId(data["targetResolutionId"] as? String ?: "1080p")
        val filterPreset = FilterPreset.fromId(data["filterPresetId"] as? String ?: "original")

        val colorMap = data["colorAdjustments"] as? Map<String, Any?>
        val colorAdjustments = ColorAdjustments(
            brightness = (colorMap?.get("brightness") as? Number)?.toFloat() ?: 0f,
            contrast = (colorMap?.get("contrast") as? Number)?.toFloat() ?: 1f,
            saturation = (colorMap?.get("saturation") as? Number)?.toFloat() ?: 1f
        )

        val rawClips = data["clips"] as? List<Map<String, Any?>> ?: emptyList()
        val clips = rawClips.mapNotNull { m ->
            val uri = m["uriString"] as? String ?: return@mapNotNull null
            val mediaTypeRaw = m["mediaType"] as? String ?: MediaType.VIDEO.name
            val mediaType = MediaType.entries.firstOrNull { it.name == mediaTypeRaw } ?: MediaType.VIDEO
            MediaClip(
                id = (m["clipId"] as? String)?.takeIf { it.isNotBlank() } ?: doc.id,
                uriString = uri,
                displayName = (m["displayName"] as? String) ?: "Clip",
                mediaType = mediaType,
                originalDurationMs = (m["originalDurationMs"] as? Number)?.toLong() ?: 5000L,
                trimStartMs = (m["trimStartMs"] as? Number)?.toLong() ?: 0L,
                trimEndMs = (m["trimEndMs"] as? Number)?.toLong() ?: 5000L,
                width = (m["width"] as? Number)?.toInt() ?: 0,
                height = (m["height"] as? Number)?.toInt() ?: 0,
                thumbnailPath = null,
                speed = (m["speed"] as? Number)?.toFloat() ?: 1f,
                rotationDegrees = (m["rotationDegrees"] as? Number)?.toInt() ?: 0,
                flipHorizontal = (m["flipHorizontal"] as? Boolean) ?: false,
                cropMode = CropMode.fromId(m["cropModeId"] as? String ?: "fit"),
                isReversed = (m["reversed"] as? Boolean) ?: false,
                volume = (m["volume"] as? Number)?.toFloat() ?: 1f,
                audioFadeInMs = (m["audioFadeInMs"] as? Number)?.toLong() ?: 0L,
                audioFadeOutMs = (m["audioFadeOutMs"] as? Number)?.toLong() ?: 0L,
                keyframes = (m["keyframes"] as? List<Map<String, Any?>> ?: emptyList()).map { km ->
                    ClipKeyframe(
                        id = (km["keyframeId"] as? String)?.takeIf { it.isNotBlank() } ?: "kf_${System.nanoTime()}",
                        timeOffsetMs = (km["timeOffsetMs"] as? Number)?.toLong() ?: 0L,
                        scale = (km["scale"] as? Number)?.toFloat() ?: 1f,
                        translationX = (km["translationX"] as? Number)?.toFloat() ?: 0f,
                        translationY = (km["translationY"] as? Number)?.toFloat() ?: 0f,
                        rotationDegrees = (km["rotationDegrees"] as? Number)?.toFloat() ?: 0f,
                        opacity = (km["opacity"] as? Number)?.toFloat() ?: 1f
                    )
                },
                transitionAfter = TransitionType.fromId(m["transitionAfterId"] as? String ?: "none")
            )
        }

        val rawAudio = data["audioTracks"] as? List<Map<String, Any?>> ?: emptyList()
        val audioTracks = rawAudio.mapNotNull { m ->
            val uri = m["uriString"] as? String ?: return@mapNotNull null
            AudioTrackItem(
                id = (m["trackId"] as? String)?.takeIf { it.isNotBlank() } ?: "audio_${System.nanoTime()}",
                uriString = uri,
                title = (m["title"] as? String) ?: "Audio Track",
                durationMs = (m["durationMs"] as? Number)?.toLong() ?: 15000L,
                startOnTimelineMs = (m["startOnTimelineMs"] as? Number)?.toLong() ?: 0L,
                volume = (m["volume"] as? Number)?.toFloat() ?: 0.8f,
                muted = (m["muted"] as? Boolean) ?: false,
                isSynthesized = (m["synthesized"] as? Boolean) ?: false,
                fadeInMs = (m["fadeInMs"] as? Number)?.toLong() ?: 0L,
                fadeOutMs = (m["fadeOutMs"] as? Number)?.toLong() ?: 0L
            )
        }

        val rawText = data["textOverlays"] as? List<Map<String, Any?>> ?: emptyList()
        val textOverlays = rawText.mapNotNull { m ->
            val text = m["text"] as? String ?: return@mapNotNull null
            TextOverlayItem(
                id = (m["overlayId"] as? String)?.takeIf { it.isNotBlank() } ?: "txt_${System.nanoTime()}",
                text = text,
                fontId = (m["fontId"] as? String) ?: "orbitron",
                colorHex = (m["colorHex"] as? Number)?.toLong() ?: 0xFF00E5FF,
                backgroundHex = (m["backgroundHex"] as? Number)?.toLong() ?: 0x9906070B,
                fontSizeSp = (m["fontSizeSp"] as? Number)?.toFloat() ?: 24f,
                startMs = (m["startMs"] as? Number)?.toLong() ?: 0L,
                endMs = (m["endMs"] as? Number)?.toLong() ?: 4000L,
                normalizedX = (m["normalizedX"] as? Number)?.toFloat() ?: 0.5f,
                normalizedY = (m["normalizedY"] as? Number)?.toFloat() ?: 0.78f,
                isSubtitle = (m["subtitle"] as? Boolean) ?: false,
                hasGlow = (m["hasGlow"] as? Boolean) ?: true,
                animation = TextAnimationStyle.fromId(m["animationId"] as? String ?: "none")
            )
        }

        val rawStickers = data["stickers"] as? List<Map<String, Any?>> ?: emptyList()
        val stickers = rawStickers.mapNotNull { m ->
            val symbol = m["symbol"] as? String ?: return@mapNotNull null
            StickerOverlayItem(
                id = (m["stickerId"] as? String)?.takeIf { it.isNotBlank() } ?: "stk_${System.nanoTime()}",
                symbol = symbol,
                label = (m["label"] as? String) ?: "Sticker",
                accentHex = (m["accentHex"] as? Number)?.toLong() ?: 0xFF9B5DE5,
                startMs = (m["startMs"] as? Number)?.toLong() ?: 0L,
                endMs = (m["endMs"] as? Number)?.toLong() ?: 4000L,
                normalizedX = (m["normalizedX"] as? Number)?.toFloat() ?: 0.82f,
                normalizedY = (m["normalizedY"] as? Number)?.toFloat() ?: 0.18f,
                scale = (m["scale"] as? Number)?.toFloat() ?: 1.0f
            )
        }

        val beatMarkers = (data["beatMarkersMs"] as? List<*>)
            ?.mapNotNull { (it as? Number)?.toLong() }
            ?: emptyList()

        val createdAtMs = (data["clientCreatedAtMs"] as? Number)?.toLong()
            ?: (data["createdAt"] as? Timestamp)?.toDate()?.time
            ?: System.currentTimeMillis()
        val updatedAtMs = (data["clientUpdatedAtMs"] as? Number)?.toLong()
            ?: (data["updatedAt"] as? Timestamp)?.toDate()?.time
            ?: createdAtMs

        return VideoProject(
            id = doc.id,
            name = name,
            aspectRatio = aspectRatio,
            targetFps = targetFps,
            targetResolution = targetRes,
            filterPreset = filterPreset,
            colorAdjustments = colorAdjustments,
            clips = clips,
            audioTracks = audioTracks,
            textOverlays = textOverlays,
            stickers = stickers,
            beatMarkersMs = beatMarkers,
            lastExportPath = null,
            isDraftAutoSaved = (data["draftAutoSaved"] as? Boolean) ?: true,
            createdAtMs = createdAtMs,
            updatedAtMs = updatedAtMs
        )
    }
}

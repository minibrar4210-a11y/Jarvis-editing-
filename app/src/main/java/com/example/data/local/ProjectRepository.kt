package com.example.data.local

import com.example.model.HistoryCheckpoint
import com.example.model.VideoProject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class ProjectRepository(
    private val projectDao: ProjectDao,
    private val historyDao: HistoryDao
) {
    val allProjects: Flow<List<VideoProject>> = projectDao.observeAllProjects().map { list ->
        list.mapNotNull { entity ->
            runCatching { ProjectJsonCodec.decode(entity.payloadJson) }.getOrNull()
        }
    }

    fun observeHistory(projectId: String): Flow<List<HistoryCheckpoint>> =
        historyDao.observeHistoryForProject(projectId).map { entities ->
            entities.map {
                HistoryCheckpoint(
                    id = it.id,
                    projectId = it.projectId,
                    actionLabel = it.actionLabel,
                    timestampMs = it.timestampMs,
                    snapshotJson = it.snapshotJson
                )
            }
        }

    suspend fun getProject(projectId: String): VideoProject? {
        val entity = projectDao.getProjectById(projectId) ?: return null
        return runCatching { ProjectJsonCodec.decode(entity.payloadJson) }.getOrNull()
    }

    suspend fun saveProject(project: VideoProject, checkpointLabel: String? = null) {
        val now = System.currentTimeMillis()
        val updated = project.copy(updatedAtMs = now)
        val encoded = ProjectJsonCodec.encode(updated)
        projectDao.upsertProject(
            ProjectEntity(
                id = updated.id,
                name = updated.name,
                aspectRatioId = updated.aspectRatio.id,
                payloadJson = encoded,
                isDraftAutoSaved = updated.isDraftAutoSaved,
                createdAtMs = updated.createdAtMs,
                updatedAtMs = now
            )
        )
        if (!checkpointLabel.isNullOrBlank()) {
            historyDao.insertCheckpoint(
                HistoryEntity(
                    projectId = updated.id,
                    actionLabel = checkpointLabel,
                    snapshotJson = encoded,
                    timestampMs = now
                )
            )
        }
    }

    /**
     * Upserts a project received from Cloud Firestore while preserving its original [updatedAtMs]
     * so timestamp-based conflict resolution remains deterministic and does not re-trigger uploads.
     */
    suspend fun upsertSyncedProject(project: VideoProject) {
        val encoded = ProjectJsonCodec.encode(project)
        projectDao.upsertProject(
            ProjectEntity(
                id = project.id,
                name = project.name,
                aspectRatioId = project.aspectRatio.id,
                payloadJson = encoded,
                isDraftAutoSaved = project.isDraftAutoSaved,
                createdAtMs = project.createdAtMs,
                updatedAtMs = project.updatedAtMs
            )
        )
    }

    suspend fun duplicateProject(source: VideoProject): VideoProject {
        val now = System.currentTimeMillis()
        val copy = source.copy(
            id = UUID.randomUUID().toString(),
            name = "${source.name} (Copy)",
            lastExportPath = null,
            createdAtMs = now,
            updatedAtMs = now
        )
        saveProject(copy, "Duplicated from ${source.name}")
        return copy
    }

    suspend fun deleteProject(projectId: String) {
        historyDao.clearHistoryForProject(projectId)
        projectDao.deleteProjectById(projectId)
    }

    fun decodeCheckpoint(snapshotJson: String): VideoProject? =
        runCatching { ProjectJsonCodec.decode(snapshotJson) }.getOrNull()
}

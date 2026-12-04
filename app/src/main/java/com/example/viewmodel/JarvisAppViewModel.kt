package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiStudioRepository
import com.example.data.ai.AiToolResponse
import com.example.data.ai.AndroidTtsEngine
import com.example.data.ai.FirebaseAiStudioRepository
import com.example.data.local.JarvisDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.ProjectRepository
import com.example.firebase.CloudProjectRepository
import com.example.firebase.CloudProjectsSnapshotState
import com.example.firebase.GoogleAuthHelper
import com.example.firebase.GoogleSignInOutcome
import com.example.media.ConnectivityMonitor
import com.example.media.ExportUiState
import com.example.media.MediaMetadataHelper
import com.example.media.ProceduralAudioGenerator
import com.example.media.VideoExportEngine
import com.example.media.VideoReverseProcessor
import com.example.model.AiLanguage
import com.example.model.AiToolType
import com.example.model.AppSettingsState
import com.example.model.AspectRatioPreset
import com.example.model.AudioTrackItem
import com.example.model.ClipKeyframe
import com.example.model.CloudSyncStatus
import com.example.model.ColorAdjustments
import com.example.model.CreatorProfile
import com.example.model.CropMode
import com.example.model.ExportResolution
import com.example.model.FilterPreset
import com.example.model.HistoryCheckpoint
import com.example.model.MediaClip
import com.example.model.MediaType
import com.example.model.StickerOverlayItem
import com.example.model.SynthTrackPreset
import com.example.model.TemplatePreset
import com.example.model.TextAnimationStyle
import com.example.model.TextOverlayItem
import com.example.model.TransitionType
import com.example.model.VideoProject
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Success(val response: AiToolResponse) : AiUiState
    data class Error(val message: String) : AiUiState
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class JarvisAppViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val database = JarvisDatabase.getInstance(appContext)
    private val projectRepository = ProjectRepository(database.projectDao(), database.historyDao())
    private val preferencesRepository = PreferencesRepository(appContext)
    private val connectivityMonitor = ConnectivityMonitor(appContext)
    private val cloudProjectRepository = CloudProjectRepository(appContext)
    private val aiRepository: AiStudioRepository = FirebaseAiStudioRepository()
    private val ttsEngine = AndroidTtsEngine(appContext)
    private val exportEngine = VideoExportEngine(appContext)

    private val _firebaseUser = MutableStateFlow<FirebaseUser?>(runCatching { Firebase.auth.currentUser }.getOrNull())
    val firebaseUser: StateFlow<FirebaseUser?> = _firebaseUser.asStateFlow()

    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading: StateFlow<Boolean> = _isAuthLoading.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _cloudSyncStatus = MutableStateFlow(CloudSyncStatus.LOCAL_ONLY)
    val cloudSyncStatus: StateFlow<CloudSyncStatus> = _cloudSyncStatus.asStateFlow()

    private val _pendingSyncProjectIds = MutableStateFlow<Set<String>>(emptySet())
    val pendingSyncProjectIds: StateFlow<Set<String>> = _pendingSyncProjectIds.asStateFlow()

    private val _cloudSyncedProjectIds = MutableStateFlow<Set<String>>(emptySet())
    val cloudSyncedProjectIds: StateFlow<Set<String>> = _cloudSyncedProjectIds.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    private val pendingDeleteProjectIds = mutableSetOf<String>()
    private val syncFlushMutex = Mutex()
    private var cloudObserverJob: Job? = null
    private var autoSignInAttempted = false

    val allProjects: StateFlow<List<VideoProject>> = projectRepository.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val settings: StateFlow<AppSettingsState> = preferencesRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppSettingsState())

    val profile: StateFlow<CreatorProfile> = combine(
        preferencesRepository.profileFlow,
        _firebaseUser
    ) { localProfile, fbUser ->
        if (fbUser != null) {
            val resolvedName = localProfile.displayName
                .takeIf { it.isNotBlank() && it != "Local Creator" }
                ?: fbUser.displayName?.takeIf { it.isNotBlank() }
                ?: fbUser.email?.substringBefore("@")
                ?: "Jarvis Creator"
            val resolvedHandle = localProfile.handle
                .takeIf { it.isNotBlank() && it != "@jarvis_editor" }
                ?: fbUser.email?.substringBefore("@")?.let { "@${it.replace(Regex("[^a-zA-Z0-9_]"), "")}" }
                ?: "@jarvis_editor"
            localProfile.copy(
                displayName = resolvedName,
                handle = resolvedHandle,
                isSignedInLocally = true,
                firebaseUid = fbUser.uid,
                email = fbUser.email,
                photoUrl = fbUser.photoUrl?.toString()
            )
        } else {
            localProfile.copy(firebaseUid = null, email = null, photoUrl = null)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CreatorProfile())

    val isOnline: StateFlow<Boolean> = connectivityMonitor.observeOnlineStatus()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    private val _activeProject = MutableStateFlow<VideoProject?>(null)
    val activeProject: StateFlow<VideoProject?> = _activeProject.asStateFlow()

    private val _selectedClipId = MutableStateFlow<String?>(null)
    val selectedClipId: StateFlow<String?> = _selectedClipId.asStateFlow()

    private val _playheadMs = MutableStateFlow(0L)
    val playheadMs: StateFlow<Long> = _playheadMs.asStateFlow()

    private val undoStack = ArrayDeque<VideoProject>()
    private val redoStack = ArrayDeque<VideoProject>()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _reverseProgress = MutableStateFlow<Int?>(null)
    val reverseProgress: StateFlow<Int?> = _reverseProgress.asStateFlow()

    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private val _cacheSizeMb = MutableStateFlow(0f)
    val cacheSizeMb: StateFlow<Float> = _cacheSizeMb.asStateFlow()

    val activeProjectHistory: StateFlow<List<HistoryCheckpoint>> = _activeProject
        .flatMapLatest { project ->
            if (project == null) flowOf(emptyList()) else projectRepository.observeHistory(project.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private var autoSaveJob: Job? = null
    private var pendingAutoSaveProject: VideoProject? = null
    private var pendingAutoSaveCheckpoint: String? = null
    private val persistFlushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        val user = auth.currentUser
        _firebaseUser.value = user
        if (user != null) {
            startCloudSyncForUser(user)
        } else {
            detachCloudListeners()
            _cloudSyncedProjectIds.value = emptySet()
            _cloudSyncStatus.value = CloudSyncStatus.LOCAL_ONLY
            _lastSyncError.value = null
        }
    }

    init {
        refreshCacheSize()
        runCatching { Firebase.auth.addAuthStateListener(authStateListener) }
        viewModelScope.launch {
            isOnline.collect { online ->
                val user = _firebaseUser.value
                if (user != null) {
                    if (online) {
                        flushPendingCloudQueue()
                    } else if (_pendingSyncProjectIds.value.isNotEmpty() || pendingDeleteProjectIds.isNotEmpty()) {
                        _cloudSyncStatus.value = CloudSyncStatus.QUEUED_OFFLINE
                    }
                }
            }
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun clearAuthError() {
        _authError.value = null
    }

    private fun postNotice(message: String) {
        _statusBanner.value = message
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            preferencesRepository.setOnboardingCompleted(true)
        }
    }

    // --- Firebase Authentication (Google Sign-In via Credential Manager) ---

    fun attemptSilentGoogleSignIn(activityContext: Context) {
        if (autoSignInAttempted || _firebaseUser.value != null) return
        autoSignInAttempted = true
        viewModelScope.launch {
            when (val outcome = GoogleAuthHelper.attemptAutoSignIn(activityContext)) {
                is GoogleSignInOutcome.Success -> {
                    _firebaseUser.value = outcome.user
                    syncUserProfileToCloud(outcome.user)
                }
                else -> Unit
            }
        }
    }

    fun signInWithGoogle(activityContext: Context) {
        if (_isAuthLoading.value) return
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authError.value = null
            when (val outcome = GoogleAuthHelper.signInWithGoogle(activityContext)) {
                is GoogleSignInOutcome.Success -> {
                    _firebaseUser.value = outcome.user
                    val displayName = outcome.user.displayName?.takeIf { it.isNotBlank() }
                        ?: profile.value.displayName
                    val handle = outcome.user.email?.substringBefore("@")
                        ?.replace(Regex("[^a-zA-Z0-9_]"), "")
                        ?.takeIf { it.isNotBlank() }
                        ?.let { "@$it" }
                        ?: profile.value.handle
                    preferencesRepository.saveLocalProfile(displayName, handle)
                    syncUserProfileToCloud(outcome.user, displayName, handle)
                    postNotice("Signed in with Google • Cloud sync active")
                }
                GoogleSignInOutcome.Cancelled -> {
                    _authError.value = null
                }
                GoogleSignInOutcome.NoSavedCredential -> {
                    _authError.value = "No Google account found on this device."
                }
                is GoogleSignInOutcome.Failure -> {
                    _authError.value = outcome.message
                }
            }
            _isAuthLoading.value = false
        }
    }

    fun signOutGoogle(context: Context) {
        viewModelScope.launch {
            _isAuthLoading.value = true
            GoogleAuthHelper.signOutFromFirebase(context) {
                detachCloudListeners()
            }
            _firebaseUser.value = null
            _cloudSyncedProjectIds.value = emptySet()
            _pendingSyncProjectIds.value = emptySet()
            pendingDeleteProjectIds.clear()
            _cloudSyncStatus.value = CloudSyncStatus.LOCAL_ONLY
            _lastSyncError.value = null
            _isAuthLoading.value = false
            postNotice("Signed out of Google Cloud • Local Room drafts kept safely on device")
        }
    }

    private fun detachCloudListeners() {
        cloudObserverJob?.cancel()
        cloudObserverJob = null
    }

    private fun startCloudSyncForUser(user: FirebaseUser) {
        if (user.uid.isBlank()) return
        detachCloudListeners()
        _cloudSyncStatus.value = if (isOnline.value) CloudSyncStatus.SYNCING else CloudSyncStatus.QUEUED_OFFLINE
        _lastSyncError.value = null

        viewModelScope.launch {
            if (isOnline.value) {
                syncUserProfileToCloud(user)
            }
        }

        cloudObserverJob = viewModelScope.launch {
            cloudProjectRepository.observeCloudProjects(user.uid).collect { snapshotState ->
                when (snapshotState) {
                    is CloudProjectsSnapshotState.Success -> {
                        _lastSyncError.value = null
                        reconcileCloudProjects(snapshotState.projects)
                    }
                    is CloudProjectsSnapshotState.Error -> {
                        _lastSyncError.value = snapshotState.message
                        _cloudSyncStatus.value = if (!isOnline.value) {
                            CloudSyncStatus.QUEUED_OFFLINE
                        } else {
                            CloudSyncStatus.SYNC_ERROR
                        }
                    }
                }
            }
        }
    }

    /**
     * Safe timestamp-based conflict resolution between Cloud Firestore and local Room projects:
     * - Remote project missing locally -> pull into Room.
     * - Remote project strictly newer than local (and local isn't pending upload) -> update Room while preserving local export path.
     * - Local project newer than remote or missing from cloud -> enqueue for cloud backup without overwriting local work.
     */
    private suspend fun reconcileCloudProjects(remoteProjects: List<VideoProject>) {
        val remoteById = remoteProjects.associateBy { it.id }
        _cloudSyncedProjectIds.value = remoteById.keys

        for (remote in remoteProjects) {
            if (remote.id in pendingDeleteProjectIds) continue
            val local = projectRepository.getProject(remote.id)
            if (local == null) {
                projectRepository.upsertSyncedProject(remote)
            } else if (remote.updatedAtMs > local.updatedAtMs && remote.id !in _pendingSyncProjectIds.value) {
                val merged = remote.copy(
                    lastExportPath = local.lastExportPath,
                    clips = remote.clips.map { rClip ->
                        val localThumb = local.clips.firstOrNull { it.id == rClip.id }?.thumbnailPath
                        if (localThumb != null) rClip.copy(thumbnailPath = localThumb) else rClip
                    }
                )
                projectRepository.upsertSyncedProject(merged)
                val active = _activeProject.value
                if (active?.id == merged.id && merged.updatedAtMs > active.updatedAtMs) {
                    _activeProject.value = merged
                }
            } else if (local.updatedAtMs > remote.updatedAtMs) {
                _pendingSyncProjectIds.value = _pendingSyncProjectIds.value + local.id
            }
        }

        val currentLocalProjects = allProjects.value
        for (local in currentLocalProjects) {
            if (local.id !in remoteById && local.id !in pendingDeleteProjectIds) {
                _pendingSyncProjectIds.value = _pendingSyncProjectIds.value + local.id
            }
        }

        if (_pendingSyncProjectIds.value.isNotEmpty() || pendingDeleteProjectIds.isNotEmpty()) {
            if (isOnline.value) {
                flushPendingCloudQueue()
            } else {
                _cloudSyncStatus.value = CloudSyncStatus.QUEUED_OFFLINE
            }
        } else {
            _cloudSyncStatus.value = CloudSyncStatus.SYNCED
        }
    }

    private fun queueProjectForCloudBackup(projectId: String) {
        if (_firebaseUser.value == null) {
            _cloudSyncStatus.value = CloudSyncStatus.LOCAL_ONLY
            return
        }
        pendingDeleteProjectIds.remove(projectId)
        _pendingSyncProjectIds.value = _pendingSyncProjectIds.value + projectId
        if (!isOnline.value) {
            _cloudSyncStatus.value = CloudSyncStatus.QUEUED_OFFLINE
            return
        }
        viewModelScope.launch {
            flushPendingCloudQueue()
        }
    }

    private fun queueProjectForCloudDelete(projectId: String) {
        _pendingSyncProjectIds.value = _pendingSyncProjectIds.value - projectId
        if (_firebaseUser.value == null) return
        pendingDeleteProjectIds.add(projectId)
        if (!isOnline.value) {
            _cloudSyncStatus.value = CloudSyncStatus.QUEUED_OFFLINE
            return
        }
        viewModelScope.launch {
            flushPendingCloudQueue()
        }
    }

    fun syncAllProjectsNow() {
        val user = _firebaseUser.value
        if (user == null) {
            postNotice("Sign in with Google in Account to enable Cloud Backup")
            return
        }
        if (!isOnline.value) {
            _pendingSyncProjectIds.value = _pendingSyncProjectIds.value + allProjects.value.map { it.id }
            _cloudSyncStatus.value = CloudSyncStatus.QUEUED_OFFLINE
            postNotice("Offline — queued ${allProjects.value.size} project(s) for automatic sync when online")
            return
        }
        viewModelScope.launch {
            _pendingSyncProjectIds.value = _pendingSyncProjectIds.value + allProjects.value.map { it.id }
            syncUserProfileToCloud(user)
            flushPendingCloudQueue()
            if (_cloudSyncStatus.value == CloudSyncStatus.SYNCED) {
                postNotice("All projects synced with Cloud Firestore")
            }
        }
    }

    private suspend fun flushPendingCloudQueue() = syncFlushMutex.withLock {
        if (_firebaseUser.value == null) {
            _cloudSyncStatus.value = CloudSyncStatus.LOCAL_ONLY
            return
        }
        if (!isOnline.value) {
            if (_pendingSyncProjectIds.value.isNotEmpty() || pendingDeleteProjectIds.isNotEmpty()) {
                _cloudSyncStatus.value = CloudSyncStatus.QUEUED_OFFLINE
            }
            return
        }

        val toUpload = _pendingSyncProjectIds.value.toList()
        val toDelete = pendingDeleteProjectIds.toList()
        if (toUpload.isEmpty() && toDelete.isEmpty()) {
            _cloudSyncStatus.value = CloudSyncStatus.SYNCED
            return
        }

        _cloudSyncStatus.value = CloudSyncStatus.SYNCING
        var hadError = false

        for (projectId in toUpload) {
            val local = projectRepository.getProject(projectId)
            if (local == null) {
                _pendingSyncProjectIds.value = _pendingSyncProjectIds.value - projectId
                continue
            }
            val res = cloudProjectRepository.backupProject(local)
            res.fold(
                onSuccess = {
                    _pendingSyncProjectIds.value = _pendingSyncProjectIds.value - projectId
                    _cloudSyncedProjectIds.value = _cloudSyncedProjectIds.value + projectId
                },
                onFailure = { err ->
                    hadError = true
                    _lastSyncError.value = err.localizedMessage ?: "Cloud backup failed"
                }
            )
        }

        for (deleteId in toDelete) {
            val res = cloudProjectRepository.deleteCloudProject(deleteId)
            res.fold(
                onSuccess = {
                    pendingDeleteProjectIds.remove(deleteId)
                    _cloudSyncedProjectIds.value = _cloudSyncedProjectIds.value - deleteId
                },
                onFailure = { err ->
                    hadError = true
                    _lastSyncError.value = err.localizedMessage ?: "Cloud delete failed"
                }
            )
        }

        _cloudSyncStatus.value = when {
            !isOnline.value && (_pendingSyncProjectIds.value.isNotEmpty() || pendingDeleteProjectIds.isNotEmpty()) ->
                CloudSyncStatus.QUEUED_OFFLINE
            hadError -> CloudSyncStatus.SYNC_ERROR
            else -> {
                _lastSyncError.value = null
                CloudSyncStatus.SYNCED
            }
        }
    }

    private suspend fun syncUserProfileToCloud(
        user: FirebaseUser,
        nameOverride: String? = null,
        handleOverride: String? = null
    ) {
        val current = profile.value
        val name = nameOverride ?: current.displayName
        val handle = handleOverride ?: current.handle
        cloudProjectRepository.upsertUserProfile(
            user = user,
            displayName = name,
            handle = handle,
            proPreviewEnabled = current.isProPreviewEnabled
        )
    }

    fun saveCreatorProfile(name: String, handle: String) {
        viewModelScope.launch {
            preferencesRepository.saveLocalProfile(name, handle)
            val fbUser = _firebaseUser.value
            if (fbUser != null && isOnline.value) {
                val res = cloudProjectRepository.upsertUserProfile(
                    user = fbUser,
                    displayName = name,
                    handle = handle,
                    proPreviewEnabled = profile.value.isProPreviewEnabled
                )
                if (res.isSuccess) {
                    postNotice("Creator profile synced to Cloud Firestore")
                } else {
                    postNotice("Saved locally (Cloud profile sync will retry online)")
                }
            } else {
                postNotice("Local creator profile updated")
            }
        }
    }

    fun signOutCreatorProfile() {
        viewModelScope.launch {
            preferencesRepository.signOutLocalProfile()
            postNotice("Switched to guest offline session")
        }
    }

    fun toggleProPreview(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setProPreview(enabled)
            _firebaseUser.value?.let { user ->
                if (isOnline.value) {
                    cloudProjectRepository.upsertUserProfile(
                        user = user,
                        displayName = profile.value.displayName,
                        handle = profile.value.handle,
                        proPreviewEnabled = enabled
                    )
                }
            }
            postNotice(if (enabled) "Jarvis Pro Preview activated" else "Switched to Standard Studio")
        }
    }

    fun updateAutoSave(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoSave(enabled) }
    }

    fun updateLowMemoryMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setLowMemoryMode(enabled) }
    }

    fun updateBeatSnap(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBeatSnap(enabled) }
    }

    fun updateDefaultResolution(resolution: ExportResolution) {
        viewModelScope.launch { preferencesRepository.setDefaultResolution(resolution) }
    }

    fun updateDefaultFps(fps: Int) {
        viewModelScope.launch { preferencesRepository.setDefaultFps(fps) }
    }

    fun refreshCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            val bytes = folderSizeBytes(appContext.cacheDir)
            _cacheSizeMb.value = bytes / (1024f * 1024f)
        }
    }

    fun clearAppCache() {
        viewModelScope.launch(Dispatchers.IO) {
            appContext.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            refreshCacheSize()
            withContext(Dispatchers.Main) {
                postNotice("Temporary render & audio cache cleared")
            }
        }
    }

    private fun folderSizeBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { folderSizeBytes(it) } ?: 0L
    }

    // --- Project Lifecycle ---

    fun openProject(projectId: String) {
        viewModelScope.launch {
            val existing = allProjects.value.firstOrNull { it.id == projectId }
                ?: projectRepository.getProject(projectId)
            if (existing != null) {
                undoStack.clear()
                redoStack.clear()
                syncUndoRedoFlags()
                _activeProject.value = existing
                _selectedClipId.value = existing.clips.firstOrNull()?.id
                _playheadMs.value = 0L
                _exportState.value = ExportUiState.Idle

                // Lazily restore cached thumbnails if system cache was cleared
                val needsThumbs = existing.clips.any {
                    it.thumbnailPath.isNullOrBlank() || !File(it.thumbnailPath).exists()
                }
                if (needsThumbs) {
                    val refreshedClips = existing.clips.map { clip ->
                        val ensured = MediaMetadataHelper.ensureThumbnailForClip(appContext, clip)
                        if (ensured != null && ensured != clip.thumbnailPath) {
                            clip.copy(thumbnailPath = ensured)
                        } else clip
                    }
                    val current = _activeProject.value
                    if (current?.id == existing.id && refreshedClips != current.clips) {
                        val updated = current.copy(clips = refreshedClips)
                        _activeProject.value = updated
                        projectRepository.saveProject(updated, null)
                    }
                }
            }
        }
    }

    fun createProject(
        name: String,
        aspectRatio: AspectRatioPreset,
        fps: Int,
        resolution: ExportResolution,
        initialUris: List<Uri>,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val clips = initialUris.map { MediaMetadataHelper.inspectVisualUri(appContext, it) }
            val project = VideoProject(
                id = UUID.randomUUID().toString(),
                name = name.trim().ifBlank { "Jarvis Edit ${allProjects.value.size + 1}" },
                aspectRatio = aspectRatio,
                targetFps = fps,
                targetResolution = resolution,
                clips = clips,
                isDraftAutoSaved = true
            )
            projectRepository.saveProject(project, "Project created (${clips.size} clips)")
            queueProjectForCloudBackup(project.id)
            undoStack.clear()
            redoStack.clear()
            syncUndoRedoFlags()
            _activeProject.value = project
            _selectedClipId.value = clips.firstOrNull()?.id
            _playheadMs.value = 0L
            onCreated(project.id)
        }
    }

    fun createProjectFromTemplate(template: TemplatePreset, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val beats = ProceduralAudioGenerator.generateBeatMarkers(template.beatBpm, 15_000L)
            val starterOverlay = TextOverlayItem(
                text = template.starterTitle,
                fontId = template.starterFontId,
                colorHex = template.accentHex,
                backgroundHex = 0xAA06070B,
                fontSizeSp = 28f,
                startMs = 0L,
                endMs = 4500L,
                normalizedX = 0.5f,
                normalizedY = 0.25f,
                hasGlow = true
            )
            val starterSticker = StickerOverlayItem(
                symbol = "● REC",
                label = "REC HUD",
                accentHex = template.accentHex,
                startMs = 0L,
                endMs = 6000L,
                normalizedX = 0.82f,
                normalizedY = 0.14f
            )
            val project = VideoProject(
                id = UUID.randomUUID().toString(),
                name = template.title,
                aspectRatio = template.aspectRatio,
                targetFps = settings.value.defaultFps,
                targetResolution = settings.value.defaultResolution,
                filterPreset = template.filterPreset,
                textOverlays = listOf(starterOverlay),
                stickers = listOf(starterSticker),
                beatMarkersMs = beats,
                isDraftAutoSaved = true
            )
            projectRepository.saveProject(project, "Created from template: ${template.title}")
            queueProjectForCloudBackup(project.id)
            undoStack.clear()
            redoStack.clear()
            syncUndoRedoFlags()
            _activeProject.value = project
            _selectedClipId.value = null
            _playheadMs.value = 0L
            onCreated(project.id)
        }
    }

    fun duplicateProject(project: VideoProject) {
        viewModelScope.launch {
            val copy = projectRepository.duplicateProject(project)
            queueProjectForCloudBackup(copy.id)
            postNotice("Duplicated '${project.name}'")
        }
    }

    fun renameProject(projectId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val target = allProjects.value.firstOrNull { it.id == projectId } ?: return@launch
            val updated = target.copy(name = clean)
            projectRepository.saveProject(updated, "Renamed to $clean")
            queueProjectForCloudBackup(projectId)
            if (_activeProject.value?.id == projectId) {
                _activeProject.value = updated
            }
            postNotice("Renamed project to '$clean'")
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            projectRepository.deleteProject(projectId)
            queueProjectForCloudDelete(projectId)
            if (_activeProject.value?.id == projectId) {
                _activeProject.value = null
                _selectedClipId.value = null
            }
            postNotice("Project deleted")
        }
    }

    fun ensureActiveProjectForQuickAction(): VideoProject {
        val current = _activeProject.value
        if (current != null) return current
        val existingFirst = allProjects.value.firstOrNull()
        if (existingFirst != null) {
            _activeProject.value = existingFirst
            _selectedClipId.value = existingFirst.clips.firstOrNull()?.id
            return existingFirst
        }
        val created = VideoProject(
            name = "Quick Cyber Draft",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            isDraftAutoSaved = true
        )
        _activeProject.value = created
        viewModelScope.launch {
            projectRepository.saveProject(created, "Quick draft initialized")
            queueProjectForCloudBackup(created.id)
        }
        return created
    }

    // --- Editor Mutations with Undo/Redo & Debounced Auto-Save ---

    private fun mutateActiveProject(
        actionLabel: String,
        recordHistoryCheckpoint: Boolean = false,
        transform: (VideoProject) -> VideoProject
    ) {
        val current = _activeProject.value ?: return
        val next = transform(current).copy(
            isDraftAutoSaved = true,
            updatedAtMs = System.currentTimeMillis()
        )
        if (next == current) return

        undoStack.addLast(current)
        if (undoStack.size > 30) undoStack.removeFirst()
        redoStack.clear()
        syncUndoRedoFlags()

        _activeProject.value = next
        scheduleAutoSave(next, if (recordHistoryCheckpoint) actionLabel else null)
    }

    private fun scheduleAutoSave(project: VideoProject, checkpointLabel: String?) {
        if (!settings.value.autoSaveEnabled && checkpointLabel == null) return
        pendingAutoSaveProject = project
        if (checkpointLabel != null) {
            pendingAutoSaveCheckpoint = checkpointLabel
        }
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(350L)
            val toSave = pendingAutoSaveProject ?: project
            val cpLabel = pendingAutoSaveCheckpoint
            pendingAutoSaveProject = null
            pendingAutoSaveCheckpoint = null
            projectRepository.saveProject(toSave, cpLabel)
            queueProjectForCloudBackup(toSave.id)
        }
    }

    /**
     * Immediately persists any debounced unsaved edits to Room before backgrounding,
     * navigating out of the editor, or clearing the ViewModel.
     */
    fun flushPendingAutoSave() {
        val toSave = pendingAutoSaveProject ?: return
        val cpLabel = pendingAutoSaveCheckpoint
        pendingAutoSaveProject = null
        pendingAutoSaveCheckpoint = null
        autoSaveJob?.cancel()
        autoSaveJob = null
        persistFlushScope.launch {
            runCatching {
                projectRepository.saveProject(toSave, cpLabel)
            }
        }
        queueProjectForCloudBackup(toSave.id)
    }

    fun saveActiveProjectManually() {
        val current = _activeProject.value ?: return
        viewModelScope.launch {
            projectRepository.saveProject(current, "Manual Save")
            queueProjectForCloudBackup(current.id)
            postNotice(
                if (_firebaseUser.value != null && isOnline.value) {
                    "Project saved locally & syncing to Cloud Firestore"
                } else if (_firebaseUser.value != null) {
                    "Project saved locally • Queued for Cloud sync when online"
                } else {
                    "Project saved to local studio"
                }
            )
        }
    }

    fun undo() {
        val current = _activeProject.value ?: return
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(current)
        syncUndoRedoFlags()
        _activeProject.value = previous
        if (_selectedClipId.value != null && previous.clips.none { it.id == _selectedClipId.value }) {
            _selectedClipId.value = previous.clips.firstOrNull()?.id
        }
        scheduleAutoSave(previous, null)
        postNotice("Undid last edit")
    }

    fun redo() {
        val current = _activeProject.value ?: return
        val restored = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(current)
        syncUndoRedoFlags()
        _activeProject.value = restored
        scheduleAutoSave(restored, null)
        postNotice("Redid edit")
    }

    fun restoreCheckpoint(checkpoint: HistoryCheckpoint) {
        val decoded = projectRepository.decodeCheckpoint(checkpoint.snapshotJson) ?: return
        val current = _activeProject.value
        if (current != null) {
            undoStack.addLast(current)
            redoStack.clear()
            syncUndoRedoFlags()
        }
        _activeProject.value = decoded
        _selectedClipId.value = decoded.clips.firstOrNull()?.id
        scheduleAutoSave(decoded, "Restored: ${checkpoint.actionLabel}")
        postNotice("Restored checkpoint: ${checkpoint.actionLabel}")
    }

    private fun syncUndoRedoFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    fun selectClip(clipId: String?) {
        _selectedClipId.value = clipId
    }

    fun updatePlayhead(ms: Long) {
        val maxMs = _activeProject.value?.totalDurationMs ?: 5000L
        _playheadMs.value = ms.coerceIn(0L, maxMs)
    }

    // --- Media Import, Trim, Split, Merge, Transform ---

    fun importMediaToActiveProject(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val imported = uris.map { MediaMetadataHelper.inspectVisualUri(appContext, it) }
            mutateActiveProject("Imported ${imported.size} clip(s)", recordHistoryCheckpoint = true) { p ->
                p.copy(clips = p.clips + imported)
            }
            if (_selectedClipId.value == null) {
                _selectedClipId.value = imported.firstOrNull()?.id
            }
            postNotice("Imported ${imported.size} clip(s) to timeline")
        }
    }

    fun updateSelectedClip(actionLabel: String, recordCheckpoint: Boolean = false, updater: (MediaClip) -> MediaClip) {
        val targetId = _selectedClipId.value ?: _activeProject.value?.clips?.firstOrNull()?.id ?: return
        mutateActiveProject(actionLabel, recordCheckpoint) { p ->
            p.copy(clips = p.clips.map { if (it.id == targetId) updater(it) else it })
        }
    }

    fun trimSelectedClip(startMs: Long, endMs: Long) {
        updateSelectedClip("Trimmed clip") { clip ->
            val safeStart = startMs.coerceIn(0L, (clip.originalDurationMs - 300L).coerceAtLeast(0L))
            val safeEnd = endMs.coerceIn(safeStart + 300L, clip.originalDurationMs.coerceAtLeast(safeStart + 300L))
            val newEffDur = (((safeEnd - safeStart).coerceAtLeast(300L)) / clip.speed.coerceIn(0.25f, 4f)).toLong()
            val clampedKeyframes = clip.keyframes.map { kf ->
                kf.copy(timeOffsetMs = kf.timeOffsetMs.coerceIn(0L, newEffDur))
            }
            clip.copy(
                trimStartMs = safeStart,
                trimEndMs = safeEnd,
                isReversed = false,
                reversedUriString = null,
                keyframes = clampedKeyframes
            )
        }
    }

    fun setPhotoClipDuration(durationMs: Long) {
        val safeDur = durationMs.coerceIn(1000L, 15_000L)
        updateSelectedClip("Photo duration ${"%.1fs".format(safeDur / 1000f)}") { clip ->
            if (clip.mediaType != MediaType.PHOTO) clip
            else clip.copy(
                originalDurationMs = safeDur,
                trimStartMs = 0L,
                trimEndMs = safeDur,
                keyframes = clip.keyframes.map { it.copy(timeOffsetMs = it.timeOffsetMs.coerceIn(0L, safeDur)) }
            )
        }
    }

    fun splitSelectedClipAtPlayhead() {
        val project = _activeProject.value ?: return
        val targetId = _selectedClipId.value ?: project.clips.firstOrNull()?.id ?: return
        val index = project.clips.indexOfFirst { it.id == targetId }
        if (index < 0) return

        val clip = project.clips[index]
        val offsetBeforeClip = project.clips.take(index).sumOf { it.effectiveDurationMs }
        val localOffsetEffective = (_playheadMs.value - offsetBeforeClip)
        val splitPointInSource = if (localOffsetEffective in 350L..(clip.effectiveDurationMs - 350L)) {
            clip.trimStartMs + (localOffsetEffective * clip.speed).toLong()
        } else {
            // Split cleanly at midpoint if playhead is outside clip bounds
            clip.trimStartMs + ((clip.trimEndMs - clip.trimStartMs) / 2L)
        }

        if (splitPointInSource <= clip.trimStartMs + 250L || splitPointInSource >= clip.trimEndMs - 250L) {
            postNotice("Clip is too short to split further")
            return
        }

        val leftEffectiveMs = (((splitPointInSource - clip.trimStartMs).coerceAtLeast(300L)) / clip.speed.coerceIn(0.25f, 4f)).toLong()
        val leftKeyframes = clip.keyframes.filter { it.timeOffsetMs <= leftEffectiveMs }
        val rightKeyframes = clip.keyframes
            .filter { it.timeOffsetMs > leftEffectiveMs }
            .map { it.copy(id = UUID.randomUUID().toString(), timeOffsetMs = (it.timeOffsetMs - leftEffectiveMs).coerceAtLeast(0L)) }

        val left = clip.copy(
            displayName = "${clip.displayName.substringBefore(" (")} (A)",
            trimEndMs = splitPointInSource,
            isReversed = false,
            reversedUriString = null,
            keyframes = leftKeyframes
        )
        val right = clip.copy(
            id = UUID.randomUUID().toString(),
            displayName = "${clip.displayName.substringBefore(" (")} (B)",
            trimStartMs = splitPointInSource,
            isReversed = false,
            reversedUriString = null,
            keyframes = rightKeyframes
        )

        mutateActiveProject("Split clip '${clip.displayName}'", recordHistoryCheckpoint = true) { p ->
            val mutable = p.clips.toMutableList()
            mutable[index] = left
            mutable.add(index + 1, right)
            p.copy(clips = mutable)
        }
        _selectedClipId.value = right.id
        postNotice("Split clip into two segments")
    }

    fun mergeSelectedWithNextClip() {
        val project = _activeProject.value ?: return
        val targetId = _selectedClipId.value ?: project.clips.firstOrNull()?.id ?: return
        val index = project.clips.indexOfFirst { it.id == targetId }
        if (index < 0 || index >= project.clips.lastIndex) {
            postNotice("Select a clip followed by another clip to merge")
            return
        }
        val first = project.clips[index]
        val second = project.clips[index + 1]

        if (first.uriString == second.uriString) {
            val shiftedSecondKeyframes = second.keyframes.map {
                it.copy(id = UUID.randomUUID().toString(), timeOffsetMs = it.timeOffsetMs + first.effectiveDurationMs)
            }
            val merged = first.copy(
                displayName = first.displayName.substringBefore(" (") + " (Merged)",
                trimStartMs = minOf(first.trimStartMs, second.trimStartMs),
                trimEndMs = maxOf(first.trimEndMs, second.trimEndMs),
                isReversed = false,
                reversedUriString = null,
                keyframes = (first.keyframes + shiftedSecondKeyframes).sortedBy { it.timeOffsetMs },
                transitionAfter = second.transitionAfter
            )
            mutateActiveProject("Merged adjacent clips", recordHistoryCheckpoint = true) { p ->
                val mutable = p.clips.toMutableList()
                mutable[index] = merged
                mutable.removeAt(index + 1)
                p.copy(clips = mutable)
            }
            postNotice("Merged adjacent segments into unified clip")
        } else {
            // Join distinct clips seamlessly with a smooth cross-dissolve bridge (rendered into 1 MP4 via Media3 Sequence)
            mutateActiveProject("Joined clips seamlessly for unified merge export", recordHistoryCheckpoint = true) { p ->
                val mutable = p.clips.toMutableList()
                mutable[index] = first.copy(transitionAfter = TransitionType.CROSS_DISSOLVE)
                p.copy(clips = mutable)
            }
            postNotice("Linked clips for seamless multi-clip merge on export")
        }
    }

    fun deleteSelectedClip() {
        val targetId = _selectedClipId.value ?: return
        mutateActiveProject("Removed clip", recordHistoryCheckpoint = true) { p ->
            p.copy(clips = p.clips.filterNot { it.id == targetId })
        }
        _selectedClipId.value = _activeProject.value?.clips?.firstOrNull()?.id
        postNotice("Clip removed from timeline")
    }

    fun moveSelectedClip(direction: Int) {
        val project = _activeProject.value ?: return
        val targetId = _selectedClipId.value ?: return
        val idx = project.clips.indexOfFirst { it.id == targetId }
        val newIdx = idx + direction
        if (idx < 0 || newIdx !in project.clips.indices) return
        reorderClip(idx, newIdx)
    }

    fun reorderClip(fromIndex: Int, toIndex: Int) {
        val project = _activeProject.value ?: return
        if (fromIndex == toIndex) return
        if (fromIndex !in project.clips.indices || toIndex !in project.clips.indices) return

        val movedClip = project.clips[fromIndex]
        mutateActiveProject("Reordered '${movedClip.displayName}'", recordHistoryCheckpoint = true) { p ->
            if (fromIndex !in p.clips.indices || toIndex !in p.clips.indices) return@mutateActiveProject p
            val list = p.clips.toMutableList()
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            p.copy(clips = list)
        }
        _selectedClipId.value = movedClip.id
        postNotice("Reordered '${movedClip.displayName}' to slot ${toIndex + 1}")
    }

    fun rotateSelectedClip90() {
        updateSelectedClip("Rotated clip 90°", recordCheckpoint = true) {
            it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360)
        }
    }

    fun toggleFlipSelectedClip() {
        updateSelectedClip("Flipped clip horizontally", recordCheckpoint = true) {
            it.copy(flipHorizontal = !it.flipHorizontal)
        }
    }

    fun setSelectedClipCrop(cropMode: CropMode) {
        updateSelectedClip("Crop mode: ${cropMode.label}", recordCheckpoint = true) {
            it.copy(cropMode = cropMode)
        }
    }

    fun setSelectedClipSpeed(speed: Float) {
        updateSelectedClip("Speed ${"%.2fx".format(speed)}") {
            it.copy(speed = speed.coerceIn(0.25f, 4.0f))
        }
    }

    fun toggleReverseSelectedClip() {
        if (_reverseProgress.value != null) return
        val project = _activeProject.value ?: return
        val targetId = _selectedClipId.value ?: project.clips.firstOrNull()?.id ?: return
        val clip = project.clips.firstOrNull { it.id == targetId } ?: return
        if (clip.mediaType != MediaType.VIDEO) {
            postNotice("Reverse is supported on video clips only")
            return
        }

        // Toggle back to original immediately if currently reversed
        if (clip.isReversed) {
            updateSelectedClip("Restored forward video", recordCheckpoint = true) {
                it.copy(isReversed = false)
            }
            postNotice("Restored original forward clip")
            return
        }

        // Reuse existing pre-rendered reversed file if still on disk
        val cachedUri = clip.reversedUriString
        if (!cachedUri.isNullOrBlank()) {
            val cachedPath = runCatching { Uri.parse(cachedUri).path }.getOrNull()
            if (!cachedPath.isNullOrBlank() && File(cachedPath).exists() && File(cachedPath).length() > 0L) {
                updateSelectedClip("Enabled reversed video", recordCheckpoint = true) {
                    it.copy(isReversed = true)
                }
                postNotice("Reversed video activated")
                return
            }
        }

        viewModelScope.launch {
            _reverseProgress.value = 1
            val result = VideoReverseProcessor.reverseVideoClip(
                context = appContext,
                clip = clip,
                lowMemoryMode = settings.value.lowMemorySafeMode
            ) { pct ->
                _reverseProgress.value = pct
            }
            _reverseProgress.value = null
            result.fold(
                onSuccess = { res ->
                    val revUri = Uri.fromFile(res.outputFile).toString()
                    mutateActiveProject("Reversed video '${clip.displayName}'", recordHistoryCheckpoint = true) { p ->
                        p.copy(
                            clips = p.clips.map {
                                if (it.id == clip.id) {
                                    it.copy(isReversed = true, reversedUriString = revUri)
                                } else it
                            }
                        )
                    }
                    refreshCacheSize()
                    val audioNote = if (res.audioReversed) "video + audio reversed" else "video reversed (silent audio)"
                    postNotice("Reversed '${clip.displayName}' (${res.frameCount} frames, $audioNote)")
                },
                onFailure = { err ->
                    postNotice("Reverse failed: ${err.localizedMessage ?: "Unsupported codec or low memory"}")
                }
            )
        }
    }

    fun toggleMuteSelectedClip() {
        updateSelectedClip("Toggled clip mute", recordCheckpoint = true) {
            val nextVol = if (it.volume > 0.01f) 0f else 1.0f
            it.copy(volume = nextVol)
        }
    }

    fun setSelectedClipVolume(volume: Float) {
        updateSelectedClip("Adjusted clip volume") {
            it.copy(volume = volume.coerceIn(0f, 1f))
        }
    }

    fun setSelectedClipAudioFades(fadeInMs: Long, fadeOutMs: Long) {
        updateSelectedClip("Clip audio fades") { clip ->
            val maxFade = (clip.effectiveDurationMs / 2L).coerceAtLeast(0L)
            clip.copy(
                audioFadeInMs = fadeInMs.coerceIn(0L, maxFade),
                audioFadeOutMs = fadeOutMs.coerceIn(0L, maxFade)
            )
        }
    }

    fun setSelectedClipTransition(transition: TransitionType) {
        updateSelectedClip("Transition: ${transition.displayName}", recordCheckpoint = true) {
            it.copy(transitionAfter = transition)
        }
    }

    // --- Keyframe Animations ---

    fun upsertKeyframeAtPlayhead(
        scale: Float,
        translationX: Float,
        translationY: Float,
        rotationDegrees: Float,
        opacity: Float
    ) {
        val project = _activeProject.value ?: return
        val targetId = _selectedClipId.value ?: project.clips.firstOrNull()?.id ?: return
        val clipIndex = project.clips.indexOfFirst { it.id == targetId }
        if (clipIndex < 0) return
        val clip = project.clips[clipIndex]
        val startBefore = project.clips.take(clipIndex).sumOf { it.effectiveDurationMs }
        val localTime = (_playheadMs.value - startBefore).coerceIn(0L, clip.effectiveDurationMs)

        updateSelectedClip("Updated keyframe") { c ->
            val existingIdx = c.keyframes.indexOfFirst { kotlin.math.abs(it.timeOffsetMs - localTime) <= 180L }
            val nextKf = ClipKeyframe(
                id = if (existingIdx >= 0) c.keyframes[existingIdx].id else UUID.randomUUID().toString(),
                timeOffsetMs = localTime,
                scale = scale.coerceIn(0.4f, 3.0f),
                translationX = translationX.coerceIn(-0.6f, 0.6f),
                translationY = translationY.coerceIn(-0.6f, 0.6f),
                rotationDegrees = rotationDegrees.coerceIn(-180f, 180f),
                opacity = opacity.coerceIn(0.1f, 1.0f)
            )
            val updatedList = c.keyframes.toMutableList()
            if (existingIdx >= 0) {
                updatedList[existingIdx] = nextKf
            } else {
                updatedList.add(nextKf)
            }
            c.copy(keyframes = updatedList.sortedBy { it.timeOffsetMs })
        }
    }

    fun removeKeyframeAtPlayhead() {
        val project = _activeProject.value ?: return
        val targetId = _selectedClipId.value ?: project.clips.firstOrNull()?.id ?: return
        val clipIndex = project.clips.indexOfFirst { it.id == targetId }
        if (clipIndex < 0) return
        val clip = project.clips[clipIndex]
        if (clip.keyframes.isEmpty()) return
        val startBefore = project.clips.take(clipIndex).sumOf { it.effectiveDurationMs }
        val localTime = (_playheadMs.value - startBefore).coerceIn(0L, clip.effectiveDurationMs)
        val nearest = clip.keyframes.minByOrNull { kotlin.math.abs(it.timeOffsetMs - localTime) } ?: return

        updateSelectedClip("Removed keyframe", recordCheckpoint = true) { c ->
            c.copy(keyframes = c.keyframes.filterNot { it.id == nearest.id })
        }
        postNotice("Removed nearest keyframe")
    }

    fun applyKeyframePreset(presetId: String) {
        val project = _activeProject.value ?: return
        val targetId = _selectedClipId.value ?: project.clips.firstOrNull()?.id ?: return
        val clip = project.clips.firstOrNull { it.id == targetId } ?: return
        val dur = clip.effectiveDurationMs.coerceAtLeast(600L)

        val keyframes = when (presetId) {
            "zoom_in" -> listOf(
                ClipKeyframe(timeOffsetMs = 0L, scale = 1.0f),
                ClipKeyframe(timeOffsetMs = dur, scale = 1.38f)
            )
            "zoom_out" -> listOf(
                ClipKeyframe(timeOffsetMs = 0L, scale = 1.38f),
                ClipKeyframe(timeOffsetMs = dur, scale = 1.0f)
            )
            "pan_right" -> listOf(
                ClipKeyframe(timeOffsetMs = 0L, scale = 1.24f, translationX = -0.10f),
                ClipKeyframe(timeOffsetMs = dur, scale = 1.24f, translationX = 0.10f)
            )
            "spin_pop" -> listOf(
                ClipKeyframe(timeOffsetMs = 0L, scale = 0.85f, rotationDegrees = -12f, opacity = 0.7f),
                ClipKeyframe(timeOffsetMs = dur / 2L, scale = 1.18f, rotationDegrees = 0f, opacity = 1.0f),
                ClipKeyframe(timeOffsetMs = dur, scale = 1.0f, rotationDegrees = 6f, opacity = 1.0f)
            )
            else -> emptyList()
        }

        updateSelectedClip("Keyframe preset: $presetId", recordCheckpoint = true) {
            it.copy(keyframes = keyframes)
        }
        postNotice(if (keyframes.isEmpty()) "Cleared clip keyframes" else "Applied '$presetId' keyframe motion")
    }

    // --- Canvas, Filters, Color Grading, Beat Markers ---

    fun setAspectRatio(ratio: AspectRatioPreset) {
        mutateActiveProject("Canvas ratio ${ratio.label}", recordHistoryCheckpoint = true) {
            it.copy(aspectRatio = ratio)
        }
    }

    fun setFilterPreset(filter: FilterPreset) {
        mutateActiveProject("Applied filter: ${filter.displayName}", recordHistoryCheckpoint = true) {
            it.copy(filterPreset = filter)
        }
    }

    fun updateColorAdjustments(adjustments: ColorAdjustments) {
        mutateActiveProject("Adjusted color grading") {
            it.copy(colorAdjustments = adjustments)
        }
    }

    fun toggleBeatMarkerAtPlayhead() {
        val pos = _playheadMs.value
        mutateActiveProject("Updated beat marker") { p ->
            val existing = p.beatMarkersMs.firstOrNull { kotlin.math.abs(it - pos) < 250L }
            val updated = if (existing != null) {
                p.beatMarkersMs.filterNot { it == existing }
            } else {
                (p.beatMarkersMs + pos).sorted()
            }
            p.copy(beatMarkersMs = updated)
        }
    }

    fun generateAutoBeatMarkers(bpm: Int) {
        val project = _activeProject.value ?: return
        val markers = ProceduralAudioGenerator.generateBeatMarkers(bpm, project.totalDurationMs.coerceAtLeast(10_000L))
        mutateActiveProject("Generated $bpm BPM beat markers", recordHistoryCheckpoint = true) {
            it.copy(beatMarkersMs = markers)
        }
        postNotice("Placed ${markers.size} beat markers at $bpm BPM")
    }

    // --- Audio Tracks ---

    fun importLocalAudioUri(uri: Uri) {
        viewModelScope.launch {
            ensureActiveProjectForQuickAction()
            val track = MediaMetadataHelper.inspectAudioUri(appContext, uri)
            mutateActiveProject("Added audio: ${track.title}", recordHistoryCheckpoint = true) { p ->
                p.copy(audioTracks = p.audioTracks + track)
            }
            postNotice("Attached local audio '${track.title}' to timeline")
        }
    }

    fun attachSynthPresetToProject(preset: SynthTrackPreset) {
        viewModelScope.launch {
            ensureActiveProjectForQuickAction()
            val uri = ProceduralAudioGenerator.ensureTrackFile(appContext, preset)
            val track = AudioTrackItem(
                uriString = uri.toString(),
                title = preset.title,
                durationMs = preset.durationSec * 1000L,
                startOnTimelineMs = 0L,
                volume = 0.8f,
                muted = false,
                isSynthesized = true
            )
            mutateActiveProject("Added synth track: ${preset.title}", recordHistoryCheckpoint = true) { p ->
                val beats = if (p.beatMarkersMs.isEmpty()) {
                    ProceduralAudioGenerator.generateBeatMarkers(preset.bpm, p.totalDurationMs.coerceAtLeast(12_000L))
                } else p.beatMarkersMs
                p.copy(audioTracks = p.audioTracks + track, beatMarkersMs = beats)
            }
            refreshCacheSize()
            postNotice("Added '${preset.title}' + ${preset.bpm} BPM beat markers")
        }
    }

    fun updateAudioTrackVolume(trackId: String, volume: Float) {
        mutateActiveProject("Adjusted music volume") { p ->
            p.copy(audioTracks = p.audioTracks.map {
                if (it.id == trackId) it.copy(volume = volume.coerceIn(0f, 1f)) else it
            })
        }
    }

    fun updateAudioTrackFades(trackId: String, fadeInMs: Long, fadeOutMs: Long) {
        mutateActiveProject("Updated audio fades", recordHistoryCheckpoint = true) { p ->
            p.copy(audioTracks = p.audioTracks.map {
                if (it.id == trackId) {
                    it.copy(
                        fadeInMs = fadeInMs.coerceIn(0L, 6000L),
                        fadeOutMs = fadeOutMs.coerceIn(0L, 6000L)
                    )
                } else it
            })
        }
    }

    fun toggleAudioTrackMute(trackId: String) {
        mutateActiveProject("Toggled audio mute") { p ->
            p.copy(audioTracks = p.audioTracks.map {
                if (it.id == trackId) it.copy(muted = !it.muted) else it
            })
        }
    }

    fun removeAudioTrack(trackId: String) {
        mutateActiveProject("Removed audio track", recordHistoryCheckpoint = true) { p ->
            p.copy(audioTracks = p.audioTracks.filterNot { it.id == trackId })
        }
    }

    // --- Text, Subtitles & Stickers ---

    fun addTextOverlay(overlay: TextOverlayItem) {
        ensureActiveProjectForQuickAction()
        mutateActiveProject("Added text: ${overlay.text.take(18)}", recordHistoryCheckpoint = true) { p ->
            p.copy(textOverlays = p.textOverlays + overlay)
        }
        postNotice("Added text overlay to timeline")
    }

    fun updateTextOverlayAnimation(overlayId: String, animation: TextAnimationStyle) {
        mutateActiveProject("Text animation: ${animation.displayName}", recordHistoryCheckpoint = true) { p ->
            p.copy(textOverlays = p.textOverlays.map {
                if (it.id == overlayId) it.copy(animation = animation) else it
            })
        }
        postNotice("Applied '${animation.displayName}' title animation")
    }

    fun applySubtitlesBatch(subtitles: List<TextOverlayItem>) {
        if (subtitles.isEmpty()) return
        ensureActiveProjectForQuickAction()
        mutateActiveProject("Applied ${subtitles.size} AI captions", recordHistoryCheckpoint = true) { p ->
            p.copy(textOverlays = p.textOverlays + subtitles)
        }
        postNotice("Applied ${subtitles.size} timed captions to active project")
    }

    fun removeTextOverlay(id: String) {
        mutateActiveProject("Removed text overlay", recordHistoryCheckpoint = true) { p ->
            p.copy(textOverlays = p.textOverlays.filterNot { it.id == id })
        }
    }

    fun addStickerOverlay(sticker: StickerOverlayItem) {
        ensureActiveProjectForQuickAction()
        mutateActiveProject("Added sticker: ${sticker.label}", recordHistoryCheckpoint = true) { p ->
            p.copy(stickers = p.stickers + sticker)
        }
        postNotice("Added '${sticker.label}' sticker to timeline")
    }

    fun removeStickerOverlay(id: String) {
        mutateActiveProject("Removed sticker", recordHistoryCheckpoint = true) { p ->
            p.copy(stickers = p.stickers.filterNot { it.id == id })
        }
    }

    // --- AI Studio (Firebase AI Logic) & Real On-Device TTS ---

    fun runAiTool(tool: AiToolType, prompt: String, language: AiLanguage = AiLanguage.ENGLISH) {
        viewModelScope.launch {
            if (tool != AiToolType.TEXT_TO_SPEECH && !isOnline.value) {
                _aiState.value = AiUiState.Error(
                    "Internet connection required for Jarvis Cloud AI (Gemini). Video editing and on-device Text-to-Speech continue working offline."
                )
                return@launch
            }
            _aiState.value = AiUiState.Loading
            val result = aiRepository.generate(tool, prompt, language, _activeProject.value)
            result.fold(
                onSuccess = { _aiState.value = AiUiState.Success(it) },
                onFailure = { _aiState.value = AiUiState.Error(it.localizedMessage ?: "AI generation failed") }
            )
        }
    }

    fun speakTtsPreview(text: String, rate: Float, pitch: Float, language: AiLanguage = AiLanguage.ENGLISH) {
        viewModelScope.launch {
            val res = ttsEngine.speakPreview(text, rate, pitch, language)
            res.onFailure { postNotice(it.localizedMessage ?: "TTS unavailable on device") }
        }
    }

    fun stopTtsPreview() {
        ttsEngine.stopSpeaking()
    }

    fun synthesizeTtsToTimeline(
        text: String,
        rate: Float,
        pitch: Float,
        language: AiLanguage = AiLanguage.ENGLISH
    ) {
        viewModelScope.launch {
            ensureActiveProjectForQuickAction()
            val res = ttsEngine.synthesizeToWavFile(text, rate, pitch, language)
            res.fold(
                onSuccess = { (uri, durationMs) ->
                    val track = AudioTrackItem(
                        uriString = uri.toString(),
                        title = "AI Voiceover (${text.take(14)})",
                        durationMs = durationMs,
                        startOnTimelineMs = _playheadMs.value,
                        volume = 1.0f,
                        isSynthesized = true
                    )
                    mutateActiveProject("Synthesized TTS voiceover", recordHistoryCheckpoint = true) { p ->
                        p.copy(audioTracks = p.audioTracks + track)
                    }
                    refreshCacheSize()
                    postNotice("Voiceover WAV synthesized & added to timeline!")
                },
                onFailure = { err ->
                    postNotice(err.localizedMessage ?: "Could not synthesize voiceover WAV")
                }
            )
        }
    }

    // --- Media3 Transformer Export ---

    fun startVideoExport(
        project: VideoProject,
        resolution: ExportResolution,
        fps: Int,
        useHevc: Boolean
    ) {
        exportEngine.startExport(
            project = project,
            resolution = resolution,
            fps = fps,
            useHevc = useHevc,
            lowMemoryMode = settings.value.lowMemorySafeMode
        ) { state ->
            _exportState.value = state
            if (state is ExportUiState.Completed) {
                viewModelScope.launch {
                    val updated = project.copy(
                        targetResolution = resolution,
                        targetFps = fps,
                        lastExportPath = state.outputFilePath,
                        updatedAtMs = System.currentTimeMillis()
                    )
                    projectRepository.saveProject(updated, "Exported ${resolution.label} ${fps}fps")
                    queueProjectForCloudBackup(updated.id)
                    if (_activeProject.value?.id == project.id) {
                        _activeProject.value = updated
                    }
                }
            }
        }
    }

    fun cancelVideoExport() {
        exportEngine.cancelExport()
        _exportState.value = ExportUiState.Idle
        postNotice("Export cancelled")
    }

    fun resetExportState() {
        _exportState.value = ExportUiState.Idle
    }

    override fun onCleared() {
        flushPendingAutoSave()
        super.onCleared()
        detachCloudListeners()
        runCatching { Firebase.auth.removeAuthStateListener(authStateListener) }
        exportEngine.cancelExport()
        ttsEngine.release()
    }
}

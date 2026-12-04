package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CloudSyncStatus
import com.example.model.VideoProject
import com.example.model.formatTimecode
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HudBadge
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonGlowButton
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.OfflineStatusBanner
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MyProjectsScreen(
    projects: List<VideoProject>,
    isOnline: Boolean,
    isCloudSignedIn: Boolean,
    cloudSyncStatus: CloudSyncStatus,
    pendingSyncIds: Set<String>,
    cloudSyncedIds: Set<String>,
    onSyncNow: () -> Unit,
    onOpenAuth: () -> Unit,
    onNewProject: () -> Unit,
    onOpenProject: (String) -> Unit,
    onExportProject: (String) -> Unit,
    onDuplicateProject: (VideoProject) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDeleteProject: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf("All") }
    var renameTarget by remember { mutableStateOf<VideoProject?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    val filters = listOf("All", "9:16", "16:9", "1:1", "Exported")

    val filteredProjects = remember(projects, searchQuery, activeFilter) {
        projects.filter { project ->
            val matchesQuery = searchQuery.isBlank() ||
                project.name.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (activeFilter) {
                "9:16", "16:9", "1:1" -> project.aspectRatio.id == activeFilter
                "Exported" -> project.lastExportPath != null
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    val syncColor = when (cloudSyncStatus) {
        CloudSyncStatus.SYNCED -> NeonEmerald
        CloudSyncStatus.SYNCING -> ElectricBlue
        CloudSyncStatus.QUEUED_OFFLINE -> NeonAmber
        CloudSyncStatus.SYNC_ERROR -> CrimsonError
        CloudSyncStatus.LOCAL_ONLY -> TextSecondary
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        OfflineStatusBanner(isOnline = isOnline)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("MY PROJECTS", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
                        Text(
                            text = "${projects.size} drafts • Offline Room + Cloud Firestore backup",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    NeonGlowButton(
                        text = "New",
                        icon = Icons.Filled.Add,
                        onClick = onNewProject,
                        testTag = "projects_new_button"
                    )
                }
            }

            // Compact Cloud Backup & Offline Queue Status Bar
            item {
                ObsidianCard(
                    borderColor = syncColor.copy(alpha = 0.45f),
                    backgroundColor = CarbonSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = when (cloudSyncStatus) {
                                    CloudSyncStatus.SYNCED -> Icons.Filled.CloudDone
                                    CloudSyncStatus.SYNCING -> Icons.Filled.CloudSync
                                    CloudSyncStatus.QUEUED_OFFLINE -> Icons.Filled.CloudQueue
                                    CloudSyncStatus.SYNC_ERROR, CloudSyncStatus.LOCAL_ONLY -> Icons.Filled.CloudOff
                                },
                                contentDescription = "Cloud sync state",
                                tint = syncColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (pendingSyncIds.isNotEmpty()) {
                                        "${cloudSyncStatus.label} • ${pendingSyncIds.size} queued"
                                    } else {
                                        cloudSyncStatus.label
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = syncColor
                                )
                                Text(
                                    text = when {
                                        !isCloudSignedIn -> "Sign in with Google to back up projects across devices"
                                        !isOnline -> "Editing offline — changes auto-sync when internet returns"
                                        cloudSyncStatus == CloudSyncStatus.SYNCED -> "Projects backed up safely to Cloud Firestore"
                                        else -> "Cloud Firestore sync connected"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        if (isCloudSignedIn) {
                            IconButton(
                                onClick = onSyncNow,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("projects_sync_now_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Sync,
                                    contentDescription = "Sync projects now",
                                    tint = ElectricBlue
                                )
                            }
                        } else {
                            TextButton(
                                onClick = onOpenAuth,
                                modifier = Modifier.testTag("projects_sign_in_button")
                            ) {
                                Text("Sign In", color = ElectricBlue)
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Filled.Search, null, tint = ElectricBlue) },
                    placeholder = { Text("Search drafts & projects...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricBlue,
                        unfocusedBorderColor = HairlineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = CarbonSurface,
                        unfocusedContainerColor = CarbonSurface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filters.forEach { f ->
                        val active = f == activeFilter
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) ElectricBlue.copy(alpha = 0.2f) else CarbonSurface)
                                .border(1.dp, if (active) ElectricBlue else HairlineBorder, RoundedCornerShape(50))
                                .clickable { activeFilter = f }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = f,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) ElectricBlue else TextSecondary
                            )
                        }
                    }
                }
            }

            if (filteredProjects.isEmpty()) {
                item {
                    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Filled.FolderOpen, null, tint = ElectricBlue, modifier = Modifier.size(40.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No matching projects found", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("Create a new project or adjust your search filters.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            } else {
                items(filteredProjects, key = { it.id }) { project ->
                    val isPending = project.id in pendingSyncIds
                    val isSynced = project.id in cloudSyncedIds && !isPending
                    ObsidianCard(
                        onClick = { onOpenProject(project.id) },
                        borderColor = ElectricBlue.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = project.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${project.clips.size} clips • ${project.textOverlays.size} text • ${project.audioTracks.size} audio • ${formatTimecode(project.totalDurationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            HudBadge(label = project.aspectRatio.label, color = ElectricBlue)
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                HudBadge(label = project.filterPreset.displayName, color = NeonPurple)
                                when {
                                    isCloudSignedIn && isPending -> HudBadge(label = "QUEUED", color = NeonAmber)
                                    isCloudSignedIn && isSynced -> HudBadge(label = "SYNCED", color = NeonEmerald)
                                }
                                if (project.lastExportPath != null) {
                                    HudBadge(label = "MP4", color = ElectricBlue)
                                }
                            }
                            Row {
                                IconButton(
                                    onClick = {
                                        renameTarget = project
                                        renameDraft = project.name
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Filled.Edit, "Rename project", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onDuplicateProject(project) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, "Duplicate project", tint = NeonPurple, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onExportProject(project.id) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Filled.FileUpload, "Export project", tint = ElectricBlue, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onDeleteProject(project.id) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Filled.Delete, "Delete project", tint = CrimsonError, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = ObsidianDeep,
            title = { Text("Rename Project", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricBlue,
                        unfocusedBorderColor = HairlineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameProject(target.id, renameDraft)
                    renameTarget = null
                }) {
                    Text("Save", color = ElectricBlue)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

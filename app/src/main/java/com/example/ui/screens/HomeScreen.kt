package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CreatorProfile
import com.example.model.VideoProject
import com.example.model.formatTimecode
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CarbonSurfaceHigh
import com.example.ui.theme.ConnectivityPill
import com.example.ui.theme.CyberMagenta
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HudBadge
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonGlowButton
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.OfflineStatusBanner
import com.example.ui.theme.SectionHeader
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun HomeScreen(
    projects: List<VideoProject>,
    profile: CreatorProfile,
    isOnline: Boolean,
    onNewProjectClick: () -> Unit,
    onQuickImportMedia: (List<Uri>) -> Unit,
    onOpenProject: (String) -> Unit,
    onOpenAiStudio: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenMusicLibrary: () -> Unit,
    onOpenTextStickers: () -> Unit,
    onOpenExportForProject: (String) -> Unit,
    onOpenAllProjects: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAuth: () -> Unit,
    onOpenPremium: () -> Unit
) {
    val quickPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onQuickImportMedia(uris)
        }
    }

    val latestDraft = projects.firstOrNull { it.isDraftAutoSaved }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        OfflineStatusBanner(isOnline = isOnline)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Top Futuristic Studio Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.img_jarvis_launcher_1796096222540),
                            contentDescription = "Jarvis logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, ElectricBlue, CircleShape)
                                .clickable(onClick = onOpenAuth)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "JARVIS EDITING",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary
                            )
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ConnectivityPill(isOnline = isOnline)
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = onOpenPremium,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_pro_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Diamond,
                                contentDescription = "Premium Membership",
                                tint = CyberMagenta
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Settings",
                                tint = ElectricBlue
                            )
                        }
                    }
                }
            }

            // Hero Studio Creation Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(216.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .border(
                            width = 1.5.dp,
                            brush = Brush.linearGradient(listOf(ElectricBlue, NeonPurple, CyberMagenta)),
                            shape = RoundedCornerShape(24.dp)
                        )
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_studio_1796096222603),
                        contentDescription = "Jarvis Video Studio Hero",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        ObsidianBlack.copy(alpha = 0.25f),
                                        ObsidianBlack.copy(alpha = 0.88f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HudBadge(label = "MEDIA3 4K ENGINE", color = ElectricBlue)
                            HudBadge(label = "60 FPS READY", color = NeonPurple)
                        }

                        Column {
                            Text(
                                text = "Create Next-Gen Edits",
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Multi-clip timeline, cinema filters, beat sync & offline MP4 export",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                NeonGlowButton(
                                    text = "New Project",
                                    icon = Icons.Filled.Add,
                                    onClick = onNewProjectClick,
                                    modifier = Modifier.weight(1f),
                                    testTag = "home_new_project_button"
                                )
                                Box(
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(CarbonSurface.copy(alpha = 0.88f))
                                        .border(1.dp, ElectricBlue.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                                        .clickable {
                                            quickPhotoPicker.launch(
                                                PickVisualMediaRequest(
                                                    ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                                )
                                            )
                                        }
                                        .padding(horizontal = 16.dp)
                                        .testTag("home_quick_import_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.PhotoLibrary,
                                            contentDescription = "Quick import media",
                                            tint = ElectricBlue,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Import",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Project Recovery Banner if Auto-Saved Draft Exists
            if (latestDraft != null) {
                item {
                    ObsidianCard(
                        borderColor = NeonEmerald.copy(alpha = 0.5f),
                        backgroundColor = CarbonSurface,
                        onClick = { onOpenProject(latestDraft.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_resume_draft_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(NeonEmerald.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = "Recover draft",
                                    tint = NeonEmerald
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PROJECT RECOVERY • AUTO-SAVED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonEmerald
                                )
                                Text(
                                    text = latestDraft.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${latestDraft.clips.size} clips • ${latestDraft.aspectRatio.label} • ${formatTimecode(latestDraft.totalDurationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Text(
                                text = "RESUME",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricBlue
                            )
                        }
                    }
                }
            }

            // Studio Quick Tools Grid
            item {
                SectionHeader(title = "Studio Modules")
                Spacer(modifier = Modifier.height(10.dp))
                val tools = listOf(
                    Triple("AI Studio", Icons.Filled.AutoAwesome, NeonPurple) to onOpenAiStudio,
                    Triple("Templates", Icons.Filled.ViewCarousel, ElectricBlue) to onOpenTemplates,
                    Triple("Music Lab", Icons.Filled.LibraryMusic, NeonEmerald) to onOpenMusicLibrary,
                    Triple("Text & FX", Icons.Filled.TextFields, CyberMagenta) to onOpenTextStickers,
                    Triple("Export", Icons.Filled.FileUpload, NeonAmber) to {
                        val firstId = projects.firstOrNull()?.id
                        if (firstId != null) onOpenExportForProject(firstId) else onNewProjectClick()
                    },
                    Triple("Account", Icons.Filled.Person, ElectricBlue) to onOpenAuth
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(tools) { (meta, action) ->
                        StudioQuickTile(
                            title = meta.first,
                            icon = meta.second,
                            accent = meta.third,
                            onClick = action
                        )
                    }
                }
            }

            // Recent Projects Section
            item {
                SectionHeader(
                    title = "Recent Projects (${projects.size})",
                    actionLabel = "View All",
                    onActionClick = onOpenAllProjects
                )
            }

            if (projects.isEmpty()) {
                item {
                    ObsidianCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = HairlineBorder
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MovieCreation,
                                contentDescription = null,
                                tint = ElectricBlue,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No timelines yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tap New Project, Import Media, or start from a Cyberpunk Template.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            NeonGlowButton(
                                text = "Create First Edit",
                                icon = Icons.Filled.AutoFixHigh,
                                onClick = onNewProjectClick
                            )
                        }
                    }
                }
            } else {
                items(projects.take(5), key = { it.id }) { project ->
                    HomeProjectCard(
                        project = project,
                        onOpen = { onOpenProject(project.id) },
                        onExport = { onOpenExportForProject(project.id) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun StudioQuickTile(
    title: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(CarbonSurface)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeProjectCard(
    project: VideoProject,
    onOpen: () -> Unit,
    onExport: () -> Unit
) {
    ObsidianCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpen,
        borderColor = ElectricBlue.copy(alpha = 0.28f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(ElectricBlue.copy(alpha = 0.25f), NeonPurple.copy(alpha = 0.3f))
                        )
                    )
                    .border(1.dp, ElectricBlue.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = project.aspectRatio.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricBlue
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${project.clips.size} clips • ${project.audioTracks.size} audio • ${formatTimecode(project.totalDurationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudBadge(label = project.filterPreset.displayName, color = NeonPurple)
                    if (project.lastExportPath != null) {
                        HudBadge(label = "EXPORTED", color = NeonEmerald)
                    }
                }
            }
            IconButton(
                onClick = onExport,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(CarbonSurfaceHigh)
            ) {
                Icon(
                    imageVector = Icons.Filled.FileUpload,
                    contentDescription = "Export project",
                    tint = ElectricBlue
                )
            }
        }
    }
}

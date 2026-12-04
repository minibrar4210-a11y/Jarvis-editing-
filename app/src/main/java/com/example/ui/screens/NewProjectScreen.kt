package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.media.MediaMetadataHelper
import com.example.model.AspectRatioPreset
import com.example.model.ExportResolution
import com.example.model.MediaClip
import com.example.model.MediaType
import com.example.model.formatTimecode
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CarbonSurfaceHigh
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HudBadge
import com.example.ui.theme.JarvisSubScreenTopBar
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonGlowButton
import com.example.ui.theme.NeonOutlineButton
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun NewProjectScreen(
    defaultResolution: ExportResolution,
    defaultFps: Int,
    onCreateProject: (String, AspectRatioPreset, Int, ExportResolution, List<Uri>) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var projectName by remember { mutableStateOf("") }
    var selectedRatio by remember { mutableStateOf(AspectRatioPreset.PORTRAIT_9_16) }
    var selectedResolution by remember { mutableStateOf(defaultResolution) }
    var selectedFps by remember { mutableIntStateOf(defaultFps) }
    var inspectedClips by remember { mutableStateOf<List<MediaClip>>(emptyList()) }
    var isInspectingMedia by remember { mutableStateOf(false) }

    fun handlePickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val existingUriStrings = inspectedClips.map { it.uriString }.toSet()
        val newUris = uris.filterNot { it.toString() in existingUriStrings }
        if (newUris.isEmpty()) return
        scope.launch {
            isInspectingMedia = true
            val newClips = newUris.map { uri -> MediaMetadataHelper.inspectVisualUri(context, uri) }
            inspectedClips = inspectedClips + newClips
            isInspectingMedia = false
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        handlePickedUris(uris)
    }

    val totalSelectedMs = remember(inspectedClips) {
        inspectedClips.sumOf { it.effectiveDurationMs }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        JarvisSubScreenTopBar(
            title = "New Project",
            subtitle = "Configure canvas & import clips",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            OutlinedTextField(
                value = projectName,
                onValueChange = { projectName = it },
                label = { Text("Project Name") },
                placeholder = { Text("e.g. Cyber Night Velocity") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricBlue,
                    unfocusedBorderColor = HairlineBorder,
                    focusedLabelColor = ElectricBlue,
                    unfocusedLabelColor = TextSecondary,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = CarbonSurface,
                    unfocusedContainerColor = CarbonSurface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("new_project_name_input")
            )

            // Aspect Ratio Selector
            ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Aspect Ratio",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AspectRatioPreset.entries.forEach { preset ->
                        val active = preset == selectedRatio
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) ElectricBlue.copy(alpha = 0.16f) else CarbonSurfaceHigh)
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) ElectricBlue else HairlineBorder,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { selectedRatio = preset }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (active) ElectricBlue else TextPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = preset.platformHint.substringBefore(" /"),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // Resolution & FPS
            ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Target Export Specs",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportResolution.entries.forEach { res ->
                        val active = res == selectedResolution
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) NeonPurple.copy(alpha = 0.22f) else CarbonSurfaceHigh)
                                .border(
                                    1.dp,
                                    if (active) NeonPurple else HairlineBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { selectedResolution = res }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = res.id.uppercase(),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) ElectricBlue else TextPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(24, 30, 60).forEach { fps ->
                        val active = fps == selectedFps
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) ElectricBlue.copy(alpha = 0.16f) else CarbonSurfaceHigh)
                                .border(
                                    1.dp,
                                    if (active) ElectricBlue else HairlineBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { selectedFps = fps }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${fps} FPS",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) ElectricBlue else TextPrimary
                            )
                        }
                    }
                }
            }

            // Zero-permission Android Photo Picker Import with Thumbnails, Duration & Resolution
            ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Media Clips (${inspectedClips.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Android Photo Picker • Multi-video & photo import",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    if (inspectedClips.isNotEmpty()) {
                        HudBadge(
                            label = formatTimecode(totalSelectedMs),
                            color = NeonEmerald
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                NeonOutlineButton(
                    text = if (inspectedClips.isEmpty()) "Import Videos & Photos" else "Add More Clips",
                    icon = Icons.Filled.AddPhotoAlternate,
                    onClick = {
                        mediaPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "new_project_import_button"
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NeonOutlineButton(
                        text = "Videos Only",
                        icon = Icons.Filled.Videocam,
                        accentColor = NeonPurple,
                        onClick = {
                            mediaPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "new_project_import_videos_button"
                    )
                    NeonOutlineButton(
                        text = "Photos Only",
                        icon = Icons.Filled.Image,
                        accentColor = NeonEmerald,
                        onClick = {
                            mediaPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "new_project_import_photos_button"
                    )
                }

                if (isInspectingMedia) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            color = ElectricBlue,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Reading video duration, resolution & thumbnails...",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBlue
                        )
                    }
                }

                if (inspectedClips.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(inspectedClips, key = { it.id }) { clip ->
                            val thumbModel: Any = remember(clip.thumbnailPath, clip.uriString) {
                                val file = clip.thumbnailPath?.let { File(it) }
                                if (file != null && file.exists()) file else Uri.parse(clip.uriString)
                            }
                            Column(
                                modifier = Modifier
                                    .width(126.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CarbonSurfaceHigh)
                                    .border(1.dp, ElectricBlue.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(84.dp)
                                        .background(ObsidianBlack)
                                ) {
                                    AsyncImage(
                                        model = thumbModel,
                                        contentDescription = "Thumbnail for ${clip.displayName}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        Color.Transparent,
                                                        ObsidianBlack.copy(alpha = 0.78f)
                                                    )
                                                )
                                            )
                                    )
                                    // Type badge (top-left)
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(5.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(ObsidianBlack.copy(alpha = 0.78f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (clip.mediaType == MediaType.VIDEO) "VID" else "IMG",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (clip.mediaType == MediaType.VIDEO) ElectricBlue else NeonEmerald
                                        )
                                    }
                                    // Remove button (top-right)
                                    IconButton(
                                        onClick = {
                                            inspectedClips = inspectedClips.filterNot { it.id == clip.id }
                                        },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(ObsidianBlack.copy(alpha = 0.82f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove clip",
                                            tint = TextPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                    // Duration badge (bottom-right)
                                    Text(
                                        text = formatTimecode(clip.originalDurationMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricBlue,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 7.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = clip.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = clip.resolutionLabel.ifBlank { "Resolution Auto" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianBlack)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding()
        ) {
            NeonGlowButton(
                text = "Open in Video Editor",
                icon = Icons.Filled.MovieFilter,
                enabled = !isInspectingMedia,
                onClick = {
                    onCreateProject(
                        projectName,
                        selectedRatio,
                        selectedFps,
                        selectedResolution,
                        inspectedClips.map { Uri.parse(it.uriString) }
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                testTag = "new_project_create_button"
            )
        }
    }
}

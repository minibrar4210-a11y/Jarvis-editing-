package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.media.ExportUiState
import com.example.model.ExportResolution
import com.example.model.StudioCatalog
import com.example.model.VideoProject
import com.example.model.formatTimecode
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CarbonSurfaceHigh
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.HudBadge
import com.example.ui.theme.JarvisSubScreenTopBar
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonGlowButton
import com.example.ui.theme.NeonOutlineButton
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File

@Composable
fun ExportStudioScreen(
    project: VideoProject?,
    exportState: ExportUiState,
    lowMemoryMode: Boolean,
    onStartExport: (VideoProject, ExportResolution, Int, Boolean) -> Unit,
    onCancelExport: () -> Unit,
    onResetExport: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    if (project == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            JarvisSubScreenTopBar(title = "Export Studio", onBack = onBack)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Select or create a project first.", color = TextSecondary)
            }
        }
        return
    }

    var resolution by remember(project.id) { mutableStateOf(project.targetResolution) }
    var fps by remember(project.id) { mutableIntStateOf(project.targetFps) }
    var useHevc by remember { mutableStateOf(false) }

    // On Android 10+ (API 29+), MediaStore Movies/JarvisEditing requires zero runtime storage permissions.
    // On Android 7-9 (API 24-28), request legacy WRITE_EXTERNAL_STORAGE cleanly before exporting.
    val legacyStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Proceed regardless — VideoExportEngine falls back safely to app Movies dir if denied on API <= 28.
        onStartExport(project, resolution, fps, useHevc)
    }

    fun launchExportWithPermissions() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                legacyStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                return
            }
        }
        onStartExport(project, resolution, fps, useHevc)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        JarvisSubScreenTopBar(
            title = "Export Studio",
            subtitle = "${project.name} • Media3 Hardware Render",
            onBack = {
                if (exportState !is ExportUiState.Exporting) {
                    onResetExport()
                    onBack()
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Project Summary
            item {
                ObsidianCard(
                    borderColor = ElectricBlue.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(project.name, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text(
                                text = "${project.clips.size} clips • ${project.audioTracks.size} audio • ${formatTimecode(project.totalDurationMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        HudBadge(label = project.aspectRatio.label, color = ElectricBlue)
                    }
                    if (lowMemoryMode) {
                        Spacer(modifier = Modifier.height(8.dp))
                        HudBadge(
                            label = "LOW-MEMORY SAFE MODE: CAPS 4K TO 1080P",
                            color = NeonAmber
                        )
                    }
                }
            }

            // Export Presets
            item {
                Text("Quick Export Presets", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioCatalog.exportPresets.forEach { preset ->
                        val active = resolution == preset.resolution && fps == preset.fps && useHevc == preset.useHevc
                        ObsidianCard(
                            onClick = {
                                resolution = preset.resolution
                                fps = preset.fps
                                useHevc = preset.useHevc
                            },
                            borderColor = if (active) ElectricBlue else HairlineBorder,
                            backgroundColor = if (active) ElectricBlue.copy(alpha = 0.14f) else CarbonSurface,
                            contentPadding = PaddingValues(12.dp),
                            modifier = Modifier.width(172.dp)
                        ) {
                            Text(preset.name, style = MaterialTheme.typography.titleSmall, color = if (active) ElectricBlue else TextPrimary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${preset.resolution.id.uppercase()} • ${preset.fps}fps • ${if (preset.useHevc) "H.265" else "H.264"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonPurple
                            )
                        }
                    }
                }
            }

            // Resolution, FPS & Codec Controls
            item {
                ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Resolution", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExportResolution.entries.forEach { res ->
                            val active = resolution == res
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) ElectricBlue.copy(alpha = 0.2f) else CarbonSurfaceHigh)
                                    .border(1.dp, if (active) ElectricBlue else HairlineBorder, RoundedCornerShape(12.dp))
                                    .clickable { resolution = res }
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

                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Frame Rate", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(24, 30, 60).forEach { targetFps ->
                            val active = fps == targetFps
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) NeonPurple.copy(alpha = 0.24f) else CarbonSurfaceHigh)
                                    .border(1.dp, if (active) NeonPurple else HairlineBorder, RoundedCornerShape(12.dp))
                                    .clickable { fps = targetFps }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$targetFps FPS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) ElectricBlue else TextPrimary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("HEVC (H.265) High Efficiency", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = "Smaller file size for 4K exports (H.264 default for widest compatibility)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = useHevc,
                            onCheckedChange = { useHevc = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = ElectricBlue)
                        )
                    }
                }
            }

            // Export Progress / Action / Result Card
            item {
                when (exportState) {
                    ExportUiState.Idle -> {
                        val estSizeMb = ((project.totalDurationMs / 1000f) * resolution.bitrateMbps / 8f)
                            .coerceAtLeast(0.5f)
                        ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Estimated output: ~${"%.1f".format(estSizeMb)} MB MP4 • Saved to Movies/JarvisEditing",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            NeonGlowButton(
                                text = "Render & Export MP4",
                                icon = Icons.Filled.FileUpload,
                                enabled = project.clips.isNotEmpty(),
                                onClick = { launchExportWithPermissions() },
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "export_start_button"
                            )
                            if (project.clips.isEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Add at least one video or photo clip in the Editor before exporting.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NeonAmber
                                )
                            }
                        }
                    }

                    is ExportUiState.Exporting -> {
                        ObsidianCard(
                            borderColor = ElectricBlue,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "RENDERING VIDEO",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ElectricBlue
                                )
                                Text(
                                    text = "${exportState.progressPercent}%",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = ElectricBlue
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { exportState.progressPercent / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = ElectricBlue,
                                trackColor = CarbonSurfaceHigh
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = exportState.stageLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            NeonOutlineButton(
                                text = "Cancel Render",
                                icon = Icons.Filled.Cancel,
                                accentColor = CrimsonError,
                                onClick = onCancelExport,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "export_cancel_button"
                            )
                        }
                    }

                    is ExportUiState.Completed -> {
                        val sizeMb = exportState.fileSizeBytes / (1024f * 1024f)
                        var playbackVerified by remember(exportState.outputFilePath) { mutableStateOf(false) }
                        var playbackError by remember(exportState.outputFilePath) { mutableStateOf<String?>(null) }

                        val player = remember(exportState.outputFilePath, exportState.mediaStoreUri) {
                            val localFile = File(exportState.outputFilePath)
                            val playbackUri = if (localFile.exists() && localFile.length() > 0L) {
                                Uri.fromFile(localFile)
                            } else {
                                exportState.mediaStoreUri?.let { Uri.parse(it) } ?: Uri.fromFile(localFile)
                            }
                            ExoPlayer.Builder(context.applicationContext).build().apply {
                                setMediaItem(MediaItem.fromUri(playbackUri))
                                prepare()
                            }
                        }
                        DisposableEffect(player) {
                            val listener = object : Player.Listener {
                                override fun onPlaybackStateChanged(playbackState: Int) {
                                    if (playbackState == Player.STATE_READY) {
                                        playbackVerified = true
                                        playbackError = null
                                    }
                                }

                                override fun onPlayerError(error: PlaybackException) {
                                    playbackVerified = false
                                    playbackError = error.localizedMessage ?: "ExoPlayer could not play exported MP4."
                                }
                            }
                            player.addListener(listener)
                            onDispose {
                                player.removeListener(listener)
                                player.release()
                            }
                        }

                        ObsidianCard(
                            borderColor = if (playbackError != null) CrimsonError else NeonEmerald,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.CheckCircle, null, tint = NeonEmerald, modifier = Modifier.size(24.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("Export Complete!", style = MaterialTheme.typography.titleLarge, color = NeonEmerald)
                                    val streamInfo = buildString {
                                        if (exportState.verifiedWidth > 0 && exportState.verifiedHeight > 0) {
                                            append("${exportState.verifiedWidth}×${exportState.verifiedHeight} • ")
                                        }
                                        append("${"%.2f".format(sizeMb)} MB • ${formatTimecode(exportState.durationMs)}")
                                        append(if (exportState.hasAudioTrack) " • Video + Audio" else " • Video Only")
                                    }
                                    Text(
                                        text = streamInfo,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                HudBadge(label = exportState.pipelineMode.uppercase(), color = ElectricBlue)
                                when {
                                    playbackError != null -> HudBadge(label = "PLAYBACK ERROR", color = CrimsonError)
                                    playbackVerified -> HudBadge(label = "EXOPLAYER PLAYBACK VERIFIED", color = NeonEmerald)
                                    else -> HudBadge(label = "LOADING MP4 PREVIEW...", color = NeonAmber)
                                }
                            }
                            if (playbackError != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = playbackError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CrimsonError
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ObsidianBlack)
                                    .border(1.dp, NeonEmerald.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            ) {
                                AndroidView(
                                    factory = { ctx ->
                                        PlayerView(ctx).apply {
                                            this.player = player
                                            useController = true
                                            layoutParams = FrameLayout.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT
                                            )
                                        }
                                    },
                                    update = { view ->
                                        if (view.player !== player) {
                                            view.player = player
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                NeonGlowButton(
                                    text = "Share Video",
                                    icon = Icons.Filled.Share,
                                    onClick = {
                                        val file = File(exportState.outputFilePath)
                                        if (file.exists()) {
                                            val shareUri = FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                file
                                            )
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "video/mp4"
                                                putExtra(Intent.EXTRA_STREAM, shareUri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(intent, "Share Jarvis Export"))
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    testTag = "export_share_button"
                                )
                                NeonOutlineButton(
                                    text = "Render Again",
                                    icon = Icons.Filled.Movie,
                                    onClick = onResetExport,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    is ExportUiState.Error -> {
                        ObsidianCard(borderColor = CrimsonError, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.ErrorOutline, null, tint = CrimsonError)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Export Error", style = MaterialTheme.typography.titleMedium, color = CrimsonError)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(exportState.message, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Spacer(modifier = Modifier.height(12.dp))
                            NeonGlowButton(
                                text = "Retry Export",
                                onClick = { launchExportWithPermissions() },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

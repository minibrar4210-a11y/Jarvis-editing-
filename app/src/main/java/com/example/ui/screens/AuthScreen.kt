package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.CloudSyncStatus
import com.example.model.CreatorProfile
import com.example.ui.theme.CarbonSurface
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

@Composable
fun AuthScreen(
    profile: CreatorProfile,
    isOnline: Boolean,
    isAuthLoading: Boolean,
    authError: String?,
    cloudSyncStatus: CloudSyncStatus,
    pendingSyncCount: Int,
    onGoogleSignIn: () -> Unit,
    onGoogleSignOut: () -> Unit,
    onSyncNow: () -> Unit,
    onSaveProfile: (String, String) -> Unit,
    onContinueToStudio: () -> Unit,
    onBack: () -> Unit
) {
    var displayName by remember(profile.firebaseUid, profile.displayName) { mutableStateOf(profile.displayName) }
    var handle by remember(profile.firebaseUid, profile.handle) { mutableStateOf(profile.handle) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        JarvisSubScreenTopBar(
            title = "Creator Account",
            subtitle = "Firebase Google Auth & Cloud Firestore Sync",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!profile.photoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = profile.photoUrl,
                    contentDescription = "Creator Google Avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .border(2.dp, ElectricBlue, CircleShape)
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.img_jarvis_launcher_1796096222540),
                    contentDescription = "Jarvis Creator Emblem",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .border(2.dp, ElectricBlue, CircleShape)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "JARVIS CREATOR STUDIO",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                if (!profile.email.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = profile.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricBlue
                    )
                }
            }

            // Firebase Authentication & Cloud Sync Card
            val syncBadgeColor = when (cloudSyncStatus) {
                CloudSyncStatus.SYNCED -> NeonEmerald
                CloudSyncStatus.SYNCING -> ElectricBlue
                CloudSyncStatus.QUEUED_OFFLINE -> NeonAmber
                CloudSyncStatus.SYNC_ERROR -> CrimsonError
                CloudSyncStatus.LOCAL_ONLY -> TextSecondary
            }

            ObsidianCard(
                borderColor = if (profile.isCloudSignedIn) NeonEmerald.copy(alpha = 0.55f) else ElectricBlue.copy(alpha = 0.5f),
                backgroundColor = if (profile.isCloudSignedIn) NeonEmerald.copy(alpha = 0.06f) else CarbonSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = when {
                                !profile.isCloudSignedIn -> Icons.Filled.CloudOff
                                cloudSyncStatus == CloudSyncStatus.SYNCED -> Icons.Filled.CloudDone
                                else -> Icons.Filled.CloudSync
                            },
                            contentDescription = "Cloud sync status",
                            tint = syncBadgeColor,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (profile.isCloudSignedIn) "Google Cloud Active" else "Firebase Cloud Backup",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    HudBadge(
                        label = if (pendingSyncCount > 0) "${cloudSyncStatus.label} ($pendingSyncCount)" else cloudSyncStatus.label,
                        color = syncBadgeColor
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (profile.isCloudSignedIn) {
                        "Your creator profile and project metadata automatically back up to Cloud Firestore and sync across devices. Offline edits queue safely until internet returns."
                    } else {
                        "Sign in with Google to sync project metadata across devices via Cloud Firestore. Local Room editing works 100% offline even without signing in."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                if (!authError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = authError,
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonError
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isAuthLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = ElectricBlue,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Authenticating with Google...",
                            style = MaterialTheme.typography.bodySmall,
                            color = ElectricBlue
                        )
                    }
                } else if (!profile.isCloudSignedIn) {
                    NeonGlowButton(
                        text = if (isOnline) "Sign in with Google" else "Connect Internet to Sign In",
                        icon = Icons.Filled.AccountCircle,
                        enabled = isOnline,
                        onClick = onGoogleSignIn,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "auth_google_sign_in_button"
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        NeonOutlineButton(
                            text = "Sync Now",
                            icon = Icons.Filled.Sync,
                            accentColor = ElectricBlue,
                            onClick = onSyncNow,
                            modifier = Modifier.weight(1f),
                            testTag = "auth_sync_now_button"
                        )
                        NeonOutlineButton(
                            text = "Sign Out",
                            icon = Icons.Filled.Logout,
                            accentColor = CrimsonError,
                            onClick = onGoogleSignOut,
                            modifier = Modifier.weight(1f),
                            testTag = "auth_google_sign_out_button"
                        )
                    }
                }
            }

            // Creator Profile Identity Form (synced to DataStore + Cloud Firestore when signed in)
            ObsidianCard(
                borderColor = ElectricBlue.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = ElectricBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Creator Profile",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Creator Name") },
                    singleLine = true,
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
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_display_name_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it },
                    label = { Text("Creator Handle") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonPurple,
                        unfocusedBorderColor = HairlineBorder,
                        focusedLabelColor = NeonPurple,
                        unfocusedLabelColor = TextSecondary,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = CarbonSurface,
                        unfocusedContainerColor = CarbonSurface
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_handle_input")
                )

                Spacer(modifier = Modifier.height(18.dp))

                NeonGlowButton(
                    text = if (profile.isCloudSignedIn) "Save & Sync Profile" else "Save Local Profile & Enter Studio",
                    icon = Icons.Filled.VerifiedUser,
                    onClick = {
                        onSaveProfile(displayName, handle)
                        onContinueToStudio()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "auth_save_profile_button"
                )
            }

            ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Security & Offline Guarantees",
                    style = MaterialTheme.typography.titleSmall,
                    color = NeonEmerald
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "• Zero account lockouts — edit, trim, and export MP4 videos 100% offline.\n" +
                        "• Cloud Firestore rules enforce per-user isolation (only your UID can read or write your projects).\n" +
                        "• Offline changes queue automatically and resolve conflicts using latest edit timestamps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}

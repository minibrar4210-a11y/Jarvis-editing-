package com.example.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.AiStudioScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ExportStudioScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MusicLibraryScreen
import com.example.ui.screens.MyProjectsScreen
import com.example.ui.screens.NewProjectScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PremiumScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TemplatesScreen
import com.example.ui.screens.TextStickersScreen
import com.example.ui.screens.VideoEditorScreen
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.JarvisAppViewModel

private data class TopLevelNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopLevelDestinations = listOf(
    TopLevelNavItem(JarvisRoutes.HOME, "Studio", Icons.Filled.Home, Icons.Outlined.Home),
    TopLevelNavItem(JarvisRoutes.MY_PROJECTS, "Projects", Icons.Filled.Folder, Icons.Outlined.Folder),
    TopLevelNavItem(JarvisRoutes.TEMPLATES, "Templates", Icons.Filled.ViewCarousel, Icons.Outlined.ViewCarousel),
    TopLevelNavItem(JarvisRoutes.AI_STUDIO, "AI Studio", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome)
)

@Composable
fun JarvisNavGraph(
    viewModel: JarvisAppViewModel = viewModel()
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val projects by viewModel.allProjects.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()
    val playheadMs by viewModel.playheadMs.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val history by viewModel.activeProjectHistory.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val isAuthLoading by viewModel.isAuthLoading.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val cloudSyncStatus by viewModel.cloudSyncStatus.collectAsStateWithLifecycle()
    val pendingSyncIds by viewModel.pendingSyncProjectIds.collectAsStateWithLifecycle()
    val cloudSyncedIds by viewModel.cloudSyncedProjectIds.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val cacheSizeMb by viewModel.cacheSizeMb.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.attemptSilentGoogleSignIn(context)
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showTopLevelChrome = currentRoute in TopLevelDestinations.map { it.route }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val useNavRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = ObsidianBlack,
            contentWindowInsets = if (showTopLevelChrome) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showTopLevelChrome && !useNavRail) {
                    NavigationBar(
                        containerColor = ObsidianDeep,
                        tonalElevation = 0.dp
                    ) {
                        TopLevelDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricBlue,
                                    selectedTextColor = ElectricBlue,
                                    indicatorColor = ElectricBlue.copy(alpha = 0.16f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelChrome && useNavRail) {
                    NavigationRail(containerColor = ObsidianDeep) {
                        TopLevelDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricBlue,
                                    selectedTextColor = ElectricBlue,
                                    indicatorColor = ElectricBlue.copy(alpha = 0.16f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = JarvisRoutes.SPLASH
                    ) {
                        composable(JarvisRoutes.SPLASH) {
                            SplashScreen(
                                onSplashFinished = {
                                    val dest = if (settings.onboardingCompleted) JarvisRoutes.HOME else JarvisRoutes.ONBOARDING
                                    navController.navigate(dest) {
                                        popUpTo(JarvisRoutes.SPLASH) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(JarvisRoutes.ONBOARDING) {
                            OnboardingScreen(
                                onFinished = {
                                    viewModel.completeOnboarding()
                                    navController.navigate(JarvisRoutes.HOME) {
                                        popUpTo(JarvisRoutes.ONBOARDING) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(JarvisRoutes.AUTH) {
                            AuthScreen(
                                profile = profile,
                                isOnline = isOnline,
                                isAuthLoading = isAuthLoading,
                                authError = authError,
                                cloudSyncStatus = cloudSyncStatus,
                                pendingSyncCount = pendingSyncIds.size,
                                onGoogleSignIn = { viewModel.signInWithGoogle(context) },
                                onGoogleSignOut = { viewModel.signOutGoogle(context) },
                                onSyncNow = { viewModel.syncAllProjectsNow() },
                                onSaveProfile = { name, handle -> viewModel.saveCreatorProfile(name, handle) },
                                onContinueToStudio = { navController.popBackStack() },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(JarvisRoutes.HOME) {
                            HomeScreen(
                                projects = projects,
                                profile = profile,
                                isOnline = isOnline,
                                onNewProjectClick = { navController.navigate(JarvisRoutes.NEW_PROJECT) },
                                onQuickImportMedia = { uris ->
                                    viewModel.createProject(
                                        name = "Quick Import Edit",
                                        aspectRatio = com.example.model.AspectRatioPreset.PORTRAIT_9_16,
                                        fps = settings.defaultFps,
                                        resolution = settings.defaultResolution,
                                        initialUris = uris
                                    ) { id ->
                                        navController.navigate(JarvisRoutes.editorRoute(id))
                                    }
                                },
                                onOpenProject = { id ->
                                    viewModel.openProject(id)
                                    navController.navigate(JarvisRoutes.editorRoute(id))
                                },
                                onOpenAiStudio = { navigateTopLevel(JarvisRoutes.AI_STUDIO) },
                                onOpenTemplates = { navigateTopLevel(JarvisRoutes.TEMPLATES) },
                                onOpenMusicLibrary = { navController.navigate(JarvisRoutes.MUSIC_LIBRARY) },
                                onOpenTextStickers = { navController.navigate(JarvisRoutes.TEXT_STICKERS) },
                                onOpenExportForProject = { id ->
                                    viewModel.openProject(id)
                                    navController.navigate(JarvisRoutes.exportRoute(id))
                                },
                                onOpenAllProjects = { navigateTopLevel(JarvisRoutes.MY_PROJECTS) },
                                onOpenSettings = { navController.navigate(JarvisRoutes.SETTINGS) },
                                onOpenAuth = { navController.navigate(JarvisRoutes.AUTH) },
                                onOpenPremium = { navController.navigate(JarvisRoutes.PREMIUM) }
                            )
                        }

                        composable(JarvisRoutes.NEW_PROJECT) {
                            NewProjectScreen(
                                defaultResolution = settings.defaultResolution,
                                defaultFps = settings.defaultFps,
                                onCreateProject = { name, ratio, fps, res, uris ->
                                    viewModel.createProject(name, ratio, fps, res, uris) { projectId ->
                                        navController.navigate(JarvisRoutes.editorRoute(projectId)) {
                                            popUpTo(JarvisRoutes.NEW_PROJECT) { inclusive = true }
                                        }
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = JarvisRoutes.EDITOR,
                            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId").orEmpty()
                            LaunchedEffect(projectId) {
                                if (activeProject?.id != projectId) {
                                    viewModel.openProject(projectId)
                                }
                            }
                            VideoEditorScreen(
                                project = activeProject,
                                selectedClipId = selectedClipId,
                                playheadMs = playheadMs,
                                canUndo = canUndo,
                                canRedo = canRedo,
                                history = history,
                                isOnline = isOnline,
                                viewModel = viewModel,
                                onOpenExport = { id -> navController.navigate(JarvisRoutes.exportRoute(id)) },
                                onOpenMusicLibrary = { navController.navigate(JarvisRoutes.MUSIC_LIBRARY) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(JarvisRoutes.AI_STUDIO) {
                            AiStudioScreen(
                                aiState = aiState,
                                activeProject = activeProject,
                                isOnline = isOnline,
                                onRunAiTool = { tool, prompt, lang -> viewModel.runAiTool(tool, prompt, lang) },
                                onApplySubtitles = { subtitles -> viewModel.applySubtitlesBatch(subtitles) },
                                onSpeakTts = { text, rate, pitch, lang -> viewModel.speakTtsPreview(text, rate, pitch, lang) },
                                onStopTts = { viewModel.stopTtsPreview() },
                                onSynthesizeTtsToTimeline = { text, rate, pitch, lang ->
                                    viewModel.synthesizeTtsToTimeline(text, rate, pitch, lang)
                                }
                            )
                        }

                        composable(JarvisRoutes.TEMPLATES) {
                            TemplatesScreen(
                                isOnline = isOnline,
                                onUseTemplate = { template ->
                                    viewModel.createProjectFromTemplate(template) { id ->
                                        navController.navigate(JarvisRoutes.editorRoute(id))
                                    }
                                }
                            )
                        }

                        composable(JarvisRoutes.MUSIC_LIBRARY) {
                            MusicLibraryScreen(
                                onImportLocalAudio = { uri -> viewModel.importLocalAudioUri(uri) },
                                onAddSynthTrackToProject = { preset -> viewModel.attachSynthPresetToProject(preset) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(JarvisRoutes.TEXT_STICKERS) {
                            TextStickersScreen(
                                onAddTextToProject = { overlay -> viewModel.addTextOverlay(overlay) },
                                onAddStickerToProject = { sticker -> viewModel.addStickerOverlay(sticker) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = JarvisRoutes.EXPORT_STUDIO,
                            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId").orEmpty()
                            LaunchedEffect(projectId) {
                                if (activeProject?.id != projectId) {
                                    viewModel.openProject(projectId)
                                }
                            }
                            ExportStudioScreen(
                                project = activeProject,
                                exportState = exportState,
                                lowMemoryMode = settings.lowMemorySafeMode,
                                onStartExport = { p, res, fps, hevc ->
                                    viewModel.startVideoExport(p, res, fps, hevc)
                                },
                                onCancelExport = { viewModel.cancelVideoExport() },
                                onResetExport = { viewModel.resetExportState() },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(JarvisRoutes.MY_PROJECTS) {
                            MyProjectsScreen(
                                projects = projects,
                                isOnline = isOnline,
                                isCloudSignedIn = profile.isCloudSignedIn,
                                cloudSyncStatus = cloudSyncStatus,
                                pendingSyncIds = pendingSyncIds,
                                cloudSyncedIds = cloudSyncedIds,
                                onSyncNow = { viewModel.syncAllProjectsNow() },
                                onOpenAuth = { navController.navigate(JarvisRoutes.AUTH) },
                                onNewProject = { navController.navigate(JarvisRoutes.NEW_PROJECT) },
                                onOpenProject = { id ->
                                    viewModel.openProject(id)
                                    navController.navigate(JarvisRoutes.editorRoute(id))
                                },
                                onExportProject = { id ->
                                    viewModel.openProject(id)
                                    navController.navigate(JarvisRoutes.exportRoute(id))
                                },
                                onDuplicateProject = { viewModel.duplicateProject(it) },
                                onRenameProject = { id, newName -> viewModel.renameProject(id, newName) },
                                onDeleteProject = { viewModel.deleteProject(it) }
                            )
                        }

                        composable(JarvisRoutes.SETTINGS) {
                            SettingsScreen(
                                settings = settings,
                                profile = profile,
                                isOnline = isOnline,
                                cacheSizeMb = cacheSizeMb,
                                onToggleAutoSave = { viewModel.updateAutoSave(it) },
                                onToggleLowMemory = { viewModel.updateLowMemoryMode(it) },
                                onToggleBeatSnap = { viewModel.updateBeatSnap(it) },
                                onSelectDefaultResolution = { viewModel.updateDefaultResolution(it) },
                                onSelectDefaultFps = { viewModel.updateDefaultFps(it) },
                                onClearCache = { viewModel.clearAppCache() },
                                onOpenAuth = { navController.navigate(JarvisRoutes.AUTH) },
                                onOpenPremium = { navController.navigate(JarvisRoutes.PREMIUM) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(JarvisRoutes.PREMIUM) {
                            PremiumScreen(
                                profile = profile,
                                onToggleProPreview = { viewModel.toggleProPreview(it) },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}

package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.OpenWaveViewModel
import com.example.ui.components.AddRssFeedDialog
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.NowPlayingModalSheet
import com.example.ui.navigation.ArchiveDetailRoute
import com.example.ui.navigation.DiscoverRoute
import com.example.ui.navigation.LibraryRoute
import com.example.ui.navigation.PodcastDetailRoute
import com.example.ui.screens.ArchiveDetailScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PodcastDetailScreen
import com.example.ui.theme.OpenWaveTheme

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as OpenWaveApp).container

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val useNavRail = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact

            val viewModel: OpenWaveViewModel = viewModel(
                factory = OpenWaveViewModel.Factory(
                    repository = appContainer.repository,
                    playerController = appContainer.playerController
                )
            )

            val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()

            OpenWaveTheme(darkTheme = isDarkTheme) {
                OpenWaveRootScreen(
                    viewModel = viewModel,
                    useNavRail = useNavRail
                )
            }
        }
    }
}

@Composable
fun OpenWaveRootScreen(
    viewModel: OpenWaveViewModel,
    useNavRail: Boolean
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val discoverState by viewModel.discoverState.collectAsStateWithLifecycle()
    val archiveDetailState by viewModel.archiveDetailState.collectAsStateWithLifecycle()
    val podcastDetailState by viewModel.podcastDetailState.collectAsStateWithLifecycle()
    val downloadedTracks by viewModel.downloadedTracks.collectAsStateWithLifecycle()
    val subscribedFeeds by viewModel.subscribedFeeds.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val totalStorageBytes by viewModel.totalStorageBytes.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()

    var showAddRssDialog by rememberSaveable { mutableStateOf(false) }
    var showNowPlayingSheet by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val isDiscoverSelected = currentDestination?.hasRoute<DiscoverRoute>() == true ||
        currentDestination?.hasRoute<ArchiveDetailRoute>() == true ||
        currentDestination?.hasRoute<PodcastDetailRoute>() == true
    val isLibrarySelected = currentDestination?.hasRoute<LibraryRoute>() == true

    val navigateTopLevel: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (!useNavRail) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (playbackState.currentTrack != null) {
                        MiniPlayerBar(
                            playbackState = playbackState,
                            onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                            onExpand = { showNowPlayingSheet = true }
                        )
                    }
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NavigationBarItem(
                            selected = isDiscoverSelected,
                            onClick = { navigateTopLevel(DiscoverRoute) },
                            icon = {
                                Icon(
                                    imageVector = if (isDiscoverSelected) Icons.Rounded.Explore else Icons.Outlined.Explore,
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(R.string.nav_discover)) },
                            modifier = Modifier.testTag("nav_discover_item")
                        )
                        NavigationBarItem(
                            selected = isLibrarySelected,
                            onClick = { navigateTopLevel(LibraryRoute) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (activeDownloads.isNotEmpty()) {
                                            Badge { Text("${activeDownloads.size}") }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (isLibrarySelected) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic,
                                        contentDescription = null
                                    )
                                }
                            },
                            label = { Text(stringResource(R.string.nav_library)) },
                            modifier = Modifier.testTag("nav_library_item")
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
            if (useNavRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(modifier = Modifier.weight(1f))
                    NavigationRailItem(
                        selected = isDiscoverSelected,
                        onClick = { navigateTopLevel(DiscoverRoute) },
                        icon = {
                            Icon(
                                imageVector = if (isDiscoverSelected) Icons.Rounded.Explore else Icons.Outlined.Explore,
                                contentDescription = null
                            )
                        },
                        label = { Text(stringResource(R.string.nav_discover)) },
                        modifier = Modifier.testTag("rail_discover_item")
                    )
                    NavigationRailItem(
                        selected = isLibrarySelected,
                        onClick = { navigateTopLevel(LibraryRoute) },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (activeDownloads.isNotEmpty()) {
                                        Badge { Text("${activeDownloads.size}") }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (isLibrarySelected) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic,
                                    contentDescription = null
                                )
                            }
                        },
                        label = { Text(stringResource(R.string.nav_library)) },
                        modifier = Modifier.testTag("rail_library_item")
                    )
                    Spacer(modifier = Modifier.weight(1f))
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                NavHost(
                    navController = navController,
                    startDestination = DiscoverRoute,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable<DiscoverRoute> {
                        DiscoverScreen(
                            uiState = discoverState,
                            curatedPodcasts = viewModel.curatedPodcasts,
                            isDarkTheme = isDarkTheme,
                            onToggleTheme = viewModel::toggleTheme,
                            onSelectSource = viewModel::selectDiscoverSource,
                            onQueryChange = viewModel::updateSearchQuery,
                            onSubmitSearch = viewModel::submitSearch,
                            onSelectArchiveFilter = viewModel::selectArchiveFilter,
                            onOpenArchiveItem = { identifier ->
                                navController.navigate(ArchiveDetailRoute(identifier))
                            },
                            onOpenPodcastFeed = { feedUrl ->
                                navController.navigate(PodcastDetailRoute(feedUrl))
                            },
                            onOpenAddRssDialog = { showAddRssDialog = true },
                            onRetryArchive = viewModel::loadArchiveResults,
                            onRetryPodcasts = viewModel::loadPodcastResults
                        )
                    }

                    composable<LibraryRoute> {
                        LibraryScreen(
                            downloadedTracks = downloadedTracks,
                            subscribedFeeds = subscribedFeeds,
                            activeDownloads = activeDownloads,
                            totalStorageBytes = totalStorageBytes,
                            playbackState = playbackState,
                            onPlayOfflineTrack = viewModel::playOfflineTrack,
                            onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                            onCancelDownload = viewModel::cancelDownload,
                            onDeleteTrack = viewModel::deleteTrack,
                            onExportTrackToMusic = viewModel::exportTrackToMusic,
                            onOpenSubscribedFeed = { feedUrl ->
                                navController.navigate(PodcastDetailRoute(feedUrl))
                            },
                            onRemoveSubscription = viewModel::removeSubscription,
                            onExploreClick = { navigateTopLevel(DiscoverRoute) }
                        )
                    }

                    composable<ArchiveDetailRoute> { entry ->
                        val route = entry.toRoute<ArchiveDetailRoute>()
                        LaunchedEffect(route.identifier) {
                            viewModel.loadArchiveDetail(route.identifier)
                        }
                        ArchiveDetailScreen(
                            detailState = archiveDetailState,
                            downloadedTracks = downloadedTracks,
                            activeDownloads = activeDownloads,
                            playbackState = playbackState,
                            onBack = { navController.popBackStack() },
                            onRetry = { viewModel.loadArchiveDetail(route.identifier, forceRefresh = true) },
                            onPlayFile = viewModel::playArchiveFile,
                            onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                            onDownloadFile = viewModel::downloadArchiveFile,
                            onCancelDownload = viewModel::cancelDownload
                        )
                    }

                    composable<PodcastDetailRoute> { entry ->
                        val route = entry.toRoute<PodcastDetailRoute>()
                        val isSubscribed by viewModel.isSubscribed(route.feedUrl)
                            .collectAsStateWithLifecycle(initialValue = false)

                        LaunchedEffect(route.feedUrl) {
                            viewModel.loadPodcastFeed(route.feedUrl)
                        }
                        PodcastDetailScreen(
                            feedState = podcastDetailState,
                            isSubscribed = isSubscribed,
                            downloadedTracks = downloadedTracks,
                            activeDownloads = activeDownloads,
                            playbackState = playbackState,
                            onBack = { navController.popBackStack() },
                            onRetry = { viewModel.loadPodcastFeed(route.feedUrl, forceRefresh = true) },
                            onToggleSubscribe = viewModel::toggleSubscribe,
                            onPlayEpisode = viewModel::playPodcastEpisode,
                            onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                            onDownloadEpisode = viewModel::downloadPodcastEpisode,
                            onCancelDownload = viewModel::cancelDownload
                        )
                    }
                }

                if (useNavRail && playbackState.currentTrack != null) {
                    MiniPlayerBar(
                        playbackState = playbackState,
                        onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                        onExpand = { showNowPlayingSheet = true },
                        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                    )
                }
            }
        }
    }

    if (showAddRssDialog) {
        AddRssFeedDialog(
            onDismiss = { showAddRssDialog = false },
            onConfirmUrl = { url ->
                showAddRssDialog = false
                navController.navigate(PodcastDetailRoute(url))
            }
        )
    }

    if (showNowPlayingSheet && playbackState.currentTrack != null) {
        NowPlayingModalSheet(
            playbackState = playbackState,
            onDismiss = { showNowPlayingSheet = false },
            onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
            onSeekTo = { viewModel.playerController.seekTo(it) },
            onSkipBy = { viewModel.playerController.skipBy(it) },
            onSelectSpeed = { viewModel.playerController.setSpeed(it) },
            onSelectSleepTimer = { viewModel.playerController.setSleepTimer(it) }
        )
    }
}

package com.example.ui.navigation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.auth.GoogleSignInResult
import com.example.data.local.LocalAudioScanner
import com.example.model.MiniPlayerMode
import com.example.ui.components.SonaraBackground
import com.example.ui.components.SonaraBottomNavBar
import com.example.ui.components.SonaraMiniPlayer
import com.example.ui.components.SonaraNavTab
import com.example.ui.components.SonaraUpdateDialog
import com.example.ui.screens.ArtistScreen
import com.example.ui.screens.CollectionDetailScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.SonaraCyanGlow
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraObsidianDeep
import com.example.ui.theme.SonaraTextPrimary
import com.example.ui.theme.SonaraTextSecondary
import com.example.ui.theme.SonaraTheme
import com.example.viewmodel.SonaraViewModel
import kotlinx.coroutines.launch
import java.util.Locale

object SonaraRoutes {
    const val SPLASH = "splash"
    const val WELCOME = "welcome"
    const val HOME = "home"
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val COLLECTION = "collection/{collectionId}"
    const val ARTIST = "artist/{artistId}"
    const val DOWNLOADS = "downloads"
    const val NOW_PLAYING = "now_playing"
    const val QUEUE = "queue"
    const val SETTINGS = "settings"

    fun collection(id: String) = "collection/$id"
    fun artist(id: String) = "artist/$id"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SonaraApp(
    openNowPlayingTrigger: Int = 0,
    openUpdateDialogTrigger: Int = 0,
    viewModel: SonaraViewModel = viewModel()
) {
    val prefs by viewModel.userPreferences.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val equalizerState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val downloadsState by viewModel.downloadsState.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val artistAllSongsState by viewModel.artistAllSongsState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()

    val baseContext = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAppResumedForUpdate(baseContext)
    }
    val baseConfig = LocalConfiguration.current
    val baseIsArabic = remember(baseConfig) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            baseConfig.locales[0]?.language == "ar"
        } else {
            @Suppress("DEPRECATION")
            baseConfig.locale?.language == "ar"
        }
    }
    val localizedContext = remember(baseContext, prefs.isArabic, baseIsArabic) {
        if (prefs.isArabic == baseIsArabic) {
            baseContext
        } else {
            baseContext.withLocale(if (prefs.isArabic) "ar" else "en")
        }
    }
    val localizedConfig = remember(baseConfig, prefs.isArabic, baseIsArabic) {
        if (prefs.isArabic == baseIsArabic) {
            baseConfig
        } else {
            Configuration(baseConfig).apply {
                val locale = Locale.forLanguageTag(if (prefs.isArabic) "ar" else "en")
                setLocale(locale)
                setLayoutDirection(locale)
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onAudioPermissionResult(granted)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.setNotificationsEnabled(false)
        }
    }

    var askedNotificationOnce by remember { mutableStateOf(false) }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig
    ) {
        SonaraTheme(isArabic = prefs.isArabic) {
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route ?: SonaraRoutes.SPLASH
            val snackbarHostState = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()

            var showDevicesSheet by remember { mutableStateOf(false) }
            var showVoiceSheet by remember { mutableStateOf(false) }
            var isGoogleSigningIn by remember { mutableStateOf(false) }

            // Handle lock-screen / notification tap opening directly to Now Playing
            LaunchedEffect(openNowPlayingTrigger) {
                if (openNowPlayingTrigger > 0) {
                    if (currentRoute == SonaraRoutes.SPLASH || currentRoute == SonaraRoutes.WELCOME) {
                        navController.navigate(SonaraRoutes.HOME) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                    navController.navigate(SonaraRoutes.NOW_PLAYING) {
                        launchSingleTop = true
                    }
                }
            }

            // Handle update notification tap opening SonaraUpdateDialog
            LaunchedEffect(openUpdateDialogTrigger) {
                if (openUpdateDialogTrigger > 0) {
                    viewModel.openUpdateDialogFromNotification()
                }
            }

            // Prompt POST_NOTIFICATIONS once on Android 13+ when playback begins
            LaunchedEffect(playbackState.isPlaying, prefs.notificationsEnabled) {
                if (playbackState.isPlaying && prefs.notificationsEnabled && !askedNotificationOnce) {
                    askedNotificationOnce = true
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            baseContext,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            LaunchedEffect(playbackState.playbackError) {
                val err = playbackState.playbackError
                if (!err.isNullOrBlank()) {
                    snackbarHostState.showSnackbar(err)
                    viewModel.clearPlaybackError()
                }
            }

            val routesWithMiniPlayerAndNav = setOf(
                SonaraRoutes.HOME,
                SonaraRoutes.SEARCH,
                SonaraRoutes.LIBRARY,
                SonaraRoutes.COLLECTION,
                SonaraRoutes.ARTIST,
                SonaraRoutes.DOWNLOADS
            )
            val showOverlayBar = currentRoute in routesWithMiniPlayerAndNav

            val activeTab = when (currentRoute) {
                SonaraRoutes.HOME -> SonaraNavTab.HOME
                SonaraRoutes.SEARCH -> SonaraNavTab.SEARCH
                SonaraRoutes.LIBRARY, SonaraRoutes.COLLECTION, SonaraRoutes.DOWNLOADS -> SonaraNavTab.LIBRARY
                else -> SonaraNavTab.HOME
            }

            val bottomContentPadding = PaddingValues(bottom = if (showOverlayBar) 168.dp else 24.dp)

            SonaraBackground {
                NavHost(
                    navController = navController,
                    startDestination = SonaraRoutes.SPLASH,
                    enterTransition = { fadeIn(tween(240)) },
                    exitTransition = { fadeOut(tween(200)) }
                ) {
                    composable(SonaraRoutes.SPLASH) {
                        SplashScreen(
                            onFinished = {
                                if (openNowPlayingTrigger > 0) {
                                    navController.navigate(SonaraRoutes.HOME) {
                                        popUpTo(SonaraRoutes.SPLASH) { inclusive = true }
                                    }
                                    navController.navigate(SonaraRoutes.NOW_PLAYING) {
                                        launchSingleTop = true
                                    }
                                } else {
                                    val target = if (prefs.hasCompletedOnboarding) {
                                        SonaraRoutes.HOME
                                    } else {
                                        SonaraRoutes.WELCOME
                                    }
                                    navController.navigate(target) {
                                        popUpTo(SonaraRoutes.SPLASH) { inclusive = true }
                                    }
                                }
                            }
                        )
                    }

                    composable(SonaraRoutes.WELCOME) {
                        WelcomeScreen(
                            isArabic = prefs.isArabic,
                            isGoogleSignInLoading = isGoogleSigningIn,
                            onToggleLanguage = { viewModel.toggleLanguage() },
                            onGetStarted = {
                                viewModel.enterGuestMode()
                                navController.navigate(SonaraRoutes.HOME) {
                                    popUpTo(SonaraRoutes.WELCOME) { inclusive = true }
                                }
                            },
                            onContinueWithGoogle = {
                                scope.launch {
                                    isGoogleSigningIn = true
                                    val res = viewModel.signInWithGoogle(baseContext)
                                    isGoogleSigningIn = false
                                    when (res) {
                                        is GoogleSignInResult.Success -> {
                                            navController.navigate(SonaraRoutes.HOME) {
                                                popUpTo(SonaraRoutes.WELCOME) { inclusive = true }
                                            }
                                        }
                                        is GoogleSignInResult.Unavailable -> {
                                            snackbarHostState.showSnackbar(res.message)
                                        }
                                        is GoogleSignInResult.Error -> {
                                            snackbarHostState.showSnackbar(res.message)
                                        }
                                        GoogleSignInResult.Cancelled -> Unit
                                    }
                                }
                            }
                        )
                    }

                    composable(SonaraRoutes.HOME) {
                        HomeScreen(
                            uiState = homeState,
                            isArabic = prefs.isArabic,
                            avatarUrl = prefs.userProfile.avatarUrl,
                            onSelectMood = viewModel::selectMoodFilter,
                            onSelectCarouselCard = viewModel::selectCarouselCard,
                            onPlayFeaturedCard = { card ->
                                viewModel.playFeaturedCard(card)
                                navController.navigate(SonaraRoutes.NOW_PLAYING)
                            },
                            onOpenCollection = { colId ->
                                navController.navigate(SonaraRoutes.collection(colId))
                            },
                            onOpenSearch = {
                                navController.navigate(SonaraRoutes.SEARCH) {
                                    launchSingleTop = true
                                }
                            },
                            onOpenSettings = {
                                navController.navigate(SonaraRoutes.SETTINGS)
                            },
                            onOpenLibrary = {
                                navController.navigate(SonaraRoutes.LIBRARY) {
                                    launchSingleTop = true
                                }
                            },
                            onScrollStateChanged = viewModel::setMiniPlayerMode,
                            bottomContentPadding = bottomContentPadding
                        )
                    }

                    composable(SonaraRoutes.SEARCH) {
                        SearchScreen(
                            uiState = searchState,
                            isArabic = prefs.isArabic,
                            avatarUrl = prefs.userProfile.avatarUrl,
                            onQueryChange = viewModel::updateSearchQuery,
                            onSearchSubmit = viewModel::addSearchHistoryTerm,
                            onSelectRecent = viewModel::applyRecentSearch,
                            onSelectCategory = viewModel::selectCategory,
                            onSelectFilterPill = viewModel::selectSearchFilterPill,
                            onLoadMoreSongs = viewModel::loadMoreSearchSongs,
                            onPlayTrack = { track ->
                                viewModel.playTrack(track, track.albumTitle)
                                viewModel.setMiniPlayerMode(MiniPlayerMode.ACTIVE_EXPANDED)
                            },
                            onOpenArtist = { artistId ->
                                navController.navigate(SonaraRoutes.artist(artistId))
                            },
                            onOpenCollection = { colId ->
                                navController.navigate(SonaraRoutes.collection(colId))
                            },
                            onVoiceSearchClick = { showVoiceSheet = true },
                            onOpenSettings = { navController.navigate(SonaraRoutes.SETTINGS) },
                            bottomContentPadding = bottomContentPadding
                        )
                    }

                    composable(SonaraRoutes.LIBRARY) {
                        LibraryScreen(
                            uiState = libraryState,
                            isArabic = prefs.isArabic,
                            avatarUrl = prefs.userProfile.avatarUrl,
                            onSelectFilter = viewModel::selectLibraryFilter,
                            onCreatePlaylist = { title ->
                                viewModel.createPlaylist(title)
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        localizedContext.getString(R.string.playlist_created_toast, title)
                                    )
                                }
                            },
                            onOpenDownloads = { navController.navigate(SonaraRoutes.DOWNLOADS) },
                            onOpenLikedSongs = { navController.navigate(SonaraRoutes.collection("col_liked_songs")) },
                            onOpenCollection = { colId ->
                                navController.navigate(SonaraRoutes.collection(colId))
                            },
                            onOpenArtist = { artistId ->
                                navController.navigate(SonaraRoutes.artist(artistId))
                            },
                            onPlayDeviceTrack = { trackId ->
                                viewModel.playDeviceTrackById(trackId)
                                navController.navigate(SonaraRoutes.NOW_PLAYING)
                            },
                            onRequestAudioPermission = {
                                audioPermissionLauncher.launch(LocalAudioScanner.requiredAudioPermission())
                            },
                            onOpenSettings = { navController.navigate(SonaraRoutes.SETTINGS) },
                            bottomContentPadding = bottomContentPadding
                        )
                    }

                    composable(
                        route = SonaraRoutes.COLLECTION,
                        arguments = listOf(navArgument("collectionId") { type = NavType.StringType })
                    ) { entry ->
                        val collectionId = entry.arguments?.getString("collectionId") ?: "col_midnight_resonance"
                        LaunchedEffect(collectionId) {
                            viewModel.loadCollectionAsync(collectionId)
                        }
                        val collection = collections.firstOrNull { it.id == collectionId }
                            ?: viewModel.getCollectionById(collectionId)
                        CollectionDetailScreen(
                            collection = collection,
                            currentPlayingTrackId = playbackState.currentTrack.id,
                            isPlaying = playbackState.isPlaying,
                            isArabic = prefs.isArabic,
                            onBack = { navController.popBackStack() },
                            onToggleLike = { viewModel.toggleCollectionLike(collection.id) },
                            onToggleDownload = {
                                val wasDownloaded = collection.isDownloaded
                                viewModel.toggleCollectionDownload(collection.id)
                                if (!wasDownloaded) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            localizedContext.getString(
                                                R.string.download_started_toast,
                                                collection.title
                                            )
                                        )
                                    }
                                }
                            },
                            onPlayAll = { shuffle -> viewModel.playCollection(collection, shuffle) },
                            onPlayTrack = { track -> viewModel.playTrack(track, collection.title) },
                            onOpenNowPlaying = { navController.navigate(SonaraRoutes.NOW_PLAYING) },
                            bottomContentPadding = bottomContentPadding
                        )
                    }

                    composable(
                        route = SonaraRoutes.ARTIST,
                        arguments = listOf(navArgument("artistId") { type = NavType.StringType })
                    ) { entry ->
                        val artistId = entry.arguments?.getString("artistId") ?: "art_aether_vox"
                        LaunchedEffect(artistId) {
                            viewModel.loadArtistAsync(artistId)
                        }
                        val artist = artists.firstOrNull { it.id == artistId }
                            ?: viewModel.getArtistById(artistId)
                        ArtistScreen(
                            artist = artist,
                            allSongsState = artistAllSongsState,
                            currentPlayingTrackId = playbackState.currentTrack.id,
                            isPlaying = playbackState.isPlaying,
                            isArabic = prefs.isArabic,
                            onBack = { navController.popBackStack() },
                            onToggleFollow = { viewModel.toggleFollowArtist(artist.id) },
                            onPlayTopTracks = { shuffle -> viewModel.playArtistTopTracks(artist, shuffle) },
                            onPlayTrack = { track -> viewModel.playTrack(track, artist.name) },
                            onOpenCollection = { colId ->
                                navController.navigate(SonaraRoutes.collection(colId))
                            },
                            onOpenAllSongs = { viewModel.loadArtistAllSongs(artist) },
                            onLoadMoreSongs = { viewModel.loadMoreArtistSongs(artist) },
                            bottomContentPadding = bottomContentPadding
                        )
                    }

                    composable(SonaraRoutes.DOWNLOADS) {
                        DownloadsScreen(
                            uiState = downloadsState,
                            isPlaying = playbackState.isPlaying,
                            isArabic = prefs.isArabic,
                            onBack = { navController.popBackStack() },
                            onSelectFilter = viewModel::selectDownloadsFilter,
                            onPlayAllDownloaded = {
                                val first = downloadsState.tracks.firstOrNull()
                                if (first != null) {
                                    viewModel.playTrack(first, localizedContext.getString(R.string.library_downloads))
                                }
                            },
                            onPlayTrack = { track ->
                                viewModel.playTrack(track, localizedContext.getString(R.string.library_downloads))
                            },
                            onDeleteDownload = viewModel::deleteDownloadedTrack,
                            onRequestAudioPermission = {
                                if (LocalAudioScanner.hasAudioPermission(baseContext)) {
                                    viewModel.refreshLocalAudioIfPermitted()
                                } else {
                                    audioPermissionLauncher.launch(LocalAudioScanner.requiredAudioPermission())
                                }
                            },
                            bottomContentPadding = bottomContentPadding
                        )
                    }

                    composable(
                        route = SonaraRoutes.NOW_PLAYING,
                        enterTransition = {
                            slideInVertically(tween(300)) { it / 2 } + fadeIn(tween(240))
                        },
                        exitTransition = {
                            slideOutVertically(tween(260)) { it / 2 } + fadeOut(tween(200))
                        }
                    ) {
                        NowPlayingScreen(
                            playbackState = playbackState,
                            isArabic = prefs.isArabic,
                            onCollapse = { navController.popBackStack() },
                            onPlayPause = viewModel::togglePlayPause,
                            onNext = viewModel::skipToNext,
                            onPrevious = viewModel::skipToPrevious,
                            onSeek = viewModel::seekToProgress,
                            onToggleShuffle = viewModel::toggleShuffle,
                            onCycleRepeat = viewModel::cycleRepeatMode,
                            onToggleLike = viewModel::toggleLikeCurrentTrack,
                            onOpenQueue = { navController.navigate(SonaraRoutes.QUEUE) },
                            onOpenArtist = { artistId ->
                                navController.navigate(SonaraRoutes.artist(artistId))
                            },
                            onSelectDevice = viewModel::setActiveDevice,
                            onDownloadTrack = { track ->
                                viewModel.downloadTrack(track)
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        localizedContext.getString(R.string.download_started_toast, track.title)
                                    )
                                }
                            }
                        )
                    }

                    composable(
                        route = SonaraRoutes.QUEUE,
                        enterTransition = {
                            slideInVertically(tween(280)) { it / 2 } + fadeIn(tween(220))
                        },
                        exitTransition = {
                            slideOutVertically(tween(240)) { it / 2 } + fadeOut(tween(180))
                        }
                    ) {
                        QueueScreen(
                            playbackState = playbackState,
                            isArabic = prefs.isArabic,
                            onCollapse = { navController.popBackStack() },
                            onClearQueue = viewModel::clearQueue,
                            onMoveItem = viewModel::moveQueueItem,
                            onRemoveItem = viewModel::removeQueueItem,
                            onPlayTrack = { track -> viewModel.playTrack(track) },
                            onPlayPause = viewModel::togglePlayPause,
                            onNext = viewModel::skipToNext,
                            onPrevious = viewModel::skipToPrevious,
                            onToggleShuffle = viewModel::toggleShuffle,
                            onCycleRepeat = viewModel::cycleRepeatMode
                        )
                    }

                    composable(SonaraRoutes.SETTINGS) {
                        SettingsScreen(
                            prefs = prefs,
                            equalizerState = equalizerState,
                            downloadedCount = downloadsState.totalTracksCount,
                            downloadedSizeMb = downloadsState.totalSizeMb,
                            updateState = updateState,
                            onBack = { navController.popBackStack() },
                            onSetAudioQuality = viewModel::setAudioQuality,
                            onSetGapless = viewModel::setGaplessPlayback,
                            onSetEqualizerPreset = viewModel::setEqualizerPreset,
                            onSetEqualizerEnabled = viewModel::setEqualizerEnabled,
                            onSetEqualizerBandLevel = viewModel::setEqualizerBandLevel,
                            onToggleLanguage = viewModel::toggleLanguage,
                            onOpenDownloads = { navController.navigate(SonaraRoutes.DOWNLOADS) },
                            onCheckForUpdates = { viewModel.checkForAppUpdate(manual = true) },
                            onSetNotifications = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        baseContext,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                viewModel.setNotificationsEnabled(enabled)
                            },
                            onLogOut = {
                                viewModel.logOut()
                                navController.navigate(SonaraRoutes.WELCOME) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        )
                    }
                }

                // Docked Mini-Player + Bottom Pill Navigation Bar overlay
                AnimatedVisibility(
                    visible = showOverlayBar,
                    enter = fadeIn(tween(200)) + slideInVertically { it / 2 },
                    exit = fadeOut(tween(160)) + slideOutVertically { it / 2 },
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SonaraMiniPlayer(
                            track = playbackState.currentTrack,
                            isPlaying = playbackState.isPlaying,
                            progress = playbackState.progress,
                            mode = playbackState.miniPlayerMode,
                            onExpand = { navController.navigate(SonaraRoutes.NOW_PLAYING) },
                            onPlayPause = viewModel::togglePlayPause,
                            onNext = viewModel::skipToNext,
                            onCastClick = { showDevicesSheet = true },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SonaraBottomNavBar(
                            currentTab = activeTab,
                            onSelectTab = { tab ->
                                val route = tab.route
                                if (currentRoute != route) {
                                    navController.navigate(route) {
                                        popUpTo(SonaraRoutes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                        )
                    }
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = if (showOverlayBar) 160.dp else 20.dp)
                )
            }

            if (showDevicesSheet) {
                val devices = listOf("SONARA Spatial Audio", "Phone Speaker", "Studio Headphones", "Living Room Soundbar")
                ModalBottomSheet(
                    onDismissRequest = { showDevicesSheet = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = SonaraObsidianDeep,
                    contentColor = SonaraTextPrimary
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.devices_sheet_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = SonaraTextPrimary
                        )
                        devices.forEach { device ->
                            val active = playbackState.activeDeviceName == device
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (active) SonaraElectricBlue.copy(alpha = 0.22f) else Color(0x18FFFFFF))
                                    .clickable {
                                        viewModel.setActiveDevice(device)
                                        showDevicesSheet = false
                                    }
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cast,
                                    contentDescription = null,
                                    tint = if (active) SonaraCyanGlow else SonaraTextSecondary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = device,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = SonaraTextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (active) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = SonaraCyanGlow)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }

            if (showVoiceSheet) {
                val suggestions = listOf("Electronic", "Synthwave", "Ambient", "Night Drive")
                ModalBottomSheet(
                    onDismissRequest = { showVoiceSheet = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = SonaraObsidianDeep,
                    contentColor = SonaraTextPrimary
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = SonaraCyanGlow)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.voice_search_prompt),
                                style = MaterialTheme.typography.titleLarge,
                                color = SonaraTextPrimary
                            )
                        }
                        suggestions.forEach { term ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0x18FFFFFF))
                                    .clickable {
                                        viewModel.applyRecentSearch(term)
                                        viewModel.addSearchHistoryTerm(term)
                                        showVoiceSheet = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Text(
                                    text = term,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = SonaraTextPrimary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }

            SonaraUpdateDialog(
                state = updateState,
                onUpdateClick = { viewModel.startAppUpdateDownload(baseContext) },
                onInstallClick = { viewModel.installPendingAppUpdate(baseContext) },
                onDismiss = viewModel::dismissUpdateDialog
            )
        }
    }
}

private fun Context.withLocale(lang: String): Context {
    val locale = Locale.forLanguageTag(lang)
    val config = Configuration(resources.configuration).apply {
        setLocale(locale)
        setLayoutDirection(locale)
    }
    return createConfigurationContext(config)
}

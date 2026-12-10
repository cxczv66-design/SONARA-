package com.example.viewmodel

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.SonaraCore
import com.example.data.SonaraSampleCatalog
import com.example.data.SonaraUserPreferences
import com.example.data.local.DownloadEntity
import com.example.data.local.LocalAudioScanner
import androidx.compose.runtime.Immutable
import com.example.data.repository.SearchResultsBundle
import com.example.model.ArtistDetail
import com.example.model.AudioQualityOption
import com.example.model.CollectionDetail
import com.example.model.DownloadStatus
import com.example.model.DownloadsFilter
import com.example.model.FeaturedCarouselCard
import com.example.model.JumpBackItem
import com.example.model.LibraryEntry
import com.example.model.LibraryFilter
import com.example.model.LibraryItemKind
import com.example.model.MiniPlayerMode
import com.example.model.MoodFilter
import com.example.model.RepeatMode
import com.example.model.SearchCategory
import com.example.model.SearchFilterPill
import com.example.model.SearchTopResult
import com.example.model.TrackItem
import com.example.model.TrackSourceKind
import com.example.model.UserProfile
import com.example.player.EqualizerController
import com.example.player.EqualizerUiState
import com.example.player.Media3PlaybackSnapshot
import com.example.player.PlaybackClient
import com.example.player.SonaraAudioSessionBridge
import com.example.updater.UpdateUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class PlaybackUiState(
    val currentTrack: TrackItem = SonaraSampleCatalog.allTracks[1],
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val progress: Float = 0f,
    val elapsedSeconds: Int = 0,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val queueSourceTitle: String = "Midnight Resonance",
    val queueTracks: List<TrackItem> = listOf(
        SonaraSampleCatalog.allTracks[0],
        SonaraSampleCatalog.allTracks[5],
        SonaraSampleCatalog.allTracks[6],
        SonaraSampleCatalog.allTracks[7],
        SonaraSampleCatalog.allTracks[2]
    ),
    val miniPlayerMode: MiniPlayerMode = MiniPlayerMode.DOCKED_ABOVE_NAV,
    val likedTrackIds: Set<String> = emptySet(),
    val activeDeviceName: String = "SONARA Spatial Audio",
    val playbackError: String? = null
)

@Immutable
data class HomeUiState(
    val selectedMood: MoodFilter = MoodFilter.ALL,
    val carouselCards: List<FeaturedCarouselCard> = SonaraSampleCatalog.featuredCarousel,
    val selectedCarouselIndex: Int = 2,
    val jumpBackItems: List<JumpBackItem> = SonaraSampleCatalog.jumpBackItems,
    val isLoading: Boolean = false
)

@Immutable
data class SearchUiState(
    val query: String = "",
    val recentSearches: List<String> = listOf("Night Drive", "Lumina", "Chill"),
    val categories: List<SearchCategory> = SonaraSampleCatalog.searchCategories,
    val selectedCategoryId: String? = null,
    val selectedFilterPill: SearchFilterPill = SearchFilterPill.ALL,
    val topResult: SearchTopResult? = null,
    val filteredTracks: List<TrackItem> = emptyList(),
    val artists: List<ArtistDetail> = emptyList(),
    val collections: List<CollectionDetail> = emptyList(),
    val songsContinuationToken: String? = null,
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false
)

@Immutable
data class ArtistAllSongsUiState(
    val artistId: String = "",
    val tracks: List<TrackItem> = emptyList(),
    val continuationToken: String? = null,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false
)

@Immutable
data class LibraryUiState(
    val selectedFilter: LibraryFilter = LibraryFilter.ALL,
    val likedSongsCount: Int = 0,
    val downloadedCount: Int = 0,
    val entries: List<LibraryEntry> = SonaraSampleCatalog.libraryEntries,
    val hasAudioPermission: Boolean = false,
    val deviceTracksCount: Int = 0,
    val deviceTracks: List<TrackItem> = emptyList()
)

@Immutable
data class DownloadsUiState(
    val selectedFilter: DownloadsFilter = DownloadsFilter.ALL,
    val totalTracksCount: Int = 0,
    val totalSizeMb: Int = 0,
    val storageQuotaRatio: Float = 0f,
    val tracks: List<TrackItem> = emptyList(),
    val activeDownloadTrackId: String = "",
    val activeDownloadProgress: Float = 0f,
    val hasAudioPermission: Boolean = false,
    val deviceTracksCount: Int = 0
)

@OptIn(FlowPreview::class)
class SonaraViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val core = SonaraCore.getInstance(appContext)
    private val prefsRepo = core.prefsRepo
    private val musicRepo = core.musicRepository
    private val downloadManager = core.downloadManager
    private val updateManager = core.appUpdateManager
    private val playbackClient = PlaybackClient(appContext)
    val equalizerController = EqualizerController()

    val updateState: StateFlow<UpdateUiState> = updateManager.uiState

    private val knownTracksById = ConcurrentHashMap<String, TrackItem>().apply {
        SonaraSampleCatalog.allTracks.forEach { put(it.id, it) }
    }

    val userPreferences: StateFlow<SonaraUserPreferences> = prefsRepo.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = SonaraUserPreferences()
        )

    val equalizerState: StateFlow<EqualizerUiState> = equalizerController.uiState

    private val _selectedTrackFallback = MutableStateFlow(SonaraSampleCatalog.allTracks[1])
    private val _queueSourceTitle = MutableStateFlow("SONARA Trending")
    private val _queueFallback = MutableStateFlow(SonaraSampleCatalog.allTracks.take(5))
    private val _miniPlayerMode = MutableStateFlow(MiniPlayerMode.DOCKED_ABOVE_NAV)
    private val _activeDeviceName = MutableStateFlow("SONARA Spatial Audio")
    private val _likedCollectionIds = MutableStateFlow(setOf("col_midnight_resonance", "col_summer_synths", "col_neon_horizon"))

    val playbackState: StateFlow<PlaybackUiState> = combine(
        playbackClient.snapshot,
        musicRepo.likedTrackIdsFlow,
        _selectedTrackFallback,
        _queueSourceTitle,
        combine(_queueFallback, _miniPlayerMode, _activeDeviceName) { q, mode, dev -> Triple(q, mode, dev) }
    ) { snapshot: Media3PlaybackSnapshot, likedIds, fallbackTrack, sourceTitle, triple ->
        val (fallbackQueue, miniMode, deviceName) = triple
        val currentTrack = snapshot.currentMediaId?.let {
            knownTracksById[it] ?: musicRepo.getKnownTrack(it)
        } ?: fallbackTrack
        val durationSec = if (snapshot.durationMs > 0L) {
            (snapshot.durationMs / 1000L).toInt().coerceAtLeast(1)
        } else {
            currentTrack.durationSeconds.coerceAtLeast(1)
        }
        val elapsedSec = (snapshot.positionMs / 1000L).toInt().coerceAtLeast(0)
        val progress = if (snapshot.durationMs > 0L) {
            (snapshot.positionMs.toFloat() / snapshot.durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val mediaIds = snapshot.queueMediaIds
        val activeIdx = snapshot.currentMediaId?.let { mediaIds.indexOf(it) } ?: -1
        val upNextTracks = if (activeIdx >= 0 && activeIdx + 1 < mediaIds.size) {
            mediaIds.drop(activeIdx + 1).mapNotNull { knownTracksById[it] ?: musicRepo.getKnownTrack(it) }
        } else if (snapshot.isConnected && mediaIds.isNotEmpty()) {
            emptyList()
        } else {
            fallbackQueue
        }

        PlaybackUiState(
            currentTrack = currentTrack,
            isPlaying = snapshot.isPlaying,
            isBuffering = snapshot.isBuffering,
            progress = progress,
            elapsedSeconds = elapsedSec,
            shuffleEnabled = snapshot.shuffleEnabled,
            repeatMode = snapshot.repeatMode,
            queueSourceTitle = sourceTitle,
            queueTracks = upNextTracks,
            miniPlayerMode = miniMode,
            likedTrackIds = likedIds,
            activeDeviceName = deviceName,
            playbackError = snapshot.playbackError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = PlaybackUiState()
    )

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _searchQueryFlow = MutableStateFlow("")
    private val _searchCategoryFlow = MutableStateFlow<String?>(null)
    private val _searchFilterPillFlow = MutableStateFlow(SearchFilterPill.ALL)
    private val _searchBundleFlow = MutableStateFlow(SearchResultsBundle())
    private val _isSearchingFlow = MutableStateFlow(false)
    private val _isLoadingMoreSearchFlow = MutableStateFlow(false)

    val searchState: StateFlow<SearchUiState> = combine(
        _searchQueryFlow,
        _searchCategoryFlow,
        _searchFilterPillFlow,
        _searchBundleFlow,
        combine(_isSearchingFlow, _isLoadingMoreSearchFlow, musicRepo.recentSearchesFlow) { s, lm, recents ->
            Triple(s, lm, recents)
        }
    ) { query, cat, filterPill, bundle, triple ->
        val (searching, loadingMore, recents) = triple
        SearchUiState(
            query = query,
            recentSearches = recents.ifEmpty { listOf("Night Drive", "Lumina", "Chill") },
            categories = SonaraSampleCatalog.searchCategories,
            selectedCategoryId = cat,
            selectedFilterPill = filterPill,
            topResult = bundle.topResult,
            filteredTracks = bundle.tracks,
            artists = bundle.artists,
            collections = bundle.collections,
            songsContinuationToken = bundle.songsContinuationToken,
            isSearching = searching,
            isLoadingMore = loadingMore
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SearchUiState()
    )

    private val _artistAllSongsState = MutableStateFlow(ArtistAllSongsUiState())
    val artistAllSongsState: StateFlow<ArtistAllSongsUiState> = _artistAllSongsState.asStateFlow()

    private val _selectedLibraryFilter = MutableStateFlow(LibraryFilter.ALL)
    private val _selectedDownloadsFilter = MutableStateFlow(DownloadsFilter.ALL)
    private val _hasAudioPermission = MutableStateFlow(false)
    private val _localDeviceTracks = MutableStateFlow<List<TrackItem>>(emptyList())

    private val _remoteCollections = MutableStateFlow<List<CollectionDetail>>(SonaraSampleCatalog.collections)
    val collections: StateFlow<List<CollectionDetail>> = combine(
        _remoteCollections,
        musicRepo.playlistsFlow,
        musicRepo.allPlaylistTracksFlow,
        musicRepo.likedTracksFlow,
        combine(musicRepo.downloadsFlow, _likedCollectionIds) { dl, likedCols -> dl to likedCols }
    ) { remoteCols, dbPlaylists, dbPlaylistTracks, likedTracks, pair ->
        val (downloads, likedCols) = pair
        val completedIds = downloads
            .filter { it.status == DownloadStatus.COMPLETED.name }
            .map { it.trackId }
            .toSet()

        val likedTrackItems = likedTracks.map { entity ->
            val track = TrackItem(
                id = entity.trackId,
                title = entity.title,
                titleAr = entity.title,
                artist = entity.artist,
                artistAr = entity.artist,
                albumTitle = entity.albumTitle,
                durationSeconds = entity.durationSeconds,
                durationLabel = entity.durationLabel,
                artworkRes = R.drawable.art_cover_midnight_resonance,
                artworkUrl = entity.artworkUrl,
                streamUrl = entity.streamUrl,
                artistId = entity.artistId,
                isLiked = true,
                isDownloaded = completedIds.contains(entity.trackId)
            )
            registerTracks(listOf(track))
            track
        }

        val likedCollection = CollectionDetail(
            id = "col_liked_songs",
            title = "Liked Songs",
            titleAr = "الأغاني المعجب بها",
            isPlaylist = true,
            metadataLabel = "Playlist • ${likedTrackItems.size} songs",
            metadataLabelAr = "قائمة تشغيل • ${likedTrackItems.size} أغنية",
            artworkRes = R.drawable.art_cover_midnight_resonance,
            tracks = likedTrackItems.ifEmpty { SonaraSampleCatalog.allTracks.filter { it.isLiked } },
            isLiked = true,
            isDownloaded = likedTrackItems.isNotEmpty() && likedTrackItems.all { completedIds.contains(it.id) }
        )

        val userPlaylists = dbPlaylists.map { pl ->
            val tracks = dbPlaylistTracks
                .filter { it.playlistId == pl.id }
                .map { ref ->
                    TrackItem(
                        id = ref.trackId,
                        title = ref.title,
                        titleAr = ref.title,
                        artist = ref.artist,
                        artistAr = ref.artist,
                        albumTitle = ref.albumTitle,
                        durationSeconds = ref.durationSeconds,
                        durationLabel = ref.durationLabel,
                        artworkRes = R.drawable.art_cover_midnight_resonance,
                        artworkUrl = ref.artworkUrl,
                        streamUrl = ref.streamUrl,
                        artistId = ref.artistId,
                        isDownloaded = completedIds.contains(ref.trackId)
                    )
                }
            registerTracks(tracks)
            CollectionDetail(
                id = pl.id,
                title = pl.title,
                titleAr = pl.title,
                isPlaylist = true,
                metadataLabel = "Playlist • ${tracks.size} tracks",
                metadataLabelAr = "قائمة تشغيل • ${tracks.size} مقطوعة",
                artworkRes = R.drawable.art_cover_midnight_resonance,
                tracks = tracks,
                isLiked = true,
                isDownloaded = tracks.isNotEmpty() && tracks.all { completedIds.contains(it.id) }
            )
        }

        val hydratedRemote = remoteCols.map { col ->
            val updatedTracks = col.tracks.map { t ->
                val dl = downloads.firstOrNull { it.trackId == t.id }
                if (dl != null) {
                    t.copy(
                        isDownloaded = dl.status == DownloadStatus.COMPLETED.name,
                        downloadProgress = if (dl.status == DownloadStatus.DOWNLOADING.name) dl.progress else null,
                        localFilePath = dl.localFilePath
                    )
                } else t
            }
            registerTracks(updatedTracks)
            col.copy(
                tracks = updatedTracks,
                isLiked = likedCols.contains(col.id),
                isDownloaded = updatedTracks.isNotEmpty() && updatedTracks.all { completedIds.contains(it.id) }
            )
        }

        listOf(likedCollection) + userPlaylists + hydratedRemote
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SonaraSampleCatalog.collections
    )

    private val _artistsCache = MutableStateFlow<List<ArtistDetail>>(SonaraSampleCatalog.artists)
    val artists: StateFlow<List<ArtistDetail>> = combine(
        _artistsCache,
        musicRepo.followedArtistIdsFlow
    ) { list, followedIds ->
        list.map { artist ->
            artist.copy(isFollowing = followedIds.contains(artist.id) || artist.isFollowing)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SonaraSampleCatalog.artists
    )

    val libraryState: StateFlow<LibraryUiState> = combine(
        _selectedLibraryFilter,
        musicRepo.likedTrackIdsFlow,
        musicRepo.downloadsFlow,
        collections,
        combine(musicRepo.followedArtistsFlow, _localDeviceTracks, _hasAudioPermission) { followed, local, perm ->
            Triple(followed, local, perm)
        }
    ) { filter, likedIds, downloads, cols, triple ->
        val (followedArtists, localTracks, hasPermission) = triple
        val completedDownloadsCount = downloads.count { it.status == DownloadStatus.COMPLETED.name }

        val collectionEntries = cols
            .filter { it.id != "col_liked_songs" }
            .map { col ->
                LibraryEntry(
                    id = "lib_${col.id}",
                    title = col.title,
                    titleAr = col.titleAr,
                    subtitle = col.metadataLabel,
                    subtitleAr = col.metadataLabelAr,
                    kind = if (col.isPlaylist) LibraryItemKind.PLAYLIST else LibraryItemKind.ALBUM,
                    artworkRes = col.artworkRes,
                    artworkUrl = col.artworkUrl,
                    targetId = col.id,
                    showPlayIcon = !col.isPlaylist
                )
            }

        val sampleArtistEntries = SonaraSampleCatalog.libraryEntries.filter { it.kind == LibraryItemKind.ARTIST }
        val dbArtistEntries = followedArtists.map { entity ->
            LibraryEntry(
                id = "lib_art_${entity.artistId}",
                title = entity.name,
                titleAr = entity.name,
                subtitle = "Artist",
                subtitleAr = "فنان",
                kind = LibraryItemKind.ARTIST,
                artworkRes = R.drawable.art_artist_aether_vox,
                artworkUrl = entity.artworkUrl,
                targetId = entity.artistId
            )
        }
        val mergedArtists = (dbArtistEntries + sampleArtistEntries).distinctBy { it.targetId }

        val deviceEntries = localTracks.map { track ->
            LibraryEntry(
                id = "lib_dev_${track.id}",
                title = track.title,
                titleAr = track.titleAr,
                subtitle = "${track.artist} • ${track.durationLabel}",
                subtitleAr = "${track.artistAr} • ${track.durationLabel}",
                kind = LibraryItemKind.DEVICE_AUDIO,
                artworkRes = track.artworkRes,
                artworkUrl = track.artworkUrl,
                targetId = track.id,
                showPlayIcon = true
            )
        }

        LibraryUiState(
            selectedFilter = filter,
            likedSongsCount = likedIds.size,
            downloadedCount = completedDownloadsCount,
            entries = (collectionEntries + mergedArtists + deviceEntries),
            hasAudioPermission = hasPermission,
            deviceTracksCount = localTracks.size,
            deviceTracks = localTracks
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = LibraryUiState()
    )

    private val mappedDownloadsFlow = musicRepo.downloadsFlow
        .map { dbDownloads -> dbDownloads.map { it.toTrackItem() } }
        .flowOn(Dispatchers.IO)

    val downloadsState: StateFlow<DownloadsUiState> = combine(
        _selectedDownloadsFilter,
        mappedDownloadsFlow,
        _localDeviceTracks,
        _hasAudioPermission
    ) { filter, downloadedTracks, localTracks, hasPerm ->
        registerTracks(downloadedTracks)

        val activeDownload = downloadedTracks.firstOrNull {
            it.downloadProgress != null && !it.isDownloaded
        }

        val filtered = when (filter) {
            DownloadsFilter.ALL -> downloadedTracks + localTracks
            DownloadsFilter.SONGS -> downloadedTracks
            DownloadsFilter.ALBUMS -> downloadedTracks.filter { it.albumTitle.isNotBlank() }
            DownloadsFilter.PLAYLISTS -> downloadedTracks
            DownloadsFilter.DEVICE_LOCAL -> localTracks
        }

        val completedDownloads = downloadedTracks.filter { it.isDownloaded }
        val totalMb = (completedDownloads.sumOf { it.fileSizeMb.toDouble() } +
            localTracks.sumOf { it.fileSizeMb.toDouble() }).toInt()
        val totalCount = completedDownloads.size + localTracks.size
        val quotaRatio = (totalMb / 2048f).coerceIn(0.04f, 1f)

        DownloadsUiState(
            selectedFilter = filter,
            totalTracksCount = totalCount,
            totalSizeMb = totalMb,
            storageQuotaRatio = if (totalCount == 0) 0.04f else quotaRatio,
            tracks = filtered,
            activeDownloadTrackId = activeDownload?.id.orEmpty(),
            activeDownloadProgress = activeDownload?.downloadProgress ?: 0f,
            hasAudioPermission = hasPerm,
            deviceTracksCount = localTracks.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = DownloadsUiState()
    )

    init {
        observeAudioSessionForEqualizer()
        observeSavedQueueOnce()
        observeDebouncedSearch()
        observeQueuePrefetch()
        observePreferenceEffects()
        viewModelScope.launch {
            delay(250L)
            loadHomeCatalog(MoodFilter.ALL)
            delay(120L)
            playbackClient.connect()
            delay(150L)
            refreshLocalAudioIfPermitted()
        }
        viewModelScope.launch(Dispatchers.IO) {
            delay(1200L)
            updateManager.checkOnStartupIfNeeded()
        }
    }

    private fun observeAudioSessionForEqualizer() {
        viewModelScope.launch {
            SonaraAudioSessionBridge.audioSessionId.collect { sessionId ->
                if (sessionId > 0) {
                    equalizerController.attachToSession(sessionId)
                }
            }
        }
    }

    private fun observePreferenceEffects() {
        viewModelScope.launch {
            var lastPreset: String? = null
            var lastGapless: Boolean? = null
            prefsRepo.preferencesFlow.collect { prefs ->
                if (lastPreset != prefs.equalizerPreset) {
                    lastPreset = prefs.equalizerPreset
                    if (prefs.equalizerPreset != "Custom") {
                        equalizerController.applyPreset(prefs.equalizerPreset)
                    }
                }
                if (lastGapless != prefs.gaplessPlayback) {
                    lastGapless = prefs.gaplessPlayback
                    playbackClient.setGaplessPlayback(prefs.gaplessPlayback)
                }
            }
        }
    }

    private fun observeSavedQueueOnce() {
        viewModelScope.launch {
            musicRepo.savedQueueFlow.collect { entities ->
                if (entities.isNotEmpty() && playbackClient.snapshot.value.queueMediaIds.isEmpty()) {
                    val savedTracks = entities.map { q ->
                        TrackItem(
                            id = q.trackId,
                            title = q.title,
                            titleAr = q.title,
                            artist = q.artist,
                            artistAr = q.artist,
                            albumTitle = q.albumTitle,
                            durationSeconds = q.durationSeconds,
                            durationLabel = q.durationLabel,
                            artworkRes = R.drawable.art_cover_blinding_lights,
                            artworkUrl = q.artworkUrl,
                            streamUrl = q.streamUrl,
                            localFilePath = q.localFilePath,
                            artistId = q.artistId,
                            sourceKind = runCatching { TrackSourceKind.valueOf(q.sourceKind) }
                                .getOrDefault(TrackSourceKind.ONLINE)
                        )
                    }
                    registerTracks(savedTracks)
                    _selectedTrackFallback.value = savedTracks.first()
                    _queueFallback.value = savedTracks.drop(1)
                }
            }
        }
    }

    private fun observeDebouncedSearch() {
        viewModelScope.launch {
            combine(_searchQueryFlow.debounce(320L), _searchCategoryFlow) { q, cat -> q to cat }
                .distinctUntilChanged()
                .collect { (query, cat) ->
                    if (query.isBlank() && cat == null) {
                        _searchBundleFlow.value = SearchResultsBundle()
                        _isSearchingFlow.value = false
                    } else {
                        _isSearchingFlow.value = true
                        val bundle = musicRepo.searchGlobalCatalog(query, cat)
                        registerTracks(bundle.tracks)
                        if (bundle.artists.isNotEmpty()) {
                            _artistsCache.update { existing ->
                                (existing + bundle.artists).distinctBy { it.id }
                            }
                        }
                        if (bundle.collections.isNotEmpty()) {
                            _remoteCollections.update { existing ->
                                (existing + bundle.collections).distinctBy { it.id }
                            }
                        }
                        _searchBundleFlow.value = bundle
                        _isSearchingFlow.value = false
                        musicRepo.prefetchStreams(
                            bundle.tracks.take(4),
                            userPreferences.value.audioQuality
                        )
                    }
                }
        }
    }

    private fun observeQueuePrefetch() {
        viewModelScope.launch {
            playbackClient.snapshot
                .distinctUntilChanged { a, b ->
                    a.currentMediaId == b.currentMediaId && a.queueMediaIds == b.queueMediaIds
                }
                .collect { snap ->
                    val mediaIds = snap.queueMediaIds
                    val activeIdx = snap.currentMediaId?.let { mediaIds.indexOf(it) } ?: -1
                    if (activeIdx >= 0 && activeIdx + 1 < mediaIds.size) {
                        val nextTwo = mediaIds.drop(activeIdx + 1)
                            .take(2)
                            .mapNotNull { knownTracksById[it] ?: musicRepo.getKnownTrack(it) }
                        if (nextTwo.isNotEmpty()) {
                            musicRepo.prefetchStreams(nextTwo, userPreferences.value.audioQuality)
                        }
                    }
                }
        }
    }

    private fun loadHomeCatalog(mood: MoodFilter) {
        viewModelScope.launch {
            _homeState.update { it.copy(selectedMood = mood, isLoading = true) }
            val trending = musicRepo.fetchTrendingTracks(moodFilter = mood)
            registerTracks(trending)
            musicRepo.prefetchStreams(trending.take(5), userPreferences.value.audioQuality)
            val carousel = musicRepo.fetchFeaturedCarousel(mood)
            val remoteCols = musicRepo.fetchTrendingCollections()
            remoteCols.forEach { registerTracks(it.tracks) }

            val jumpBack = remoteCols.take(4).mapIndexed { index, col ->
                JumpBackItem(
                    id = "jb_${col.id}_$index",
                    title = col.title,
                    titleAr = col.titleAr,
                    artworkRes = col.artworkRes,
                    artworkUrl = col.artworkUrl,
                    collectionId = col.id
                )
            }.ifEmpty { SonaraSampleCatalog.jumpBackItems }

            if (remoteCols.isNotEmpty()) {
                _remoteCollections.value = (remoteCols + SonaraSampleCatalog.collections).distinctBy { it.id }
            }
            if (trending.isNotEmpty() && playbackClient.snapshot.value.currentMediaId == null) {
                _selectedTrackFallback.value = trending.first()
                _queueFallback.value = trending.drop(1).take(6)
            }

            _homeState.update {
                it.copy(
                    selectedMood = mood,
                    carouselCards = carousel.ifEmpty { SonaraSampleCatalog.featuredCarousel },
                    selectedCarouselIndex = (carousel.size / 2).coerceIn(0, (carousel.size - 1).coerceAtLeast(0)),
                    jumpBackItems = jumpBack,
                    isLoading = false
                )
            }
        }
    }

    private fun registerTracks(tracks: List<TrackItem>) {
        musicRepo.registerKnownTracks(tracks)
        tracks.forEach { track ->
            val existing = knownTracksById[track.id]
            // Prefer tracks with real streamUrl or localFilePath
            if (existing == null || track.streamUrl != null || track.localFilePath != null) {
                knownTracksById[track.id] = track
            }
        }
    }

    // --- Onboarding, Auth & Language ---
    fun toggleLanguage() {
        val nextArabic = !userPreferences.value.isArabic
        setArabicLanguage(nextArabic)
    }

    fun setArabicLanguage(isArabic: Boolean) {
        viewModelScope.launch {
            prefsRepo.setArabic(isArabic)
            val tag = if (isArabic) "ar" else "en"
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        }
    }

    fun enterGuestMode() {
        viewModelScope.launch {
            val currentName = userPreferences.value.userProfile.displayName.takeIf { it.isNotBlank() }
                ?: appContext.getString(R.string.local_profile_default_name)
            prefsRepo.saveUserProfile(
                UserProfile(
                    displayName = currentName,
                    email = "local@sonara.audio",
                    avatarUrl = null,
                    isGuest = false
                )
            )
            prefsRepo.setOnboardingDone(true)
        }
    }

    fun updateDisplayName(name: String) {
        viewModelScope.launch {
            prefsRepo.updateDisplayName(name)
        }
    }

    fun logOut() {
        viewModelScope.launch {
            prefsRepo.clearUserProfileForLogout()
        }
    }

    // --- Settings & Equalizer ---
    fun setAudioQuality(quality: AudioQualityOption) {
        viewModelScope.launch { prefsRepo.setAudioQuality(quality) }
    }

    fun setGaplessPlayback(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setGaplessPlayback(enabled)
            playbackClient.setGaplessPlayback(enabled)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setNotificationsEnabled(enabled) }
    }

    fun setEqualizerPreset(preset: String) {
        viewModelScope.launch {
            equalizerController.applyPreset(preset)
            prefsRepo.setEqualizerPreset(preset)
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        equalizerController.setEnabled(enabled)
    }

    fun setEqualizerBandLevel(bandIndex: Int, levelMb: Int) {
        equalizerController.setBandLevel(bandIndex, levelMb)
        viewModelScope.launch {
            prefsRepo.setEqualizerPreset("Custom")
        }
    }

    // --- In-App Self-Updater ---
    fun checkForAppUpdate(manual: Boolean = true) {
        updateManager.checkForUpdate(manual)
    }

    fun startAppUpdateDownload(context: Context) {
        updateManager.startDownload(context)
    }

    fun installPendingAppUpdate(context: Context) {
        updateManager.installDownloadedApk(context)
    }

    fun onAppResumedForUpdate(context: Context) {
        updateManager.onHostResumed(context)
    }

    fun dismissUpdateDialog() {
        updateManager.dismissDialog()
    }

    fun openUpdateDialogFromNotification() {
        updateManager.openDialogFromNotification()
    }

    // --- Playback Controls (Media3 ExoPlayer + MediaSession) ---
    fun togglePlayPause() {
        val snap = playbackClient.snapshot.value
        if (!snap.isConnected || snap.queueMediaIds.isEmpty()) {
            val current = playbackState.value.currentTrack
            val queue = playbackState.value.queueTracks
            playTrackList(listOf(current) + queue, startIndex = 0, sourceTitle = playbackState.value.queueSourceTitle)
        } else {
            playbackClient.togglePlayPause()
        }
    }

    fun seekToProgress(newProgress: Float) {
        playbackClient.seekToProgress(newProgress)
    }

    fun playFeaturedCard(card: FeaturedCarouselCard) {
        val track = knownTracksById[card.trackId]
            ?: musicRepo.getKnownTrack(card.trackId)
            ?: SonaraSampleCatalog.allTracks.firstOrNull { it.id == card.trackId }
            ?: SonaraSampleCatalog.allTracks.first()
        playTrack(track, card.title)
    }

    fun playTrack(track: TrackItem, sourceTitle: String? = null) {
        registerTracks(listOf(track))
        val remainingQueue = playbackState.value.queueTracks.filterNot { it.id == track.id }
        val fullList = listOf(track) + remainingQueue
        playTrackList(fullList, startIndex = 0, sourceTitle = sourceTitle ?: track.albumTitle)
    }

    fun playCollection(collection: CollectionDetail, shuffle: Boolean = false) {
        if (collection.tracks.isEmpty()) {
            viewModelScope.launch {
                val hydrated = musicRepo.fetchCollectionDetail(collection.id) ?: return@launch
                if (hydrated.tracks.isNotEmpty()) {
                    registerTracks(hydrated.tracks)
                    _remoteCollections.update { list ->
                        listOf(hydrated) + list.filterNot { it.id == hydrated.id }
                    }
                    playTrackList(hydrated.tracks, startIndex = 0, sourceTitle = hydrated.title, shuffle = shuffle)
                }
            }
            return
        }
        registerTracks(collection.tracks)
        playTrackList(collection.tracks, startIndex = 0, sourceTitle = collection.title, shuffle = shuffle)
    }

    fun playArtistTopTracks(artist: ArtistDetail, shuffle: Boolean = false) {
        if (artist.popularTracks.isEmpty()) return
        registerTracks(artist.popularTracks)
        playTrackList(artist.popularTracks, startIndex = 0, sourceTitle = artist.name, shuffle = shuffle)
    }

    private fun playTrackList(
        tracks: List<TrackItem>,
        startIndex: Int,
        sourceTitle: String,
        shuffle: Boolean? = null
    ) {
        if (tracks.isEmpty()) return
        val safeStart = startIndex.coerceIn(0, tracks.lastIndex)
        val startTrack = tracks[safeStart]
        registerTracks(tracks)
        _selectedTrackFallback.value = startTrack
        _queueSourceTitle.value = sourceTitle
        _queueFallback.value = tracks.filterIndexed { idx, _ -> idx != safeStart }
        playbackClient.beginOptimisticTrackTransition(startTrack.id)

        val activeQuality = userPreferences.value.audioQuality
        viewModelScope.launch {
            // Pre-warm next 2 queue tracks in background; resolve & Range-verify startTrack immediately.
            val nextUp = tracks.drop(safeStart + 1).take(2)
            musicRepo.prefetchStreams(nextUp, activeQuality)
            val startStream = musicRepo.resolvePlayableAudio(startTrack.id, startTrack, quality = activeQuality)
            if (startStream == null) {
                val detail = musicRepo.getLastResolutionFailureDetail(startTrack.id)
                    ?: "No verified audio stream available"
                playbackClient.reportDirectPlaybackError(
                    "Unable to play \"${startTrack.title}\": $detail"
                )
                return@launch
            }
            val paired = tracks.mapIndexed { idx, track ->
                val uri = when {
                    idx == safeStart -> startStream.url
                    !track.localFilePath.isNullOrBlank() &&
                        (track.localFilePath.startsWith("content://") || track.localFilePath.startsWith("file://")) ->
                        track.localFilePath
                    else -> musicRepo.getCachedResolvedStream(track.id, activeQuality)?.url.orEmpty()
                }
                track to uri
            }
            playbackClient.playTracks(paired, startIndex = safeStart, shuffle = shuffle)
            musicRepo.saveQueue(tracks)
        }
    }

    fun skipToNext() {
        playbackClient.skipNext()
    }

    fun skipToPrevious() {
        playbackClient.skipPrevious()
    }

    fun toggleShuffle() {
        playbackClient.setShuffle(!playbackState.value.shuffleEnabled)
    }

    fun cycleRepeatMode() {
        val next = when (playbackState.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        playbackClient.setRepeatMode(next)
    }

    fun toggleLikeCurrentTrack() {
        val track = playbackState.value.currentTrack
        val isLiked = playbackState.value.likedTrackIds.contains(track.id)
        viewModelScope.launch {
            musicRepo.toggleLikeTrack(track, isLiked)
        }
    }

    fun setMiniPlayerMode(mode: MiniPlayerMode) {
        _miniPlayerMode.value = mode
    }

    fun setActiveDevice(deviceName: String) {
        _activeDeviceName.value = deviceName
    }

    fun clearPlaybackError() {
        playbackClient.clearError()
    }

    // --- Queue actions ---
    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        playbackClient.moveQueueItem(fromIndex, toIndex)
        viewModelScope.launch {
            val current = playbackState.value.currentTrack
            val updated = playbackState.value.queueTracks.toMutableList()
            if (fromIndex in updated.indices && toIndex in updated.indices && fromIndex != toIndex) {
                val moved = updated.removeAt(fromIndex)
                updated.add(toIndex, moved)
                musicRepo.saveQueue(listOf(current) + updated)
            }
        }
    }

    fun removeQueueItem(index: Int) {
        playbackClient.removeQueueItem(index)
        viewModelScope.launch {
            val current = playbackState.value.currentTrack
            val updated = playbackState.value.queueTracks.toMutableList()
            if (index in updated.indices) {
                updated.removeAt(index)
                musicRepo.saveQueue(listOf(current) + updated)
            }
        }
    }

    fun clearQueue() {
        playbackClient.clearUpcomingQueue()
        viewModelScope.launch {
            musicRepo.saveQueue(listOf(playbackState.value.currentTrack))
        }
    }

    // --- Home ---
    fun selectMoodFilter(mood: MoodFilter) {
        loadHomeCatalog(mood)
    }

    fun selectCarouselCard(index: Int) {
        _homeState.update {
            it.copy(selectedCarouselIndex = index.coerceIn(0, (it.carouselCards.size - 1).coerceAtLeast(0)))
        }
    }

    // --- Search ---
    fun updateSearchQuery(query: String) {
        _searchQueryFlow.value = query
    }

    fun applyRecentSearch(term: String) {
        _searchCategoryFlow.value = null
        _searchQueryFlow.value = term
    }

    fun selectCategory(categoryId: String) {
        _searchCategoryFlow.value = if (_searchCategoryFlow.value == categoryId) null else categoryId
    }

    fun selectSearchFilterPill(pill: SearchFilterPill) {
        _searchFilterPillFlow.value = pill
    }

    fun loadMoreSearchSongs() {
        val token = _searchBundleFlow.value.songsContinuationToken ?: return
        if (_isLoadingMoreSearchFlow.value) return
        _isLoadingMoreSearchFlow.value = true
        viewModelScope.launch {
            try {
                val page = musicRepo.loadMoreSearchSongs(token)
                if (page.tracks.isNotEmpty()) {
                    registerTracks(page.tracks)
                }
                _searchBundleFlow.update { current ->
                    current.copy(
                        tracks = (current.tracks + page.tracks).distinctBy { it.id },
                        songsContinuationToken = page.continuationToken
                    )
                }
            } finally {
                _isLoadingMoreSearchFlow.value = false
            }
        }
    }

    fun addSearchHistoryTerm(term: String) {
        viewModelScope.launch {
            musicRepo.addRecentSearch(term)
        }
    }

    // --- Library & Local Device Audio ---
    fun selectLibraryFilter(filter: LibraryFilter) {
        _selectedLibraryFilter.value = filter
    }

    fun onAudioPermissionResult(granted: Boolean) {
        _hasAudioPermission.value = granted || LocalAudioScanner.hasAudioPermission(appContext)
        refreshLocalAudioIfPermitted()
    }

    fun refreshLocalAudioIfPermitted() {
        viewModelScope.launch {
            val granted = withContext(Dispatchers.IO) {
                LocalAudioScanner.hasAudioPermission(appContext)
            }
            _hasAudioPermission.value = granted
            if (!granted) return@launch
            val localTracks = LocalAudioScanner.scanDeviceAudio(appContext)
            registerTracks(localTracks)
            _localDeviceTracks.value = localTracks
        }
    }

    fun playDeviceTrackById(trackId: String) {
        val track = _localDeviceTracks.value.firstOrNull { it.id == trackId } ?: return
        val list = _localDeviceTracks.value
        val startIdx = list.indexOfFirst { it.id == trackId }.coerceAtLeast(0)
        playTrackList(list, startIndex = startIdx, sourceTitle = appContext.getString(R.string.library_device_audio))
    }

    fun createPlaylist(title: String) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            val seedTracks = listOf(playbackState.value.currentTrack)
            musicRepo.createPlaylist(cleanTitle, seedTracks)
        }
    }

    // --- Collections, Artists & Downloads ---
    fun getCollectionById(id: String): CollectionDetail {
        return collections.value.firstOrNull { it.id == id } ?: collections.value.first()
    }

    fun loadCollectionAsync(collectionId: String) {
        if (collectionId == "col_liked_songs" || collectionId.startsWith("pl_")) return
        viewModelScope.launch {
            val hydrated = musicRepo.fetchCollectionDetail(collectionId) ?: return@launch
            if (hydrated.tracks.isNotEmpty()) {
                registerTracks(hydrated.tracks)
                _remoteCollections.update { list ->
                    listOf(hydrated) + list.filterNot { it.id == hydrated.id }
                }
            }
        }
    }

    fun toggleCollectionLike(collectionId: String) {
        _likedCollectionIds.update { set ->
            if (set.contains(collectionId)) set - collectionId else set + collectionId
        }
    }

    fun downloadTrack(track: TrackItem) {
        val quality = userPreferences.value.audioQuality
        viewModelScope.launch {
            registerTracks(listOf(track))
            downloadManager.enqueueTrackDownload(track, quality)
        }
    }

    fun toggleCollectionDownload(collectionId: String) {
        val collection = getCollectionById(collectionId)
        val quality = userPreferences.value.audioQuality
        viewModelScope.launch {
            if (collection.isDownloaded) {
                collection.tracks.forEach { track ->
                    downloadManager.deleteOrCancelDownload(track.id)
                }
            } else {
                val tracks = if (collection.tracks.isNotEmpty()) {
                    collection.tracks
                } else {
                    musicRepo.fetchCollectionDetail(collection.id)?.tracks.orEmpty()
                }
                registerTracks(tracks)
                downloadManager.enqueueCollectionDownload(tracks, quality)
            }
        }
    }

    fun getArtistById(id: String): ArtistDetail {
        val existing = artists.value.firstOrNull { it.id == id }
        if (existing != null) return existing
        viewModelScope.launch {
            val fetched = musicRepo.fetchArtistDetail(id)
            registerTracks(fetched.popularTracks)
            _artistsCache.update { list -> (list + fetched).distinctBy { it.id } }
        }
        return artists.value.first()
    }

    fun loadArtistAsync(artistId: String) {
        viewModelScope.launch {
            val fetched = musicRepo.fetchArtistDetail(artistId)
            registerTracks(fetched.popularTracks)
            _artistsCache.update { list ->
                val filtered = list.filterNot { it.id == fetched.id }
                listOf(fetched) + filtered
            }
        }
    }

    fun loadArtistAllSongs(artist: ArtistDetail) {
        val current = _artistAllSongsState.value
        if (current.artistId == artist.id && current.tracks.isNotEmpty() && !current.isLoading) return
        _artistAllSongsState.value = ArtistAllSongsUiState(
            artistId = artist.id,
            tracks = artist.popularTracks,
            isLoading = true
        )
        viewModelScope.launch {
            val page = musicRepo.fetchArtistSongsPage(artist, continuationToken = null)
            val combined = (artist.popularTracks + page.tracks).distinctBy { it.id }
            registerTracks(combined)
            _artistAllSongsState.value = ArtistAllSongsUiState(
                artistId = artist.id,
                tracks = combined,
                continuationToken = page.continuationToken,
                isLoading = false
            )
        }
    }

    fun loadMoreArtistSongs(artist: ArtistDetail) {
        val current = _artistAllSongsState.value
        val token = current.continuationToken ?: return
        if (current.isLoadingMore || current.artistId != artist.id) return
        _artistAllSongsState.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            val page = musicRepo.fetchArtistSongsPage(artist, continuationToken = token)
            val combined = (current.tracks + page.tracks).distinctBy { it.id }
            registerTracks(page.tracks)
            _artistAllSongsState.update {
                it.copy(
                    tracks = combined,
                    continuationToken = page.continuationToken,
                    isLoadingMore = false
                )
            }
        }
    }

    fun toggleFollowArtist(artistId: String) {
        val artist = getArtistById(artistId)
        viewModelScope.launch {
            musicRepo.toggleFollowArtist(artist, artist.isFollowing)
        }
    }

    fun selectDownloadsFilter(filter: DownloadsFilter) {
        _selectedDownloadsFilter.value = filter
    }

    fun deleteDownloadedTrack(trackId: String) {
        viewModelScope.launch {
            downloadManager.deleteOrCancelDownload(trackId)
        }
    }

    private fun DownloadEntity.toTrackItem(): TrackItem {
        val completed = status == DownloadStatus.COMPLETED.name &&
            !localFilePath.isNullOrBlank() &&
            File(localFilePath).exists()
        val activeProg = when (status) {
            DownloadStatus.QUEUED.name -> progress.coerceAtLeast(0.02f)
            DownloadStatus.DOWNLOADING.name -> progress
            else -> null
        }
        return TrackItem(
            id = trackId,
            title = title,
            titleAr = title,
            artist = artist,
            artistAr = artist,
            albumTitle = albumTitle,
            durationSeconds = durationSeconds,
            durationLabel = durationLabel,
            artworkRes = R.drawable.art_cover_midnight_resonance,
            artworkUrl = artworkUrl,
            streamUrl = remoteStreamUrl,
            localFilePath = localFilePath,
            sourceKind = if (completed) TrackSourceKind.DOWNLOADED else TrackSourceKind.ONLINE,
            fileSizeMb = fileSizeMb,
            isDownloaded = completed,
            downloadProgress = activeProg
        )
    }

    override fun onCleared() {
        playbackClient.release()
        equalizerController.release()
        super.onCleared()
    }
}

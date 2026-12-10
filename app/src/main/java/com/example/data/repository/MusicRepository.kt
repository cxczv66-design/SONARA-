package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.SonaraPreferencesRepository
import com.example.data.SonaraSampleCatalog
import com.example.data.local.DownloadEntity
import com.example.data.local.FollowedArtistEntity
import com.example.data.local.LikedTrackEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.QueueItemEntity
import com.example.data.local.RecentSearchEntity
import com.example.data.local.SonaraDatabase
import com.example.data.remote.AudiusApiService
import com.example.data.remote.AudiusHostManager
import com.example.data.remote.AudiusPlaylistDto
import com.example.data.remote.AudiusTrackDto
import com.example.data.remote.AudiusUserDto
import com.example.data.remote.InnerTubeClient
import com.example.data.remote.InvidiousClient
import com.example.data.remote.PipedInstanceManager
import com.example.data.remote.PipedSearchItemDto
import com.example.data.remote.ResolvedAudioStream
import com.example.data.remote.executeCancellable
import com.example.data.remote.isHlsStream
import com.example.data.remote.mergeVerifiedMimeType
import com.example.data.remote.normalizeHttpsStreamUrl
import com.example.data.remote.raceFirstNonNull
import com.example.data.remote.verifyStreamByteRange
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Immutable
import com.example.model.ArtistAlbumSummary
import com.example.model.ArtistDetail
import com.example.model.ArtworkUrlHelper
import com.example.model.AudioQualityOption
import com.example.model.CollectionDetail
import com.example.model.DownloadStatus
import com.example.model.FeaturedCarouselCard
import com.example.model.MoodFilter
import com.example.model.SearchTopResult
import com.example.model.TrackItem
import com.example.model.TrackSourceKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Immutable
data class SearchResultsBundle(
    val topResult: SearchTopResult? = null,
    val tracks: List<TrackItem> = emptyList(),
    val artists: List<ArtistDetail> = emptyList(),
    val collections: List<CollectionDetail> = emptyList(),
    val songsContinuationToken: String? = null
)

@Immutable
data class ArtistSongsPage(
    val tracks: List<TrackItem> = emptyList(),
    val continuationToken: String? = null
)

class MusicRepository(
    context: Context,
    private val database: SonaraDatabase,
    private val prefsRepo: SonaraPreferencesRepository,
    private val hostManager: AudiusHostManager,
    private val innerTubeClient: InnerTubeClient,
    private val pipedManager: PipedInstanceManager,
    private val invidiousClient: InvidiousClient
) {
    private val appContext = context.applicationContext

    val okHttpClient: OkHttpClient get() = hostManager.okHttpClient

    // Shared in-memory caches used by both ViewModel and background SonaraPlaybackService / WorkManager
    private val streamCache = ConcurrentHashMap<String, ResolvedAudioStream>()
    private val lastResolutionErrors = ConcurrentHashMap<String, String>()
    private val artworkBytesCache = ConcurrentHashMap<String, ByteArray>()
    private val knownTracks = ConcurrentHashMap<String, TrackItem>().apply {
        SonaraSampleCatalog.allTracks.forEach { put(it.id, it) }
    }
    private val hydratedCollectionsCache = ConcurrentHashMap<String, CollectionDetail>()
    private val hydratedArtistsCache = ConcurrentHashMap<String, ArtistDetail>()
    @Volatile
    private var lastHomeCollections: List<CollectionDetail> = emptyList()

    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefetchSemaphore = Semaphore(3)
    private val inFlightPrefetchIds = ConcurrentHashMap.newKeySet<String>()

    // --- Reactive Room Flows ---
    val likedTracksFlow: Flow<List<LikedTrackEntity>> = database.likedTrackDao().observeAll()
    val likedTrackIdsFlow: Flow<Set<String>> = likedTracksFlow.map { list -> list.map { it.trackId }.toSet() }
    val followedArtistsFlow: Flow<List<FollowedArtistEntity>> = database.followedArtistDao().observeAll()
    val followedArtistIdsFlow: Flow<Set<String>> = followedArtistsFlow.map { list -> list.map { it.artistId }.toSet() }
    val playlistsFlow: Flow<List<PlaylistEntity>> = database.playlistDao().observePlaylists()
    val allPlaylistTracksFlow: Flow<List<PlaylistTrackCrossRef>> = database.playlistDao().observeAllPlaylistTracks()
    val recentSearchesFlow: Flow<List<String>> = database.recentSearchDao().observeRecent().map { list -> list.map { it.query } }
    val savedQueueFlow: Flow<List<QueueItemEntity>> = database.queueDao().observeQueue()
    val downloadsFlow: Flow<List<DownloadEntity>> = database.downloadDao().observeAll()

    fun registerKnownTracks(tracks: List<TrackItem>) {
        tracks.forEach { track ->
            val existing = knownTracks[track.id]
            if (existing == null || track.localFilePath != null || track.streamUrl != null) {
                knownTracks[track.id] = track
            }
        }
    }

    fun getKnownTrack(trackId: String): TrackItem? = knownTracks[trackId]

    fun invalidateStreamCache(trackId: String) {
        AudioQualityOption.entries.forEach { q ->
            streamCache.remove(streamCacheKey(trackId, q))
        }
    }

    fun getCachedResolvedStream(
        trackId: String,
        quality: AudioQualityOption = AudioQualityOption.HIGH
    ): ResolvedAudioStream? {
        val now = System.currentTimeMillis()
        val exact = streamCache[streamCacheKey(trackId, quality)]
        if (exact != null && (now - exact.fetchedAtMs) < STREAM_CACHE_TTL_MS) {
            return exact
        }
        return AudioQualityOption.entries
            .asSequence()
            .mapNotNull { q -> streamCache[streamCacheKey(trackId, q)] }
            .firstOrNull { (now - it.fetchedAtMs) < STREAM_CACHE_TTL_MS }
    }

    fun findCachedUserAgentForUrl(url: String): String? {
        val normalized = normalizeHttpsStreamUrl(url)
        return streamCache.values.firstOrNull {
            normalizeHttpsStreamUrl(it.url) == normalized
        }?.userAgent
    }

    fun getLastResolutionFailureDetail(trackId: String): String? = lastResolutionErrors[trackId]

    fun reportStreamPlaybackFailure(trackId: String, failedStream: ResolvedAudioStream?) {
        invalidateStreamCache(trackId)
        val tag = failedStream?.sourceTag ?: failedStream?.userAgent ?: return
        when {
            tag.startsWith("innertube:") || failedStream?.sourceTag == null -> {
                innerTubeClient.reportClientFailure(tag)
            }
            tag.startsWith("piped:") -> pipedManager.reportInstanceFailure(tag)
            tag.startsWith("invidious:") -> invidiousClient.reportInstanceFailure(tag)
        }
    }

    fun getCachedArtworkBytes(trackId: String): ByteArray? = artworkBytesCache[trackId]

    suspend fun fetchOrGetArtworkBytes(trackId: String, rawUrl: String?): ByteArray? =
        withContext(Dispatchers.IO) {
            artworkBytesCache[trackId]?.let { return@withContext it }
            val candidates = ArtworkUrlHelper.candidateUrls(rawUrl)
            if (candidates.isEmpty()) return@withContext null

            for (url in candidates) {
                val bytes = runCatching {
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", "SONARA/1.0 Android")
                        .get()
                        .build()
                    fastProbeClient.executeCancellable(req).use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val rawBytes = resp.body?.bytes() ?: return@use null
                        downscaleArtworkBytes(rawBytes)
                    }
                }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) {
                    if (artworkBytesCache.size > 80) {
                        artworkBytesCache.keys.take(20).forEach { artworkBytesCache.remove(it) }
                    }
                    artworkBytesCache[trackId] = bytes
                    return@withContext bytes
                }
            }
            null
        }

    private fun downscaleArtworkBytes(rawBytes: ByteArray): ByteArray? {
        if (rawBytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        if (maxDim <= 0) return null
        var sampleSize = 1
        while (maxDim / sampleSize > 320) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null
        return try {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
            out.toByteArray()
        } finally {
            bmp.recycle()
        }
    }

    /**
     * Proactively pre-resolves metadata audio stream URLs and compact lock-screen cover art
     * for upcoming queue items and top visible Home/Search tracks without downloading full audio.
     */
    fun prefetchStreams(
        tracks: List<TrackItem>,
        quality: AudioQualityOption = AudioQualityOption.HIGH
    ) {
        if (tracks.isEmpty()) return
        registerKnownTracks(tracks)
        tracks.forEach { track ->
            if (!track.localFilePath.isNullOrBlank() || track.isDownloaded) return@forEach
            val key = streamCacheKey(track.id, quality)
            val cached = streamCache[key]
            val hasFreshStream = cached != null &&
                (System.currentTimeMillis() - cached.fetchedAtMs) < STREAM_CACHE_TTL_MS
            val hasArtwork = artworkBytesCache.containsKey(track.id) || track.artworkUrl.isNullOrBlank()
            if (hasFreshStream && hasArtwork) return@forEach

            if (!inFlightPrefetchIds.add(key)) return@forEach
            prefetchScope.launch {
                try {
                    prefetchSemaphore.withPermit {
                        if (!hasFreshStream) {
                            runCatching {
                                resolvePlayableAudio(
                                    trackId = track.id,
                                    fallbackTrack = track,
                                    quality = quality,
                                    forceRefresh = false
                                )
                            }
                        }
                        if (!hasArtwork) {
                            runCatching {
                                fetchOrGetArtworkBytes(track.id, track.artworkUrl)
                            }
                        }
                    }
                } finally {
                    inFlightPrefetchIds.remove(key)
                }
            }
        }
    }

    // --- Online Audius Failover Helper (Secondary Backup) ---
    private suspend fun <T> withAudiusFailover(block: suspend (AudiusApiService) -> T): Result<T> {
        return try {
            val api = hostManager.getApi()
            Result.success(block(api))
        } catch (firstError: Exception) {
            Log.w("MusicRepository", "Primary Audius node failed, rotating host: ${firstError.message}")
            try {
                val backupApi = hostManager.rotateHostAndGetApi()
                Result.success(block(backupApi))
            } catch (secondError: Exception) {
                Log.w("MusicRepository", "Audius offline/unavailable: ${secondError.message}")
                Result.failure(secondError)
            }
        }
    }

    // --- Blended Global + Arabic/Regional Charts & Daily New Releases ---
    suspend fun fetchTrendingTracks(genre: String? = null, moodFilter: MoodFilter = MoodFilter.ALL): List<TrackItem> =
        withContext(Dispatchers.IO) {
            if (!genre.isNullOrBlank()) {
                val genreSearch = searchTracks(query = "$genre top hits", categoryId = null)
                if (genreSearch.isNotEmpty()) return@withContext genreSearch
            }

            // 1. Primary: YouTube Music InnerTube (Global ZZ + Arabic EG/SA charts & new releases)
            val ytmFeed = runCatching {
                innerTubeClient.fetchBlendedChartsAndNewReleases(moodFilter)
            }.getOrNull()

            if (ytmFeed != null) {
                if (ytmFeed.collections.isNotEmpty()) {
                    lastHomeCollections = ytmFeed.collections
                    ytmFeed.collections.forEach { col ->
                        hydratedCollectionsCache.putIfAbsent(col.id, col)
                    }
                }
                if (ytmFeed.tracks.isNotEmpty()) {
                    registerKnownTracks(ytmFeed.tracks)
                    return@withContext mergeWithLocalDownloads(ytmFeed.tracks)
                }
            }

            // 2. Failover: Piped music search
            val pipedQuery = when (moodFilter) {
                MoodFilter.ALL -> "top global music hits 2025"
                MoodFilter.CHILL -> "chill ambient lofi music"
                MoodFilter.FOCUS -> "deep focus instrumental study"
                MoodFilter.NIGHT_DRIVE -> "synthwave night drive electronic"
            }
            val pipedTracks = pipedManager.searchSongs(pipedQuery)
                .mapIndexedNotNull { idx, item -> item.toTrackItem(idx, moodFilter) }
            if (pipedTracks.isNotEmpty()) {
                registerKnownTracks(pipedTracks)
                return@withContext mergeWithLocalDownloads(pipedTracks)
            }

            // 3. Failover: Invidious search
            val invidiousTracks = invidiousClient.searchSongs(pipedQuery)
                .map { it.copy(mood = moodFilter) }
            if (invidiousTracks.isNotEmpty()) {
                registerKnownTracks(invidiousTracks)
                return@withContext mergeWithLocalDownloads(invidiousTracks)
            }

            // 4. Secondary Backup: Audius
            val apiGenre = genre ?: when (moodFilter) {
                MoodFilter.ALL -> null
                MoodFilter.CHILL -> "Ambient"
                MoodFilter.FOCUS -> "Lo-Fi"
                MoodFilter.NIGHT_DRIVE -> "Electronic"
            }
            val audiusTracks = withAudiusFailover { api ->
                api.getTrendingTracks(genre = apiGenre, limit = 20).data
            }.getOrNull()
                ?.filter { it.id.isNotBlank() && it.duration > 0 }
                ?.mapIndexed { idx, dto -> dto.toTrackItem(idx, moodFilter) }
                .orEmpty()

            if (audiusTracks.isNotEmpty()) {
                registerKnownTracks(audiusTracks)
                mergeWithLocalDownloads(audiusTracks)
            } else {
                mergeWithLocalDownloads(SonaraSampleCatalog.allTracks)
            }
        }

    suspend fun fetchFeaturedCarousel(moodFilter: MoodFilter): List<FeaturedCarouselCard> {
        val tracks = fetchTrendingTracks(moodFilter = moodFilter).take(5)
        if (tracks.isEmpty()) return SonaraSampleCatalog.featuredCarousel
        return tracks.mapIndexed { idx, track ->
            FeaturedCarouselCard(
                id = "fc_live_${track.id}",
                title = track.title.uppercase(Locale.US),
                subtitle = track.artist,
                artworkRes = fallbackArtworkForIndex(idx),
                artworkUrl = track.artworkUrl,
                trackId = track.id,
                mood = moodFilter
            )
        }
    }

    suspend fun fetchTrendingCollections(): List<CollectionDetail> = withContext(Dispatchers.IO) {
        val cachedHome = lastHomeCollections
        val seedCols = if (cachedHome.isNotEmpty()) {
            cachedHome
        } else {
            runCatching { innerTubeClient.fetchBlendedChartsAndNewReleases(MoodFilter.ALL).collections }
                .getOrDefault(emptyList())
        }

        if (seedCols.isNotEmpty()) {
            // Hydrate tracklists for the first 4 Jump Back In collections so play/preview is instant
            val hydratedTop = seedCols.take(4).map { col ->
                if (col.tracks.isNotEmpty()) col
                else fetchCollectionDetail(col.id) ?: col
            }
            val combined = (hydratedTop + seedCols.drop(4)).distinctBy { it.id }
            return@withContext combined
        }

        val audiusCols = withAudiusFailover { api -> api.getTrendingPlaylists(limit = 6).data }
            .getOrNull()
            ?.mapIndexedNotNull { idx, dto -> dto.toCollectionDetail(idx) }
            .orEmpty()

        if (audiusCols.isNotEmpty()) audiusCols else SonaraSampleCatalog.collections
    }

    suspend fun fetchCollectionDetail(collectionId: String): CollectionDetail? = withContext(Dispatchers.IO) {
        val existingHydrated = hydratedCollectionsCache[collectionId]
        if (existingHydrated != null && existingHydrated.tracks.isNotEmpty()) {
            val merged = mergeWithLocalDownloads(existingHydrated.tracks)
            return@withContext existingHydrated.copy(tracks = merged)
        }

        if (collectionId.startsWith("ytm_col_")) {
            val ytmCol = runCatching { innerTubeClient.fetchCollectionDetail(collectionId) }.getOrNull()
            if (ytmCol != null && ytmCol.tracks.isNotEmpty()) {
                registerKnownTracks(ytmCol.tracks)
                val merged = mergeWithLocalDownloads(ytmCol.tracks)
                val enriched = ytmCol.copy(tracks = merged)
                hydratedCollectionsCache[collectionId] = enriched
                return@withContext enriched
            }

            // Piped playlist fallback
            val pipedRes = pipedManager.fetchPlaylist(collectionId)
            if (pipedRes != null && !pipedRes.relatedStreams.isNullOrEmpty()) {
                val tracks = pipedRes.relatedStreams.mapIndexedNotNull { idx, dto ->
                    dto.toTrackItem(idx, MoodFilter.ALL, defaultAlbum = pipedRes.name)
                }
                if (tracks.isNotEmpty()) {
                    registerKnownTracks(tracks)
                    val merged = mergeWithLocalDownloads(tracks)
                    val col = CollectionDetail(
                        id = collectionId,
                        title = pipedRes.name ?: "Album",
                        titleAr = pipedRes.name ?: "ألبوم",
                        isPlaylist = !collectionId.contains("MPREb_"),
                        metadataLabel = "${tracks.size} tracks",
                        metadataLabelAr = "${tracks.size} مقطوعة",
                        artworkRes = R.drawable.art_cover_midnight_resonance,
                        artworkUrl = pipedRes.thumbnailUrl ?: tracks.firstOrNull()?.artworkUrl,
                        tracks = merged
                    )
                    hydratedCollectionsCache[collectionId] = col
                    return@withContext col
                }
            }
        }

        SonaraSampleCatalog.collections.firstOrNull { it.id == collectionId }
            ?: hydratedCollectionsCache[collectionId]
    }

    suspend fun searchGlobalCatalog(query: String, categoryId: String? = null): SearchResultsBundle =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty() && categoryId != null) {
                val genreQuery = when (categoryId) {
                    "electronic" -> "Electronic Dance Hits"
                    "ambient" -> "Ambient Chill Instrumental"
                    "hiphop" -> "Hip-Hop Rap Global Hits"
                    "pop" -> "Global Pop Hits Arabic Pop"
                    "workout" -> "Workout Energy Gym Hits"
                    "focus" -> "Deep Focus Lo-Fi Beats"
                    else -> "Top Music Hits"
                }
                return@withContext searchGlobalCatalog(genreQuery, null)
            }
            if (trimmed.isEmpty()) return@withContext SearchResultsBundle()

            // 1. Primary: YouTube Music InnerTube Search (multilingual + Top Result + Songs/Artists/Albums + continuation)
            val bundle = runCatching { innerTubeClient.search(trimmed) }.getOrNull()
            if (bundle != null && (bundle.tracks.isNotEmpty() || bundle.artists.isNotEmpty() || bundle.collections.isNotEmpty())) {
                bundle.collections.forEach { col -> hydratedCollectionsCache.putIfAbsent(col.id, col) }
                bundle.artists.forEach { art -> hydratedArtistsCache.putIfAbsent(art.id, art) }
                val tagged = bundle.tracks.map { it.copy(categoryId = categoryId ?: it.categoryId) }
                registerKnownTracks(tagged)
                val mergedTracks = mergeWithLocalDownloads(tagged)
                val topResult = bundle.topResult ?: mergedTracks.firstOrNull()?.let { SearchTopResult.Track(it) }
                return@withContext SearchResultsBundle(
                    topResult = topResult,
                    tracks = mergedTracks,
                    artists = bundle.artists,
                    collections = bundle.collections,
                    songsContinuationToken = bundle.songsContinuationToken
                )
            }

            // 2. Failover: Piped Search
            val piped = pipedManager.searchSongs(trimmed)
                .mapIndexedNotNull { idx, dto -> dto.toTrackItem(idx, MoodFilter.ALL, categoryId ?: "pop") }
            if (piped.isNotEmpty()) {
                registerKnownTracks(piped)
                val merged = mergeWithLocalDownloads(piped)
                return@withContext SearchResultsBundle(
                    topResult = merged.firstOrNull()?.let { SearchTopResult.Track(it) },
                    tracks = merged
                )
            }

            // 3. Failover: Invidious Search
            val invidious = invidiousClient.searchSongs(trimmed)
                .map { it.copy(categoryId = categoryId ?: it.categoryId) }
            if (invidious.isNotEmpty()) {
                registerKnownTracks(invidious)
                val merged = mergeWithLocalDownloads(invidious)
                return@withContext SearchResultsBundle(
                    topResult = merged.firstOrNull()?.let { SearchTopResult.Track(it) },
                    tracks = merged
                )
            }

            // 4. Secondary Backup: Audius
            val audius = withAudiusFailover { api -> api.searchTracks(query = trimmed, limit = 25).data }
                .getOrNull()
                ?.filter { it.id.isNotBlank() }
                ?.mapIndexed { idx, dto -> dto.toTrackItem(idx, MoodFilter.ALL, categoryId ?: "electronic") }
                .orEmpty()
            val audiusArtists = withAudiusFailover { api -> api.searchUsers(query = trimmed, limit = 6).data }
                .getOrNull()
                ?.mapIndexed { idx, user -> user.toArtistDetail(idx, emptyList()) }
                .orEmpty()
            if (audius.isNotEmpty() || audiusArtists.isNotEmpty()) {
                registerKnownTracks(audius)
                val merged = mergeWithLocalDownloads(audius)
                return@withContext SearchResultsBundle(
                    topResult = merged.firstOrNull()?.let { SearchTopResult.Track(it) }
                        ?: audiusArtists.firstOrNull()?.let { SearchTopResult.Artist(it) },
                    tracks = merged,
                    artists = audiusArtists
                )
            }

            // 5. Offline Fallback
            val offlineTracks = SonaraSampleCatalog.allTracks.filter {
                it.title.contains(trimmed, true) || it.artist.contains(trimmed, true)
            }
            SearchResultsBundle(
                topResult = offlineTracks.firstOrNull()?.let { SearchTopResult.Track(it) },
                tracks = offlineTracks
            )
        }

    suspend fun loadMoreSearchSongs(continuationToken: String): ArtistSongsPage =
        withContext(Dispatchers.IO) {
            if (continuationToken.isBlank()) return@withContext ArtistSongsPage()
            val page = runCatching { innerTubeClient.searchSongsContinuation(continuationToken) }.getOrNull()
                ?: return@withContext ArtistSongsPage()
            if (page.tracks.isNotEmpty()) {
                registerKnownTracks(page.tracks)
            }
            ArtistSongsPage(
                tracks = mergeWithLocalDownloads(page.tracks),
                continuationToken = page.continuationToken
            )
        }

    suspend fun fetchArtistSongsPage(
        artist: ArtistDetail,
        continuationToken: String? = null
    ): ArtistSongsPage = withContext(Dispatchers.IO) {
        val browseId = artist.allSongsBrowseId
        if (!browseId.isNullOrBlank()) {
            val page = runCatching {
                innerTubeClient.fetchArtistSongsPage(
                    browseId = browseId,
                    params = artist.allSongsParams,
                    continuationToken = continuationToken
                )
            }.getOrNull()
            if (page != null && page.tracks.isNotEmpty()) {
                registerKnownTracks(page.tracks)
                return@withContext ArtistSongsPage(
                    tracks = mergeWithLocalDownloads(page.tracks),
                    continuationToken = page.continuationToken
                )
            }
        }
        if (continuationToken == null) {
            val searchMatches = searchTracks("${artist.name} songs")
                .distinctBy { it.id }
            val merged = (artist.popularTracks + searchMatches).distinctBy { it.id }
            return@withContext ArtistSongsPage(tracks = merged, continuationToken = null)
        }
        ArtistSongsPage()
    }

    suspend fun searchTracks(query: String, categoryId: String? = null): List<TrackItem> =
        searchGlobalCatalog(query, categoryId).tracks

    suspend fun searchArtists(query: String): List<ArtistDetail> =
        searchGlobalCatalog(query, null).artists

    suspend fun fetchArtistDetail(artistId: String): ArtistDetail = withContext(Dispatchers.IO) {
        val localMatch = SonaraSampleCatalog.artists.firstOrNull { it.id == artistId }
        if (localMatch != null && artistId.startsWith("art_")) {
            val liveBundle = runCatching { innerTubeClient.search(localMatch.name) }.getOrNull()
            val liveYtmArtist = liveBundle?.artists?.firstOrNull()
            if (liveYtmArtist != null && liveYtmArtist.id.startsWith("ytm_artist_")) {
                val hydrated = runCatching { innerTubeClient.fetchArtistDetail(liveYtmArtist.id) }.getOrNull()
                if (hydrated != null && hydrated.popularTracks.isNotEmpty()) {
                    val tracks = mergeWithLocalDownloads(hydrated.popularTracks)
                    registerKnownTracks(tracks)
                    return@withContext hydrated.copy(
                        id = localMatch.id,
                        name = localMatch.name,
                        nameAr = localMatch.nameAr,
                        popularTracks = tracks,
                        albums = hydrated.albums.ifEmpty { localMatch.albums }
                    )
                }
            }
            val liveTracks = searchTracks(localMatch.name).take(6)
            return@withContext if (liveTracks.isNotEmpty()) {
                localMatch.copy(popularTracks = liveTracks)
            } else {
                localMatch
            }
        }

        if (artistId.startsWith("ytm_artist_")) {
            val cached = hydratedArtistsCache[artistId]
            val hydrated = runCatching { innerTubeClient.fetchArtistDetail(artistId) }.getOrNull()
            if (hydrated != null) {
                val mergedTracks = mergeWithLocalDownloads(hydrated.popularTracks)
                registerKnownTracks(mergedTracks)
                val full = hydrated.copy(popularTracks = mergedTracks)
                hydratedArtistsCache[artistId] = full
                return@withContext full
            }

            // Failover to Piped /channel
            val pipedChannel = pipedManager.fetchChannel(artistId)
            if (pipedChannel != null) {
                val tracks = pipedChannel.relatedStreams.orEmpty()
                    .mapIndexedNotNull { idx, dto -> dto.toTrackItem(idx) }
                registerKnownTracks(tracks)
                val detail = ArtistDetail(
                    id = artistId,
                    name = pipedChannel.name ?: cached?.name ?: "Artist",
                    nameAr = pipedChannel.name ?: cached?.nameAr ?: "فنان",
                    monthlyListenersLabel = formatCompactCount(pipedChannel.subscriberCount ?: 0L) + " subscribers",
                    monthlyListenersLabelAr = formatCompactCount(pipedChannel.subscriberCount ?: 0L) + " مشترك",
                    isVerified = pipedChannel.verified ?: true,
                    portraitRes = R.drawable.art_artist_weeknd,
                    portraitUrl = pipedChannel.avatarUrl ?: cached?.portraitUrl,
                    popularTracks = mergeWithLocalDownloads(tracks),
                    albums = cached?.albums.orEmpty()
                )
                hydratedArtistsCache[artistId] = detail
                return@withContext detail
            }
            if (cached != null) return@withContext cached
        }

        // Audius user lookup fallback
        val userRes = withAudiusFailover { api -> api.getUser(artistId).data }.getOrNull()
        val tracksRes = withAudiusFailover { api -> api.getUserTracks(artistId, limit = 12).data }
            .getOrNull()
            ?.mapIndexed { idx, dto -> dto.toTrackItem(idx) }
            .orEmpty()
        registerKnownTracks(tracksRes)

        if (userRes != null) {
            userRes.toArtistDetail(0, mergeWithLocalDownloads(tracksRes))
        } else {
            SonaraSampleCatalog.artists.first()
        }
    }

    // --- Playable Audio Stream Resolution (InnerTube -> Piped Failover -> Audius Backup) ---

    suspend fun resolvePlayableAudioForService(
        trackId: String,
        forceRefresh: Boolean = false
    ): ResolvedAudioStream? {
        val quality = runCatching { prefsRepo.getCurrentAudioQuality() }.getOrDefault(AudioQualityOption.HIGH)
        val track = knownTracks[trackId] ?: loadTrackFallbackFromDb(trackId)
        return resolvePlayableAudio(trackId, track, quality, forceRefresh)
    }

    suspend fun resolveBackupAudioForSourceError(
        trackId: String,
        failedStream: ResolvedAudioStream?
    ): ResolvedAudioStream? = withContext(Dispatchers.IO) {
        reportStreamPlaybackFailure(trackId, failedStream)
        val quality = runCatching { prefsRepo.getCurrentAudioQuality() }.getOrDefault(AudioQualityOption.HIGH)
        val track = knownTracks[trackId] ?: loadTrackFallbackFromDb(trackId)

        var backup: ResolvedAudioStream? = null
        if (trackId.startsWith("ytm_")) {
            val videoId = trackId.removePrefix("ytm_")
            // 1. Race Piped + Invidious first, excluding failed InnerTube client
            backup = raceFirstNonNull(
                listOf(
                    { pipedManager.resolveAudioStream(videoId, quality) },
                    { invidiousClient.resolveAudioStream(videoId, quality) }
                )
            )
            // 2. Try another InnerTube client (failed one is now on cooldown)
            if (backup == null) {
                backup = innerTubeClient.resolveAudioStreamUrl(videoId, quality)
            }
            // 3. Alternate "<title> <artist> audio" match via Piped / Invidious / InnerTube
            if (backup == null && track != null) {
                backup = resolveViaAlternateAudioSearch(track, excludeVideoId = videoId, quality = quality)
            }
            // 4. Audius fallback
            if (backup == null && track != null) {
                backup = resolveViaAudiusFallback(track.title, track.artist)
            }
        } else {
            backup = resolvePlayableAudio(trackId, track, quality, forceRefresh = true)
        }

        val normalized = backup?.let {
            if (it.url.startsWith("http", ignoreCase = true)) {
                it.copy(url = normalizeHttpsStreamUrl(it.url))
            } else {
                it
            }
        }
        if (normalized != null && normalized.url.startsWith("https://")) {
            streamCache[streamCacheKey(trackId, quality)] = normalized
        }
        normalized
    }

    suspend fun resolvePlayableUri(
        track: TrackItem,
        quality: AudioQualityOption = AudioQualityOption.HIGH,
        forceRefresh: Boolean = false
    ): String {
        registerKnownTracks(listOf(track))
        return resolvePlayableAudio(track.id, track, quality, forceRefresh)?.url.orEmpty()
    }

    suspend fun resolvePlayableAudio(
        trackId: String,
        fallbackTrack: TrackItem? = null,
        quality: AudioQualityOption = AudioQualityOption.HIGH,
        forceRefresh: Boolean = false
    ): ResolvedAudioStream? = withContext(Dispatchers.IO) {
        val track = fallbackTrack ?: knownTracks[trackId] ?: loadTrackFallbackFromDb(trackId)

        // 1. Offline Downloaded File Check (Always highest priority)
        val downloaded = database.downloadDao().getById(trackId)
        if (downloaded != null && downloaded.status == DownloadStatus.COMPLETED.name) {
            val filePath = downloaded.localFilePath
            if (!filePath.isNullOrBlank() && File(filePath).exists()) {
                lastResolutionErrors.remove(trackId)
                return@withContext ResolvedAudioStream(
                    url = File(filePath).toURI().toString(),
                    mimeType = "audio/mp4",
                    bitrateBps = 256_000,
                    userAgent = null
                )
            }
        }

        // 2. Local Device MediaStore File Check
        val localPath = track?.localFilePath
        if (!localPath.isNullOrBlank()) {
            if (localPath.startsWith("content://") || localPath.startsWith("file://")) {
                lastResolutionErrors.remove(trackId)
                return@withContext ResolvedAudioStream(
                    url = localPath,
                    mimeType = "audio/*",
                    bitrateBps = 320_000,
                    userAgent = null
                )
            }
            val file = File(localPath)
            if (file.exists()) {
                lastResolutionErrors.remove(trackId)
                return@withContext ResolvedAudioStream(
                    url = file.toURI().toString(),
                    mimeType = "audio/*",
                    bitrateBps = 320_000,
                    userAgent = null
                )
            }
        }

        // 3. In-memory TTL Cache Check (re-probes entries older than 60s on network change / token expiry)
        val cacheKey = streamCacheKey(trackId, quality)
        if (!forceRefresh) {
            val cached = streamCache[cacheKey]
            val ageMs = if (cached != null) System.currentTimeMillis() - cached.fetchedAtMs else Long.MAX_VALUE
            if (cached != null && ageMs < STREAM_CACHE_TTL_MS) {
                if (ageMs < RECENTLY_VERIFIED_CACHE_MS || !cached.url.startsWith("https://", ignoreCase = true)) {
                    lastResolutionErrors.remove(trackId)
                    return@withContext cached
                }
                val probe = verifyStreamByteRange(
                    client = fastProbeClient,
                    url = cached.url,
                    userAgent = cached.userAgent ?: AUDIUS_USER_AGENT,
                    isHlsCandidate = isHlsStream(cached.url, cached.mimeType)
                )
                if (probe.isPlayable) {
                    lastResolutionErrors.remove(trackId)
                    return@withContext cached
                }
                invalidateStreamCache(trackId)
            }
        } else {
            invalidateStreamCache(trackId)
        }

        var resolved: ResolvedAudioStream? = null

        // 4A. YouTube Music / InnerTube Track ID (`ytm_<videoId>`)
        if (trackId.startsWith("ytm_")) {
            val videoId = trackId.removePrefix("ytm_")
            resolved = resolveVideoStreamWithFailover(videoId, quality, skipInnerTube = forceRefresh)
            // Smart alternate-audio fallback if primary videoId is blocked/restricted/dead
            if (resolved == null && track != null) {
                resolved = resolveViaAlternateAudioSearch(track, excludeVideoId = videoId, quality = quality)
            }
            // Audius backup if InnerTube, Piped, Invidious, and alternate matches all failed
            if (resolved == null && track != null) {
                resolved = resolveViaAudiusFallback(track.title, track.artist)
            }
        } else if (trackId.startsWith("t_")) {
            // 4B. Legacy Sample Track ID: race InnerTube / Piped / Invidious search matches, then Audius
            val query = track?.let { "${it.title} ${it.artist}" }.orEmpty()
            if (query.isNotBlank()) {
                val candidateIds = findCandidateVideoIds(query).take(3)
                for (vid in candidateIds) {
                    resolved = resolveVideoStreamWithFailover(vid, quality, skipInnerTube = forceRefresh)
                    if (resolved != null) break
                }
                if (resolved == null && track != null) {
                    resolved = resolveViaAlternateAudioSearch(track, excludeVideoId = candidateIds.firstOrNull(), quality = quality)
                }
                if (resolved == null && track != null) {
                    resolved = resolveViaAudiusFallback(track.title, track.artist)
                }
            }
        } else {
            // 4C. Audius Track ID (must pass Range: bytes=0-1023 audio check)
            if (!forceRefresh) {
                val directUrl = track?.streamUrl?.takeIf { it.startsWith("http") }
                    ?.let { normalizeHttpsStreamUrl(it) }
                    ?: normalizeHttpsStreamUrl(hostManager.buildStreamUrl(trackId))
                val probe = verifyStreamByteRange(
                    client = fastProbeClient,
                    url = directUrl,
                    userAgent = AUDIUS_USER_AGENT
                )
                if (probe.isPlayable) {
                    resolved = ResolvedAudioStream(
                        url = directUrl,
                        mimeType = mergeVerifiedMimeType("audio/mpeg", probe.contentType),
                        bitrateBps = 192_000,
                        userAgent = AUDIUS_USER_AGENT,
                        sourceTag = "audius:${hostManager.currentHost}"
                    )
                } else {
                    probe.failureReason?.let { lastResolutionErrors[trackId] = "Audius: $it" }
                }
            }
            if (resolved == null) {
                val rotatedApi = runCatching { hostManager.rotateHostAndGetApi() }.getOrNull()
                if (rotatedApi != null) {
                    val rotatedUrl = normalizeHttpsStreamUrl(hostManager.buildStreamUrl(trackId))
                    val probe = verifyStreamByteRange(
                        client = fastProbeClient,
                        url = rotatedUrl,
                        userAgent = AUDIUS_USER_AGENT
                    )
                    if (probe.isPlayable) {
                        resolved = ResolvedAudioStream(
                            url = rotatedUrl,
                            mimeType = mergeVerifiedMimeType("audio/mpeg", probe.contentType),
                            bitrateBps = 192_000,
                            userAgent = AUDIUS_USER_AGENT,
                            sourceTag = "audius:${hostManager.currentHost}"
                        )
                    } else {
                        probe.failureReason?.let { lastResolutionErrors[trackId] = "Audius: $it" }
                    }
                }
                if (resolved == null && track != null) {
                    resolved = resolveViaAlternateAudioSearch(track, excludeVideoId = null, quality = quality)
                        ?: resolveViaAudiusFallback(track.title, track.artist)
                }
            }
        }

        val normalizedResolved = resolved?.let {
            if (it.url.startsWith("http", ignoreCase = true)) {
                it.copy(url = normalizeHttpsStreamUrl(it.url))
            } else {
                it
            }
        }
        if (normalizedResolved != null && normalizedResolved.url.startsWith("https://")) {
            lastResolutionErrors.remove(trackId)
            streamCache[cacheKey] = normalizedResolved
        } else if (normalizedResolved == null) {
            lastResolutionErrors.putIfAbsent(
                trackId,
                "All audio sources failed Range verification (403/blocked or offline)"
            )
        }
        normalizedResolved
    }

    private suspend fun resolveVideoStreamWithFailover(
        videoId: String,
        quality: AudioQualityOption,
        skipInnerTube: Boolean = false
    ): ResolvedAudioStream? {
        if (!skipInnerTube) {
            raceFirstNonNull(
                listOf(
                    { innerTubeClient.resolveAudioStreamUrl(videoId, quality) },
                    { pipedManager.resolveAudioStream(videoId, quality) },
                    { invidiousClient.resolveAudioStream(videoId, quality) }
                )
            )?.let { return it }
            Log.w("MusicRepository", "Concurrent stream race returned null for $videoId")
        } else {
            Log.w("MusicRepository", "Force-refresh racing Piped/Invidious first for $videoId")
            raceFirstNonNull(
                listOf(
                    { pipedManager.resolveAudioStream(videoId, quality) },
                    { invidiousClient.resolveAudioStream(videoId, quality) }
                )
            )?.let { return it }
            innerTubeClient.resolveAudioStreamUrl(videoId, quality)?.let { return it }
        }
        return null
    }

    private suspend fun resolveViaAlternateAudioSearch(
        track: TrackItem,
        excludeVideoId: String?,
        quality: AudioQualityOption
    ): ResolvedAudioStream? {
        val cleanTitle = track.title
            .replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ")
            .substringBefore("|")
            .trim()
        val cleanArtist = track.artist
            .substringBefore(",")
            .substringBefore("&")
            .trim()
        val altQuery = listOf(cleanTitle, cleanArtist, "audio")
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (altQuery.isBlank()) return null

        val altIds = findCandidateVideoIds(altQuery)
            .filter { it != excludeVideoId }
            .take(2)
        if (altIds.isEmpty()) return null

        return raceFirstNonNull(
            altIds.map { altVid ->
                suspend { resolveVideoStreamWithFailover(altVid, quality, skipInnerTube = false) }
            }
        )
    }

    private suspend fun findCandidateVideoIds(query: String): List<String> {
        val ytmMatches = runCatching { innerTubeClient.search(query).tracks }
            .getOrDefault(emptyList())
            .map { it.id.removePrefix("ytm_") }
            .filter { it.isNotBlank() }
        if (ytmMatches.isNotEmpty()) return ytmMatches.distinct()

        val pipedMatches = pipedManager.searchSongs(query)
            .mapNotNull { dto ->
                val raw = dto.url.orEmpty()
                raw.substringAfter("v=", "").substringBefore("&")
                    .ifBlank { raw.substringAfterLast("/").trim() }
                    .takeIf { it.isNotBlank() }
            }
        if (pipedMatches.isNotEmpty()) return pipedMatches.distinct()

        return invidiousClient.searchSongs(query)
            .map { it.id.removePrefix("ytm_") }
            .filter { it.isNotBlank() }
            .distinct()
    }

    private val fastProbeClient: OkHttpClient by lazy {
        hostManager.okHttpClient.newBuilder()
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(3500, TimeUnit.MILLISECONDS)
            .callTimeout(4500, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private suspend fun resolveViaAudiusFallback(title: String, artist: String): ResolvedAudioStream? {
        val cleanTitle = title
            .replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ")
            .substringBefore("|")
            .substringBefore(" - ")
            .trim()
        val cleanArtist = artist
            .substringBefore(",")
            .substringBefore("&")
            .replace(Regex("\\s+feat\\..*$", RegexOption.IGNORE_CASE), "")
            .trim()

        val queries = listOf(
            "$cleanTitle $cleanArtist",
            cleanTitle,
            "$title $artist",
            title,
            cleanArtist
        )
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        for (q in queries) {
            val matches = withAudiusFailover { api -> api.searchTracks(query = q, limit = 5).data }
                .getOrNull()
                ?.filter { it.id.isNotBlank() }
                .orEmpty()
            for (match in matches.take(3)) {
                val url = normalizeHttpsStreamUrl(hostManager.buildStreamUrl(match.id))
                val probe = verifyStreamByteRange(
                    client = fastProbeClient,
                    url = url,
                    userAgent = AUDIUS_USER_AGENT
                )
                if (probe.isPlayable) {
                    return ResolvedAudioStream(
                        url = url,
                        mimeType = mergeVerifiedMimeType("audio/mpeg", probe.contentType),
                        bitrateBps = 192_000,
                        userAgent = AUDIUS_USER_AGENT,
                        sourceTag = "audius:${hostManager.currentHost}"
                    )
                }
            }
        }
        return null
    }

    private suspend fun loadTrackFallbackFromDb(trackId: String): TrackItem? {
        SonaraSampleCatalog.allTracks.firstOrNull { it.id == trackId }?.let { return it }
        database.downloadDao().getById(trackId)?.let { dl ->
            return TrackItem(
                id = dl.trackId,
                title = dl.title,
                titleAr = dl.title,
                artist = dl.artist,
                artistAr = dl.artist,
                albumTitle = dl.albumTitle,
                durationSeconds = dl.durationSeconds,
                durationLabel = dl.durationLabel,
                artworkRes = R.drawable.art_cover_midnight_resonance,
                artworkUrl = dl.artworkUrl,
                streamUrl = dl.remoteStreamUrl,
                localFilePath = dl.localFilePath,
                fileSizeMb = dl.fileSizeMb
            )
        }
        database.likedTrackDao().getById(trackId)?.let { liked ->
            return TrackItem(
                id = liked.trackId,
                title = liked.title,
                titleAr = liked.title,
                artist = liked.artist,
                artistAr = liked.artist,
                albumTitle = liked.albumTitle,
                durationSeconds = liked.durationSeconds,
                durationLabel = liked.durationLabel,
                artworkRes = R.drawable.art_cover_midnight_resonance,
                artworkUrl = liked.artworkUrl,
                streamUrl = liked.streamUrl,
                artistId = liked.artistId
            )
        }
        database.queueDao().getByTrackId(trackId)?.let { q ->
            return TrackItem(
                id = q.trackId,
                title = q.title,
                titleAr = q.title,
                artist = q.artist,
                artistAr = q.artist,
                albumTitle = q.albumTitle,
                durationSeconds = q.durationSeconds,
                durationLabel = q.durationLabel,
                artworkRes = R.drawable.art_cover_midnight_resonance,
                artworkUrl = q.artworkUrl,
                streamUrl = q.streamUrl,
                localFilePath = q.localFilePath,
                artistId = q.artistId
            )
        }
        return null
    }

    // --- Persistence Operations ---
    suspend fun toggleLikeTrack(track: TrackItem, currentlyLiked: Boolean) {
        if (currentlyLiked) {
            database.likedTrackDao().delete(track.id)
        } else {
            database.likedTrackDao().upsert(
                LikedTrackEntity(
                    trackId = track.id,
                    title = track.title,
                    artist = track.artist,
                    albumTitle = track.albumTitle,
                    durationSeconds = track.durationSeconds,
                    durationLabel = track.durationLabel,
                    artworkUrl = track.artworkUrl,
                    streamUrl = track.streamUrl ?: "",
                    artistId = track.artistId
                )
            )
        }
    }

    suspend fun createPlaylist(title: String, initialTracks: List<TrackItem>): String {
        val id = "pl_${System.currentTimeMillis()}"
        database.playlistDao().insertPlaylist(PlaylistEntity(id = id, title = title.trim()))
        initialTracks.forEachIndexed { index, track ->
            database.playlistDao().insertPlaylistTrack(
                PlaylistTrackCrossRef(
                    playlistId = id,
                    trackId = track.id,
                    position = index,
                    title = track.title,
                    artist = track.artist,
                    albumTitle = track.albumTitle,
                    durationSeconds = track.durationSeconds,
                    durationLabel = track.durationLabel,
                    artworkUrl = track.artworkUrl,
                    streamUrl = track.streamUrl,
                    artistId = track.artistId
                )
            )
        }
        return id
    }

    suspend fun toggleFollowArtist(artist: ArtistDetail, currentlyFollowing: Boolean) {
        if (currentlyFollowing) {
            database.followedArtistDao().delete(artist.id)
        } else {
            database.followedArtistDao().upsert(
                FollowedArtistEntity(
                    artistId = artist.id,
                    name = artist.name,
                    artworkUrl = artist.portraitUrl,
                    monthlyListenersLabel = artist.monthlyListenersLabel
                )
            )
        }
    }

    suspend fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.isNotEmpty()) {
            database.recentSearchDao().insert(RecentSearchEntity(query = clean))
        }
    }

    suspend fun saveQueue(tracks: List<TrackItem>) {
        registerKnownTracks(tracks)
        val entities = tracks.mapIndexed { index, track ->
            QueueItemEntity(
                position = index,
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                albumTitle = track.albumTitle,
                durationSeconds = track.durationSeconds,
                durationLabel = track.durationLabel,
                artworkUrl = track.artworkUrl,
                streamUrl = track.streamUrl,
                localFilePath = track.localFilePath,
                artistId = track.artistId,
                sourceKind = track.sourceKind.name
            )
        }
        database.queueDao().replaceQueue(entities)
    }

    suspend fun clearQueue() {
        database.queueDao().clearAll()
    }

    suspend fun deleteDownload(trackId: String) = withContext(Dispatchers.IO) {
        val existing = database.downloadDao().getById(trackId)
        if (existing?.localFilePath != null) {
            runCatching { File(existing.localFilePath).delete() }
        }
        database.downloadDao().delete(trackId)
    }

    private suspend fun mergeWithLocalDownloads(tracks: List<TrackItem>): List<TrackItem> {
        return tracks.map { track ->
            val dl = database.downloadDao().getById(track.id)
            if (dl != null && dl.status == DownloadStatus.COMPLETED.name && !dl.localFilePath.isNullOrBlank()) {
                track.copy(
                    isDownloaded = true,
                    downloadProgress = 1f,
                    localFilePath = dl.localFilePath,
                    fileSizeMb = dl.fileSizeMb,
                    sourceKind = TrackSourceKind.DOWNLOADED
                )
            } else if (dl != null && dl.status == DownloadStatus.DOWNLOADING.name) {
                track.copy(
                    isDownloaded = false,
                    downloadProgress = dl.progress
                )
            } else {
                track
            }
        }
    }

    private fun PipedSearchItemDto.toTrackItem(
        index: Int,
        moodFilter: MoodFilter = MoodFilter.ALL,
        categoryId: String = "pop",
        defaultAlbum: String? = null
    ): TrackItem? {
        val rawUrl = url.orEmpty()
        val videoId = rawUrl.substringAfter("v=", "").substringBefore("&").ifBlank {
            rawUrl.substringAfterLast("/").trim()
        }
        if (videoId.isBlank()) return null
        val dur = (duration ?: 200L).toInt().coerceAtLeast(1)
        val mins = dur / 60
        val secs = dur % 60
        val channelId = uploaderUrl?.substringAfterLast("/")?.takeIf { it.startsWith("UC") }
        return TrackItem(
            id = "ytm_$videoId",
            title = title ?: name ?: "Untitled",
            titleAr = title ?: name ?: "مقطوعة",
            artist = uploaderName ?: "Global Artist",
            artistAr = uploaderName ?: "فنان",
            albumTitle = defaultAlbum ?: "Global Hits",
            durationSeconds = dur,
            durationLabel = "$mins:${secs.toString().padStart(2, '0')}",
            artworkRes = fallbackArtworkForIndex(index),
            artworkUrl = ArtworkUrlHelper.normalizeArtworkUrl(thumbnail),
            streamUrl = null,
            artistId = channelId?.let { "ytm_artist_$it" } ?: "art_aether_vox",
            sourceKind = TrackSourceKind.ONLINE,
            playCountLabel = "Global Chart",
            fileSizeMb = ((dur * 160_000f) / (8f * 1024f * 1024f)).coerceAtLeast(2.4f),
            mood = moodFilter,
            categoryId = categoryId
        )
    }

    private fun AudiusTrackDto.toTrackItem(
        index: Int,
        moodFilter: MoodFilter = MoodFilter.NIGHT_DRIVE,
        categoryId: String = "electronic"
    ): TrackItem {
        val dur = duration.coerceAtLeast(1)
        val mins = dur / 60
        val secs = dur % 60
        val countFormatted = NumberFormat.getNumberInstance(Locale.US).format(playCount.coerceAtLeast(1000))
        return TrackItem(
            id = id,
            title = title.ifBlank { "Untitled Frequency" },
            titleAr = title.ifBlank { "تردد غير معنون" },
            artist = user?.name?.ifBlank { user.handle } ?: "Audius Artist",
            artistAr = user?.name?.ifBlank { user.handle } ?: "فنان أوديوس",
            albumTitle = genre ?: "Audius Stream",
            durationSeconds = dur,
            durationLabel = "$mins:${secs.toString().padStart(2, '0')}",
            artworkRes = fallbackArtworkForIndex(index),
            artworkUrl = ArtworkUrlHelper.normalizeArtworkUrl(artwork?.bestUrl() ?: user?.profilePicture?.bestUrl()),
            streamUrl = hostManager.buildStreamUrl(id),
            artistId = user?.id?.takeIf { it.isNotBlank() } ?: "art_aether_vox",
            sourceKind = TrackSourceKind.ONLINE,
            playCountLabel = countFormatted,
            fileSizeMb = ((dur * 160_000f) / (8f * 1024f * 1024f)).coerceAtLeast(1.2f),
            mood = moodFilter,
            categoryId = categoryId
        )
    }

    private fun AudiusUserDto.toArtistDetail(index: Int, tracks: List<TrackItem>): ArtistDetail {
        val followersFormatted = formatCompactCount(followerCount)
        val normalizedPortrait = ArtworkUrlHelper.normalizeArtworkUrl(profilePicture?.bestUrl())
        return ArtistDetail(
            id = id,
            name = name.ifBlank { handle },
            nameAr = name.ifBlank { handle },
            monthlyListenersLabel = "$followersFormatted followers",
            monthlyListenersLabelAr = "$followersFormatted متابع",
            isVerified = isVerified,
            portraitRes = fallbackArtworkForIndex(index),
            portraitUrl = normalizedPortrait,
            popularTracks = tracks,
            albums = listOf(
                ArtistAlbumSummary(
                    id = "alb_${id}_1",
                    title = "Top Frequency",
                    year = 2026,
                    songCount = trackCount.coerceAtLeast(tracks.size),
                    artworkRes = R.drawable.art_cover_neon_horizon,
                    artworkUrl = normalizedPortrait,
                    collectionId = "col_neon_horizon"
                )
            )
        )
    }

    private fun AudiusPlaylistDto.toCollectionDetail(index: Int): CollectionDetail? {
        val mappedTracks = tracks?.mapIndexed { tIdx, t -> t.toTrackItem(tIdx) }.orEmpty()
        if (mappedTracks.isEmpty() && trackCount == 0) return null
        return CollectionDetail(
            id = id,
            title = playlistName.ifBlank { "Resonance Mix" },
            titleAr = playlistName.ifBlank { "مزيج الصدى" },
            isPlaylist = !isAlbum,
            metadataLabel = "${if (isAlbum) "Album" else "Playlist"} • ${mappedTracks.size.coerceAtLeast(trackCount)} tracks",
            metadataLabelAr = "${if (isAlbum) "ألبوم" else "قائمة تشغيل"} • ${mappedTracks.size.coerceAtLeast(trackCount)} مقطوعة",
            artworkRes = fallbackArtworkForIndex(index),
            artworkUrl = ArtworkUrlHelper.normalizeArtworkUrl(artwork?.bestUrl() ?: user?.profilePicture?.bestUrl()),
            tracks = mappedTracks
        )
    }

    private fun formatCompactCount(count: Long): String {
        return when {
            count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
            count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
            else -> count.toString()
        }
    }

    private fun fallbackArtworkForIndex(index: Int): Int {
        val pool = listOf(
            R.drawable.art_cover_blinding_lights,
            R.drawable.art_cover_neon_echoes,
            R.drawable.art_cover_midnight_resonance,
            R.drawable.art_cover_summer_synths,
            R.drawable.art_cover_midnight_city,
            R.drawable.art_cover_nightcall
        )
        return pool[index.mod(pool.size)]
    }

    private fun streamCacheKey(trackId: String, quality: AudioQualityOption): String =
        "${trackId}_${quality.name}"

    companion object {
        private const val STREAM_CACHE_TTL_MS = 3L * 60L * 60L * 1000L + 30L * 60L * 1000L // 3.5 hours
        private const val RECENTLY_VERIFIED_CACHE_MS = 60_000L
        private const val AUDIUS_USER_AGENT = "SONARA/1.0 Android"
    }
}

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
import com.example.model.ArtistAlbumSummary
import com.example.model.ArtistDetail
import com.example.model.AudioQualityOption
import com.example.model.CollectionDetail
import com.example.model.DownloadStatus
import com.example.model.FeaturedCarouselCard
import com.example.model.MoodFilter
import com.example.model.TrackItem
import com.example.model.TrackSourceKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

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
    private val knownTracks = ConcurrentHashMap<String, TrackItem>().apply {
        SonaraSampleCatalog.allTracks.forEach { put(it.id, it) }
    }
    private val hydratedCollectionsCache = ConcurrentHashMap<String, CollectionDetail>()
    private val hydratedArtistsCache = ConcurrentHashMap<String, ArtistDetail>()
    @Volatile
    private var lastHomeCollections: List<CollectionDetail> = emptyList()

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

    suspend fun searchTracks(query: String, categoryId: String? = null): List<TrackItem> =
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
                return@withContext searchTracks(genreQuery, null)
            }
            if (trimmed.isEmpty()) return@withContext emptyList()

            // 1. Primary: YouTube Music InnerTube Search (multilingual: Arabic, English, French, all languages)
            val bundle = runCatching { innerTubeClient.search(trimmed) }.getOrNull()
            if (bundle != null) {
                bundle.collections.forEach { col -> hydratedCollectionsCache.putIfAbsent(col.id, col) }
                bundle.artists.forEach { art -> hydratedArtistsCache.putIfAbsent(art.id, art) }
                if (bundle.tracks.isNotEmpty()) {
                    val tagged = bundle.tracks.map { it.copy(categoryId = categoryId ?: it.categoryId) }
                    registerKnownTracks(tagged)
                    return@withContext mergeWithLocalDownloads(tagged)
                }
            }

            // 2. Failover: Piped Search
            val piped = pipedManager.searchSongs(trimmed)
                .mapIndexedNotNull { idx, dto -> dto.toTrackItem(idx, MoodFilter.ALL, categoryId ?: "pop") }
            if (piped.isNotEmpty()) {
                registerKnownTracks(piped)
                return@withContext mergeWithLocalDownloads(piped)
            }

            // 3. Failover: Invidious Search
            val invidious = invidiousClient.searchSongs(trimmed)
                .map { it.copy(categoryId = categoryId ?: it.categoryId) }
            if (invidious.isNotEmpty()) {
                registerKnownTracks(invidious)
                return@withContext mergeWithLocalDownloads(invidious)
            }

            // 4. Secondary Backup: Audius
            val audius = withAudiusFailover { api -> api.searchTracks(query = trimmed, limit = 25).data }
                .getOrNull()
                ?.filter { it.id.isNotBlank() }
                ?.mapIndexed { idx, dto -> dto.toTrackItem(idx, MoodFilter.ALL, categoryId ?: "electronic") }
                .orEmpty()
            if (audius.isNotEmpty()) {
                registerKnownTracks(audius)
                return@withContext mergeWithLocalDownloads(audius)
            }

            // 4. Offline Fallback
            SonaraSampleCatalog.allTracks.filter {
                it.title.contains(trimmed, true) || it.artist.contains(trimmed, true)
            }
        }

    suspend fun searchArtists(query: String): List<ArtistDetail> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val ytmArtists = runCatching { innerTubeClient.search(query, songsOnlyFallback = false).artists }
            .getOrDefault(emptyList())
        if (ytmArtists.isNotEmpty()) {
            ytmArtists.forEach { hydratedArtistsCache.putIfAbsent(it.id, it) }
            return@withContext ytmArtists
        }

        val audiusArtists = withAudiusFailover { api -> api.searchUsers(query = query, limit = 8).data }
            .getOrNull()
            ?.mapIndexed { idx, user -> user.toArtistDetail(idx, emptyList()) }
            .orEmpty()
        audiusArtists
    }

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

    suspend fun resolvePlayableUri(
        track: TrackItem,
        quality: AudioQualityOption = AudioQualityOption.HIGH,
        forceRefresh: Boolean = false
    ): String {
        registerKnownTracks(listOf(track))
        return resolvePlayableAudio(track.id, track, quality, forceRefresh)?.url
            ?: track.streamUrl
            ?: hostManager.buildStreamUrl(track.id)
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
                return@withContext ResolvedAudioStream(
                    url = localPath,
                    mimeType = "audio/*",
                    bitrateBps = 320_000,
                    userAgent = null
                )
            }
            val file = File(localPath)
            if (file.exists()) {
                return@withContext ResolvedAudioStream(
                    url = file.toURI().toString(),
                    mimeType = "audio/*",
                    bitrateBps = 320_000,
                    userAgent = null
                )
            }
        }

        // 3. In-memory TTL Cache Check (avoids unnecessary network requests)
        val cacheKey = streamCacheKey(trackId, quality)
        if (!forceRefresh) {
            val cached = streamCache[cacheKey]
            if (cached != null && (System.currentTimeMillis() - cached.fetchedAtMs) < STREAM_CACHE_TTL_MS) {
                return@withContext cached
            }
        } else {
            invalidateStreamCache(trackId)
        }

        var resolved: ResolvedAudioStream? = null

        // 4A. YouTube Music / InnerTube Track ID (`ytm_<videoId>`)
        if (trackId.startsWith("ytm_")) {
            val videoId = trackId.removePrefix("ytm_")
            resolved = resolveVideoStreamWithFailover(videoId, quality, skipInnerTube = forceRefresh)
            // Audius backup if InnerTube, Piped, and Invidious all failed
            if (resolved == null && track != null) {
                resolved = resolveViaAudiusFallback(track.title, track.artist)
            }
        } else if (trackId.startsWith("t_")) {
            // 4B. Legacy Sample Track ID: resolve via InnerTube / Piped / Invidious search, then Audius
            val query = track?.let { "${it.title} ${it.artist}" }.orEmpty()
            if (query.isNotBlank()) {
                val candidateIds = findCandidateVideoIds(query).take(2)
                candidateIds.firstOrNull()?.let { firstVid ->
                    resolved = resolveVideoStreamWithFailover(firstVid, quality, skipInnerTube = forceRefresh)
                }
                if (resolved == null && !forceRefresh && candidateIds.size > 1) {
                    // Only try alternate videoId via InnerTube in case candidate #1 was region/age restricted
                    resolved = innerTubeClient.resolveAudioStreamUrl(candidateIds[1], quality)
                }
                if (resolved == null && track != null) {
                    resolved = resolveViaAudiusFallback(track.title, track.artist)
                }
            }
        } else {
            // 4C. Audius Track ID
            if (!forceRefresh) {
                val directUrl = track?.streamUrl?.takeIf { it.startsWith("http") }
                    ?: hostManager.buildStreamUrl(trackId)
                resolved = ResolvedAudioStream(
                    url = directUrl,
                    mimeType = "audio/mpeg",
                    bitrateBps = 192_000,
                    userAgent = "SONARA/1.0 Android"
                )
            } else {
                val rotatedApi = runCatching { hostManager.rotateHostAndGetApi() }.getOrNull()
                if (rotatedApi != null) {
                    resolved = ResolvedAudioStream(
                        url = hostManager.buildStreamUrl(trackId),
                        mimeType = "audio/mpeg",
                        bitrateBps = 192_000,
                        userAgent = "SONARA/1.0 Android"
                    )
                }
                if (resolved == null && track != null) {
                    val candidateIds = findCandidateVideoIds("${track.title} ${track.artist}").take(1)
                    for (vid in candidateIds) {
                        resolved = resolveVideoStreamWithFailover(vid, quality, skipInnerTube = false)
                        if (resolved != null) break
                    }
                }
            }
        }

        if (resolved != null && resolved.url.startsWith("http")) {
            streamCache[cacheKey] = resolved
        }
        resolved
    }

    private suspend fun resolveVideoStreamWithFailover(
        videoId: String,
        quality: AudioQualityOption,
        skipInnerTube: Boolean = false
    ): ResolvedAudioStream? {
        if (!skipInnerTube) {
            innerTubeClient.resolveAudioStreamUrl(videoId, quality)?.let { return it }
            Log.w("MusicRepository", "Direct InnerTube failed for $videoId, trying Piped")
        } else {
            Log.w("MusicRepository", "Force-refresh skipping InnerTube for $videoId, rotating to Piped/Invidious")
        }
        pipedManager.resolveAudioStream(videoId, quality)?.let { return it }
        Log.w("MusicRepository", "Piped failed for $videoId, trying Invidious")
        invidiousClient.resolveAudioStream(videoId, quality)?.let { return it }
        if (skipInnerTube) {
            innerTubeClient.resolveAudioStreamUrl(videoId, quality)?.let { return it }
        }
        return null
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
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private fun isStreamReachable(url: String): Boolean {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Range", "bytes=0-63")
                .header("User-Agent", "SONARA/1.0 Android")
                .get()
                .build()
            fastProbeClient.newCall(req).execute().use { resp ->
                resp.isSuccessful || resp.code == 206
            }
        }.getOrDefault(false)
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
                val url = hostManager.buildStreamUrl(match.id)
                if (isStreamReachable(url)) {
                    return ResolvedAudioStream(
                        url = url,
                        mimeType = "audio/mpeg",
                        bitrateBps = 192_000,
                        userAgent = "SONARA/1.0 Android"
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
            artworkUrl = thumbnail,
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
            artworkUrl = artwork?.bestUrl() ?: user?.profilePicture?.bestUrl(),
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
        return ArtistDetail(
            id = id,
            name = name.ifBlank { handle },
            nameAr = name.ifBlank { handle },
            monthlyListenersLabel = "$followersFormatted followers",
            monthlyListenersLabelAr = "$followersFormatted متابع",
            isVerified = isVerified,
            portraitRes = fallbackArtworkForIndex(index),
            portraitUrl = profilePicture?.bestUrl(),
            popularTracks = tracks,
            albums = listOf(
                ArtistAlbumSummary(
                    id = "alb_${id}_1",
                    title = "Top Frequency",
                    year = 2026,
                    songCount = trackCount.coerceAtLeast(tracks.size),
                    artworkRes = R.drawable.art_cover_neon_horizon,
                    artworkUrl = profilePicture?.bestUrl(),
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
            artworkUrl = artwork?.bestUrl() ?: user?.profilePicture?.bestUrl(),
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
    }
}

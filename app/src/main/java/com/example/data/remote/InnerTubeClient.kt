package com.example.data.remote

import android.util.Log
import com.example.R
import com.example.model.ArtistAlbumSummary
import com.example.model.ArtistDetail
import com.example.model.ArtworkUrlHelper
import com.example.model.AudioQualityOption
import com.example.model.CollectionDetail
import com.example.model.MoodFilter
import com.example.model.SearchTopResult
import com.example.model.TrackItem
import com.example.model.TrackSourceKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class InnerTubeSearchBundle(
    val tracks: List<TrackItem>,
    val artists: List<ArtistDetail>,
    val collections: List<CollectionDetail>,
    val topResult: SearchTopResult? = null,
    val songsContinuationToken: String? = null
)

data class InnerTubeArtistSongsPage(
    val tracks: List<TrackItem>,
    val continuationToken: String? = null
)

data class InnerTubeHomeFeed(
    val tracks: List<TrackItem>,
    val collections: List<CollectionDetail>
)

class InnerTubeClient(
    private val okHttpClient: OkHttpClient
) {
    private val racingOkHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(3500, TimeUnit.MILLISECONDS)
            .callTimeout(4500, TimeUnit.MILLISECONDS)
            .build()
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    @Volatile
    private var cachedVisitorData: String? = null
    private val clientFailedUntilMs = ConcurrentHashMap<String, Long>()

    private fun getOrFetchVisitorData(): String? {
        cachedVisitorData?.let { return it }
        val fetched = runCatching {
            val payload = JSONObject().apply {
                put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject().apply {
                            put("clientName", "WEB_REMIX")
                            put("clientVersion", WEB_REMIX_VERSION)
                            put("hl", "en")
                            put("gl", "US")
                        }
                    )
                )
            }
            val req = Request.Builder()
                .url(YTM_VISITOR_ID_URL)
                .header("User-Agent", WEB_USER_AGENT)
                .header("Origin", "https://music.youtube.com")
                .header("X-YouTube-Client-Name", "67")
                .header("X-YouTube-Client-Version", WEB_REMIX_VERSION)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            racingOkHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val text = resp.body?.string() ?: return@use null
                JSONObject(text).optJSONObject("responseContext")?.optString("visitorData")
                    ?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
        if (!fetched.isNullOrBlank()) {
            cachedVisitorData = fetched
        }
        return cachedVisitorData
    }

    fun reportClientFailure(sourceTagOrUserAgent: String?) {
        val normalized = sourceTagOrUserAgent?.trim().orEmpty()
        if (normalized.isEmpty()) return
        val clientName = when {
            normalized.startsWith("innertube:") -> normalized.removePrefix("innertube:")
            normalized == ANDROID_VR_UA -> "ANDROID_VR"
            normalized == ANDROID_MUSIC_UA -> "ANDROID_MUSIC"
            normalized == IOS_UA -> "IOS"
            normalized == WEB_USER_AGENT -> "TVHTML5_SIMPLY_EMBEDDED_PLAYER"
            else -> null
        }
        if (!clientName.isNullOrBlank()) {
            clientFailedUntilMs[clientName] = System.currentTimeMillis() + CLIENT_COOLDOWN_MS
        }
    }

    suspend fun resolveAudioStreamUrl(
        videoId: String,
        quality: AudioQualityOption
    ): ResolvedAudioStream? = withContext(Dispatchers.IO) {
        val cleanId = videoId.removePrefix("ytm_").trim()
        if (cleanId.isBlank()) return@withContext null

        val now = System.currentTimeMillis()
        val primaryClients = listOf(
            PlayerClientSpec(
                endpoint = YT_PLAYER_URL,
                clientId = "28",
                clientName = "ANDROID_VR",
                clientVersion = "1.65.10",
                userAgent = ANDROID_VR_UA,
                extraClientFields = mapOf(
                    "deviceMake" to "Oculus",
                    "deviceModel" to "Quest 3",
                    "androidSdkVersion" to 32,
                    "osName" to "Android",
                    "osVersion" to "12L"
                )
            ),
            PlayerClientSpec(
                endpoint = YTM_PLAYER_URL,
                clientId = "21",
                clientName = "ANDROID_MUSIC",
                clientVersion = "8.10.52",
                userAgent = ANDROID_MUSIC_UA,
                extraClientFields = mapOf(
                    "androidSdkVersion" to 34,
                    "osName" to "Android",
                    "osVersion" to "14"
                )
            ),
            PlayerClientSpec(
                endpoint = YT_PLAYER_URL,
                clientId = "5",
                clientName = "IOS",
                clientVersion = "20.10.4",
                userAgent = IOS_UA,
                extraClientFields = mapOf(
                    "deviceMake" to "Apple",
                    "deviceModel" to "iPhone16,2",
                    "osName" to "iOS",
                    "osVersion" to "18.3.1"
                )
            )
        )

        val healthyPrimaries = primaryClients.filter { (clientFailedUntilMs[it.clientName] ?: 0L) <= now }
            .ifEmpty { primaryClients }

        val primaryTasks = healthyPrimaries.map { spec ->
            suspend {
                val res = requestPlayerStream(
                    endpoint = spec.endpoint,
                    videoId = cleanId,
                    clientId = spec.clientId,
                    clientName = spec.clientName,
                    clientVersion = spec.clientVersion,
                    userAgent = spec.userAgent,
                    extraClientFields = spec.extraClientFields,
                    quality = quality
                )
                if (res != null) {
                    clientFailedUntilMs.remove(spec.clientName)
                } else {
                    clientFailedUntilMs[spec.clientName] = System.currentTimeMillis() + CLIENT_COOLDOWN_MS
                }
                res
            }
        }

        raceFirstNonNull(primaryTasks)?.let { return@withContext it }

        // 4. TVHTML5 embedded player fallback if primary clients fail or are rate-limited
        requestPlayerStream(
            endpoint = YT_PLAYER_URL,
            videoId = cleanId,
            clientId = "85",
            clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
            clientVersion = "2.0",
            userAgent = WEB_USER_AGENT,
            extraClientFields = emptyMap(),
            thirdPartyEmbedUrl = "https://www.youtube.com/",
            quality = quality
        )
    }

    private data class PlayerClientSpec(
        val endpoint: String,
        val clientId: String,
        val clientName: String,
        val clientVersion: String,
        val userAgent: String,
        val extraClientFields: Map<String, Any>
    )

    private suspend fun requestPlayerStream(
        endpoint: String,
        videoId: String,
        clientId: String,
        clientName: String,
        clientVersion: String,
        userAgent: String,
        extraClientFields: Map<String, Any>,
        quality: AudioQualityOption,
        thirdPartyEmbedUrl: String? = null
    ): ResolvedAudioStream? {
        return runCatching {
            val visitorData = getOrFetchVisitorData()
            val clientObj = JSONObject().apply {
                put("clientName", clientName)
                put("clientVersion", clientVersion)
                put("hl", "en")
                put("gl", "US")
                if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                extraClientFields.forEach { (k, v) -> put(k, v) }
            }
            val contextObj = JSONObject().apply {
                put("client", clientObj)
                if (!thirdPartyEmbedUrl.isNullOrBlank()) {
                    put("thirdParty", JSONObject().put("embedUrl", thirdPartyEmbedUrl))
                }
            }
            val payload = JSONObject().apply {
                put("context", contextObj)
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            }
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .header("User-Agent", userAgent)
                .header("Content-Type", "application/json")
                .header("Origin", "https://music.youtube.com")
                .header("X-YouTube-Client-Name", clientId)
                .header("X-YouTube-Client-Version", clientVersion)
                .post(payload.toString().toRequestBody(jsonMediaType))
            if (!visitorData.isNullOrBlank()) {
                reqBuilder.header("X-Goog-Visitor-Id", visitorData)
            }

            racingOkHttpClient.executeCancellable(reqBuilder.build()).use { resp ->
                if (!resp.isSuccessful) {
                    Log.d("InnerTubeClient", "$clientName HTTP ${resp.code} for $videoId")
                    return@use null
                }
                val body = resp.body?.string() ?: return@use null
                val root = JSONObject(body)
                val status = root.optJSONObject("playabilityStatus")?.optString("status")
                if (status != "OK") {
                    Log.d("InnerTubeClient", "$clientName playability=$status for $videoId")
                    return@use null
                }
                val streamingData = root.optJSONObject("streamingData") ?: return@use null
                val candidates = mutableListOf<AdaptiveCandidate>()

                val adaptive = streamingData.optJSONArray("adaptiveFormats")
                if (adaptive != null) {
                    for (i in 0 until adaptive.length()) {
                        val fmt = adaptive.optJSONObject(i) ?: continue
                        val mime = fmt.optString("mimeType")
                        val directUrl = fmt.optString("url")
                        if (mime.startsWith("audio/", ignoreCase = true) &&
                            directUrl.startsWith("http") &&
                            !isHlsStream(directUrl, mime)
                        ) {
                            val bitrate = fmt.optInt("bitrate", fmt.optInt("averageBitrate", 128_000))
                            candidates.add(
                                AdaptiveCandidate(
                                    url = normalizeHttpsStreamUrl(directUrl),
                                    mimeType = mime.substringBefore(";").trim(),
                                    bitrateBps = bitrate
                                )
                            )
                        }
                    }
                }

                // Fallback to muxed formats if adaptive audio formats lack unencrypted direct URLs
                if (candidates.isEmpty()) {
                    val formats = streamingData.optJSONArray("formats")
                    if (formats != null) {
                        for (i in 0 until formats.length()) {
                            val fmt = formats.optJSONObject(i) ?: continue
                            val directUrl = fmt.optString("url")
                            val mime = fmt.optString("mimeType").ifBlank { "video/mp4" }
                            if (directUrl.startsWith("http") && !isHlsStream(directUrl, mime)) {
                                candidates.add(
                                    AdaptiveCandidate(
                                        url = normalizeHttpsStreamUrl(directUrl),
                                        mimeType = mime.substringBefore(";").trim(),
                                        bitrateBps = fmt.optInt("bitrate", 128_000)
                                    )
                                )
                            }
                        }
                    }
                }

                val orderedCandidates = orderAdaptiveByQuality(candidates, quality)
                val probeList = buildList {
                    orderedCandidates.take(3).forEach { add(it to false) }
                    val hlsManifest = streamingData.optString("hlsManifestUrl")
                    if (hlsManifest.startsWith("http")) {
                        add(
                            AdaptiveCandidate(
                                url = normalizeHttpsStreamUrl(hlsManifest),
                                mimeType = "application/x-mpegURL",
                                bitrateBps = 128_000
                            ) to true
                        )
                    }
                }

                for ((candidate, isHls) in probeList) {
                    val probe = verifyStreamByteRange(
                        client = racingOkHttpClient,
                        url = candidate.url,
                        userAgent = userAgent,
                        isHlsCandidate = isHls
                    )
                    if (probe.isPlayable) {
                        val effectiveMime = if (isHls) {
                            "application/x-mpegURL"
                        } else {
                            mergeVerifiedMimeType(candidate.mimeType, probe.contentType)
                        }
                        return@use ResolvedAudioStream(
                            url = normalizeHttpsStreamUrl(candidate.url),
                            mimeType = effectiveMime,
                            bitrateBps = candidate.bitrateBps,
                            userAgent = userAgent,
                            sourceTag = "innertube:$clientName"
                        )
                    } else {
                        Log.d(
                            "InnerTubeClient",
                            "$clientName stream rejected by Range probe for $videoId: ${probe.failureReason}"
                        )
                    }
                }
                null
            }
        }.onFailure {
            Log.w("InnerTubeClient", "$clientName /player failed for $videoId: ${it.message}")
        }.getOrNull()
    }

    private data class AdaptiveCandidate(
        val url: String,
        val mimeType: String,
        val bitrateBps: Int
    )

    private fun orderAdaptiveByQuality(
        candidates: List<AdaptiveCandidate>,
        quality: AudioQualityOption
    ): List<AdaptiveCandidate> {
        if (candidates.isEmpty()) return emptyList()
        val sorted = candidates.sortedBy { it.bitrateBps }
        return when (quality) {
            AudioQualityOption.LOW -> {
                val preferred = sorted.lastOrNull { it.bitrateBps <= 75_000 } ?: sorted.first()
                listOf(preferred) + sorted.filter { it !== preferred }
            }
            AudioQualityOption.NORMAL -> {
                val target = 128_000
                candidates.sortedBy { c ->
                    val diff = kotlin.math.abs(c.bitrateBps - target)
                    val mp4Bonus = if (c.mimeType.contains("mp4", true)) -5_000 else 0
                    diff + mp4Bonus
                }
            }
            AudioQualityOption.HIGH, AudioQualityOption.LOSSLESS -> {
                val maxBitrate = sorted.last().bitrateBps
                val bestMp4 = candidates
                    .filter { it.mimeType.contains("mp4", true) }
                    .maxByOrNull { it.bitrateBps }
                val primary = if (bestMp4 != null && bestMp4.bitrateBps >= (maxBitrate * 0.72f)) {
                    bestMp4
                } else {
                    sorted.last()
                }
                val rest = sorted.reversed().filter { it !== primary }
                listOf(primary) + rest
            }
        }
    }

    suspend fun fetchBlendedChartsAndNewReleases(moodFilter: MoodFilter): InnerTubeHomeFeed =
        coroutineScope {
            if (moodFilter != MoodFilter.ALL) {
                val moodQuery = when (moodFilter) {
                    MoodFilter.CHILL -> "chill ambient lofi hits"
                    MoodFilter.FOCUS -> "deep focus instrumental study beats"
                    MoodFilter.NIGHT_DRIVE -> "night drive synthwave electronic hits"
                    MoodFilter.ALL -> "top hits"
                }
                val searchRes = search(moodQuery)
                return@coroutineScope InnerTubeHomeFeed(
                    tracks = searchRes.tracks.map { it.copy(mood = moodFilter) },
                    collections = searchRes.collections
                )
            }

            // Global charts + Arabic/MENA regional charts + Daily New Releases in parallel
            val globalChartsJob = async(Dispatchers.IO) { browseCharts("ZZ") }
            val arabicChartsJob = async(Dispatchers.IO) { browseCharts("EG") }
            val globalExploreJob = async(Dispatchers.IO) { browseExplore("ZZ") }
            val arabicExploreJob = async(Dispatchers.IO) { browseExplore("SA") }

            val globalCharts = globalChartsJob.await()
            val arabicCharts = arabicChartsJob.await()
            val globalExplore = globalExploreJob.await()
            val arabicExplore = arabicExploreJob.await()

            val blendedTracks = interleaveDistinctById(
                primary = globalCharts.tracks + globalExplore.tracks,
                secondary = arabicCharts.tracks + arabicExplore.tracks
            ).take(24)

            val blendedCollections = interleaveDistinctCollections(
                primary = globalExplore.collections + globalCharts.collections,
                secondary = arabicExplore.collections + arabicCharts.collections
            ).take(12)

            InnerTubeHomeFeed(
                tracks = blendedTracks,
                collections = blendedCollections
            )
        }

    private fun browseCharts(countryCode: String): InnerTubeHomeFeed {
        val root = postWebRemix(
            endpoint = YTM_BROWSE_URL,
            countryCode = countryCode,
            body = JSONObject().apply {
                put("browseId", "FEmusic_charts")
            }
        ) ?: return InnerTubeHomeFeed(emptyList(), emptyList())

        val (tracks, collections, _) = extractAllRenderersFromBrowse(root, MoodFilter.ALL)
        return InnerTubeHomeFeed(tracks = tracks, collections = collections)
    }

    private fun browseExplore(countryCode: String): InnerTubeHomeFeed {
        val effectiveCountry = if (countryCode == "ZZ") "US" else countryCode
        val root = postWebRemix(
            endpoint = YTM_BROWSE_URL,
            countryCode = effectiveCountry,
            body = JSONObject().apply {
                put("browseId", "FEmusic_explore")
            }
        ) ?: return InnerTubeHomeFeed(emptyList(), emptyList())

        val (tracks, collections, _) = extractAllRenderersFromBrowse(root, MoodFilter.ALL)
        return InnerTubeHomeFeed(tracks = tracks, collections = collections)
    }

    suspend fun search(query: String, songsOnlyFallback: Boolean = true): InnerTubeSearchBundle =
        coroutineScope {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@coroutineScope InnerTubeSearchBundle(emptyList(), emptyList(), emptyList())

            val primaryJob = async(Dispatchers.IO) {
                postWebRemix(
                    endpoint = YTM_SEARCH_URL,
                    countryCode = "US",
                    body = JSONObject().apply { put("query", trimmed) }
                )
            }
            val songsJob = if (songsOnlyFallback) {
                async(Dispatchers.IO) {
                    postWebRemix(
                        endpoint = YTM_SEARCH_URL,
                        countryCode = "US",
                        body = JSONObject().apply {
                            put("query", trimmed)
                            put("params", PARAMS_SEARCH_SONGS)
                        }
                    )
                }
            } else null

            val root = primaryJob.await()
            val primaryExtracted = if (root != null) {
                extractBrowseBundle(root, MoodFilter.ALL)
            } else {
                ExtractedBrowseResult(emptyList(), emptyList(), emptyList())
            }

            val songsRoot = songsJob?.await()
            val songsExtracted = if (songsRoot != null) {
                extractBrowseBundle(songsRoot, MoodFilter.ALL)
            } else {
                ExtractedBrowseResult(emptyList(), emptyList(), emptyList())
            }

            val combinedTracks = (songsExtracted.tracks + primaryExtracted.tracks).distinctBy { it.id }
            val combinedArtists = (primaryExtracted.artists + songsExtracted.artists).distinctBy { it.id }
            val combinedCols = (primaryExtracted.collections + songsExtracted.collections).distinctBy { it.id }
            val topResult = primaryExtracted.topResult
                ?: combinedArtists.firstOrNull()?.let { SearchTopResult.Artist(it) }
                ?: combinedTracks.firstOrNull()?.let { SearchTopResult.Track(it) }
                ?: combinedCols.firstOrNull()?.let { SearchTopResult.Collection(it) }

            val merged = InnerTubeSearchBundle(
                tracks = combinedTracks,
                artists = combinedArtists,
                collections = combinedCols,
                topResult = topResult,
                songsContinuationToken = songsExtracted.continuationToken ?: primaryExtracted.continuationToken
            )

            if (merged.tracks.isNotEmpty() || merged.artists.isNotEmpty() || merged.collections.isNotEmpty()) {
                return@coroutineScope merged
            }

            // Fallback: Standard YouTube Search API if YTM music.youtube.com returned empty
            val webTracks = withContext(Dispatchers.IO) { searchStandardYoutubeVideos(trimmed) }
            InnerTubeSearchBundle(
                tracks = webTracks,
                artists = emptyList(),
                collections = emptyList(),
                topResult = webTracks.firstOrNull()?.let { SearchTopResult.Track(it) },
                songsContinuationToken = null
            )
        }

    suspend fun searchSongsContinuation(continuationToken: String): InnerTubeArtistSongsPage =
        withContext(Dispatchers.IO) {
            val cleanToken = continuationToken.trim()
            if (cleanToken.isEmpty()) return@withContext InnerTubeArtistSongsPage(emptyList(), null)
            val root = postWebRemix(
                endpoint = YTM_SEARCH_URL,
                countryCode = "US",
                body = JSONObject().put("continuation", cleanToken)
            ) ?: return@withContext InnerTubeArtistSongsPage(emptyList(), null)

            val extracted = extractBrowseBundle(root, MoodFilter.ALL)
            InnerTubeArtistSongsPage(
                tracks = extracted.tracks,
                continuationToken = extracted.continuationToken
            )
        }

    private fun searchStandardYoutubeVideos(query: String): List<TrackItem> {
        return runCatching {
            val visitorData = getOrFetchVisitorData()
            val clientObj = JSONObject().apply {
                put("clientName", "WEB")
                put("clientVersion", "2.20250310.01.00")
                put("hl", "en")
                put("gl", "US")
                if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
            }
            val payload = JSONObject().apply {
                put("context", JSONObject().put("client", clientObj))
                put("query", query)
            }
            val req = Request.Builder()
                .url(YT_SEARCH_URL)
                .header("User-Agent", WEB_USER_AGENT)
                .header("X-YouTube-Client-Name", "1")
                .header("X-YouTube-Client-Version", "2.20250310.01.00")
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val text = resp.body?.string() ?: return@use emptyList()
                val root = JSONObject(text)
                val out = mutableListOf<TrackItem>()
                fun walkVideos(node: Any?) {
                    when (node) {
                        is JSONObject -> {
                            node.optJSONObject("videoRenderer")?.let { vr ->
                                val vid = vr.optString("videoId")
                                val title = extractRunsText(vr.optJSONObject("title"))
                                val artist = extractRunsText(vr.optJSONObject("ownerText"))
                                    .ifBlank { extractRunsText(vr.optJSONObject("longBylineText")) }
                                    .ifBlank { "Global Artist" }
                                val durText = extractRunsText(vr.optJSONObject("lengthText")).ifBlank { "3:30" }
                                val art = extractBestThumbnail(vr.optJSONObject("thumbnail"))
                                if (vid.isNotBlank() && title.isNotBlank()) {
                                    out.add(
                                        buildYtmTrack(
                                            videoId = vid,
                                            title = title,
                                            artistName = artist,
                                            artistBrowseId = null,
                                            albumTitle = title,
                                            durationLabel = durText,
                                            artworkUrl = art,
                                            index = out.size,
                                            moodFilter = MoodFilter.ALL
                                        )
                                    )
                                }
                                return
                            }
                            val keys = node.keys()
                            while (keys.hasNext()) walkVideos(node.opt(keys.next()))
                        }
                        is JSONArray -> {
                            for (i in 0 until node.length()) walkVideos(node.opt(i))
                        }
                    }
                }
                walkVideos(root)
                out.distinctBy { it.id }.take(15)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchArtistDetail(artistId: String): ArtistDetail? = withContext(Dispatchers.IO) {
        val browseId = artistId.removePrefix("ytm_artist_").trim()
        if (!browseId.startsWith("UC")) return@withContext null

        val root = postWebRemix(
            endpoint = YTM_BROWSE_URL,
            countryCode = "US",
            body = JSONObject().put("browseId", browseId)
        ) ?: return@withContext null

        val headerObj = root.optJSONObject("header")
        val immersive = headerObj?.optJSONObject("musicImmersiveHeaderRenderer")
        val visual = headerObj?.optJSONObject("musicVisualHeaderRenderer")
        val header = immersive ?: visual

        val name = extractRunsText(header?.optJSONObject("title")).ifBlank { "Artist" }
        val subsText = extractRunsText(
            header?.optJSONObject("subscriptionButton")
                ?.optJSONObject("subscribeButtonRenderer")
                ?.optJSONObject("longSubscriberCountText")
                ?: header?.optJSONObject("subscriptionButton")
                    ?.optJSONObject("subscribeButtonRenderer")
                    ?.optJSONObject("subscriberCountText")
                ?: header?.optJSONObject("monthlyListenerCount")
        ).ifBlank { "Global Artist" }
        val portraitUrl = extractBestThumbnail(header?.optJSONObject("thumbnail"))

        val extracted = extractBrowseBundle(root, MoodFilter.ALL)
        val normalizedTracks = extracted.tracks.map { t ->
            if (t.artistId.startsWith("ytm_artist_UC")) t else t.copy(artistId = "ytm_artist_$browseId")
        }

        val allSummaries = extracted.collections.mapIndexed { idx, col ->
            val meta = col.metadataLabel
            val type = when {
                meta.contains("Single", ignoreCase = true) -> "Single"
                meta.contains("EP", ignoreCase = true) -> "EP"
                else -> "Album"
            }
            ArtistAlbumSummary(
                id = "alb_${col.id}_$idx",
                title = col.title,
                year = Regex("(19|20)\\d{2}").find(meta)?.value?.toIntOrNull() ?: 2025,
                songCount = col.tracks.size.coerceAtLeast(if (type == "Single") 1 else 8),
                artworkRes = col.artworkRes,
                artworkUrl = col.artworkUrl ?: portraitUrl,
                collectionId = col.id,
                releaseType = type
            )
        }
        val albums = allSummaries.filter { it.releaseType == "Album" }
        val singles = allSummaries.filter { it.releaseType != "Album" }

        ArtistDetail(
            id = "ytm_artist_$browseId",
            name = name,
            nameAr = name,
            monthlyListenersLabel = subsText,
            monthlyListenersLabelAr = subsText,
            isVerified = true,
            portraitRes = R.drawable.art_artist_weeknd,
            portraitUrl = portraitUrl,
            popularTracks = normalizedTracks,
            albums = albums.ifEmpty { allSummaries },
            isFollowing = false,
            singles = singles,
            allSongsBrowseId = extracted.allSongsBrowseId,
            allSongsParams = extracted.allSongsParams
        )
    }

    suspend fun fetchArtistSongsPage(
        browseId: String?,
        params: String?,
        continuationToken: String?
    ): InnerTubeArtistSongsPage = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            val token = continuationToken?.trim()
            if (!token.isNullOrEmpty()) {
                put("continuation", token)
            } else if (!browseId.isNullOrBlank()) {
                put("browseId", browseId)
                if (!params.isNullOrBlank()) put("params", params)
            }
        }
        if (body.length() == 0) return@withContext InnerTubeArtistSongsPage(emptyList(), null)

        val root = postWebRemix(
            endpoint = YTM_BROWSE_URL,
            countryCode = "US",
            body = body
        ) ?: return@withContext InnerTubeArtistSongsPage(emptyList(), null)

        val extracted = extractBrowseBundle(root, MoodFilter.ALL)
        InnerTubeArtistSongsPage(
            tracks = extracted.tracks,
            continuationToken = extracted.continuationToken
        )
    }

    suspend fun fetchCollectionDetail(collectionId: String): CollectionDetail? = withContext(Dispatchers.IO) {
        val browseId = collectionId.removePrefix("ytm_col_").trim()
        if (browseId.isBlank()) return@withContext null

        val normalizedBrowseId = if (browseId.startsWith("OLAK5uy_")) "VL$browseId" else browseId
        val root = postWebRemix(
            endpoint = YTM_BROWSE_URL,
            countryCode = "US",
            body = JSONObject().put("browseId", normalizedBrowseId)
        ) ?: return@withContext null

        // Header may live under top-level header OR twoColumnBrowseResultsRenderer primary section
        val headerObj = root.optJSONObject("header")
        val legacyHeader = headerObj?.optJSONObject("musicDetailHeaderRenderer")
            ?: headerObj?.optJSONObject("musicEditablePlaylistDetailHeaderRenderer")
                ?.optJSONObject("header")
                ?.optJSONObject("musicDetailHeaderRenderer")
        val modernHeader = findFirstObjectByKey(root, "musicResponsiveHeaderRenderer")
        val header = modernHeader ?: legacyHeader

        val title = extractRunsText(header?.optJSONObject("title")).ifBlank { "Album" }
        val subtitle = extractRunsText(header?.optJSONObject("subtitle"))
        val secondSubtitle = extractRunsText(header?.optJSONObject("secondSubtitle"))
        val artistStrapline = extractRunsText(
            header?.optJSONObject("straplineTextOne")
        )
        val artUrl = extractBestThumbnail(
            header?.optJSONObject("thumbnail")
        )

        val isAlbum = normalizedBrowseId.startsWith("MPREb_") || subtitle.contains("Album", true) || subtitle.contains("Single", true) || subtitle.contains("EP", true)
        val (rawTracks, _, _) = extractAllRenderersFromBrowse(
            root = root,
            moodFilter = MoodFilter.ALL,
            defaultAlbumTitle = title,
            defaultArtistName = artistStrapline.ifBlank { null },
            defaultArtworkUrl = artUrl
        )

        val distinctTracks = rawTracks.distinctBy { it.id }
        if (distinctTracks.isEmpty()) return@withContext null

        val meta = listOfNotNull(
            subtitle.takeIf { it.isNotBlank() } ?: if (isAlbum) "Album" else "Playlist",
            secondSubtitle.takeIf { it.isNotBlank() } ?: "${distinctTracks.size} tracks"
        ).joinToString(" • ")

        CollectionDetail(
            id = "ytm_col_$browseId",
            title = title,
            titleAr = title,
            isPlaylist = !isAlbum,
            metadataLabel = meta,
            metadataLabelAr = meta,
            artworkRes = R.drawable.art_cover_midnight_resonance,
            artworkUrl = artUrl ?: distinctTracks.firstOrNull()?.artworkUrl,
            tracks = distinctTracks
        )
    }

    private fun postWebRemix(
        endpoint: String,
        countryCode: String,
        body: JSONObject
    ): JSONObject? {
        return runCatching {
            val visitorData = getOrFetchVisitorData()
            val clientObj = JSONObject().apply {
                put("clientName", "WEB_REMIX")
                put("clientVersion", WEB_REMIX_VERSION)
                put("hl", "en")
                put("gl", countryCode)
                if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
            }
            val payload = JSONObject(body.toString()).apply {
                put("context", JSONObject().put("client", clientObj))
            }
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .header("User-Agent", WEB_USER_AGENT)
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .header("X-Origin", "https://music.youtube.com")
                .header("X-YouTube-Client-Name", "67")
                .header("X-YouTube-Client-Version", WEB_REMIX_VERSION)
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
            if (!visitorData.isNullOrBlank()) {
                reqBuilder.header("X-Goog-Visitor-Id", visitorData)
            }

            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w("InnerTubeClient", "WEB_REMIX HTTP ${resp.code} on $endpoint")
                    return@use null
                }
                val text = resp.body?.string() ?: return@use null
                JSONObject(text)
            }
        }.onFailure {
            Log.w("InnerTubeClient", "WEB_REMIX request failed on $endpoint: ${it.message}")
        }.getOrNull()
    }

    // --- Recursive Renderer Extraction ---

    private data class ExtractedBrowseResult(
        val tracks: List<TrackItem>,
        val collections: List<CollectionDetail>,
        val artists: List<ArtistDetail>,
        val topResult: SearchTopResult? = null,
        val continuationToken: String? = null,
        val allSongsBrowseId: String? = null,
        val allSongsParams: String? = null
    )

    private fun extractAllRenderersFromBrowse(
        root: JSONObject,
        moodFilter: MoodFilter,
        defaultAlbumTitle: String? = null,
        defaultArtistName: String? = null,
        defaultArtworkUrl: String? = null
    ): Triple<List<TrackItem>, List<CollectionDetail>, List<ArtistDetail>> {
        val bundle = extractBrowseBundle(
            root = root,
            moodFilter = moodFilter,
            defaultAlbumTitle = defaultAlbumTitle,
            defaultArtistName = defaultArtistName,
            defaultArtworkUrl = defaultArtworkUrl
        )
        return Triple(bundle.tracks, bundle.collections, bundle.artists)
    }

    private fun extractBrowseBundle(
        root: JSONObject,
        moodFilter: MoodFilter,
        defaultAlbumTitle: String? = null,
        defaultArtistName: String? = null,
        defaultArtworkUrl: String? = null
    ): ExtractedBrowseResult {
        val tracks = mutableListOf<TrackItem>()
        val collections = mutableListOf<CollectionDetail>()
        val artists = mutableListOf<ArtistDetail>()
        var topResult: SearchTopResult? = null
        var continuationToken: String? = null
        var allSongsBrowseId: String? = null
        var allSongsParams: String? = null

        fun captureContinuation(obj: JSONObject) {
            if (continuationToken != null) return
            obj.optJSONObject("continuationItemRenderer")
                ?.optJSONObject("continuationEndpoint")
                ?.optJSONObject("continuationCommand")
                ?.optString("token")
                ?.takeIf { it.isNotBlank() }
                ?.let { continuationToken = it }

            if (continuationToken == null) {
                val contArr = obj.optJSONArray("continuations")
                if (contArr != null) {
                    for (i in 0 until contArr.length()) {
                        val token = contArr.optJSONObject(i)
                            ?.optJSONObject("nextContinuationData")
                            ?.optString("continuation")
                            ?.takeIf { it.isNotBlank() }
                        if (token != null) {
                            continuationToken = token
                            break
                        }
                    }
                }
            }
        }

        fun walk(node: Any?, indexHint: Int = 0) {
            when (node) {
                is JSONObject -> {
                    captureContinuation(node)

                    node.optJSONObject("musicShelfRenderer")?.let { shelf ->
                        if (allSongsBrowseId == null) {
                            val bottomEp = shelf.optJSONObject("bottomEndpoint")
                                ?.optJSONObject("browseEndpoint")
                            val bId = bottomEp?.optString("browseId").orEmpty()
                            if (bId.startsWith("VL") || bId.startsWith("MPAD") || bId.startsWith("OLAK")) {
                                allSongsBrowseId = bId
                                allSongsParams = bottomEp?.optString("params")?.takeIf { it.isNotBlank() }
                            }
                        }
                    }

                    node.optJSONObject("musicResponsiveListItemRenderer")?.let { item ->
                        parseResponsiveItem(
                            item = item,
                            index = tracks.size,
                            moodFilter = moodFilter,
                            defaultAlbumTitle = defaultAlbumTitle,
                            defaultArtistName = defaultArtistName,
                            defaultArtworkUrl = defaultArtworkUrl,
                            onTrack = { tracks.add(it) },
                            onCollection = { collections.add(it) },
                            onArtist = { artists.add(it) }
                        )
                    }
                    node.optJSONObject("musicTwoRowItemRenderer")?.let { item ->
                        parseTwoRowItem(
                            item = item,
                            index = collections.size + tracks.size,
                            moodFilter = moodFilter,
                            onTrack = { tracks.add(it) },
                            onCollection = { collections.add(it) },
                            onArtist = { artists.add(it) }
                        )
                    }
                    node.optJSONObject("musicCardShelfRenderer")?.let { card ->
                        parseCardShelfRenderer(
                            card = card,
                            moodFilter = moodFilter,
                            onTrack = { t ->
                                tracks.add(t)
                                if (topResult == null) topResult = SearchTopResult.Track(t)
                            },
                            onCollection = { col ->
                                collections.add(col)
                                if (topResult == null) topResult = SearchTopResult.Collection(col)
                            },
                            onArtist = { art ->
                                artists.add(art)
                                if (topResult == null) topResult = SearchTopResult.Artist(art)
                            }
                        )
                    }

                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (key == "musicResponsiveListItemRenderer" ||
                            key == "musicTwoRowItemRenderer" ||
                            key == "musicCardShelfRenderer"
                        ) continue
                        walk(node.opt(key), indexHint)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        walk(node.opt(i), i)
                    }
                }
            }
        }

        walk(root)
        return ExtractedBrowseResult(
            tracks = tracks.distinctBy { it.id },
            collections = collections.distinctBy { it.id },
            artists = artists.distinctBy { it.id },
            topResult = topResult,
            continuationToken = continuationToken,
            allSongsBrowseId = allSongsBrowseId,
            allSongsParams = allSongsParams
        )
    }

    private fun parseCardShelfRenderer(
        card: JSONObject,
        moodFilter: MoodFilter,
        onTrack: (TrackItem) -> Unit,
        onCollection: (CollectionDetail) -> Unit,
        onArtist: (ArtistDetail) -> Unit
    ) {
        val title = extractRunsText(card.optJSONObject("title"))
        val subtitleRuns = card.optJSONObject("subtitle")?.optJSONArray("runs")
        val subtitle = extractRunsText(card.optJSONObject("subtitle"))
        val artUrl = extractBestThumbnail(card.optJSONObject("thumbnail"))

        val titleEndpoint = card.optJSONObject("title")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")
            ?: card.optJSONObject("onTap")

        val videoId = titleEndpoint?.optJSONObject("watchEndpoint")?.optString("videoId").orEmpty()
        val browseId = titleEndpoint?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()

        if (videoId.isNotBlank() && title.isNotBlank()) {
            val (artistName, artistBrowseId) = extractArtistFromRuns(subtitleRuns)
            onTrack(
                buildYtmTrack(
                    videoId = videoId,
                    title = title,
                    artistName = artistName.ifBlank { subtitle.substringAfter("•").substringBefore("•").trim().ifBlank { "SONARA Global" } },
                    artistBrowseId = artistBrowseId,
                    albumTitle = title,
                    durationLabel = extractDurationFromText(subtitle) ?: "3:30",
                    artworkUrl = artUrl,
                    index = 0,
                    moodFilter = moodFilter
                )
            )
        } else if (browseId.startsWith("UC") && title.isNotBlank()) {
            onArtist(
                ArtistDetail(
                    id = "ytm_artist_$browseId",
                    name = title,
                    nameAr = title,
                    monthlyListenersLabel = subtitle.ifBlank { "Artist" },
                    monthlyListenersLabelAr = subtitle.ifBlank { "فنان" },
                    isVerified = true,
                    portraitRes = R.drawable.art_artist_weeknd,
                    portraitUrl = artUrl,
                    popularTracks = emptyList(),
                    albums = emptyList()
                )
            )
        } else if ((browseId.startsWith("MPREb_") || browseId.startsWith("VL") || browseId.startsWith("OLAK5uy_")) && title.isNotBlank()) {
            val isPlaylist = browseId.startsWith("VL")
            onCollection(
                CollectionDetail(
                    id = "ytm_col_$browseId",
                    title = title,
                    titleAr = title,
                    isPlaylist = isPlaylist,
                    metadataLabel = subtitle.ifBlank { if (isPlaylist) "Playlist" else "Album" },
                    metadataLabelAr = subtitle.ifBlank { if (isPlaylist) "قائمة تشغيل" else "ألبوم" },
                    artworkRes = R.drawable.art_cover_midnight_resonance,
                    artworkUrl = artUrl,
                    tracks = emptyList()
                )
            )
        }
    }

    private fun parseResponsiveItem(
        item: JSONObject,
        index: Int,
        moodFilter: MoodFilter,
        defaultAlbumTitle: String?,
        defaultArtistName: String?,
        defaultArtworkUrl: String?,
        onTrack: (TrackItem) -> Unit,
        onCollection: (CollectionDetail) -> Unit,
        onArtist: (ArtistDetail) -> Unit
    ) {
        val flexColumns = item.optJSONArray("flexColumns") ?: return
        val col0Runs = flexColumns.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
        val title = joinRuns(col0Runs)
        if (title.isBlank()) return

        val col1Runs = flexColumns.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
        val col2Runs = flexColumns.optJSONObject(2)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")

        val fixedColumns = item.optJSONArray("fixedColumns")
        val fixedText = fixedColumns?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
            ?.optJSONObject("text")
            ?.let { extractRunsText(it) }

        val watchVideoId = item.optJSONObject("playlistItemData")?.optString("videoId").orEmpty()
            .ifBlank {
                col0Runs?.optJSONObject(0)
                    ?.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("watchEndpoint")
                    ?.optString("videoId")
                    .orEmpty()
            }
            .ifBlank {
                item.optJSONObject("overlay")
                    ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                    ?.optJSONObject("content")
                    ?.optJSONObject("musicPlayButtonRenderer")
                    ?.optJSONObject("playNavigationEndpoint")
                    ?.optJSONObject("watchEndpoint")
                    ?.optString("videoId")
                    .orEmpty()
            }

        val itemBrowseId = item.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
            ?.optString("browseId")
            .orEmpty()

        val artUrl = extractBestThumbnail(item.optJSONObject("thumbnail")) ?: defaultArtworkUrl

        if (watchVideoId.isNotBlank()) {
            val (artistFromCol1, artistBrowseId) = extractArtistFromRuns(col1Runs)
            val subtitleText = joinRuns(col1Runs)
            val artistName = artistFromCol1
                .ifBlank { defaultArtistName ?: "" }
                .ifBlank { extractFirstMeaningfulSegment(subtitleText) }
                .ifBlank { "SONARA Global" }

            val albumFromRuns = extractAlbumFromRuns(col1Runs)
                ?: extractAlbumFromRuns(col2Runs)
                ?: defaultAlbumTitle
                ?: "Single"

            val durationText = extractDurationFromText(fixedText)
                ?: extractDurationFromText(subtitleText)
                ?: "3:28"

            onTrack(
                buildYtmTrack(
                    videoId = watchVideoId,
                    title = title,
                    artistName = artistName,
                    artistBrowseId = artistBrowseId,
                    albumTitle = albumFromRuns,
                    durationLabel = durationText,
                    artworkUrl = artUrl,
                    index = index,
                    moodFilter = moodFilter
                )
            )
            return
        }

        if (itemBrowseId.startsWith("UC")) {
            val subText = joinRuns(col1Runs).ifBlank { "Artist" }
            onArtist(
                ArtistDetail(
                    id = "ytm_artist_$itemBrowseId",
                    name = title,
                    nameAr = title,
                    monthlyListenersLabel = subText,
                    monthlyListenersLabelAr = subText,
                    isVerified = true,
                    portraitRes = fallbackArtworkForIndex(index),
                    portraitUrl = artUrl,
                    popularTracks = emptyList(),
                    albums = emptyList()
                )
            )
        } else if (itemBrowseId.startsWith("MPREb_") || itemBrowseId.startsWith("VL") || itemBrowseId.startsWith("OLAK5uy_")) {
            val subText = joinRuns(col1Runs)
            val isPlaylist = itemBrowseId.startsWith("VL")
            onCollection(
                CollectionDetail(
                    id = "ytm_col_$itemBrowseId",
                    title = title,
                    titleAr = title,
                    isPlaylist = isPlaylist,
                    metadataLabel = subText.ifBlank { if (isPlaylist) "Playlist" else "Album" },
                    metadataLabelAr = subText.ifBlank { if (isPlaylist) "قائمة تشغيل" else "ألبوم" },
                    artworkRes = fallbackArtworkForIndex(index),
                    artworkUrl = artUrl,
                    tracks = emptyList()
                )
            )
        }
    }

    private fun parseTwoRowItem(
        item: JSONObject,
        index: Int,
        moodFilter: MoodFilter,
        onTrack: (TrackItem) -> Unit,
        onCollection: (CollectionDetail) -> Unit,
        onArtist: (ArtistDetail) -> Unit
    ) {
        val title = extractRunsText(item.optJSONObject("title"))
        if (title.isBlank()) return
        val subtitleRuns = item.optJSONObject("subtitle")?.optJSONArray("runs")
        val subtitle = joinRuns(subtitleRuns)
        val artUrl = extractBestThumbnail(item.optJSONObject("thumbnailRenderer"))

        val navEndpoint = item.optJSONObject("navigationEndpoint")
        val videoId = navEndpoint?.optJSONObject("watchEndpoint")?.optString("videoId").orEmpty()
        val browseId = navEndpoint?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()

        if (videoId.isNotBlank()) {
            val (artistName, artistBrowseId) = extractArtistFromRuns(subtitleRuns)
            onTrack(
                buildYtmTrack(
                    videoId = videoId,
                    title = title,
                    artistName = artistName.ifBlank { extractFirstMeaningfulSegment(subtitle) }.ifBlank { "SONARA Global" },
                    artistBrowseId = artistBrowseId,
                    albumTitle = title,
                    durationLabel = extractDurationFromText(subtitle) ?: "3:25",
                    artworkUrl = artUrl,
                    index = index,
                    moodFilter = moodFilter
                )
            )
        } else if (browseId.startsWith("UC")) {
            onArtist(
                ArtistDetail(
                    id = "ytm_artist_$browseId",
                    name = title,
                    nameAr = title,
                    monthlyListenersLabel = subtitle.ifBlank { "Artist" },
                    monthlyListenersLabelAr = subtitle.ifBlank { "فنان" },
                    isVerified = true,
                    portraitRes = fallbackArtworkForIndex(index),
                    portraitUrl = artUrl,
                    popularTracks = emptyList(),
                    albums = emptyList()
                )
            )
        } else if (browseId.isNotBlank()) {
            val isPlaylist = browseId.startsWith("VL") || browseId.startsWith("RD")
            onCollection(
                CollectionDetail(
                    id = "ytm_col_$browseId",
                    title = title,
                    titleAr = title,
                    isPlaylist = isPlaylist,
                    metadataLabel = subtitle.ifBlank { if (isPlaylist) "Playlist" else "Album" },
                    metadataLabelAr = subtitle.ifBlank { if (isPlaylist) "قائمة تشغيل" else "ألبوم" },
                    artworkRes = fallbackArtworkForIndex(index),
                    artworkUrl = artUrl,
                    tracks = emptyList()
                )
            )
        }
    }

    private fun buildYtmTrack(
        videoId: String,
        title: String,
        artistName: String,
        artistBrowseId: String?,
        albumTitle: String,
        durationLabel: String,
        artworkUrl: String?,
        index: Int,
        moodFilter: MoodFilter
    ): TrackItem {
        val durationSec = parseDurationSeconds(durationLabel)
        val normalizedArtId = if (!artistBrowseId.isNullOrBlank()) {
            "ytm_artist_$artistBrowseId"
        } else {
            "art_aether_vox"
        }
        return TrackItem(
            id = "ytm_$videoId",
            title = title,
            titleAr = title,
            artist = artistName,
            artistAr = artistName,
            albumTitle = albumTitle,
            durationSeconds = durationSec,
            durationLabel = durationLabel,
            artworkRes = fallbackArtworkForIndex(index),
            artworkUrl = artworkUrl,
            streamUrl = null, // Resolved on demand via InnerTube / Piped failover
            artistId = normalizedArtId,
            sourceKind = TrackSourceKind.ONLINE,
            playCountLabel = "Global Chart",
            fileSizeMb = ((durationSec * 160_000f) / (8f * 1024f * 1024f)).coerceAtLeast(2.4f),
            mood = moodFilter,
            categoryId = "pop"
        )
    }

    // --- JSON Helpers ---

    private fun findFirstObjectByKey(node: Any?, targetKey: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject(targetKey)?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = findFirstObjectByKey(node.opt(keys.next()), targetKey)
                    if (found != null) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findFirstObjectByKey(node.opt(i), targetKey)
                    if (found != null) return found
                }
            }
        }
        return null
    }

    private fun extractRunsText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText")
        if (simple.isNotBlank()) return simple
        return joinRuns(obj.optJSONArray("runs"))
    }

    private fun joinRuns(runs: JSONArray?): String {
        if (runs == null) return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            val text = runs.optJSONObject(i)?.optString("text").orEmpty()
            sb.append(text)
        }
        return sb.toString().trim()
    }

    private fun extractArtistFromRuns(runs: JSONArray?): Pair<String, String?> {
        if (runs == null) return "" to null
        val names = mutableListOf<String>()
        var firstArtistBrowseId: String? = null
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val text = run.optString("text").trim()
            val browseId = run.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("browseId")
                .orEmpty()
            if (browseId.startsWith("UC") && text.isNotBlank()) {
                names.add(text)
                if (firstArtistBrowseId == null) firstArtistBrowseId = browseId
            }
        }
        if (names.isNotEmpty()) {
            return names.joinToString(", ") to firstArtistBrowseId
        }
        return "" to null
    }

    private fun extractAlbumFromRuns(runs: JSONArray?): String? {
        if (runs == null) return null
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val text = run.optString("text").trim()
            val browseId = run.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("browseId")
                .orEmpty()
            if (browseId.startsWith("MPREb_") && text.isNotBlank()) {
                return text
            }
        }
        return null
    }

    private fun extractFirstMeaningfulSegment(subtitle: String): String {
        val parts = subtitle.split("•").map { it.trim() }.filter { it.isNotBlank() }
        val ignoredPrefixes = setOf("Song", "Video", "Album", "Single", "EP", "Playlist", "Artist")
        return parts.firstOrNull { part ->
            part !in ignoredPrefixes &&
                !part.matches(Regex("\\d+:\\d{2}(:\\d{2})?")) &&
                !part.contains("plays", ignoreCase = true) &&
                !part.contains("views", ignoreCase = true)
        }.orEmpty()
    }

    private fun extractDurationFromText(text: String?): String? {
        if (text.isNullOrBlank()) return null
        return Regex("\\b(\\d{1,2}:\\d{2}(:\\d{2})?)\\b").find(text)?.value
    }

    private fun parseDurationSeconds(label: String): Int {
        val parts = label.split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]).coerceAtLeast(1)
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).coerceAtLeast(1)
            else -> 210
        }
    }

    private fun extractBestThumbnail(obj: JSONObject?): String? {
        if (obj == null) return null
        val thumbs = obj.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?: obj.optJSONObject("croppedSquareThumbnailRenderer")
                ?.optJSONObject("thumbnail")
                ?.optJSONArray("thumbnails")
            ?: obj.optJSONArray("thumbnails")
            ?: return null

        var bestUrl: String? = null
        var bestSize = -1
        for (i in 0 until thumbs.length()) {
            val t = thumbs.optJSONObject(i) ?: continue
            val url = t.optString("url")
            val w = t.optInt("width", 0)
            if (url.startsWith("http") && w >= bestSize) {
                bestSize = w
                bestUrl = url
            }
        }
        return bestUrl?.let { upgradeArtworkResolution(it) }
    }

    private fun upgradeArtworkResolution(url: String): String {
        return ArtworkUrlHelper.normalizeArtworkUrl(url) ?: url
    }

    private fun interleaveDistinctById(
        primary: List<TrackItem>,
        secondary: List<TrackItem>
    ): List<TrackItem> {
        val result = mutableListOf<TrackItem>()
        val seen = HashSet<String>()
        val maxLen = maxOf(primary.size, secondary.size)
        for (i in 0 until maxLen) {
            primary.getOrNull(i)?.let { if (seen.add(it.id)) result.add(it) }
            secondary.getOrNull(i)?.let { if (seen.add(it.id)) result.add(it) }
        }
        return result
    }

    private fun interleaveDistinctCollections(
        primary: List<CollectionDetail>,
        secondary: List<CollectionDetail>
    ): List<CollectionDetail> {
        val result = mutableListOf<CollectionDetail>()
        val seen = HashSet<String>()
        val maxLen = maxOf(primary.size, secondary.size)
        for (i in 0 until maxLen) {
            primary.getOrNull(i)?.let { if (seen.add(it.id)) result.add(it) }
            secondary.getOrNull(i)?.let { if (seen.add(it.id)) result.add(it) }
        }
        return result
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

    companion object {
        private const val CLIENT_COOLDOWN_MS = 2 * 60 * 1000L
        private const val YTM_VISITOR_ID_URL = "https://music.youtube.com/youtubei/v1/visitor_id?prettyPrint=false"
        private const val YTM_BROWSE_URL = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"
        private const val YTM_SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
        private const val YT_SEARCH_URL = "https://www.youtube.com/youtubei/v1/search?prettyPrint=false"
        private const val YTM_PLAYER_URL = "https://music.youtube.com/youtubei/v1/player?prettyPrint=false"
        private const val YT_PLAYER_URL = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
        private const val PARAMS_SEARCH_SONGS = "EgWKAQIIAWoKEAoQAxAEEAkQBQ=="
        private const val WEB_REMIX_VERSION = "1.20250310.01.00"

        private const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36"
        private const val ANDROID_VR_UA =
            "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        private const val ANDROID_MUSIC_UA =
            "com.google.android.apps.youtube.music/8.10.52 (Linux; U; Android 14; en_US; Pixel 8) gzip"
        private const val IOS_UA =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_1 like Mac OS X)"
    }
}

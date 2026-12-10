package com.example.data.remote

import android.util.Log
import com.example.model.AudioQualityOption
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit
import kotlin.math.abs

interface PipedApiService {

    @GET("streams/{videoId}")
    suspend fun getStreams(
        @Path("videoId") videoId: String
    ): PipedStreamsResponse

    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("filter") filter: String = "music_songs"
    ): PipedSearchResponse

    @GET("channel/{channelId}")
    suspend fun getChannel(
        @Path("channelId") channelId: String
    ): PipedChannelResponse

    @GET("playlists/{playlistId}")
    suspend fun getPlaylist(
        @Path("playlistId") playlistId: String
    ): PipedPlaylistResponse
}

class PipedInstanceManager(
    baseOkHttpClient: OkHttpClient
) {
    private val fastClient: OkHttpClient by lazy {
        baseOkHttpClient.newBuilder()
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(3500, TimeUnit.MILLISECONDS)
            .callTimeout(4500, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val mutex = Mutex()
    private var instanceUrls: List<String> = emptyList()
    private var currentIndex = 0
    private var cachedService: Pair<String, PipedApiService>? = null
    private val failedUntilMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private suspend fun healthyCandidateUrls(limit: Int = 3): List<String> = mutex.withLock {
        if (instanceUrls.isEmpty()) {
            instanceUrls = discoverInstances()
            currentIndex = 0
        }
        val now = System.currentTimeMillis()
        val ordered = List(instanceUrls.size) { offset ->
            instanceUrls[(currentIndex + offset) % instanceUrls.size]
        }.filter { (failedUntilMs[it] ?: 0L) <= now }
        ordered.take(limit)
    }

    private suspend fun markSuccess(baseUrl: String) = mutex.withLock {
        val raw = baseUrl.trimEnd('/')
        failedUntilMs.remove(raw)
        val idx = instanceUrls.indexOf(raw)
        if (idx >= 0) currentIndex = idx
    }

    private suspend fun nextHealthyService(rotate: Boolean = false): Pair<String, PipedApiService> = mutex.withLock {
        if (instanceUrls.isEmpty()) {
            instanceUrls = discoverInstances()
            currentIndex = 0
        } else if (rotate && instanceUrls.size > 1) {
            currentIndex = (currentIndex + 1) % instanceUrls.size
        }

        val now = System.currentTimeMillis()
        var chosenIndex = currentIndex
        for (offset in instanceUrls.indices) {
            val candidateIdx = (currentIndex + offset) % instanceUrls.size
            val candidateBase = instanceUrls[candidateIdx]
            val cooldown = failedUntilMs[candidateBase] ?: 0L
            if (cooldown <= now) {
                chosenIndex = candidateIdx
                break
            }
        }
        currentIndex = chosenIndex

        val base = instanceUrls[currentIndex].trimEnd('/') + "/"
        val existing = cachedService
        if (existing != null && existing.first == base) {
            return existing
        }
        val api = createServiceForBase(base)
        val pair = base to api
        cachedService = pair
        pair
    }

    private fun createServiceForBase(baseWithSlash: String): PipedApiService {
        return Retrofit.Builder()
            .baseUrl(baseWithSlash)
            .client(fastClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(PipedApiService::class.java)
    }

    private suspend fun <T> withFailover(block: suspend (PipedApiService) -> T): T? {
        nextHealthyService(rotate = false)
        val now = System.currentTimeMillis()
        val healthyCount = instanceUrls.count { (failedUntilMs[it] ?: 0L) <= now }
        if (healthyCount == 0) return null

        val attempts = healthyCount.coerceIn(1, 5)
        for (attempt in 0 until attempts) {
            val (base, api) = nextHealthyService(rotate = attempt > 0)
            val rawBase = base.trimEnd('/')
            try {
                return block(api)
            } catch (e: Exception) {
                failedUntilMs[rawBase] = System.currentTimeMillis() + INSTANCE_COOLDOWN_MS
                Log.w("PipedInstanceManager", "Piped $rawBase failed: ${e.message}")
            }
        }
        return null
    }

    fun reportInstanceFailure(sourceTag: String?) {
        val raw = sourceTag?.removePrefix("piped:")?.trimEnd('/') ?: return
        if (raw.isNotBlank()) {
            failedUntilMs[raw] = System.currentTimeMillis() + INSTANCE_COOLDOWN_MS
        }
    }

    suspend fun resolveAudioStream(
        videoId: String,
        quality: AudioQualityOption
    ): ResolvedAudioStream? = withContext(Dispatchers.IO) {
        val cleanId = videoId.removePrefix("ytm_").trim()
        if (cleanId.isBlank()) return@withContext null

        val candidatesBaseUrls = healthyCandidateUrls(limit = 4)
        if (candidatesBaseUrls.isEmpty()) return@withContext null

        val tasks = candidatesBaseUrls.map { rawBase ->
            suspend {
                try {
                    val baseTrimmed = rawBase.trimEnd('/')
                    val baseSlash = "$baseTrimmed/"
                    val api = createServiceForBase(baseSlash)
                    val streams = api.getStreams(cleanId)
                    val candidates = streams.audioStreams
                        .orEmpty()
                        .filter { stream ->
                            val url = stream.url.orEmpty()
                            val mime = stream.mimeType.orEmpty().lowercase()
                            (url.startsWith("http") || url.startsWith("/")) &&
                                stream.videoOnly != true &&
                                mime.startsWith("audio/") &&
                                !isHlsStream(url, mime)
                        }
                    val ordered = orderPipedStreamsByQuality(candidates, quality)
                    val probeTargets = buildList {
                        ordered.take(3).forEach { dto ->
                            val rawUrl = dto.url.orEmpty()
                            val absUrl = if (rawUrl.startsWith("/")) "$baseTrimmed$rawUrl" else rawUrl
                            add(
                                Triple(
                                    normalizeHttpsStreamUrl(absUrl),
                                    dto.mimeType ?: "audio/mp4",
                                    dto.bitrate ?: 128_000
                                ) to false
                            )
                        }
                        val hlsRaw = streams.hls.orEmpty()
                        if (hlsRaw.startsWith("http") || hlsRaw.startsWith("/")) {
                            val absHls = if (hlsRaw.startsWith("/")) "$baseTrimmed$hlsRaw" else hlsRaw
                            add(
                                Triple(
                                    normalizeHttpsStreamUrl(absHls),
                                    "application/x-mpegURL",
                                    128_000
                                ) to true
                            )
                        }
                    }

                    var verified: ResolvedAudioStream? = null
                    for ((target, isHls) in probeTargets) {
                        val (url, rawMime, bitrate) = target
                        val probe = verifyStreamByteRange(
                            client = fastClient,
                            url = url,
                            userAgent = PIPED_UA,
                            isHlsCandidate = isHls
                        )
                        if (probe.isPlayable) {
                            markSuccess(rawBase)
                            verified = ResolvedAudioStream(
                                url = url,
                                mimeType = if (isHls) "application/x-mpegURL" else mergeVerifiedMimeType(rawMime, probe.contentType),
                                bitrateBps = bitrate,
                                userAgent = PIPED_UA,
                                sourceTag = "piped:$rawBase"
                            )
                            break
                        } else {
                            Log.d("PipedInstanceManager", "Piped stream rejected by Range probe on $rawBase: ${probe.failureReason}")
                        }
                    }
                    if (verified == null) {
                        failedUntilMs[rawBase] = System.currentTimeMillis() + INSTANCE_COOLDOWN_MS
                    }
                    verified
                } catch (e: Exception) {
                    failedUntilMs[rawBase] = System.currentTimeMillis() + INSTANCE_COOLDOWN_MS
                    Log.d("PipedInstanceManager", "Piped race $rawBase failed: ${e.message}")
                    null
                }
            }
        }

        raceFirstNonNull(tasks)
    }

    suspend fun searchSongs(query: String): List<PipedSearchItemDto> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        withFailover { api ->
            val items = api.search(query = query, filter = "music_songs").items.orEmpty()
            if (items.isNotEmpty()) items
            else api.search(query = query, filter = "videos").items.orEmpty()
        }.orEmpty()
    }

    suspend fun fetchChannel(channelId: String): PipedChannelResponse? = withContext(Dispatchers.IO) {
        val cleanId = channelId.removePrefix("ytm_artist_")
        if (cleanId.isBlank()) return@withContext null
        withFailover { api -> api.getChannel(cleanId) }
    }

    suspend fun fetchPlaylist(playlistId: String): PipedPlaylistResponse? = withContext(Dispatchers.IO) {
        val cleanId = playlistId.removePrefix("ytm_col_").removePrefix("VL")
        if (cleanId.isBlank()) return@withContext null
        withFailover { api -> api.getPlaylist(cleanId) }
    }

    private fun orderPipedStreamsByQuality(
        streams: List<PipedAudioStreamDto>,
        quality: AudioQualityOption
    ): List<PipedAudioStreamDto> {
        if (streams.isEmpty()) return emptyList()
        val sortedByBitrate = streams.sortedBy { it.bitrate ?: 0 }
        return when (quality) {
            AudioQualityOption.LOW -> {
                val preferred = sortedByBitrate.lastOrNull { (it.bitrate ?: 0) <= 75_000 }
                    ?: sortedByBitrate.first()
                listOf(preferred) + sortedByBitrate.filter { it !== preferred }
            }
            AudioQualityOption.NORMAL -> {
                val target = 128_000
                streams.sortedBy { stream ->
                    val diff = abs((stream.bitrate ?: target) - target)
                    val m4aBonus = if (stream.mimeType?.contains("mp4", true) == true) -5_000 else 0
                    diff + m4aBonus
                }
            }
            AudioQualityOption.HIGH, AudioQualityOption.LOSSLESS -> {
                val maxBitrate = sortedByBitrate.lastOrNull()?.bitrate ?: 0
                val bestM4a = streams
                    .filter { it.mimeType?.contains("mp4", true) == true }
                    .maxByOrNull { it.bitrate ?: 0 }
                val primary = if (bestM4a != null && (bestM4a.bitrate ?: 0) >= (maxBitrate * 0.72f)) {
                    bestM4a
                } else {
                    sortedByBitrate.last()
                }
                listOf(primary) + sortedByBitrate.reversed().filter { it !== primary }
            }
        }
    }

    private fun discoverInstances(): List<String> {
        val discovered = runCatching {
            val req = Request.Builder()
                .url(PIPED_INSTANCES_DIRECTORY_URL)
                .header("User-Agent", "SONARA/1.0 Android")
                .get()
                .build()
            fastClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string()
                if (resp.isSuccessful && !body.isNullOrBlank()) {
                    val listType = Types.newParameterizedType(List::class.java, PipedInstanceDto::class.java)
                    val adapter = moshi.adapter<List<PipedInstanceDto>>(listType)
                    val parsed = adapter.fromJson(body).orEmpty()
                    parsed.asSequence()
                        .filter { it.upToDate != false }
                        .mapNotNull { it.apiUrl?.trimEnd('/') }
                        .filter { it.startsWith("https://") }
                        .distinct()
                        .take(8)
                        .toList()
                } else {
                    emptyList()
                }
            }
        }.getOrDefault(emptyList())

        return (discovered + FALLBACK_INSTANCES).distinct()
    }

    companion object {
        private const val INSTANCE_COOLDOWN_MS = 5 * 60 * 1000L
        private const val PIPED_UA = "Mozilla/5.0 (Android 14; Mobile) AppleWebKit/537.36"
        private const val PIPED_INSTANCES_DIRECTORY_URL = "https://piped-instances.kavin.rocks/"
        private val FALLBACK_INSTANCES = listOf(
            "https://pipedapi.kavin.rocks",
            "https://api.piped.private.coffee",
            "https://pipedapi.adminforge.de",
            "https://pipedapi.darkness.services",
            "https://pipedapi.ducks.party",
            "https://pipedapi.tokhmi.xyz"
        )
    }
}

package com.example.data.remote

import android.util.Log
import com.example.R
import com.example.model.ArtworkUrlHelper
import com.example.model.AudioQualityOption
import com.example.model.MoodFilter
import com.example.model.TrackItem
import com.example.model.TrackSourceKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class InvidiousClient(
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

    private val mutex = Mutex()
    private var instances: List<String> = emptyList()
    private var activeIndex = 0
    private val failedUntilMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private suspend fun nextInstances(): List<String> = mutex.withLock {
        if (instances.isEmpty()) {
            instances = discoverInstances()
            activeIndex = 0
        }
        val now = System.currentTimeMillis()
        val size = instances.size
        List(size) { offset -> instances[(activeIndex + offset) % size] }
            .filter { (failedUntilMs[it] ?: 0L) <= now }
    }

    private suspend fun markSuccess(url: String) = mutex.withLock {
        failedUntilMs.remove(url)
        val idx = instances.indexOf(url)
        if (idx >= 0) activeIndex = idx
    }

    fun reportInstanceFailure(sourceTag: String?) {
        val raw = sourceTag?.removePrefix("invidious:")?.trimEnd('/') ?: return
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

        val candidates = nextInstances().take(4)
        if (candidates.isEmpty()) return@withContext null

        val tasks = candidates.map { baseUrl ->
            suspend {
                val stream = fetchVideoStreamFromInstance(baseUrl, cleanId, quality)
                if (stream != null) {
                    markSuccess(baseUrl)
                    stream
                } else {
                    failedUntilMs[baseUrl] = System.currentTimeMillis() + INSTANCE_COOLDOWN_MS
                    null
                }
            }
        }
        raceFirstNonNull(tasks)
    }

    suspend fun searchSongs(query: String): List<TrackItem> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")

        val candidates = nextInstances().take(4)
        for (baseUrl in candidates) {
            val results = runCatching {
                val req = Request.Builder()
                    .url("$baseUrl/api/v1/search?q=$encoded&type=video")
                    .header("User-Agent", INVIDIOUS_UA)
                    .get()
                    .build()
                fastClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val body = resp.body?.string() ?: return@use emptyList()
                    val arr = JSONArray(body)
                    val list = mutableListOf<TrackItem>()
                    for (i in 0 until minOf(arr.length(), 20)) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val vid = obj.optString("videoId")
                        val title = obj.optString("title")
                        if (vid.isBlank() || title.isBlank()) continue
                        val author = obj.optString("author").ifBlank { "Global Artist" }
                        val dur = obj.optInt("lengthSeconds", 210).coerceAtLeast(1)
                        val mins = dur / 60
                        val secs = dur % 60
                        val thumb = extractBestInvidiousThumb(obj.optJSONArray("videoThumbnails"))
                        val authorId = obj.optString("authorId").takeIf { it.startsWith("UC") }
                        list.add(
                            TrackItem(
                                id = "ytm_$vid",
                                title = title,
                                titleAr = title,
                                artist = author,
                                artistAr = author,
                                albumTitle = "Global Hits",
                                durationSeconds = dur,
                                durationLabel = "$mins:${secs.toString().padStart(2, '0')}",
                                artworkRes = R.drawable.art_cover_blinding_lights,
                                artworkUrl = thumb,
                                streamUrl = null,
                                artistId = authorId?.let { "ytm_artist_$it" } ?: "art_aether_vox",
                                sourceKind = TrackSourceKind.ONLINE,
                                playCountLabel = "Global Chart",
                                fileSizeMb = ((dur * 160_000f) / (8f * 1024f * 1024f)).coerceAtLeast(2.4f),
                                mood = MoodFilter.ALL,
                                categoryId = "pop"
                            )
                        )
                    }
                    list
                }
            }.getOrDefault(emptyList())

            if (results.isNotEmpty()) {
                markSuccess(baseUrl)
                return@withContext results
            }
        }
        emptyList()
    }

    private suspend fun fetchVideoStreamFromInstance(
        baseUrl: String,
        videoId: String,
        quality: AudioQualityOption
    ): ResolvedAudioStream? {
        val safeBase = normalizeHttpsStreamUrl(baseUrl).trimEnd('/')
        val parsed = runCatching {
            val req = Request.Builder()
                .url("$safeBase/api/v1/videos/$videoId?local=true")
                .header("User-Agent", INVIDIOUS_UA)
                .get()
                .build()
            fastClient.executeCancellable(req).use { resp ->
                if (!resp.isSuccessful) return@use emptyList<StreamCandidate>() to null
                val body = resp.body?.string() ?: return@use emptyList<StreamCandidate>() to null
                if (!body.trimStart().startsWith("{")) return@use emptyList<StreamCandidate>() to null
                val root = JSONObject(body)

                val adaptive = root.optJSONArray("adaptiveFormats")
                val audioCandidates = mutableListOf<StreamCandidate>()
                if (adaptive != null) {
                    for (i in 0 until adaptive.length()) {
                        val fmt = adaptive.optJSONObject(i) ?: continue
                        val type = fmt.optString("type")
                        val rawUrl = fmt.optString("url")
                        if (type.startsWith("audio/", ignoreCase = true) && rawUrl.isNotBlank() && !isHlsStream(rawUrl, type)) {
                            val resolvedUrl = normalizeUrl(safeBase, rawUrl)
                            val bitrate = fmt.optString("bitrate").toIntOrNull()
                                ?: fmt.optInt("bitrate", 128_000)
                            audioCandidates.add(
                                StreamCandidate(
                                    url = resolvedUrl,
                                    mimeType = type.substringBefore(";").trim(),
                                    bitrateBps = bitrate
                                )
                            )
                        }
                    }
                }

                // Fallback to muxed formatStreams if adaptive audio formats unavailable
                if (audioCandidates.isEmpty()) {
                    val formatStreams = root.optJSONArray("formatStreams")
                    if (formatStreams != null) {
                        for (i in 0 until formatStreams.length()) {
                            val fmt = formatStreams.optJSONObject(i) ?: continue
                            val rawUrl = fmt.optString("url")
                            val type = fmt.optString("type").ifBlank { "video/mp4" }
                            if (rawUrl.isNotBlank() && !isHlsStream(rawUrl, type)) {
                                audioCandidates.add(
                                    StreamCandidate(
                                        url = normalizeUrl(safeBase, rawUrl),
                                        mimeType = type.substringBefore(";").trim(),
                                        bitrateBps = 128_000
                                    )
                                )
                            }
                        }
                    }
                }

                val hlsRaw = root.optString("hlsUrl").takeIf { it.isNotBlank() }?.let {
                    normalizeUrl(safeBase, it)
                }
                audioCandidates to hlsRaw
            }
        }.onFailure {
            Log.d("InvidiousClient", "$safeBase /videos failed for $videoId: ${it.message}")
        }.getOrDefault(emptyList<StreamCandidate>() to null)

        val orderedRaw = orderByQuality(parsed.first, quality)
        val probeCandidates = buildInvidiousProxiedCandidates(
            baseUrl = safeBase,
            videoId = videoId,
            orderedRawCandidates = orderedRaw,
            hlsUrl = parsed.second
        )

        for (candidate in probeCandidates.take(5)) {
            val isHls = isHlsStream(candidate.url, candidate.mimeType)
            val probe = verifyStreamByteRange(
                client = fastClient,
                url = candidate.url,
                userAgent = INVIDIOUS_UA,
                isHlsCandidate = isHls
            )
            if (probe.isPlayable) {
                val effectiveMime = if (isHls) {
                    "application/x-mpegURL"
                } else {
                    mergeVerifiedMimeType(candidate.mimeType, probe.contentType)
                }
                return ResolvedAudioStream(
                    url = normalizeHttpsStreamUrl(candidate.url),
                    mimeType = effectiveMime,
                    bitrateBps = candidate.bitrateBps,
                    userAgent = INVIDIOUS_UA,
                    sourceTag = "invidious:$safeBase"
                )
            } else {
                Log.d(
                    "InvidiousClient",
                    "$safeBase stream rejected by Range probe for $videoId: ${probe.failureReason}"
                )
            }
        }
        return null
    }

    internal data class StreamCandidate(
        val url: String,
        val mimeType: String,
        val bitrateBps: Int
    )

    private fun orderByQuality(
        candidates: List<StreamCandidate>,
        quality: AudioQualityOption
    ): List<StreamCandidate> {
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
                    val diff = abs(c.bitrateBps - target)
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
                listOf(primary) + sorted.reversed().filter { it !== primary }
            }
        }
    }

    private fun normalizeUrl(baseUrl: String, rawUrl: String): String {
        val safeBase = normalizeHttpsStreamUrl(baseUrl).trimEnd('/')
        val combined = when {
            rawUrl.startsWith("http://") || rawUrl.startsWith("https://") -> rawUrl
            rawUrl.startsWith("//") -> "https:$rawUrl"
            rawUrl.startsWith("/") -> "$safeBase$rawUrl"
            else -> "$safeBase/$rawUrl"
        }
        return normalizeHttpsStreamUrl(combined)
    }

    private fun extractBestInvidiousThumb(arr: JSONArray?): String? {
        if (arr == null) return null
        var bestUrl: String? = null
        var bestW = -1
        for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i) ?: continue
            val url = t.optString("url")
            val w = t.optInt("width", 0)
            if (url.startsWith("http") && w >= bestW) {
                bestW = w
                bestUrl = url
            }
        }
        return ArtworkUrlHelper.normalizeArtworkUrl(bestUrl)
    }

    private fun discoverInstances(): List<String> {
        val discovered = runCatching {
            val req = Request.Builder()
                .url(INVIDIOUS_INSTANCES_URL)
                .header("User-Agent", INVIDIOUS_UA)
                .get()
                .build()
            fastClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string() ?: return@use emptyList()
                val arr = JSONArray(body)
                val urls = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val pair = arr.optJSONArray(i) ?: continue
                    val meta = pair.optJSONObject(1) ?: continue
                    val apiEnabled = meta.optBoolean("api", false)
                    val uri = meta.optString("uri").trimEnd('/')
                    if (apiEnabled && uri.startsWith("https://")) {
                        urls.add(uri)
                        if (urls.size >= 8) break
                    }
                }
                urls
            }
        }.getOrDefault(emptyList())

        return (discovered + FALLBACK_INSTANCES).distinct()
    }

    companion object {
        private const val INSTANCE_COOLDOWN_MS = 5 * 60 * 1000L
        private const val INVIDIOUS_INSTANCES_URL = "https://api.invidious.io/instances.json?sort_by=health"
        private const val INVIDIOUS_UA = "SONARA/1.0 Android"
        private val FALLBACK_INSTANCES = listOf(
            "https://inv.nadeko.net",
            "https://yewtu.be",
            "https://invidious.nerdvpn.de",
            "https://invidious.privacyredirect.com",
            "https://iv.datura.network",
            "https://invidious.fdn.fr"
        )

        internal fun buildInvidiousProxiedCandidates(
            baseUrl: String,
            videoId: String,
            orderedRawCandidates: List<StreamCandidate>,
            hlsUrl: String?
        ): List<StreamCandidate> {
            val safeBase = normalizeHttpsStreamUrl(baseUrl).trimEnd('/')
            val encodedId = URLEncoder.encode(videoId, "UTF-8")
            val out = mutableListOf<StreamCandidate>()
            val directFallback = mutableListOf<StreamCandidate>()

            fun appendLocalParamIfMissing(url: String): String {
                return if (url.contains("local=true", ignoreCase = true)) {
                    url
                } else {
                    val sep = if (url.contains("?")) "&" else "?"
                    "${url}${sep}local=true"
                }
            }

            orderedRawCandidates.forEach { c ->
                val lower = c.url.lowercase()
                if (lower.contains("googlevideo.com")) {
                    val query = c.url.substringAfter("?", "")
                    if (query.isNotBlank()) {
                        out.add(
                            c.copy(url = appendLocalParamIfMissing("$safeBase/videoplayback?$query"))
                        )
                    }
                    directFallback.add(c)
                } else {
                    val proxied = if (lower.contains("/videoplayback")) {
                        appendLocalParamIfMissing(c.url)
                    } else {
                        c.url
                    }
                    out.add(c.copy(url = proxied))
                }
            }

            // Direct Invidious proxy stream endpoints bypass 4G PO-Token / googlevideo 403 blocks
            out.add(
                StreamCandidate(
                    url = "$safeBase/latest_version?id=$encodedId&itag=140&local=true",
                    mimeType = "audio/mp4",
                    bitrateBps = 128_000
                )
            )
            out.add(
                StreamCandidate(
                    url = "$safeBase/latest_version?id=$encodedId&itag=251&local=true",
                    mimeType = "audio/webm",
                    bitrateBps = 160_000
                )
            )
            out.add(
                StreamCandidate(
                    url = "$safeBase/latest_version?id=$encodedId&itag=18&local=true",
                    mimeType = "video/mp4",
                    bitrateBps = 96_000
                )
            )

            if (!hlsUrl.isNullOrBlank()) {
                out.add(
                    StreamCandidate(
                        url = normalizeHttpsStreamUrl(hlsUrl),
                        mimeType = "application/x-mpegURL",
                        bitrateBps = 128_000
                    )
                )
            }

            out.addAll(directFallback)
            return out.distinctBy { it.url }
        }
    }
}

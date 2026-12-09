package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

data class ResolvedAudioStream(
    val url: String,
    val mimeType: String,
    val bitrateBps: Int,
    val userAgent: String? = null,
    val sourceTag: String? = null,
    val fetchedAtMs: Long = System.currentTimeMillis()
)

fun normalizeHttpsStreamUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    return when {
        trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
        trimmed.startsWith("//") -> "https:$trimmed"
        else -> trimmed
    }
}

fun isHlsStream(url: String?, mimeType: String?): Boolean {
    val u = url?.lowercase().orEmpty()
    val m = mimeType?.lowercase().orEmpty()
    return u.contains(".m3u8") ||
        m.contains("mpegurl") ||
        m == "application/vnd.apple.mpegurl" ||
        m == "application/x-mpegurl"
}

@JsonClass(generateAdapter = true)
data class PipedInstanceDto(
    val name: String? = null,
    @Json(name = "api_url") val apiUrl: String? = null,
    @Json(name = "up_to_date") val upToDate: Boolean? = null,
    val locations: String? = null
)

@JsonClass(generateAdapter = true)
data class PipedAudioStreamDto(
    val url: String? = null,
    val format: String? = null,
    val quality: String? = null,
    val mimeType: String? = null,
    val codec: String? = null,
    val bitrate: Int? = null,
    val videoOnly: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class PipedStreamsResponse(
    val title: String? = null,
    val uploader: String? = null,
    val uploaderUrl: String? = null,
    val thumbnailUrl: String? = null,
    val duration: Int? = null,
    val hls: String? = null,
    val audioStreams: List<PipedAudioStreamDto>? = null
)

@JsonClass(generateAdapter = true)
data class PipedSearchItemDto(
    val url: String? = null,
    val type: String? = null,
    val title: String? = null,
    val name: String? = null,
    val uploaderName: String? = null,
    val uploaderUrl: String? = null,
    val thumbnail: String? = null,
    val duration: Long? = null,
    val subscribers: Long? = null,
    val videos: Int? = null
)

@JsonClass(generateAdapter = true)
data class PipedSearchResponse(
    val items: List<PipedSearchItemDto>? = null
)

@JsonClass(generateAdapter = true)
data class PipedChannelResponse(
    val id: String? = null,
    val name: String? = null,
    val avatarUrl: String? = null,
    val subscriberCount: Long? = null,
    val verified: Boolean? = null,
    val relatedStreams: List<PipedSearchItemDto>? = null
)

@JsonClass(generateAdapter = true)
data class PipedPlaylistResponse(
    val name: String? = null,
    val thumbnailUrl: String? = null,
    val uploader: String? = null,
    val relatedStreams: List<PipedSearchItemDto>? = null
)

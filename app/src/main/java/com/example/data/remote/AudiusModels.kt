package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AudiusHostDirectoryResponse(
    val data: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AudiusArtworkDto(
    @Json(name = "150x150") val size150: String? = null,
    @Json(name = "480x480") val size480: String? = null,
    @Json(name = "1000x1000") val size1000: String? = null
) {
    fun bestUrl(): String? = size480 ?: size1000 ?: size150
}

@JsonClass(generateAdapter = true)
data class AudiusUserDto(
    val id: String = "",
    val name: String = "",
    val handle: String = "",
    @Json(name = "is_verified") val isVerified: Boolean = false,
    @Json(name = "follower_count") val followerCount: Long = 0L,
    @Json(name = "track_count") val trackCount: Int = 0,
    @Json(name = "profile_picture") val profilePicture: AudiusArtworkDto? = null
)

@JsonClass(generateAdapter = true)
data class AudiusTrackDto(
    val id: String = "",
    val title: String = "",
    val duration: Int = 0,
    val genre: String? = null,
    val mood: String? = null,
    @Json(name = "play_count") val playCount: Long = 0L,
    val artwork: AudiusArtworkDto? = null,
    val user: AudiusUserDto? = null
)

@JsonClass(generateAdapter = true)
data class AudiusPlaylistDto(
    val id: String = "",
    @Json(name = "playlist_name") val playlistName: String = "",
    @Json(name = "is_album") val isAlbum: Boolean = false,
    @Json(name = "track_count") val trackCount: Int = 0,
    val artwork: AudiusArtworkDto? = null,
    val user: AudiusUserDto? = null,
    val tracks: List<AudiusTrackDto>? = null
)

@JsonClass(generateAdapter = true)
data class AudiusTrackListResponse(
    val data: List<AudiusTrackDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AudiusUserResponse(
    val data: AudiusUserDto? = null
)

@JsonClass(generateAdapter = true)
data class AudiusUserListResponse(
    val data: List<AudiusUserDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AudiusPlaylistListResponse(
    val data: List<AudiusPlaylistDto> = emptyList()
)

package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "liked_tracks")
data class LikedTrackEntity(
    @PrimaryKey val trackId: String,
    val title: String,
    val artist: String,
    val albumTitle: String,
    val durationSeconds: Int,
    val durationLabel: String,
    val artworkUrl: String?,
    val streamUrl: String?,
    val artistId: String,
    val likedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"]
)
data class PlaylistTrackCrossRef(
    val playlistId: String,
    val trackId: String,
    val position: Int,
    val title: String,
    val artist: String,
    val albumTitle: String,
    val durationSeconds: Int,
    val durationLabel: String,
    val artworkUrl: String?,
    val streamUrl: String?,
    val artistId: String
)

@Entity(tableName = "followed_artists")
data class FollowedArtistEntity(
    @PrimaryKey val artistId: String,
    val name: String,
    val artworkUrl: String?,
    val monthlyListenersLabel: String,
    val followedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recent_searches")
data class RecentSearchEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "queue_items")
data class QueueItemEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val position: Int,
    val trackId: String,
    val title: String,
    val artist: String,
    val albumTitle: String,
    val durationSeconds: Int,
    val durationLabel: String,
    val artworkUrl: String?,
    val streamUrl: String?,
    val localFilePath: String?,
    val artistId: String,
    val sourceKind: String
)

@Entity(tableName = "downloaded_tracks")
data class DownloadEntity(
    @PrimaryKey val trackId: String,
    val title: String,
    val artist: String,
    val albumTitle: String,
    val durationSeconds: Int,
    val durationLabel: String,
    val artworkUrl: String?,
    val remoteStreamUrl: String,
    val localFilePath: String?,
    val fileSizeMb: Float,
    val progress: Float,
    val status: String,
    val updatedAt: Long = System.currentTimeMillis()
)

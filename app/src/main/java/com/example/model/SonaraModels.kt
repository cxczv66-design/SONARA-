package com.example.model

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable

enum class MiniPlayerMode {
    ACTIVE_EXPANDED,
    COMPACT_SCROLL,
    DOCKED_ABOVE_NAV
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

enum class AudioQualityOption(val labelKey: String) {
    LOW("Low"),
    NORMAL("Normal"),
    HIGH("High"),
    LOSSLESS("Lossless")
}

enum class MoodFilter {
    ALL,
    CHILL,
    FOCUS,
    NIGHT_DRIVE
}

enum class SearchFilterPill {
    ALL,
    SONGS,
    ALBUMS,
    ARTISTS
}

enum class LibraryFilter {
    ALL,
    PLAYLISTS,
    ARTISTS,
    ALBUMS,
    DOWNLOADS,
    DEVICE_AUDIO
}

enum class DownloadsFilter {
    ALL,
    SONGS,
    ALBUMS,
    PLAYLISTS,
    DEVICE_LOCAL
}

enum class TrackSourceKind {
    ONLINE,
    DOWNLOADED,
    DEVICE_LOCAL
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED
}

enum class CategoryWaveStyle {
    DUAL_WAVE,
    RIPPLE_RINGS,
    EQUALIZER_SPARK,
    NEON_CURVE,
    PULSE_SLANT,
    RESONANCE_ORB
}

@Immutable
data class UserProfile(
    val displayName: String = "Alex Mercer",
    val email: String = "alex@sonara.audio",
    val avatarUrl: String? = null,
    val isGuest: Boolean = true,
    val isSignedInWithGoogle: Boolean = false
)

@Immutable
data class TrackItem(
    val id: String,
    val title: String,
    val titleAr: String,
    val artist: String,
    val artistAr: String,
    val albumTitle: String,
    val durationSeconds: Int,
    val durationLabel: String,
    @DrawableRes val artworkRes: Int,
    val artworkUrl: String? = null,
    val streamUrl: String? = null,
    val localFilePath: String? = null,
    val artistId: String = "art_aether_vox",
    val sourceKind: TrackSourceKind = TrackSourceKind.ONLINE,
    val isLiked: Boolean = false,
    val playCountLabel: String = "12,408,900",
    val fileSizeMb: Float = 9.4f,
    val isDownloaded: Boolean = false,
    val downloadProgress: Float? = null,
    val mood: MoodFilter = MoodFilter.NIGHT_DRIVE,
    val categoryId: String = "electronic"
)

@Immutable
data class FeaturedCarouselCard(
    val id: String,
    val title: String,
    val subtitle: String,
    @DrawableRes val artworkRes: Int,
    val artworkUrl: String? = null,
    val trackId: String,
    val mood: MoodFilter
)

@Immutable
data class JumpBackItem(
    val id: String,
    val title: String,
    val titleAr: String,
    @DrawableRes val artworkRes: Int,
    val artworkUrl: String? = null,
    val collectionId: String
)

@Immutable
data class SearchCategory(
    val id: String,
    val titleEn: String,
    val titleAr: String,
    val waveStyle: CategoryWaveStyle
)

@Immutable
data class CollectionDetail(
    val id: String,
    val title: String,
    val titleAr: String,
    val isPlaylist: Boolean,
    val metadataLabel: String,
    val metadataLabelAr: String,
    @DrawableRes val artworkRes: Int,
    val artworkUrl: String? = null,
    val tracks: List<TrackItem>,
    val isLiked: Boolean = true,
    val isDownloaded: Boolean = false
)

@Immutable
data class ArtistAlbumSummary(
    val id: String,
    val title: String,
    val year: Int,
    val songCount: Int,
    @DrawableRes val artworkRes: Int,
    val artworkUrl: String? = null,
    val collectionId: String,
    val releaseType: String = "Album"
)

@Immutable
data class ArtistDetail(
    val id: String,
    val name: String,
    val nameAr: String,
    val monthlyListenersLabel: String,
    val monthlyListenersLabelAr: String,
    val isVerified: Boolean,
    @DrawableRes val portraitRes: Int,
    val portraitUrl: String? = null,
    val popularTracks: List<TrackItem>,
    val albums: List<ArtistAlbumSummary>,
    val isFollowing: Boolean = false,
    val singles: List<ArtistAlbumSummary> = emptyList(),
    val allSongsBrowseId: String? = null,
    val allSongsParams: String? = null
)

@Immutable
sealed interface SearchTopResult {
    @Immutable
    data class Track(val track: TrackItem) : SearchTopResult

    @Immutable
    data class Artist(val artist: ArtistDetail) : SearchTopResult

    @Immutable
    data class Collection(val collection: CollectionDetail) : SearchTopResult
}

enum class LibraryItemKind {
    PLAYLIST,
    ALBUM,
    ARTIST,
    DEVICE_AUDIO
}

@Immutable
data class LibraryEntry(
    val id: String,
    val title: String,
    val titleAr: String,
    val subtitle: String,
    val subtitleAr: String,
    val kind: LibraryItemKind,
    @DrawableRes val artworkRes: Int,
    val artworkUrl: String? = null,
    val targetId: String,
    val showPlayIcon: Boolean = false
)

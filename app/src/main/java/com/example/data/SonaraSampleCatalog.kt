package com.example.data

import com.example.R
import com.example.model.ArtistAlbumSummary
import com.example.model.ArtistDetail
import com.example.model.CategoryWaveStyle
import com.example.model.CollectionDetail
import com.example.model.FeaturedCarouselCard
import com.example.model.JumpBackItem
import com.example.model.LibraryEntry
import com.example.model.LibraryItemKind
import com.example.model.MoodFilter
import com.example.model.SearchCategory
import com.example.model.TrackItem

object SonaraSampleCatalog {

    val allTracks: List<TrackItem> = listOf(
        TrackItem(
            id = "t_after_hours",
            title = "After Hours",
            titleAr = "ساعات متأخرة",
            artist = "The Weeknd",
            artistAr = "ذا ويكند",
            albumTitle = "Midnight Resonance",
            durationSeconds = 361,
            durationLabel = "6:01",
            artworkRes = R.drawable.art_cover_after_hours,
            isLiked = false,
            playCountLabel = "31,940,112",
            fileSizeMb = 12.1f,
            isDownloaded = true,
            mood = MoodFilter.NIGHT_DRIVE,
            categoryId = "electronic"
        ),
        TrackItem(
            id = "t_blinding_lights",
            title = "Blinding Lights",
            titleAr = "أضواء مبهرة",
            artist = "The Weeknd",
            artistAr = "ذا ويكند",
            albumTitle = "Midnight Resonance",
            durationSeconds = 200,
            durationLabel = "3:20",
            artworkRes = R.drawable.art_cover_blinding_lights,
            isLiked = true,
            playCountLabel = "48,210,840",
            fileSizeMb = 9.4f,
            isDownloaded = true,
            mood = MoodFilter.NIGHT_DRIVE,
            categoryId = "pop"
        ),
        TrackItem(
            id = "t_save_your_tears",
            title = "Save Your Tears",
            titleAr = "وفّر دموعك",
            artist = "The Weeknd",
            artistAr = "ذا ويكند",
            albumTitle = "Midnight Resonance",
            durationSeconds = 215,
            durationLabel = "3:35",
            artworkRes = R.drawable.art_cover_after_hours,
            isLiked = true,
            playCountLabel = "29,411,300",
            fileSizeMb = 9.8f,
            isDownloaded = false,
            mood = MoodFilter.CHILL,
            categoryId = "pop"
        ),
        TrackItem(
            id = "t_in_your_eyes",
            title = "In Your Eyes",
            titleAr = "في عينيك",
            artist = "The Weeknd",
            artistAr = "ذا ويكند",
            albumTitle = "Midnight Resonance",
            durationSeconds = 237,
            durationLabel = "3:57",
            artworkRes = R.drawable.art_cover_after_hours,
            isLiked = false,
            playCountLabel = "22,190,450",
            fileSizeMb = 10.3f,
            isDownloaded = false,
            mood = MoodFilter.NIGHT_DRIVE,
            categoryId = "electronic"
        ),
        TrackItem(
            id = "t_faith",
            title = "Faith",
            titleAr = "إيمان",
            artist = "The Weeknd",
            artistAr = "ذا ويكند",
            albumTitle = "Midnight Resonance",
            durationSeconds = 283,
            durationLabel = "4:43",
            artworkRes = R.drawable.art_cover_after_hours,
            isLiked = false,
            playCountLabel = "17,842,100",
            fileSizeMb = 11.4f,
            isDownloaded = false,
            mood = MoodFilter.FOCUS,
            categoryId = "ambient"
        ),
        TrackItem(
            id = "t_midnight_city",
            title = "Midnight City",
            titleAr = "مدينة منتصف الليل",
            artist = "M83",
            artistAr = "إم 83",
            albumTitle = "Hurry Up, We're Dreaming",
            durationSeconds = 243,
            durationLabel = "4:03",
            artworkRes = R.drawable.art_cover_midnight_city,
            isLiked = true,
            playCountLabel = "34,102,510",
            fileSizeMb = 9.9f,
            isDownloaded = true,
            mood = MoodFilter.NIGHT_DRIVE,
            categoryId = "electronic"
        ),
        TrackItem(
            id = "t_starboy",
            title = "Starboy",
            titleAr = "ستار بوي",
            artist = "The Weeknd",
            artistAr = "ذا ويكند",
            albumTitle = "Starboy",
            durationSeconds = 230,
            durationLabel = "3:50",
            artworkRes = R.drawable.art_cover_starboy,
            isLiked = true,
            playCountLabel = "40,910,320",
            fileSizeMb = 9.7f,
            isDownloaded = true,
            mood = MoodFilter.NIGHT_DRIVE,
            categoryId = "hiphop"
        ),
        TrackItem(
            id = "t_nightcall",
            title = "Nightcall",
            titleAr = "نداء الليل",
            artist = "Kavinsky",
            artistAr = "كافينسكي",
            albumTitle = "OutRun",
            durationSeconds = 258,
            durationLabel = "4:18",
            artworkRes = R.drawable.art_cover_nightcall,
            isLiked = false,
            playCountLabel = "26,440,190",
            fileSizeMb = 10.5f,
            isDownloaded = false,
            mood = MoodFilter.NIGHT_DRIVE,
            categoryId = "electronic"
        ),
        TrackItem(
            id = "t_neon_echoes",
            title = "Neon Echoes",
            titleAr = "أصداء النيون",
            artist = "Aether Vox",
            artistAr = "إيثر فوكس",
            albumTitle = "Neon Horizon",
            durationSeconds = 225,
            durationLabel = "3:45",
            artworkRes = R.drawable.art_cover_neon_echoes,
            isLiked = true,
            playCountLabel = "24,812,401",
            fileSizeMb = 11.2f,
            isDownloaded = true,
            mood = MoodFilter.FOCUS,
            categoryId = "electronic"
        ),
        TrackItem(
            id = "t_vortex_of_sound",
            title = "Vortex of Sound",
            titleAr = "دوامة الصوت",
            artist = "Aether Vox",
            artistAr = "إيثر فوكس",
            albumTitle = "Neon Horizon",
            durationSeconds = 252,
            durationLabel = "4:12",
            artworkRes = R.drawable.art_cover_vortex,
            isLiked = false,
            playCountLabel = "18,504,229",
            fileSizeMb = 10.6f,
            isDownloaded = false,
            mood = MoodFilter.NIGHT_DRIVE,
            categoryId = "workout"
        ),
        TrackItem(
            id = "t_midnight_pulse",
            title = "Midnight Pulse",
            titleAr = "نبض منتصف الليل",
            artist = "Aether Vox",
            artistAr = "إيثر فوكس",
            albumTitle = "Crimson Echoes",
            durationSeconds = 238,
            durationLabel = "3:58",
            artworkRes = R.drawable.art_cover_midnight_pulse,
            isLiked = false,
            playCountLabel = "14,291,080",
            fileSizeMb = 9.5f,
            isDownloaded = false,
            mood = MoodFilter.CHILL,
            categoryId = "ambient"
        ),
        TrackItem(
            id = "t_lumina_drift",
            title = "Lumina",
            titleAr = "لومينا",
            artist = "Lumina",
            artistAr = "لومينا",
            albumTitle = "Glass Horizon",
            durationSeconds = 204,
            durationLabel = "3:24",
            artworkRes = R.drawable.art_artist_lumina,
            isLiked = true,
            playCountLabel = "11,203,800",
            fileSizeMb = 8.7f,
            isDownloaded = false,
            downloadProgress = 0.68f,
            mood = MoodFilter.CHILL,
            categoryId = "focus"
        ),
        TrackItem(
            id = "t_summer_synths",
            title = "Summer Synths",
            titleAr = "سينث الصيف",
            artist = "Neon Eclipse",
            artistAr = "نيون إكليبس",
            albumTitle = "Summer Synths",
            durationSeconds = 212,
            durationLabel = "3:32",
            artworkRes = R.drawable.art_cover_summer_synths,
            isLiked = true,
            playCountLabel = "9,814,210",
            fileSizeMb = 8.9f,
            isDownloaded = true,
            mood = MoodFilter.CHILL,
            categoryId = "electronic"
        )
    )

    val featuredCarousel: List<FeaturedCarouselCard> = listOf(
        FeaturedCarouselCard(
            id = "fc_1",
            title = "NEON PULSE",
            subtitle = "Beris Waves",
            artworkRes = R.drawable.art_cover_midnight_pulse,
            trackId = "t_midnight_pulse",
            mood = MoodFilter.FOCUS
        ),
        FeaturedCarouselCard(
            id = "fc_2",
            title = "NIGHT RUNNER",
            subtitle = "Le La Lulca",
            artworkRes = R.drawable.art_carousel_night_runner,
            trackId = "t_nightcall",
            mood = MoodFilter.NIGHT_DRIVE
        ),
        FeaturedCarouselCard(
            id = "fc_3",
            title = "ECLIPSE",
            subtitle = "Sonara Waves",
            artworkRes = R.drawable.art_carousel_eclipse,
            trackId = "t_blinding_lights",
            mood = MoodFilter.NIGHT_DRIVE
        ),
        FeaturedCarouselCard(
            id = "fc_4",
            title = "AFTER HOURS",
            subtitle = "Crimson Echoes",
            artworkRes = R.drawable.art_carousel_after_hours,
            trackId = "t_after_hours",
            mood = MoodFilter.CHILL
        ),
        FeaturedCarouselCard(
            id = "fc_5",
            title = "BLUE",
            subtitle = "Lumina",
            artworkRes = R.drawable.art_artist_lumina,
            trackId = "t_lumina_drift",
            mood = MoodFilter.CHILL
        )
    )

    val jumpBackItems: List<JumpBackItem> = listOf(
        JumpBackItem(
            id = "jb_1",
            title = "Late Night Drive",
            titleAr = "قيادة ليلية",
            artworkRes = R.drawable.art_cover_late_night_drive,
            collectionId = "col_midnight_resonance"
        ),
        JumpBackItem(
            id = "jb_2",
            title = "Synthwave Chill",
            titleAr = "سينث ويف هادئ",
            artworkRes = R.drawable.art_cover_synthwave_chill,
            collectionId = "col_summer_synths"
        ),
        JumpBackItem(
            id = "jb_3",
            title = "Lo-Fi Beats",
            titleAr = "إيقاعات لو فاي",
            artworkRes = R.drawable.art_cover_lofi_beats,
            collectionId = "col_neon_horizon"
        )
    )

    val searchCategories: List<SearchCategory> = listOf(
        SearchCategory("electronic", "Electronic", "إلكترونيك", CategoryWaveStyle.DUAL_WAVE),
        SearchCategory("ambient", "Ambient", "موسيقى هادئة", CategoryWaveStyle.RIPPLE_RINGS),
        SearchCategory("hiphop", "Hip-Hop", "هيب هوب", CategoryWaveStyle.EQUALIZER_SPARK),
        SearchCategory("pop", "Pop", "بوب", CategoryWaveStyle.NEON_CURVE),
        SearchCategory("workout", "Workout", "تمارين", CategoryWaveStyle.PULSE_SLANT),
        SearchCategory("focus", "Focus", "تركيز", CategoryWaveStyle.RESONANCE_ORB)
    )

    val collections: List<CollectionDetail> = listOf(
        CollectionDetail(
            id = "col_midnight_resonance",
            title = "Midnight Resonance",
            titleAr = "صدى منتصف الليل",
            isPlaylist = true,
            metadataLabel = "Playlist • 18 tracks • 1h 04m",
            metadataLabelAr = "قائمة تشغيل • 18 مقطوعة • 1س 04د",
            artworkRes = R.drawable.art_cover_midnight_resonance,
            tracks = listOf(
                allTracks[0],
                allTracks[1],
                allTracks[2],
                allTracks[3],
                allTracks[4],
                allTracks[5],
                allTracks[6],
                allTracks[7]
            ),
            isLiked = true,
            isDownloaded = true
        ),
        CollectionDetail(
            id = "col_summer_synths",
            title = "Summer Synths",
            titleAr = "سينث الصيف",
            isPlaylist = true,
            metadataLabel = "Playlist • 28 tracks • 1h 32m",
            metadataLabelAr = "قائمة تشغيل • 28 مقطوعة • 1س 32د",
            artworkRes = R.drawable.art_cover_summer_synths,
            tracks = listOf(allTracks[12], allTracks[8], allTracks[5], allTracks[11], allTracks[1]),
            isLiked = true,
            isDownloaded = false
        ),
        CollectionDetail(
            id = "col_aether_vox_album",
            title = "Aether Vox",
            titleAr = "إيثر فوكس",
            isPlaylist = false,
            metadataLabel = "Album • Aether Vox • 2025",
            metadataLabelAr = "ألبوم • إيثر فوكس • 2025",
            artworkRes = R.drawable.art_cover_aether_vox,
            tracks = listOf(allTracks[8], allTracks[9], allTracks[10]),
            isLiked = false,
            isDownloaded = true
        ),
        CollectionDetail(
            id = "col_neon_horizon",
            title = "Neon Horizon",
            titleAr = "أفق النيون",
            isPlaylist = false,
            metadataLabel = "Album • 12 songs • 46m",
            metadataLabelAr = "ألبوم • 12 أغنية • 46د",
            artworkRes = R.drawable.art_cover_neon_horizon,
            tracks = listOf(allTracks[8], allTracks[9], allTracks[11], allTracks[12]),
            isLiked = true,
            isDownloaded = false
        ),
        CollectionDetail(
            id = "col_crimson_echoes",
            title = "Crimson Echoes",
            titleAr = "أصداء قرمزية",
            isPlaylist = false,
            metadataLabel = "Album • 10 songs • 39m",
            metadataLabelAr = "ألبوم • 10 أغاني • 39د",
            artworkRes = R.drawable.art_cover_crimson_echoes,
            tracks = listOf(allTracks[10], allTracks[0], allTracks[7]),
            isLiked = false,
            isDownloaded = false
        ),
        CollectionDetail(
            id = "col_neon_eclipse",
            title = "Neon Eclipse",
            titleAr = "كسوف النيون",
            isPlaylist = false,
            metadataLabel = "Album • Vector Wave • 2024",
            metadataLabelAr = "ألبوم • فيكتور ويف • 2024",
            artworkRes = R.drawable.art_cover_neon_eclipse,
            tracks = listOf(allTracks[12], allTracks[5], allTracks[7]),
            isLiked = false,
            isDownloaded = true
        )
    )

    val artists: List<ArtistDetail> = listOf(
        ArtistDetail(
            id = "art_aether_vox",
            name = "Aether Vox",
            nameAr = "إيثر فوكس",
            monthlyListenersLabel = "12.4M monthly listeners",
            monthlyListenersLabelAr = "12.4 مليون مستمع شهرياً",
            isVerified = true,
            portraitRes = R.drawable.art_artist_aether_vox,
            popularTracks = listOf(allTracks[8], allTracks[9], allTracks[10]),
            albums = listOf(
                ArtistAlbumSummary(
                    id = "alb_nh",
                    title = "Neon Horizon",
                    year = 2025,
                    songCount = 12,
                    artworkRes = R.drawable.art_cover_neon_horizon,
                    collectionId = "col_neon_horizon"
                ),
                ArtistAlbumSummary(
                    id = "alb_ce",
                    title = "Crimson Echoes",
                    year = 2024,
                    songCount = 10,
                    artworkRes = R.drawable.art_cover_crimson_echoes,
                    collectionId = "col_crimson_echoes"
                )
            ),
            isFollowing = false
        ),
        ArtistDetail(
            id = "art_lumina",
            name = "LUMINA",
            nameAr = "لومينا",
            monthlyListenersLabel = "8.7M monthly listeners",
            monthlyListenersLabelAr = "8.7 مليون مستمع شهرياً",
            isVerified = true,
            portraitRes = R.drawable.art_artist_lumina,
            popularTracks = listOf(allTracks[11], allTracks[12], allTracks[8]),
            albums = listOf(
                ArtistAlbumSummary(
                    id = "alb_gh",
                    title = "Neon Horizon",
                    year = 2025,
                    songCount = 12,
                    artworkRes = R.drawable.art_cover_neon_horizon,
                    collectionId = "col_neon_horizon"
                )
            ),
            isFollowing = true
        ),
        ArtistDetail(
            id = "art_weeknd",
            name = "The Weeknd",
            nameAr = "ذا ويكند",
            monthlyListenersLabel = "94.2M monthly listeners",
            monthlyListenersLabelAr = "94.2 مليون مستمع شهرياً",
            isVerified = true,
            portraitRes = R.drawable.art_artist_weeknd,
            popularTracks = listOf(allTracks[1], allTracks[0], allTracks[2], allTracks[3], allTracks[6]),
            albums = listOf(
                ArtistAlbumSummary(
                    id = "alb_mr",
                    title = "Midnight Resonance",
                    year = 2025,
                    songCount = 18,
                    artworkRes = R.drawable.art_cover_midnight_resonance,
                    collectionId = "col_midnight_resonance"
                ),
                ArtistAlbumSummary(
                    id = "alb_ce2",
                    title = "Crimson Echoes",
                    year = 2024,
                    songCount = 10,
                    artworkRes = R.drawable.art_cover_crimson_echoes,
                    collectionId = "col_crimson_echoes"
                )
            ),
            isFollowing = true
        )
    )

    val libraryEntries: List<LibraryEntry> = listOf(
        LibraryEntry(
            id = "lib_1",
            title = "Summer Synths",
            titleAr = "سينث الصيف",
            subtitle = "Playlist • 28 tracks",
            subtitleAr = "قائمة تشغيل • 28 مقطوعة",
            kind = LibraryItemKind.PLAYLIST,
            artworkRes = R.drawable.art_cover_summer_synths,
            targetId = "col_summer_synths"
        ),
        LibraryEntry(
            id = "lib_2",
            title = "Aether Vox",
            titleAr = "إيثر فوكس",
            subtitle = "Album • Aether Vox",
            subtitleAr = "ألبوم • إيثر فوكس",
            kind = LibraryItemKind.ALBUM,
            artworkRes = R.drawable.art_cover_aether_vox,
            targetId = "col_aether_vox_album",
            showPlayIcon = true
        ),
        LibraryEntry(
            id = "lib_3",
            title = "LUMINA",
            titleAr = "لومينا",
            subtitle = "Artist",
            subtitleAr = "فنان",
            kind = LibraryItemKind.ARTIST,
            artworkRes = R.drawable.art_artist_lumina,
            targetId = "art_lumina"
        ),
        LibraryEntry(
            id = "lib_4",
            title = "Midnight Resonance",
            titleAr = "صدى منتصف الليل",
            subtitle = "Playlist • 45 tracks",
            subtitleAr = "قائمة تشغيل • 45 مقطوعة",
            kind = LibraryItemKind.PLAYLIST,
            artworkRes = R.drawable.art_cover_midnight_resonance,
            targetId = "col_midnight_resonance"
        ),
        LibraryEntry(
            id = "lib_5",
            title = "Neon Eclipse",
            titleAr = "كسوف النيون",
            subtitle = "Album • Vector Wave",
            subtitleAr = "ألبوم • فيكتور ويف",
            kind = LibraryItemKind.ALBUM,
            artworkRes = R.drawable.art_cover_neon_eclipse,
            targetId = "col_neon_eclipse",
            showPlayIcon = true
        ),
        LibraryEntry(
            id = "lib_6",
            title = "The Weeknd",
            titleAr = "ذا ويكند",
            subtitle = "Artist",
            subtitleAr = "فنان",
            kind = LibraryItemKind.ARTIST,
            artworkRes = R.drawable.art_artist_weeknd,
            targetId = "art_weeknd"
        )
    )
}

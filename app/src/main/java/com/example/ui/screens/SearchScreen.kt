package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CategoryWaveStyle
import com.example.model.SearchCategory
import com.example.model.SearchFilterPill
import com.example.model.SearchTopResult
import com.example.model.TrackItem
import com.example.ui.components.SonaraArtworkImage
import com.example.ui.components.SonaraAvatarButton
import com.example.ui.components.SonaraFilterChip
import com.example.ui.components.SonaraGlassCard
import com.example.ui.theme.SonaraCrimson
import com.example.ui.theme.SonaraCyanGlow
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraGlassBorder
import com.example.ui.theme.SonaraTextPrimary
import com.example.ui.theme.SonaraTextSecondary
import com.example.viewmodel.SearchUiState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    uiState: SearchUiState,
    isArabic: Boolean,
    avatarUrl: String? = null,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: (String) -> Unit,
    onSelectRecent: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectFilterPill: (SearchFilterPill) -> Unit,
    onLoadMoreSongs: () -> Unit,
    onPlayTrack: (TrackItem) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenCollection: (String) -> Unit,
    onVoiceSearchClick: () -> Unit,
    onOpenSettings: () -> Unit,
    bottomContentPadding: PaddingValues
) {
    val focusManager = LocalFocusManager.current
    val showingResults = uiState.query.isNotBlank() || uiState.selectedCategoryId != null
    val filterPills = listOf(
        SearchFilterPill.ALL to stringResource(R.string.mood_all),
        SearchFilterPill.SONGS to stringResource(R.string.search_songs),
        SearchFilterPill.ALBUMS to stringResource(R.string.search_albums),
        SearchFilterPill.ARTISTS to stringResource(R.string.search_artists)
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding()
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.search_title),
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = SonaraTextPrimary
                )
                SonaraAvatarButton(
                    onClick = onOpenSettings,
                    avatarUrl = avatarUrl,
                    modifier = Modifier.testTag("search_avatar_button")
                )
            }
        }

        // Glowing electric-blue outline frosted-glass search bar
        item {
            val shape = RoundedCornerShape(50)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .shadow(
                        elevation = 14.dp,
                        shape = shape,
                        ambientColor = SonaraElectricBlue,
                        spotColor = SonaraElectricBlue
                    )
                    .clip(shape)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0x402E2A36), Color(0x40162D42))
                        )
                    )
                    .border(1.5.dp, SonaraCyanGlow, shape)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = stringResource(R.string.nav_search),
                    tint = SonaraTextSecondary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (uiState.query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = SonaraTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = uiState.query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = SonaraTextPrimary),
                        cursorBrush = SolidColor(SonaraCyanGlow),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                onSearchSubmit(uiState.query)
                                focusManager.clearFocus()
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_input")
                    )
                }
                if (uiState.query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_clear_search),
                            tint = SonaraTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onVoiceSearchClick,
                        modifier = Modifier.testTag("voice_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = stringResource(R.string.cd_voice_search),
                            tint = SonaraTextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Recent Searches
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.search_recent_searches),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SonaraTextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.recentSearches.forEach { term ->
                        SonaraFilterChip(
                            label = term,
                            selected = uiState.query.equals(term, ignoreCase = true),
                            onClick = { onSelectRecent(term) },
                            modifier = Modifier.testTag("recent_chip_$term")
                        )
                    }
                }
            }
        }

        // Browse Categories header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.search_browse_categories),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = SonaraTextPrimary
                )
                Text(
                    text = if (showingResults) stringResource(R.string.action_reset) else stringResource(R.string.action_see_all),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SonaraTextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            onQueryChange("")
                            if (uiState.selectedCategoryId != null) {
                                onSelectCategory(uiState.selectedCategoryId)
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }

        // Categorized Global Search Results if query or category active
        if (showingResults) {
            item(key = "search_filter_pills") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filterPills, key = { it.first.name }) { (pill, label) ->
                        SonaraFilterChip(
                            label = label,
                            selected = uiState.selectedFilterPill == pill,
                            onClick = { onSelectFilterPill(pill) },
                            modifier = Modifier.testTag("search_filter_${pill.name.lowercase()}")
                        )
                    }
                }
            }

            if (uiState.isSearching) {
                item(key = "search_loading_indicator") {
                    LinearProgressIndicator(
                        color = SonaraCyanGlow,
                        trackColor = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                    )
                }
            }

            val hasAnyResults = uiState.topResult != null ||
                uiState.filteredTracks.isNotEmpty() ||
                uiState.artists.isNotEmpty() ||
                uiState.collections.isNotEmpty()

            if (!uiState.isSearching && !hasAnyResults) {
                item(key = "search_empty") {
                    SonaraGlassCard(
                        cornerRadius = 18.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.search_no_results),
                            style = MaterialTheme.typography.bodyLarge,
                            color = SonaraTextSecondary
                        )
                    }
                }
            } else {
                // Top Result Hero Card
                val topResult = uiState.topResult
                if (topResult != null && uiState.selectedFilterPill == SearchFilterPill.ALL) {
                    item(key = "search_top_result_header") {
                        Text(
                            text = stringResource(R.string.search_top_result),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = SonaraTextPrimary
                        )
                    }
                    item(key = "search_top_result_card") {
                        SearchTopResultCard(
                            topResult = topResult,
                            isArabic = isArabic,
                            onPlayTrack = onPlayTrack,
                            onOpenArtist = onOpenArtist,
                            onOpenCollection = onOpenCollection
                        )
                    }
                }

                // Artists Carousel / Section
                val showArtists = (uiState.selectedFilterPill == SearchFilterPill.ALL ||
                    uiState.selectedFilterPill == SearchFilterPill.ARTISTS) && uiState.artists.isNotEmpty()
                if (showArtists) {
                    item(key = "search_artists_header") {
                        Text(
                            text = stringResource(R.string.search_artists),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = SonaraTextPrimary
                        )
                    }
                    item(key = "search_artists_row") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(uiState.artists, key = { it.id }) { artist ->
                                SonaraGlassCard(
                                    cornerRadius = 18.dp,
                                    onClick = { onOpenArtist(artist.id) },
                                    contentPadding = PaddingValues(10.dp),
                                    modifier = Modifier
                                        .width(126.dp)
                                        .testTag("search_artist_${artist.id}")
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        SonaraArtworkImage(
                                            artworkUrl = artist.portraitUrl,
                                            fallbackRes = artist.portraitRes,
                                            contentDescription = if (isArabic) artist.nameAr else artist.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(76.dp)
                                                .clip(CircleShape)
                                                .border(1.dp, SonaraGlassBorder, CircleShape)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = if (isArabic) artist.nameAr else artist.name,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                color = SonaraTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (artist.isVerified) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(
                                                    imageVector = Icons.Rounded.Verified,
                                                    contentDescription = null,
                                                    tint = SonaraCyanGlow,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = if (isArabic) artist.monthlyListenersLabelAr else artist.monthlyListenersLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SonaraTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Albums Carousel / Section
                val showAlbums = (uiState.selectedFilterPill == SearchFilterPill.ALL ||
                    uiState.selectedFilterPill == SearchFilterPill.ALBUMS) && uiState.collections.isNotEmpty()
                if (showAlbums) {
                    item(key = "search_albums_header") {
                        Text(
                            text = stringResource(R.string.search_albums),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = SonaraTextPrimary
                        )
                    }
                    item(key = "search_albums_row") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(uiState.collections, key = { it.id }) { col ->
                                SonaraGlassCard(
                                    cornerRadius = 18.dp,
                                    onClick = { onOpenCollection(col.id) },
                                    contentPadding = PaddingValues(10.dp),
                                    modifier = Modifier
                                        .width(140.dp)
                                        .testTag("search_album_${col.id}")
                                ) {
                                    Column {
                                        SonaraArtworkImage(
                                            artworkUrl = col.artworkUrl,
                                            fallbackRes = col.artworkRes,
                                            contentDescription = if (isArabic) col.titleAr else col.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(120.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = if (isArabic) col.titleAr else col.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                            color = SonaraTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isArabic) col.metadataLabelAr else col.metadataLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SonaraTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Infinite-Scroll Songs List
                val showSongs = (uiState.selectedFilterPill == SearchFilterPill.ALL ||
                    uiState.selectedFilterPill == SearchFilterPill.SONGS) && uiState.filteredTracks.isNotEmpty()
                if (showSongs) {
                    item(key = "search_songs_header") {
                        Text(
                            text = stringResource(R.string.search_songs),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = SonaraTextPrimary
                        )
                    }
                    items(uiState.filteredTracks, key = { it.id }) { track ->
                        SonaraGlassCard(
                            cornerRadius = 16.dp,
                            onClick = { onPlayTrack(track) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SonaraArtworkImage(
                                    artworkUrl = track.artworkUrl,
                                    fallbackRes = track.artworkRes,
                                    contentDescription = track.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isArabic) track.titleAr else track.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SonaraTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${if (isArabic) track.artistAr else track.artist} • ${track.durationLabel}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SonaraTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_play),
                                    tint = SonaraCyanGlow
                                )
                            }
                        }
                    }

                    if (uiState.songsContinuationToken != null || uiState.isLoadingMore) {
                        item(key = "search_songs_pagination") {
                            LaunchedEffect(uiState.songsContinuationToken, uiState.filteredTracks.size) {
                                if (!uiState.isLoadingMore && uiState.songsContinuationToken != null) {
                                    onLoadMoreSongs()
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (uiState.isLoadingMore) {
                                    CircularProgressIndicator(
                                        color = SonaraCyanGlow,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(24.dp)
                                    )
                                } else {
                                    SonaraFilterChip(
                                        label = stringResource(R.string.action_load_more),
                                        selected = false,
                                        onClick = onLoadMoreSongs
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2-Column Browse Categories Frosted-Glass Grid
        val rows = uiState.categories.chunked(2)
        items(
            items = rows,
            key = { pair -> pair.joinToString("_") { it.id } }
        ) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { category ->
                    CategoryGlassTile(
                        category = category,
                        isArabic = isArabic,
                        selected = uiState.selectedCategoryId == category.id,
                        onClick = { onSelectCategory(category.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SearchTopResultCard(
    topResult: SearchTopResult,
    isArabic: Boolean,
    onPlayTrack: (TrackItem) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenCollection: (String) -> Unit
) {
    when (topResult) {
        is SearchTopResult.Track -> {
            val track = topResult.track
            SonaraGlassCard(
                cornerRadius = 20.dp,
                isHighlighted = true,
                onClick = { onPlayTrack(track) },
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SonaraArtworkImage(
                        artworkUrl = track.artworkUrl,
                        fallbackRes = track.artworkRes,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) track.titleAr else track.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = SonaraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${if (isArabic) track.artistAr else track.artist} • ${track.durationLabel}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SonaraTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play),
                        tint = SonaraCyanGlow,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        is SearchTopResult.Artist -> {
            val artist = topResult.artist
            SonaraGlassCard(
                cornerRadius = 20.dp,
                isHighlighted = true,
                onClick = { onOpenArtist(artist.id) },
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SonaraArtworkImage(
                        artworkUrl = artist.portraitUrl,
                        fallbackRes = artist.portraitRes,
                        contentDescription = if (isArabic) artist.nameAr else artist.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) artist.nameAr else artist.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = SonaraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.search_artist_badge),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SonaraCyanGlow
                        )
                    }
                }
            }
        }

        is SearchTopResult.Collection -> {
            val col = topResult.collection
            SonaraGlassCard(
                cornerRadius = 20.dp,
                isHighlighted = true,
                onClick = { onOpenCollection(col.id) },
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SonaraArtworkImage(
                        artworkUrl = col.artworkUrl,
                        fallbackRes = col.artworkRes,
                        contentDescription = if (isArabic) col.titleAr else col.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) col.titleAr else col.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = SonaraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isArabic) col.metadataLabelAr else col.metadataLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SonaraTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryGlassTile(
    category: SearchCategory,
    isArabic: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .height(106.dp)
            .testTag("category_${category.id}")
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0x46232833),
                        Color(0x36131C26)
                    )
                )
            )
            .border(
                width = if (selected) 1.6.dp else 1.dp,
                color = if (selected) SonaraCyanGlow else SonaraGlassBorder,
                shape = shape
            )
            .clickable(onClick = onClick)
    ) {
        CategoryWaveformCanvas(
            style = category.waveStyle,
            modifier = Modifier.fillMaxSize()
        )
        Text(
            text = if (isArabic) category.titleAr else category.titleEn,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = SonaraTextPrimary,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun CategoryWaveformCanvas(
    style: CategoryWaveStyle,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cy = h * 0.45f
        val dualBrush = Brush.horizontalGradient(
            colors = listOf(SonaraCrimson, Color(0xFFFF8F73), SonaraCyanGlow, SonaraElectricBlue)
        )

        when (style) {
            CategoryWaveStyle.DUAL_WAVE -> {
                for (layer in 0..4) {
                    val path = Path()
                    val amp = h * (0.24f - layer * 0.03f)
                    for (xStep in 0..40) {
                        val t = xStep / 40f
                        val x = w * t
                        val y = cy + sin(t * PI * 3.5 + layer * 0.6).toFloat() * amp * sin(t * PI).toFloat()
                        if (xStep == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        brush = dualBrush,
                        alpha = 0.85f - layer * 0.12f,
                        style = Stroke(width = 2.2f)
                    )
                }
            }

            CategoryWaveStyle.RIPPLE_RINGS -> {
                val center = Offset(w * 0.56f, cy)
                for (ring in 1..4) {
                    drawOval(
                        color = SonaraCyanGlow.copy(alpha = 0.7f - ring * 0.14f),
                        topLeft = Offset(center.x - ring * w * 0.11f, center.y - ring * h * 0.08f),
                        size = androidx.compose.ui.geometry.Size(ring * w * 0.22f, ring * h * 0.16f),
                        style = Stroke(width = 2.5f)
                    )
                }
            }

            CategoryWaveStyle.EQUALIZER_SPARK -> {
                val bars = 22
                val barW = w / (bars * 1.4f)
                for (i in 0 until bars) {
                    val t = i / bars.toFloat()
                    val bh = (0.15f + abs(sin(t * PI * 3.0)).toFloat() * 0.52f) * h
                    val color = if (t < 0.45f) SonaraCyanGlow else SonaraCrimson
                    drawLine(
                        color = color.copy(alpha = 0.85f),
                        start = Offset(w * 0.08f + i * (barW * 1.3f), cy - bh * 0.5f),
                        end = Offset(w * 0.08f + i * (barW * 1.3f), cy + bh * 0.5f),
                        strokeWidth = barW * 0.7f,
                        cap = StrokeCap.Round
                    )
                }
            }

            CategoryWaveStyle.NEON_CURVE -> {
                for (layer in 0..3) {
                    val path = Path()
                    val amp = h * (0.28f - layer * 0.045f)
                    for (xStep in 0..40) {
                        val t = xStep / 40f
                        val x = w * t
                        val y = cy + cos(t * PI * 4.2 + layer * 0.7).toFloat() * amp
                        if (xStep == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        brush = dualBrush,
                        alpha = 0.85f - layer * 0.14f,
                        style = Stroke(width = 2.4f)
                    )
                }
            }

            CategoryWaveStyle.PULSE_SLANT -> {
                val spikes = 18
                for (i in 0 until spikes) {
                    val t = i / (spikes - 1f)
                    val x = w * (0.1f + t * 0.8f)
                    val len = h * (0.16f + sin(t * PI).toFloat() * 0.48f)
                    val color = if (t < 0.55f) SonaraCrimson else SonaraCyanGlow
                    drawLine(
                        color = color.copy(alpha = 0.85f),
                        start = Offset(x - 10f, cy + len * 0.45f),
                        end = Offset(x + 10f, cy - len * 0.45f),
                        strokeWidth = 3.2f,
                        cap = StrokeCap.Round
                    )
                }
            }

            CategoryWaveStyle.RESONANCE_ORB -> {
                val center = Offset(w * 0.55f, cy)
                drawCircle(
                    color = SonaraCyanGlow.copy(alpha = 0.55f),
                    radius = h * 0.22f,
                    center = center,
                    style = Stroke(width = 2.5f)
                )
                for (layer in 0..2) {
                    val path = Path()
                    for (xStep in 0..40) {
                        val t = xStep / 40f
                        val x = w * t
                        val y = cy + sin(t * PI * 3.0 + layer * 0.9).toFloat() * h * (0.22f - layer * 0.05f)
                        if (xStep == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = SonaraCyanGlow.copy(alpha = 0.78f - layer * 0.16f),
                        style = Stroke(width = 2.2f)
                    )
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ArtistDetail
import com.example.model.TrackItem
import com.example.ui.components.SonaraArtworkImage
import com.example.ui.components.SonaraCircleIconButton
import com.example.ui.components.SonaraGlassCard
import com.example.ui.components.SonaraPlayFab
import com.example.ui.theme.SonaraCyanGlow
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraGlassBorder
import com.example.ui.theme.SonaraTextPrimary
import com.example.ui.theme.SonaraTextSecondary

@Composable
fun ArtistScreen(
    artist: ArtistDetail,
    currentPlayingTrackId: String,
    isPlaying: Boolean,
    isArabic: Boolean,
    onBack: () -> Unit,
    onToggleFollow: () -> Unit,
    onPlayTopTracks: (Boolean) -> Unit,
    onPlayTrack: (TrackItem) -> Unit,
    onOpenCollection: (String) -> Unit,
    bottomContentPadding: PaddingValues
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 10.dp,
            bottom = bottomContentPadding.calculateBottomPadding()
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SonaraCircleIconButton(
                    onClick = onBack,
                    contentDescription = stringResource(R.string.cd_back),
                    modifier = Modifier.testTag("artist_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = SonaraTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                SonaraCircleIconButton(
                    onClick = onToggleFollow,
                    contentDescription = stringResource(R.string.cd_more_options)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = SonaraTextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Circular portrait with luminous halo + verified badge + monthly listeners
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(148.dp)
                        .shadow(
                            elevation = 18.dp,
                            shape = CircleShape,
                            ambientColor = Color.White.copy(alpha = 0.35f),
                            spotColor = SonaraCyanGlow
                        )
                        .clip(CircleShape)
                        .border(
                            width = 2.5.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(Color(0x99FFFFFF), SonaraCyanGlow.copy(alpha = 0.65f))
                            ),
                            shape = CircleShape
                        )
                        .padding(4.dp)
                ) {
                    SonaraArtworkImage(
                        artworkUrl = artist.portraitUrl,
                        fallbackRes = artist.portraitRes,
                        contentDescription = if (isArabic) artist.nameAr else artist.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isArabic) artist.nameAr else artist.name,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = SonaraTextPrimary
                    )
                    if (artist.isVerified) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = stringResource(R.string.cd_verified_artist),
                            tint = SonaraElectricBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isArabic) artist.monthlyListenersLabelAr else artist.monthlyListenersLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SonaraTextSecondary
                )
            }
        }

        // Follow pill + Shuffle + Glowing blue Play button
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.verticalGradient(
                                colors = if (artist.isFollowing) {
                                    listOf(SonaraElectricBlue.copy(alpha = 0.32f), SonaraElectricBlue.copy(alpha = 0.14f))
                                } else {
                                    listOf(Color(0x40FFFFFF), Color(0x18FFFFFF))
                                }
                            )
                        )
                        .border(
                            width = 1.dp,
                            color = if (artist.isFollowing) SonaraCyanGlow else SonaraGlassBorder,
                            shape = RoundedCornerShape(50)
                        )
                        .clickable(onClick = onToggleFollow)
                        .padding(horizontal = 24.dp)
                        .testTag("artist_follow_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(
                            if (artist.isFollowing) R.string.artist_following else R.string.artist_follow
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = SonaraTextPrimary
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                SonaraCircleIconButton(
                    onClick = { onPlayTopTracks(true) },
                    contentDescription = stringResource(R.string.cd_shuffle)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = stringResource(R.string.cd_shuffle),
                        tint = SonaraTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                SonaraPlayFab(
                    isPlaying = isPlaying && artist.popularTracks.any { it.id == currentPlayingTrackId },
                    onClick = { onPlayTopTracks(false) },
                    size = 54.dp,
                    iconSize = 28.dp,
                    modifier = Modifier.testTag("artist_play_fab")
                )
            }
        }

        // Popular Header
        item {
            Text(
                text = stringResource(R.string.artist_popular),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = SonaraTextPrimary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        // Popular Track Rows
        itemsIndexed(artist.popularTracks, key = { index, item -> "${item.id}_$index" }) { index, track ->
            val isCurrent = track.id == currentPlayingTrackId
            SonaraGlassCard(
                cornerRadius = 14.dp,
                isHighlighted = isCurrent,
                onClick = { onPlayTrack(track) },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SonaraArtworkImage(
                        artworkUrl = track.artworkUrl,
                        fallbackRes = track.artworkRes,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SonaraTextSecondary,
                        modifier = Modifier.width(18.dp)
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isArabic) track.titleAr else track.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isCurrent) SonaraCyanGlow else SonaraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = " • ${track.playCountLabel}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SonaraTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = track.durationLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SonaraTextSecondary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = null,
                        tint = SonaraTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Albums Section
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.artist_albums),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = SonaraTextPrimary
                )
                Text(
                    text = stringResource(R.string.action_see_all),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SonaraTextSecondary
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                artist.albums.take(2).forEach { album ->
                    SonaraGlassCard(
                        cornerRadius = 16.dp,
                        onClick = { onOpenCollection(album.collectionId) },
                        contentPadding = PaddingValues(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SonaraArtworkImage(
                                artworkUrl = album.artworkUrl,
                                fallbackRes = album.artworkRes,
                                contentDescription = album.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = album.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = SonaraTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(
                                        R.string.artist_album_meta,
                                        album.year,
                                        album.songCount
                                    ),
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
    }
}

package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CollectionDetail
import com.example.model.TrackItem
import com.example.ui.components.SonaraArtworkImage
import com.example.ui.components.SonaraCircleIconButton
import com.example.ui.components.SonaraEqualizerBars
import com.example.ui.components.SonaraGlassCard
import com.example.ui.components.SonaraPlayFab
import com.example.ui.theme.SonaraCyanGlow
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraGlassBorder
import com.example.ui.theme.SonaraTextPrimary
import com.example.ui.theme.SonaraTextSecondary

@Composable
fun CollectionDetailScreen(
    collection: CollectionDetail,
    currentPlayingTrackId: String,
    isPlaying: Boolean,
    isArabic: Boolean,
    onBack: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleDownload: () -> Unit,
    onPlayAll: (Boolean) -> Unit,
    onPlayTrack: (TrackItem) -> Unit,
    onOpenNowPlaying: () -> Unit,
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
        // Top bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SonaraCircleIconButton(
                    onClick = onBack,
                    contentDescription = stringResource(R.string.cd_back),
                    modifier = Modifier.testTag("collection_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = SonaraTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                SonaraCircleIconButton(
                    onClick = onOpenNowPlaying,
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

        // Circular Header Cover + Title + Metadata
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, SonaraGlassBorder, CircleShape)
                ) {
                    SonaraArtworkImage(
                        artworkUrl = collection.artworkUrl,
                        fallbackRes = collection.artworkRes,
                        contentDescription = if (isArabic) collection.titleAr else collection.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (isArabic) collection.titleAr else collection.title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = SonaraTextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isArabic) collection.metadataLabelAr else collection.metadataLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SonaraTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Action row: Heart, Download, Shuffle + Glowing Blue Play FAB
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SonaraCircleIconButton(
                    onClick = onToggleLike,
                    contentDescription = stringResource(R.string.cd_like_collection),
                    highlighted = collection.isLiked
                ) {
                    Icon(
                        imageVector = if (collection.isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(R.string.cd_like_collection),
                        tint = if (collection.isLiked) SonaraCyanGlow else SonaraTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0x3CFFFFFF), Color(0x18FFFFFF))
                            )
                        )
                        .border(
                            width = 1.dp,
                            color = if (collection.isDownloaded) SonaraElectricBlue else SonaraGlassBorder,
                            shape = RoundedCornerShape(50)
                        )
                ) {
                    SonaraCircleIconButton(
                        onClick = onToggleDownload,
                        contentDescription = stringResource(R.string.cd_download_collection),
                        size = 44.dp,
                        highlighted = collection.isDownloaded
                    ) {
                        Icon(
                            imageVector = if (collection.isDownloaded) Icons.Rounded.DownloadDone else Icons.Outlined.DownloadForOffline,
                            contentDescription = stringResource(R.string.cd_download_collection),
                            tint = if (collection.isDownloaded) SonaraCyanGlow else SonaraTextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                SonaraCircleIconButton(
                    onClick = { onPlayAll(true) },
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
                    isPlaying = isPlaying && collection.tracks.any { it.id == currentPlayingTrackId },
                    onClick = { onPlayAll(false) },
                    size = 54.dp,
                    iconSize = 28.dp,
                    modifier = Modifier.testTag("collection_play_fab")
                )
            }
        }

        // Tracklist rows
        itemsIndexed(collection.tracks, key = { index, item -> "${item.id}_$index" }) { index, track ->
            val isCurrent = track.id == currentPlayingTrackId
            SonaraGlassCard(
                cornerRadius = 16.dp,
                isHighlighted = isCurrent,
                darkGlass = !isCurrent,
                onClick = { onPlayTrack(track) },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("collection_track_${index + 1}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isCurrent) SonaraTextPrimary else SonaraTextSecondary,
                        modifier = Modifier.width(24.dp)
                    )
                    if (isCurrent) {
                        SonaraEqualizerBars(
                            isPlaying = isPlaying,
                            barColor = SonaraCyanGlow
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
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
                            text = " • ${if (isArabic) track.artistAr else track.artist}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SonaraTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isCurrent) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = SonaraCyanGlow,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Text(
                        text = track.durationLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SonaraTextSecondary
                    )
                }
            }
        }
    }
}

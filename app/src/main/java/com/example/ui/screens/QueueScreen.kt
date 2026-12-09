package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.RepeatMode
import com.example.model.TrackItem
import com.example.ui.components.SonaraArtworkImage
import com.example.ui.components.SonaraCircleIconButton
import com.example.ui.components.SonaraEqualizerBars
import com.example.ui.components.SonaraGlassCard
import com.example.ui.theme.SonaraCyanGlow
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraGlassBorder
import com.example.ui.theme.SonaraTextPrimary
import com.example.ui.theme.SonaraTextSecondary
import com.example.viewmodel.PlaybackUiState

@Composable
fun QueueScreen(
    playbackState: PlaybackUiState,
    isArabic: Boolean,
    onCollapse: () -> Unit,
    onClearQueue: () -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onPlayTrack: (TrackItem) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    val current = playbackState.currentTrack

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Collapse chevron + Up Next + Clear
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SonaraCircleIconButton(
                        onClick = onCollapse,
                        contentDescription = stringResource(R.string.cd_collapse),
                        modifier = Modifier.testTag("queue_collapse_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.cd_collapse),
                            tint = SonaraTextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.queue_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = SonaraTextPrimary,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.queue_clear),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = SonaraElectricBlue,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClearQueue)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("queue_clear_button")
                    )
                }
            }

            // NOW PLAYING Highlighted Card
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.now_playing_header),
                        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp),
                        color = SonaraTextSecondary
                    )
                    SonaraGlassCard(
                        cornerRadius = 18.dp,
                        isHighlighted = true,
                        onClick = onCollapse,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("queue_now_playing_card")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SonaraArtworkImage(
                                artworkUrl = current.artworkUrl,
                                fallbackRes = current.artworkRes,
                                contentDescription = current.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isArabic) current.titleAr else current.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = SonaraTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (isArabic) current.artistAr else current.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SonaraTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                SonaraEqualizerBars(
                                    isPlaying = playbackState.isPlaying,
                                    barColor = SonaraCyanGlow
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "${formatSeconds(playbackState.elapsedSeconds)} / ${current.durationLabel}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SonaraTextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Next in Queue Header
            item {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    Text(
                        text = stringResource(R.string.queue_next_in_queue),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = SonaraTextPrimary
                    )
                    Text(
                        text = stringResource(R.string.queue_from_source, playbackState.queueSourceTitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SonaraTextSecondary
                    )
                }
            }

            if (playbackState.queueTracks.isEmpty()) {
                item {
                    SonaraGlassCard(
                        cornerRadius = 16.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.queue_empty_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = SonaraTextSecondary
                        )
                    }
                }
            } else {
                itemsIndexed(playbackState.queueTracks, key = { index, item -> "${item.id}_q_$index" }) { index, track ->
                    var dragY by remember { mutableFloatStateOf(0f) }
                    SonaraGlassCard(
                        cornerRadius = 16.dp,
                        onClick = { onPlayTrack(track) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("queue_item_$index")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .pointerInput(index, playbackState.queueTracks.size) {
                                        detectVerticalDragGestures(
                                            onDragEnd = { dragY = 0f },
                                            onVerticalDrag = { _, delta ->
                                                dragY += delta
                                                if (dragY > 56f && index < playbackState.queueTracks.lastIndex) {
                                                    onMoveItem(index, index + 1)
                                                    dragY = 0f
                                                } else if (dragY < -56f && index > 0) {
                                                    onMoveItem(index, index - 1)
                                                    dragY = 0f
                                                }
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = stringResource(R.string.cd_reorder_handle),
                                    tint = SonaraTextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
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
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = SonaraTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isArabic) track.artistAr else track.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SonaraTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = track.durationLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonaraTextSecondary,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                            IconButton(
                                onClick = { onRemoveItem(index) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.queue_remove),
                                    tint = SonaraTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Frosted-Glass Playback Control Pill
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color(0x52B03224), Color(0x4C1D2A37), Color(0x520D4B6E))
                    )
                )
                .border(1.dp, SonaraGlassBorder, RoundedCornerShape(50))
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.cd_shuffle),
                    tint = if (playbackState.shuffleEnabled) SonaraCyanGlow else SonaraTextSecondary
                )
            }
            IconButton(onClick = onPrevious) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = stringResource(R.string.cd_previous),
                    tint = SonaraTextPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .shadow(
                        elevation = 12.dp,
                        shape = CircleShape,
                        ambientColor = SonaraElectricBlue,
                        spotColor = SonaraElectricBlue
                    )
                    .clip(CircleShape)
                    .background(SonaraElectricBlue.copy(alpha = 0.3f))
                    .border(1.8.dp, SonaraCyanGlow, CircleShape)
                    .clickable(onClick = onPlayPause)
                    .testTag("queue_play_pause_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(if (playbackState.isPlaying) R.string.cd_pause else R.string.cd_play),
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
            IconButton(onClick = onNext) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(R.string.cd_next),
                    tint = SonaraTextPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
            IconButton(onClick = onCycleRepeat) {
                Icon(
                    imageVector = if (playbackState.repeatMode == RepeatMode.ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    },
                    contentDescription = stringResource(R.string.cd_repeat),
                    tint = if (playbackState.repeatMode != RepeatMode.OFF) SonaraCyanGlow else SonaraTextSecondary
                )
            }
        }
    }
}

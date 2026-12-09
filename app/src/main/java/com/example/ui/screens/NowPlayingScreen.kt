package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.example.ui.components.SonaraCircularProgressRing
import com.example.ui.components.SonaraPlayFab
import com.example.ui.theme.SonaraCyanGlow
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraGlassBorder
import com.example.ui.theme.SonaraObsidianDeep
import com.example.ui.theme.SonaraTextPrimary
import com.example.ui.theme.SonaraTextSecondary
import com.example.viewmodel.PlaybackUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    playbackState: PlaybackUiState,
    isArabic: Boolean,
    onCollapse: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onSelectDevice: (String) -> Unit,
    onDownloadTrack: (TrackItem) -> Unit
) {
    val context = LocalContext.current
    val track = playbackState.currentTrack
    val isLiked = playbackState.likedTrackIds.contains(track.id)

    var showDevicesSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Bar: Collapse chevron + NOW PLAYING + Menu
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SonaraCircleIconButton(
                onClick = onCollapse,
                contentDescription = stringResource(R.string.cd_collapse),
                modifier = Modifier.testTag("now_playing_collapse")
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.cd_collapse),
                    tint = SonaraTextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Text(
                text = stringResource(R.string.now_playing_header),
                style = MaterialTheme.typography.labelLarge.copy(
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = SonaraTextSecondary
            )

            SonaraCircleIconButton(
                onClick = { showMoreSheet = true },
                contentDescription = stringResource(R.string.cd_more_options),
                modifier = Modifier.testTag("now_playing_more")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = stringResource(R.string.cd_more_options),
                    tint = SonaraTextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.weight(0.6f))

        // Circular album artwork + Glowing electric-blue circular progress ring with scrub thumb
        SonaraCircularProgressRing(
            progress = playbackState.progress,
            onProgressChange = onSeek,
            ringSize = 278.dp,
            modifier = Modifier.testTag("now_playing_ring")
        ) {
            SonaraArtworkImage(
                artworkUrl = track.artworkUrl,
                fallbackRes = track.artworkRes,
                contentDescription = if (isArabic) track.titleAr else track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        }

        Spacer(modifier = Modifier.weight(0.5f))

        // Track title / artist + Electric-blue Heart icon
        Row(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        onOpenArtist(track.artistId)
                    }
            ) {
                Text(
                    text = if (isArabic) track.titleAr else track.title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = SonaraTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isArabic) track.artistAr else track.artist,
                    style = MaterialTheme.typography.bodyLarge,
                    color = SonaraTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onToggleLike,
                modifier = Modifier.testTag("now_playing_heart")
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = stringResource(R.string.cd_like_track),
                    tint = if (isLiked) SonaraElectricBlue else SonaraTextSecondary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Timestamps
        Row(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatSeconds(playbackState.elapsedSeconds),
                style = MaterialTheme.typography.labelMedium,
                color = SonaraCyanGlow
            )
            Text(
                text = track.durationLabel,
                style = MaterialTheme.typography.labelMedium,
                color = SonaraTextSecondary
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Main Playback Controls: Shuffle, Previous, Play/Pause, Next, Repeat
        Row(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onToggleShuffle,
                modifier = Modifier.testTag("now_playing_shuffle")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.cd_shuffle),
                    tint = if (playbackState.shuffleEnabled) SonaraCyanGlow else SonaraTextSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = onPrevious,
                modifier = Modifier
                    .size(52.dp)
                    .testTag("now_playing_prev")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = stringResource(R.string.cd_previous),
                    tint = SonaraTextPrimary,
                    modifier = Modifier.size(34.dp)
                )
            }

            SonaraPlayFab(
                isPlaying = playbackState.isPlaying,
                onClick = onPlayPause,
                size = 74.dp,
                iconSize = 36.dp,
                modifier = Modifier.testTag("now_playing_play_pause")
            )

            IconButton(
                onClick = onNext,
                modifier = Modifier
                    .size(52.dp)
                    .testTag("now_playing_next")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(R.string.cd_next),
                    tint = SonaraTextPrimary,
                    modifier = Modifier.size(34.dp)
                )
            }

            IconButton(
                onClick = onCycleRepeat,
                modifier = Modifier.testTag("now_playing_repeat")
            ) {
                Icon(
                    imageVector = if (playbackState.repeatMode == RepeatMode.ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    },
                    contentDescription = stringResource(R.string.cd_repeat),
                    tint = if (playbackState.repeatMode != RepeatMode.OFF) SonaraCyanGlow else SonaraTextSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(modifier = Modifier.weight(0.55f))

        // Bottom Frosted-Glass Utility Pill: Devices, Share, Queue
        Row(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color(0x46B03224), Color(0x401D2A37), Color(0x460D4B6E))
                    )
                )
                .border(1.dp, SonaraGlassBorder, RoundedCornerShape(50))
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            UtilityPillAction(
                icon = Icons.Rounded.Cast,
                label = stringResource(R.string.now_playing_devices),
                onClick = { showDevicesSheet = true },
                testTag = "utility_devices"
            )
            UtilityPillAction(
                icon = Icons.Rounded.Share,
                label = stringResource(R.string.now_playing_share),
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            "${track.title} — ${track.artist} • SONARA"
                        )
                    }
                    val hostActivity = context.findHostActivity()
                    val chooser = Intent.createChooser(shareIntent, track.title).apply {
                        if (hostActivity == null) {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    }
                    runCatching {
                        (hostActivity ?: context).startActivity(chooser)
                    }
                },
                testTag = "utility_share"
            )
            UtilityPillAction(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                label = stringResource(R.string.now_playing_queue),
                onClick = onOpenQueue,
                testTag = "utility_queue"
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
    }

    if (showDevicesSheet) {
        val devices = listOf("SONARA Spatial Audio", "Phone Speaker", "Studio Headphones", "Living Room Soundbar")
        ModalBottomSheet(
            onDismissRequest = { showDevicesSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SonaraObsidianDeep,
            contentColor = SonaraTextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.devices_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = SonaraTextPrimary
                )
                devices.forEach { device ->
                    val active = playbackState.activeDeviceName == device
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) SonaraElectricBlue.copy(alpha = 0.22f) else Color(0x18FFFFFF))
                            .clickable {
                                onSelectDevice(device)
                                showDevicesSheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cast,
                            contentDescription = null,
                            tint = if (active) SonaraCyanGlow else SonaraTextSecondary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = device,
                            style = MaterialTheme.typography.bodyLarge,
                            color = SonaraTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (active) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = SonaraCyanGlow
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showMoreSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMoreSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SonaraObsidianDeep,
            contentColor = SonaraTextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (isArabic) track.titleAr else track.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = SonaraTextPrimary
                )
                Text(
                    text = if (isArabic) track.artistAr else track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SonaraTextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                SheetActionRow(
                    text = stringResource(R.string.now_playing_view_artist),
                    onClick = {
                        showMoreSheet = false
                        onOpenArtist(track.artistId)
                    }
                )
                SheetActionRow(
                    text = stringResource(R.string.cd_download_collection),
                    onClick = {
                        showMoreSheet = false
                        onDownloadTrack(track)
                    }
                )
                SheetActionRow(
                    text = stringResource(R.string.now_playing_open_queue),
                    onClick = {
                        showMoreSheet = false
                        onOpenQueue()
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun UtilityPillAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = SonaraTextSecondary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = SonaraTextSecondary
        )
    }
}

@Composable
private fun SheetActionRow(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x18FFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = SonaraTextPrimary
        )
    }
}

fun formatSeconds(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

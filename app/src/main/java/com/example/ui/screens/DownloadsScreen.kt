package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DownloadsFilter
import com.example.model.TrackItem
import com.example.model.TrackSourceKind
import com.example.ui.components.SonaraArtworkImage
import com.example.ui.components.SonaraCircleIconButton
import com.example.ui.components.SonaraFilterChip
import com.example.ui.components.SonaraGlassCard
import com.example.ui.components.SonaraPlayFab
import com.example.ui.components.SonaraTopBackHeader
import com.example.ui.theme.SonaraCyanGlow
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraObsidianDeep
import com.example.ui.theme.SonaraTextPrimary
import com.example.ui.theme.SonaraTextSecondary
import com.example.viewmodel.DownloadsUiState
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DownloadsScreen(
    uiState: DownloadsUiState,
    isPlaying: Boolean,
    isArabic: Boolean,
    onBack: () -> Unit,
    onSelectFilter: (DownloadsFilter) -> Unit,
    onPlayAllDownloaded: () -> Unit,
    onPlayTrack: (TrackItem) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onRequestAudioPermission: () -> Unit,
    bottomContentPadding: PaddingValues
) {
    val filters = listOf(
        DownloadsFilter.ALL to stringResource(R.string.mood_all),
        DownloadsFilter.SONGS to stringResource(R.string.downloads_songs),
        DownloadsFilter.ALBUMS to stringResource(R.string.library_albums),
        DownloadsFilter.PLAYLISTS to stringResource(R.string.library_playlists),
        DownloadsFilter.DEVICE_LOCAL to stringResource(R.string.downloads_device_local)
    )

    Column(modifier = Modifier.fillMaxSize()) {
        SonaraTopBackHeader(
            title = stringResource(R.string.library_downloads),
            onBack = onBack,
            trailing = {
                SonaraCircleIconButton(
                    onClick = onRequestAudioPermission,
                    contentDescription = stringResource(R.string.cd_more_options)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = SonaraTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                top = 6.dp,
                bottom = bottomContentPadding.calculateBottomPadding()
            )
        ) {
            // Storage Summary Card
            item {
                SonaraGlassCard(
                    cornerRadius = 20.dp,
                    contentPadding = PaddingValues(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .testTag("downloads_summary_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(
                                        R.string.downloads_summary_format,
                                        uiState.totalTracksCount,
                                        uiState.totalSizeMb
                                    ),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = SonaraTextPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    tint = SonaraTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.downloads_offline_ready),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonaraTextSecondary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            // Glowing electric-blue progress bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.2f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(uiState.storageQuotaRatio)
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(SonaraElectricBlue, SonaraCyanGlow)
                                            )
                                        )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        SonaraPlayFab(
                            isPlaying = isPlaying,
                            onClick = onPlayAllDownloaded,
                            size = 54.dp,
                            iconSize = 28.dp,
                            modifier = Modifier.testTag("downloads_play_fab")
                        )
                    }
                }
            }

            // Filter Pills
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filters, key = { it.first.name }) { (filter, label) ->
                        SonaraFilterChip(
                            label = label,
                            selected = uiState.selectedFilter == filter,
                            onClick = { onSelectFilter(filter) }
                        )
                    }
                }
            }

            // Device Audio Permission Prompt when Device Audio filter active or not granted
            if (uiState.selectedFilter == DownloadsFilter.DEVICE_LOCAL && !uiState.hasAudioPermission) {
                item {
                    SonaraGlassCard(
                        cornerRadius = 18.dp,
                        onClick = onRequestAudioPermission,
                        contentPadding = PaddingValues(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.device_audio_permission_title),
                                style = MaterialTheme.typography.bodyLarge,
                                color = SonaraTextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.device_audio_permission_action),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = SonaraCyanGlow
                            )
                        }
                    }
                }
            }

            // Downloaded Track Rows
            items(uiState.tracks, key = { it.id }) { track ->
                var showRowMenu by remember(track.id) { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayTrack(track) }
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                        .testTag("download_row_${track.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SonaraArtworkImage(
                        artworkUrl = track.artworkUrl,
                        fallbackRes = track.artworkRes,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(10.dp))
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
                        val sizeStr = String.format(Locale.US, "%.1f", track.fileSizeMb)
                        Text(
                            text = "${if (isArabic) track.artistAr else track.artist} • $sizeStr MB",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SonaraTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val activeProgress = track.downloadProgress
                    if (activeProgress != null && !track.isDownloaded) {
                        CircularDownloadRing(
                            progress = activeProgress,
                            onClick = { }
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = stringResource(R.string.cd_downloaded),
                            tint = SonaraElectricBlue,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))
                    Box {
                        IconButton(onClick = { showRowMenu = true }) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = SonaraTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showRowMenu,
                            onDismissRequest = { showRowMenu = false },
                            containerColor = SonaraObsidianDeep
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.cd_play), color = SonaraTextPrimary) },
                                onClick = {
                                    showRowMenu = false
                                    onPlayTrack(track)
                                }
                            )
                            if (track.sourceKind != TrackSourceKind.DEVICE_LOCAL) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.download_delete), color = SonaraCyanGlow) },
                                    onClick = {
                                        showRowMenu = false
                                        onDeleteDownload(track.id)
                                    }
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    color = Color.White.copy(alpha = 0.14f)
                )
            }
        }
    }
}

@Composable
private fun CircularDownloadRing(
    progress: Float,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 2.6.dp.toPx()
            drawArc(
                color = Color.White.copy(alpha = 0.22f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = SonaraElectricBlue,
                startAngle = -90f,
                sweepAngle = progress.coerceIn(0f, 1f) * 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Text(
            text = "${(progress * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = SonaraTextPrimary
        )
    }
}

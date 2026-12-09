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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.LibraryEntry
import com.example.model.LibraryFilter
import com.example.model.LibraryItemKind
import com.example.ui.components.SonaraArtworkImage
import com.example.ui.components.SonaraAvatarButton
import com.example.ui.components.SonaraCircleIconButton
import com.example.ui.components.SonaraFilterChip
import com.example.ui.components.SonaraGlassCard
import com.example.ui.theme.SonaraCyanGlow
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraGlassBorder
import com.example.ui.theme.SonaraObsidianDeep
import com.example.ui.theme.SonaraTextPrimary
import com.example.ui.theme.SonaraTextSecondary
import com.example.viewmodel.LibraryUiState

@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    isArabic: Boolean,
    avatarUrl: String? = null,
    onSelectFilter: (LibraryFilter) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenLikedSongs: () -> Unit,
    onOpenCollection: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onPlayDeviceTrack: (String) -> Unit,
    onRequestAudioPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    bottomContentPadding: PaddingValues
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val filters = listOf(
        LibraryFilter.ALL to stringResource(R.string.mood_all),
        LibraryFilter.PLAYLISTS to stringResource(R.string.library_playlists),
        LibraryFilter.ARTISTS to stringResource(R.string.library_artists),
        LibraryFilter.ALBUMS to stringResource(R.string.library_albums),
        LibraryFilter.DOWNLOADS to stringResource(R.string.library_downloads),
        LibraryFilter.DEVICE_AUDIO to stringResource(R.string.library_device_audio)
    )

    val displayedEntries = remember(uiState.selectedFilter, uiState.entries) {
        when (uiState.selectedFilter) {
            LibraryFilter.ALL -> uiState.entries
            LibraryFilter.PLAYLISTS -> uiState.entries.filter { it.kind == LibraryItemKind.PLAYLIST }
            LibraryFilter.ARTISTS -> uiState.entries.filter { it.kind == LibraryItemKind.ARTIST }
            LibraryFilter.ALBUMS -> uiState.entries.filter { it.kind == LibraryItemKind.ALBUM }
            LibraryFilter.DOWNLOADS -> uiState.entries.filter { it.kind != LibraryItemKind.ARTIST }
            LibraryFilter.DEVICE_AUDIO -> uiState.entries.filter { it.kind == LibraryItemKind.DEVICE_AUDIO }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding()
        )
    ) {
        // Header: Library + (+) + Avatar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.library_title),
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = SonaraTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                SonaraCircleIconButton(
                    onClick = { showCreateDialog = true },
                    contentDescription = stringResource(R.string.cd_create_playlist),
                    modifier = Modifier.testTag("create_playlist_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.cd_create_playlist),
                        tint = SonaraTextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                SonaraAvatarButton(
                    onClick = onOpenSettings,
                    avatarUrl = avatarUrl,
                    modifier = Modifier.testTag("library_avatar_button")
                )
            }
        }

        // Filter Pills
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filters, key = { it.first.name }) { (filter, label) ->
                    SonaraFilterChip(
                        label = label,
                        selected = uiState.selectedFilter == filter,
                        onClick = {
                            if (filter == LibraryFilter.DOWNLOADS) {
                                onOpenDownloads()
                            } else {
                                onSelectFilter(filter)
                            }
                        },
                        modifier = Modifier.testTag("lib_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        // 2 Quick-Access Frosted-Glass Cards: Liked Songs & Downloads
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SonaraGlassCard(
                    cornerRadius = 18.dp,
                    onClick = onOpenLikedSongs,
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("liked_songs_card")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.FavoriteBorder,
                            contentDescription = stringResource(R.string.library_liked_songs),
                            tint = SonaraCyanGlow,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.library_liked_songs),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = SonaraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.library_songs_count, uiState.likedSongsCount),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonaraTextSecondary
                            )
                        }
                    }
                }

                SonaraGlassCard(
                    cornerRadius = 18.dp,
                    onClick = onOpenDownloads,
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("downloads_card")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = stringResource(R.string.library_downloads),
                            tint = SonaraCyanGlow,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.library_downloads),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = SonaraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.library_tracks_count, uiState.downloadedCount),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonaraTextSecondary
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Clean list differentiating square albums/playlists/device tracks from circular artists
        if (uiState.selectedFilter == LibraryFilter.DEVICE_AUDIO && !uiState.hasAudioPermission) {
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
        } else if (uiState.selectedFilter == LibraryFilter.DEVICE_AUDIO && displayedEntries.isEmpty()) {
            item {
                SonaraGlassCard(
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.device_audio_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = SonaraTextSecondary
                    )
                }
            }
        }

        items(displayedEntries, key = { it.id }) { entry ->
            LibraryEntryRow(
                entry = entry,
                isArabic = isArabic,
                onClick = {
                    when (entry.kind) {
                        LibraryItemKind.ARTIST -> onOpenArtist(entry.targetId)
                        LibraryItemKind.DEVICE_AUDIO -> onPlayDeviceTrack(entry.targetId)
                        else -> onOpenCollection(entry.targetId)
                    }
                }
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 18.dp),
                color = Color.White.copy(alpha = 0.14f)
            )
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = SonaraObsidianDeep,
            titleContentColor = SonaraTextPrimary,
            textContentColor = SonaraTextSecondary,
            title = { Text(text = stringResource(R.string.dialog_create_playlist_title)) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.dialog_create_playlist_hint)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SonaraElectricBlue,
                        unfocusedBorderColor = SonaraGlassBorder,
                        focusedTextColor = SonaraTextPrimary,
                        unfocusedTextColor = SonaraTextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCreatePlaylist(newPlaylistName)
                        newPlaylistName = ""
                        showCreateDialog = false
                    }
                ) {
                    Text(stringResource(R.string.action_create), color = SonaraCyanGlow)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = SonaraTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun LibraryEntryRow(
    entry: LibraryEntry,
    isArabic: Boolean,
    onClick: () -> Unit
) {
    val thumbShape = if (entry.kind == LibraryItemKind.ARTIST) CircleShape else RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag("library_row_${entry.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SonaraArtworkImage(
            artworkUrl = entry.artworkUrl,
            fallbackRes = entry.artworkRes,
            contentDescription = if (isArabic) entry.titleAr else entry.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(54.dp)
                .clip(thumbShape)
                .border(1.dp, Color.White.copy(alpha = 0.16f), thumbShape)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (isArabic) entry.titleAr else entry.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = SonaraTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (isArabic) entry.subtitleAr else entry.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = SonaraTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (entry.showPlayIcon) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = stringResource(R.string.cd_play),
                tint = SonaraTextSecondary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = SonaraTextSecondary,
            modifier = Modifier.size(22.dp)
        )
    }
}

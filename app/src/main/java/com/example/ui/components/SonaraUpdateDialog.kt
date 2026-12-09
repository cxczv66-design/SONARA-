package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.SonaraCrimsonWarm
import com.example.ui.theme.SonaraCyanGlow
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraGlassBorder
import com.example.ui.theme.SonaraObsidianDeep
import com.example.ui.theme.SonaraTextPrimary
import com.example.ui.theme.SonaraTextSecondary
import com.example.updater.UpdateCheckStatus
import com.example.updater.UpdateUiState

@Composable
fun SonaraUpdateDialog(
    state: UpdateUiState,
    onUpdateClick: () -> Unit,
    onInstallClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val info = state.updateInfo
    if (!state.showDialog || info == null) return

    val isDownloading = state.status == UpdateCheckStatus.DOWNLOADING
    val needsPermission = state.status == UpdateCheckStatus.NEEDS_INSTALL_PERMISSION
    val readyToInstall = state.status == UpdateCheckStatus.READY_TO_INSTALL
    val isError = state.status == UpdateCheckStatus.ERROR

    val animatedProgress by animateFloatAsState(
        targetValue = (state.downloadProgressPercent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180),
        label = "update_download_progress"
    )

    Dialog(
        onDismissRequest = {
            if (!isDownloading) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .shadow(
                    elevation = 12.dp,
                    shape = RoundedCornerShape(28.dp),
                    ambientColor = SonaraElectricBlue,
                    spotColor = SonaraElectricBlue
                )
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xF00B131E),
                            SonaraObsidianDeep.copy(alpha = 0.96f)
                        )
                    )
                )
                .border(
                    width = 1.4.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            SonaraCyanGlow.copy(alpha = 0.85f),
                            SonaraElectricBlue.copy(alpha = 0.6f),
                            SonaraGlassBorder
                        )
                    ),
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(22.dp)
                .testTag("sonara_update_dialog")
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header with SONARA emblem + title + version pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SonaraLogoEmblem(size = 44.dp, glowIntensity = 1f)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                isDownloading -> stringResource(R.string.update_downloading_title)
                                needsPermission -> stringResource(R.string.update_permission_title)
                                readyToInstall -> stringResource(R.string.update_ready_title)
                                else -> stringResource(R.string.update_title)
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = SonaraTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(SonaraElectricBlue.copy(alpha = 0.24f))
                                .border(1.dp, SonaraCyanGlow.copy(alpha = 0.7f), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.update_version_pill, info.versionName),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = SonaraCyanGlow
                            )
                        }
                    }
                }

                // Body: changelog, permission note, or error feedback
                when {
                    needsPermission -> {
                        SonaraGlassCard(
                            cornerRadius = 18.dp,
                            darkGlass = true,
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.update_permission_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonaraTextSecondary
                            )
                        }
                    }

                    isError -> {
                        SonaraGlassCard(
                            cornerRadius = 18.dp,
                            darkGlass = true,
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.update_download_failed),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonaraCrimsonWarm
                            )
                        }
                    }

                    info.changelog.isNotBlank() -> {
                        SonaraGlassCard(
                            cornerRadius = 18.dp,
                            darkGlass = true,
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 160.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.update_whats_new),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = SonaraCyanGlow
                                )
                                Text(
                                    text = info.changelog,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SonaraTextPrimary.copy(alpha = 0.9f)
                                )
                            }
                        }
                    }
                }

                // Live 0%..100% progress bar during download / ready state
                if (isDownloading || readyToInstall) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_progress_section"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.update_progress_percent,
                                    state.downloadProgressPercent
                                ),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = SonaraCyanGlow,
                                modifier = Modifier.testTag("update_progress_percent_text")
                            )
                            if (state.totalMb > 0f) {
                                Text(
                                    text = stringResource(
                                        R.string.update_progress_bytes,
                                        state.downloadedMb,
                                        state.totalMb
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SonaraTextSecondary
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.14f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedProgress.coerceAtLeast(0.03f))
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(SonaraElectricBlue, SonaraCyanGlow)
                                        )
                                    )
                            )
                        }
                    }
                }

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isDownloading) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, SonaraGlassBorder, RoundedCornerShape(50))
                                .clickable(onClick = onDismiss)
                                .padding(vertical = 12.dp)
                                .testTag("update_later_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.update_action_later),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = SonaraTextSecondary
                            )
                        }
                    }

                    val primaryLabel = when {
                        isDownloading -> stringResource(
                            R.string.update_progress_percent,
                            state.downloadProgressPercent
                        )
                        needsPermission -> stringResource(R.string.update_action_allow_installs)
                        readyToInstall -> stringResource(R.string.update_action_install)
                        isError -> stringResource(R.string.update_action_retry)
                        else -> stringResource(R.string.update_action_update)
                    }
                    val primaryIcon = if (readyToInstall) Icons.Rounded.CheckCircle else Icons.Rounded.SystemUpdate

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(
                                    colors = if (isDownloading) {
                                        listOf(
                                            SonaraElectricBlue.copy(alpha = 0.45f),
                                            SonaraCyanGlow.copy(alpha = 0.35f)
                                        )
                                    } else {
                                        listOf(SonaraElectricBlue, SonaraCyanGlow)
                                    }
                                )
                            )
                            .then(
                                if (!isDownloading) {
                                    Modifier.clickable {
                                        if (needsPermission || readyToInstall) {
                                            onInstallClick()
                                        } else {
                                            onUpdateClick()
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(vertical = 12.dp, horizontal = 14.dp)
                            .testTag("update_primary_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = primaryIcon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = primaryLabel,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

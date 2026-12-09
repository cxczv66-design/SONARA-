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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.SonaraUserPreferences
import com.example.model.AudioQualityOption
import com.example.player.EqualizerUiState
import com.example.ui.components.SonaraArtworkImage
import com.example.ui.components.SonaraGlassCard
import com.example.ui.components.SonaraTopBackHeader
import com.example.ui.theme.SonaraCrimsonWarm
import com.example.ui.theme.SonaraCyanGlow
import com.example.ui.theme.SonaraElectricBlue
import com.example.ui.theme.SonaraObsidianDeep
import com.example.ui.theme.SonaraTextPrimary
import com.example.ui.theme.SonaraTextSecondary
import com.example.updater.UpdateCheckStatus
import com.example.updater.UpdateUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    prefs: SonaraUserPreferences,
    equalizerState: EqualizerUiState,
    downloadedCount: Int,
    downloadedSizeMb: Int,
    updateState: UpdateUiState = UpdateUiState(),
    onBack: () -> Unit,
    onSetAudioQuality: (AudioQualityOption) -> Unit,
    onSetGapless: (Boolean) -> Unit,
    onSetEqualizerPreset: (String) -> Unit,
    onSetEqualizerEnabled: (Boolean) -> Unit,
    onSetEqualizerBandLevel: (Int, Int) -> Unit,
    onToggleLanguage: () -> Unit,
    onOpenDownloads: () -> Unit,
    onCheckForUpdates: () -> Unit = {},
    onUpdateDisplayName: (String) -> Unit = {},
    onSetNotifications: (Boolean) -> Unit,
    onLogOut: () -> Unit
) {
    var showQualitySheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var editedName by remember(prefs.userProfile.displayName) { mutableStateOf(prefs.userProfile.displayName) }

    LaunchedEffect(updateState.showDialog) {
        if (updateState.showDialog) {
            showAboutDialog = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        SonaraTopBackHeader(
            title = stringResource(R.string.settings_title),
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Profile Card with glowing electric-blue outline (tap to customize local display name)
            item {
                SonaraGlassCard(
                    cornerRadius = 20.dp,
                    isHighlighted = true,
                    onClick = {
                        editedName = prefs.userProfile.displayName
                        showEditNameDialog = true
                    },
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_profile_card")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .border(2.dp, SonaraCyanGlow, CircleShape)
                                .padding(2.dp)
                        ) {
                            SonaraArtworkImage(
                                artworkUrl = prefs.userProfile.avatarUrl,
                                fallbackRes = R.drawable.art_profile_alex,
                                contentDescription = prefs.userProfile.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = prefs.userProfile.displayName,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = SonaraTextPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.settings_tap_to_edit_name),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonaraTextSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = SonaraTextSecondary
                        )
                    }
                }
            }

            // PLAYBACK & AUDIO group
            item {
                SonaraGlassCard(
                    cornerRadius = 20.dp,
                    contentPadding = PaddingValues(vertical = 8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.settings_section_playback),
                            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp),
                            color = SonaraTextSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                        SettingsNavRow(
                            title = stringResource(R.string.settings_audio_quality),
                            valueText = qualityLabel(prefs.audioQuality),
                            valueColor = SonaraCyanGlow,
                            onClick = { showQualitySheet = true },
                            testTag = "settings_audio_quality"
                        )
                        SettingsDivider()
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_gapless_playback),
                            checked = prefs.gaplessPlayback,
                            onCheckedChange = onSetGapless,
                            testTag = "settings_gapless_switch"
                        )
                        SettingsDivider()
                        SettingsNavRow(
                            title = stringResource(R.string.settings_equalizer),
                            valueText = prefs.equalizerPreset,
                            valueColor = SonaraTextSecondary,
                            onClick = { showEqualizerSheet = true },
                            testTag = "settings_equalizer"
                        )
                    }
                }
            }

            // PREFERENCES & STORAGE group
            item {
                SonaraGlassCard(
                    cornerRadius = 20.dp,
                    contentPadding = PaddingValues(vertical = 8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.settings_section_preferences),
                            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp),
                            color = SonaraTextSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                        SettingsNavRow(
                            title = stringResource(R.string.settings_language),
                            valueText = stringResource(R.string.settings_language_value),
                            valueColor = SonaraCyanGlow,
                            onClick = onToggleLanguage,
                            testTag = "settings_language_row"
                        )
                        SettingsDivider()
                        SettingsNavRow(
                            title = stringResource(R.string.settings_downloads_storage),
                            valueText = stringResource(
                                R.string.downloads_summary_format,
                                downloadedCount,
                                downloadedSizeMb
                            ),
                            valueColor = SonaraTextSecondary,
                            onClick = onOpenDownloads,
                            testTag = "settings_downloads_row"
                        )
                        SettingsDivider()
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_notifications),
                            checked = prefs.notificationsEnabled,
                            onCheckedChange = onSetNotifications,
                            testTag = "settings_notifications_switch"
                        )
                    }
                }
            }

            // About SONARA
            item {
                SonaraGlassCard(
                    cornerRadius = 18.dp,
                    onClick = {
                        showAboutDialog = true
                        onCheckForUpdates()
                    },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_about_row")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.settings_about_sonara),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                            color = SonaraTextPrimary
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = SonaraTextSecondary
                        )
                    }
                }
            }

            // Log Out Pill
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0x36FFFFFF), Color(0x20FFFFFF))
                                )
                            )
                            .border(1.2.dp, SonaraCrimsonWarm.copy(alpha = 0.85f), RoundedCornerShape(50))
                            .clickable { showLogoutDialog = true }
                            .padding(horizontal = 36.dp, vertical = 12.dp)
                            .testTag("settings_logout_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.settings_log_out),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = SonaraTextPrimary
                        )
                    }
                }
            }
        }
    }

    if (showQualitySheet) {
        ModalBottomSheet(
            onDismissRequest = { showQualitySheet = false },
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
                    text = stringResource(R.string.settings_audio_quality),
                    style = MaterialTheme.typography.titleLarge,
                    color = SonaraTextPrimary
                )
                AudioQualityOption.entries.forEach { option ->
                    val selected = prefs.audioQuality == option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) SonaraElectricBlue.copy(alpha = 0.22f) else Color(0x18FFFFFF))
                            .clickable {
                                onSetAudioQuality(option)
                                showQualitySheet = false
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = qualityLabel(option),
                            style = MaterialTheme.typography.bodyLarge,
                            color = SonaraTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = SonaraCyanGlow)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showEqualizerSheet) {
        val presets = equalizerState.availablePresets
        ModalBottomSheet(
            onDismissRequest = { showEqualizerSheet = false },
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.settings_equalizer),
                        style = MaterialTheme.typography.titleLarge,
                        color = SonaraTextPrimary
                    )
                    Switch(
                        checked = equalizerState.isEnabled,
                        onCheckedChange = onSetEqualizerEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = SonaraElectricBlue
                        )
                    )
                }

                // Preset Chips
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(presets.size) { idx ->
                        val preset = presets[idx]
                        val selected = prefs.equalizerPreset == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) SonaraElectricBlue else Color(0x24FFFFFF))
                                .clickable { onSetEqualizerPreset(preset) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelLarge,
                                color = SonaraTextPrimary
                            )
                        }
                    }
                }

                if (!equalizerState.isSupported) {
                    Text(
                        text = stringResource(R.string.eq_device_unsupported),
                        style = MaterialTheme.typography.bodySmall,
                        color = SonaraTextSecondary
                    )
                }

                // Real AudioFX Frequency Band Sliders
                val minF = equalizerState.minLevelMb.toFloat()
                val maxF = equalizerState.maxLevelMb.toFloat().coerceAtLeast(minF + 100f)
                for (bandIdx in 0 until equalizerState.bandCount.coerceAtMost(5)) {
                    val freqHz = equalizerState.bandCenterFreqHz.getOrElse(bandIdx) { 60 * (bandIdx + 1) }
                    val freqLabel = if (freqHz >= 1000) "${freqHz / 1000} kHz" else "$freqHz Hz"
                    val levelMb = equalizerState.bandLevelsMb.getOrElse(bandIdx) { 0 }
                    val db = levelMb / 100f

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = freqLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = SonaraTextSecondary,
                            modifier = Modifier.width(56.dp)
                        )
                        Slider(
                            value = levelMb.toFloat().coerceIn(minF, maxF),
                            onValueChange = { onSetEqualizerBandLevel(bandIdx, it.toInt()) },
                            valueRange = minF..maxF,
                            enabled = equalizerState.isEnabled,
                            colors = SliderDefaults.colors(
                                thumbColor = SonaraCyanGlow,
                                activeTrackColor = SonaraElectricBlue,
                                inactiveTrackColor = Color(0x33FFFFFF)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = String.format(java.util.Locale.US, "%+.1f dB", db),
                            style = MaterialTheme.typography.labelSmall,
                            color = SonaraCyanGlow,
                            modifier = Modifier.width(58.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = SonaraObsidianDeep,
            titleContentColor = SonaraTextPrimary,
            textContentColor = SonaraTextSecondary,
            title = { Text(stringResource(R.string.settings_about_sonara)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(
                            R.string.settings_about_body,
                            BuildConfig.VERSION_NAME,
                            BuildConfig.VERSION_CODE
                        )
                    )
                    val statusText = when (updateState.status) {
                        UpdateCheckStatus.CHECKING -> stringResource(R.string.update_checking)
                        UpdateCheckStatus.UP_TO_DATE -> stringResource(R.string.update_up_to_date)
                        UpdateCheckStatus.ERROR -> stringResource(R.string.update_check_failed)
                        UpdateCheckStatus.AVAILABLE -> stringResource(R.string.update_title)
                        else -> null
                    }
                    if (statusText != null) {
                        val statusColor = when (updateState.status) {
                            UpdateCheckStatus.ERROR -> SonaraCrimsonWarm
                            UpdateCheckStatus.UP_TO_DATE, UpdateCheckStatus.AVAILABLE -> SonaraCyanGlow
                            else -> SonaraTextSecondary
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = statusColor
                        )
                    }
                }
            },
            dismissButton = {
                if (updateState.status != UpdateCheckStatus.CHECKING) {
                    TextButton(onClick = onCheckForUpdates) {
                        Text(stringResource(R.string.update_action_check_now), color = SonaraTextSecondary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text(stringResource(R.string.action_ok), color = SonaraCyanGlow)
                }
            }
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            containerColor = SonaraObsidianDeep,
            titleContentColor = SonaraTextPrimary,
            textContentColor = SonaraTextSecondary,
            title = { Text(stringResource(R.string.settings_log_out)) },
            text = { Text(stringResource(R.string.settings_logout_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        onLogOut()
                    }
                ) {
                    Text(stringResource(R.string.settings_log_out), color = SonaraCrimsonWarm)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = SonaraTextSecondary)
                }
            }
        )
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = SonaraObsidianDeep,
            titleContentColor = SonaraTextPrimary,
            textContentColor = SonaraTextSecondary,
            title = { Text(stringResource(R.string.settings_edit_profile_title)) },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.settings_display_name_label)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = SonaraTextPrimary,
                        unfocusedTextColor = SonaraTextPrimary,
                        focusedBorderColor = SonaraCyanGlow,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                        focusedLabelColor = SonaraCyanGlow,
                        unfocusedLabelColor = SonaraTextSecondary,
                        cursorColor = SonaraCyanGlow
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_edit_name_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateDisplayName(editedName)
                        showEditNameDialog = false
                    }
                ) {
                    Text(stringResource(R.string.action_save), color = SonaraCyanGlow)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = SonaraTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun qualityLabel(option: AudioQualityOption): String = when (option) {
    AudioQualityOption.LOW -> stringResource(R.string.quality_low)
    AudioQualityOption.NORMAL -> stringResource(R.string.quality_normal)
    AudioQualityOption.HIGH -> stringResource(R.string.quality_high)
    AudioQualityOption.LOSSLESS -> stringResource(R.string.quality_lossless)
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = Color.White.copy(alpha = 0.14f)
    )
}

@Composable
private fun SettingsNavRow(
    title: String,
    valueText: String?,
    valueColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = SonaraTextPrimary,
            modifier = Modifier.weight(1f)
        )
        if (valueText != null) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = valueColor
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = SonaraTextSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = SonaraTextPrimary,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SonaraElectricBlue,
                uncheckedThumbColor = SonaraTextSecondary,
                uncheckedTrackColor = Color(0x33FFFFFF),
                uncheckedBorderColor = Color.White.copy(alpha = 0.25f)
            )
        )
    }
}

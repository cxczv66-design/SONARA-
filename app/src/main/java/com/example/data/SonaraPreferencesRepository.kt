package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AudioQualityOption
import com.example.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sonaraDataStore: DataStore<Preferences> by preferencesDataStore(name = "sonara_prefs")

data class SonaraUserPreferences(
    val isArabic: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val audioQuality: AudioQualityOption = AudioQualityOption.HIGH,
    val gaplessPlayback: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val equalizerPreset: String = "Deep Clarity",
    val userProfile: UserProfile = UserProfile()
)

class SonaraPreferencesRepository(private val context: Context) {

    private object Keys {
        val IS_ARABIC = booleanPreferencesKey("is_arabic")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val GAPLESS_PLAYBACK = booleanPreferencesKey("gapless_playback")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val EQUALIZER_PRESET = stringPreferencesKey("equalizer_preset")
        val USER_NAME = stringPreferencesKey("user_name")
        val USER_EMAIL = stringPreferencesKey("user_email")
        val USER_AVATAR = stringPreferencesKey("user_avatar")
        val IS_GUEST = booleanPreferencesKey("is_guest")
    }

    val preferencesFlow: Flow<SonaraUserPreferences> = context.sonaraDataStore.data.map { prefs ->
        val qualityName = prefs[Keys.AUDIO_QUALITY] ?: AudioQualityOption.HIGH.name
        val quality = runCatching { AudioQualityOption.valueOf(qualityName) }
            .getOrDefault(AudioQualityOption.HIGH)
        val isGuest = prefs[Keys.IS_GUEST] ?: false
        val profile = UserProfile(
            displayName = prefs[Keys.USER_NAME] ?: "SONARA Listener",
            email = prefs[Keys.USER_EMAIL] ?: "local@sonara.audio",
            avatarUrl = prefs[Keys.USER_AVATAR],
            isGuest = isGuest
        )
        SonaraUserPreferences(
            isArabic = prefs[Keys.IS_ARABIC] ?: false,
            hasCompletedOnboarding = prefs[Keys.ONBOARDING_DONE] ?: false,
            audioQuality = quality,
            gaplessPlayback = prefs[Keys.GAPLESS_PLAYBACK] ?: true,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            equalizerPreset = prefs[Keys.EQUALIZER_PRESET] ?: "Deep Clarity",
            userProfile = profile
        )
    }

    suspend fun setArabic(isArabic: Boolean) {
        context.sonaraDataStore.edit { it[Keys.IS_ARABIC] = isArabic }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        context.sonaraDataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setAudioQuality(quality: AudioQualityOption) {
        context.sonaraDataStore.edit { it[Keys.AUDIO_QUALITY] = quality.name }
    }

    suspend fun setGaplessPlayback(enabled: Boolean) {
        context.sonaraDataStore.edit { it[Keys.GAPLESS_PLAYBACK] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.sonaraDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setEqualizerPreset(preset: String) {
        context.sonaraDataStore.edit { it[Keys.EQUALIZER_PRESET] = preset }
    }

    suspend fun saveUserProfile(profile: UserProfile) {
        context.sonaraDataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = profile.displayName
            prefs[Keys.USER_EMAIL] = profile.email
            if (profile.avatarUrl != null) {
                prefs[Keys.USER_AVATAR] = profile.avatarUrl
            } else {
                prefs.remove(Keys.USER_AVATAR)
            }
            prefs[Keys.IS_GUEST] = profile.isGuest
        }
    }

    suspend fun updateDisplayName(displayName: String) {
        val clean = displayName.trim().ifBlank { "SONARA Listener" }
        context.sonaraDataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = clean
            if (prefs[Keys.USER_EMAIL].isNullOrBlank()) {
                prefs[Keys.USER_EMAIL] = "local@sonara.audio"
            }
            prefs[Keys.IS_GUEST] = false
        }
    }

    suspend fun getCurrentAudioQuality(): AudioQualityOption {
        return preferencesFlow.first().audioQuality
    }

    suspend fun clearUserProfileForLogout() {
        context.sonaraDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_DONE] = false
            prefs[Keys.IS_GUEST] = false
            prefs.remove(Keys.USER_NAME)
            prefs.remove(Keys.USER_EMAIL)
            prefs.remove(Keys.USER_AVATAR)
        }
    }
}

package com.example.player

import android.media.audiofx.Equalizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object SonaraAudioSessionBridge {
    private val _audioSessionId = MutableStateFlow(0)
    val audioSessionId: StateFlow<Int> = _audioSessionId.asStateFlow()

    fun updateSessionId(sessionId: Int) {
        if (sessionId > 0) {
            _audioSessionId.value = sessionId
        }
    }
}

data class EqualizerUiState(
    val isSupported: Boolean = false,
    val isEnabled: Boolean = true,
    val bandCount: Int = 5,
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val bandLevelsMb: List<Int> = listOf(0, 0, 0, 0, 0),
    val bandCenterFreqHz: List<Int> = listOf(60, 230, 910, 3600, 14000),
    val selectedPreset: String = "Deep Clarity",
    val availablePresets: List<String> = DEFAULT_PRESETS
) {
    companion object {
        val DEFAULT_PRESETS = listOf(
            "Flat",
            "Deep Clarity",
            "Bass Boost",
            "Vocal Studio",
            "Night Drive"
        )
    }
}

class EqualizerController {

    private var equalizer: Equalizer? = null
    private var attachedSessionId: Int = 0

    private val _uiState = MutableStateFlow(EqualizerUiState())
    val uiState: StateFlow<EqualizerUiState> = _uiState.asStateFlow()

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return

        releaseEqualizerOnly()
        attachedSessionId = audioSessionId

        runCatching {
            val eq = Equalizer(0, audioSessionId).apply {
                enabled = _uiState.value.isEnabled
            }
            equalizer = eq
            val bands = eq.numberOfBands.toInt().coerceIn(1, 10)
            val range = eq.bandLevelRange
            val minMb = range.getOrNull(0)?.toInt() ?: -1500
            val maxMb = range.getOrNull(1)?.toInt() ?: 1500
            val freqs = (0 until bands).map { band ->
                runCatching { eq.getCenterFreq(band.toShort()) / 1000 }.getOrDefault(60 * (band + 1))
            }

            _uiState.update { current ->
                current.copy(
                    isSupported = true,
                    bandCount = bands,
                    minLevelMb = minMb,
                    maxLevelMb = maxMb,
                    bandCenterFreqHz = freqs
                )
            }
            applyPreset(_uiState.value.selectedPreset)
        }.onFailure { err ->
            Log.w("EqualizerController", "Hardware Equalizer unavailable on session $audioSessionId: ${err.message}")
            _uiState.update { current ->
                current.copy(isSupported = false)
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isEnabled = enabled) }
        runCatching { equalizer?.enabled = enabled }
    }

    fun applyPreset(presetName: String) {
        val state = _uiState.value
        val count = state.bandCount.coerceAtLeast(5)
        val min = state.minLevelMb
        val max = state.maxLevelMb

        val normalizedCurves = when (presetName) {
            "Flat" -> listOf(0f, 0f, 0f, 0f, 0f)
            "Deep Clarity" -> listOf(0.28f, 0.08f, -0.05f, 0.30f, 0.42f)
            "Bass Boost" -> listOf(0.68f, 0.44f, 0.05f, -0.10f, 0.08f)
            "Vocal Studio" -> listOf(-0.20f, 0.05f, 0.45f, 0.38f, 0.12f)
            "Night Drive" -> listOf(0.52f, 0.25f, -0.12f, 0.22f, 0.48f)
            else -> listOf(0.2f, 0.1f, 0f, 0.2f, 0.3f)
        }

        val targetLevels = (0 until count).map { idx ->
            val ratio = normalizedCurves[idx.coerceAtMost(normalizedCurves.lastIndex)]
            val raw = if (ratio >= 0f) (ratio * max).toInt() else (-ratio * min).toInt()
            raw.coerceIn(min, max)
        }

        applyBandLevelsToHardware(targetLevels)
        _uiState.update {
            it.copy(
                selectedPreset = presetName,
                bandLevelsMb = targetLevels
            )
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val state = _uiState.value
        if (bandIndex !in 0 until state.bandCount) return
        val clamped = levelMb.coerceIn(state.minLevelMb, state.maxLevelMb)
        val updated = state.bandLevelsMb.toMutableList()
        while (updated.size < state.bandCount) updated.add(0)
        updated[bandIndex] = clamped

        runCatching {
            equalizer?.setBandLevel(bandIndex.toShort(), clamped.toShort())
        }
        _uiState.update {
            it.copy(
                selectedPreset = "Custom",
                bandLevelsMb = updated
            )
        }
    }

    private fun applyBandLevelsToHardware(levels: List<Int>) {
        val eq = equalizer ?: return
        runCatching {
            val bands = eq.numberOfBands.toInt()
            for (i in 0 until bands) {
                val lvl = levels.getOrElse(i) { 0 }
                eq.setBandLevel(i.toShort(), lvl.toShort())
            }
        }.onFailure { err ->
            Log.w("EqualizerController", "Failed applying EQ bands: ${err.message}")
        }
    }

    private fun releaseEqualizerOnly() {
        runCatching { equalizer?.release() }
        equalizer = null
    }

    fun release() {
        releaseEqualizerOnly()
        attachedSessionId = 0
    }
}

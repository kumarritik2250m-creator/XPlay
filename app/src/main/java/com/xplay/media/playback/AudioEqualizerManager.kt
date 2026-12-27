package com.xplay.media.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class EqPreset(val label: String, val ratios: List<Float>) {
    NORMAL("Normal", listOf(0.5f, 0.5f, 0.5f, 0.5f, 0.5f)),
    BASS("Bass", listOf(0.86f, 0.72f, 0.50f, 0.48f, 0.52f)),
    POP("Pop", listOf(0.45f, 0.68f, 0.74f, 0.64f, 0.46f)),
    ROCK("Rock", listOf(0.76f, 0.62f, 0.42f, 0.68f, 0.78f)),
    VOCAL("Vocal", listOf(0.40f, 0.52f, 0.78f, 0.72f, 0.48f)),
    CUSTOM("Custom", listOf(0.5f, 0.5f, 0.5f, 0.5f, 0.5f)),
}

data class EqBandUi(
    val index: Short,
    val label: String,
    val levelFraction: Float, // 0f..1f
)

data class EqualizerUiState(
    val isSupported: Boolean = true,
    val isEnabled: Boolean = false,
    val activePreset: EqPreset = EqPreset.NORMAL,
    val bands: List<EqBandUi> = listOf(
        EqBandUi(0, "60Hz", 0.5f),
        EqBandUi(1, "230Hz", 0.5f),
        EqBandUi(2, "910Hz", 0.5f),
        EqBandUi(3, "3.6kHz", 0.5f),
        EqBandUi(4, "14kHz", 0.5f),
    ),
    val bassBoostStrength: Float = 0f, // 0f..1f
)

/**
 * Real 5-band Android Equalizer & BassBoost controller attached directly to
 * XPlayAudioService's live audioSessionId. Falls back gracefully if device blocks direct bands.
 */
class AudioEqualizerManager {

    private var attachedSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var minLevelMb: Short = -1500
    private var maxLevelMb: Short = 1500

    private val _state = MutableStateFlow(EqualizerUiState())
    val state: StateFlow<EqualizerUiState> = _state.asStateFlow()

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        release()
        attachedSessionId = audioSessionId

        runCatching {
            val eq = Equalizer(0, audioSessionId)
            val range = eq.bandLevelRange
            minLevelMb = range[0]
            maxLevelMb = range[1]
            val bandCount = minOf(eq.numberOfBands.toInt(), 5)
            val uiBands = (0 until bandCount).map { idx ->
                val shortIdx = idx.toShort()
                val hz = eq.getCenterFreq(shortIdx) / 1000
                val label = if (hz >= 1000) "${hz / 1000}kHz" else "${hz}Hz"
                val cur = eq.getBandLevel(shortIdx)
                val frac = if (maxLevelMb > minLevelMb) {
                    (cur - minLevelMb).toFloat() / (maxLevelMb - minLevelMb).toFloat()
                } else {
                    0.5f
                }
                EqBandUi(index = shortIdx, label = label, levelFraction = frac.coerceIn(0f, 1f))
            }
            eq.enabled = _state.value.isEnabled
            equalizer = eq

            val bb = runCatching {
                BassBoost(0, audioSessionId).apply {
                    enabled = _state.value.isEnabled
                    setStrength((_state.value.bassBoostStrength * 1000).toInt().toShort())
                }
            }.getOrNull()
            bassBoost = bb

            _state.update {
                it.copy(isSupported = true, bands = uiBands)
            }
        }.onFailure {
            _state.update { it.copy(isSupported = false) }
        }
    }

    fun setEnabled(enabled: Boolean) {
        runCatching { equalizer?.enabled = enabled }
        runCatching { bassBoost?.enabled = enabled }
        _state.update { it.copy(isEnabled = enabled) }
    }

    fun applyPreset(preset: EqPreset) {
        val current = _state.value
        val updatedBands = current.bands.mapIndexed { idx, band ->
            val ratio = preset.ratios.getOrElse(idx) { 0.5f }
            applyBandHardware(band.index, ratio)
            band.copy(levelFraction = ratio)
        }
        val autoBass = when (preset) {
            EqPreset.BASS -> 0.7f
            EqPreset.ROCK -> 0.45f
            EqPreset.NORMAL -> 0f
            else -> current.bassBoostStrength
        }
        setEnabled(preset != EqPreset.NORMAL || current.isEnabled)
        setBassBoost(autoBass)
        _state.update {
            it.copy(
                activePreset = preset,
                bands = updatedBands,
                bassBoostStrength = autoBass,
            )
        }
    }

    fun setBandLevel(bandIndex: Short, fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        setEnabled(true)
        applyBandHardware(bandIndex, clamped)
        _state.update { current ->
            current.copy(
                activePreset = EqPreset.CUSTOM,
                isEnabled = true,
                bands = current.bands.map {
                    if (it.index == bandIndex) it.copy(levelFraction = clamped) else it
                },
            )
        }
    }

    fun setBassBoost(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        runCatching {
            bassBoost?.enabled = _state.value.isEnabled || clamped > 0f
            bassBoost?.setStrength((clamped * 1000f).toInt().toShort())
        }
        _state.update { it.copy(bassBoostStrength = clamped) }
    }

    private fun applyBandHardware(bandIndex: Short, fraction: Float) {
        runCatching {
            val mb = (minLevelMb + fraction * (maxLevelMb - minLevelMb)).toInt().toShort()
            equalizer?.setBandLevel(bandIndex, mb)
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        attachedSessionId = 0
    }
}

package com.xplay.media.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

enum class SleepTimerOption(
    val label: String,
    val minutes: Int? = null,
    val endOfTrack: Boolean = false,
) {
    OFF("Off"),
    MIN_15("15m", minutes = 15),
    MIN_30("30m", minutes = 30),
    MIN_45("45m", minutes = 45),
    MIN_60("60m", minutes = 60),
    END_OF_TRACK("End of track", endOfTrack = true),
}

data class SleepTimerState(
    val option: SleepTimerOption = SleepTimerOption.OFF,
    val remainingSeconds: Long = 0L,
) {
    val isActive: Boolean get() = option != SleepTimerOption.OFF

    val badgeLabel: String
        get() = when {
            option == SleepTimerOption.OFF -> ""
            option.endOfTrack -> "End"
            else -> {
                val mins = remainingSeconds / 60L
                val secs = remainingSeconds % 60L
                String.format(Locale.US, "%d:%02d", mins, secs)
            }
        }
}

/**
 * Shared background-safe Sleep Timer driving XPlayAudioService directly.
 * Keeps ticking even while the Activity is closed/backgrounded.
 */
object SleepTimerManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var countdownJob: Job? = null
    private var onExpireCallback: (() -> Unit)? = null

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    fun attachExpireCallback(callback: (() -> Unit)?) {
        onExpireCallback = callback
    }

    fun start(option: SleepTimerOption) {
        countdownJob?.cancel()
        countdownJob = null

        when {
            option == SleepTimerOption.OFF -> {
                _state.value = SleepTimerState(SleepTimerOption.OFF, 0L)
            }

            option.endOfTrack -> {
                _state.value = SleepTimerState(SleepTimerOption.END_OF_TRACK, 0L)
            }

            option.minutes != null -> {
                val totalSec = option.minutes * 60L
                _state.value = SleepTimerState(option, totalSec)
                countdownJob = scope.launch {
                    var remaining = totalSec
                    while (remaining > 0L) {
                        delay(1_000L)
                        remaining--
                        _state.value = SleepTimerState(option, remaining)
                    }
                    _state.value = SleepTimerState(SleepTimerOption.OFF, 0L)
                    onExpireCallback?.invoke()
                }
            }
        }
    }

    fun onTrackEnded(): Boolean {
        if (_state.value.option == SleepTimerOption.END_OF_TRACK) {
            cancel()
            onExpireCallback?.invoke()
            return true
        }
        return false
    }

    fun cancel() {
        countdownJob?.cancel()
        countdownJob = null
        _state.value = SleepTimerState(SleepTimerOption.OFF, 0L)
    }
}

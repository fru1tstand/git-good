package me.fru1t.gitgood.core.contracts.workout

import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern

/** Secondary timer mode displayed inside the Active Workout footer and drawer. */
@Serializable
enum class TimerMode {
  REST_COUNTDOWN,
  STOPWATCH,
}

/** Monotonic-clock timer snapshot emitted every ~1s by the Foreground Timer Service. */
@Serializable
data class TimerSnapshot(
  val elapsedWorkoutMs: Long = 0L,
  val timerMode: TimerMode = TimerMode.REST_COUNTDOWN,
  val restRemainingMs: Long? = null,
  val restDurationMs: Long = 0L,
  val stopwatchMs: Long = 0L,
  val stopwatchRunning: Boolean = false,
  val isPaused: Boolean = false,
  val pendingPauseOnRestZero: Boolean = false,
)

/**
 * Single controller binding UI footer/drawer controls and persistent notification actions
 * (`+30s`, `Skip`) to the Foreground Timer Service (`:infra:timer`).
 */
interface TimerServiceController {
  val timerState: StateFlow<TimerSnapshot>

  fun startWorkoutTimer(initialElapsedMs: Long = 0L)
  fun startRestTimer(durationSec: Int)
  fun adjustRest(deltaSec: Int)
  fun skipRest()
  fun startStopwatch()
  fun pauseStopwatch()
  fun resetStopwatch()
  fun pauseForHub()
  fun resumeFromHub()
  fun stopAll()
  fun previewChime(sound: ChimeSound, volume: Float)
  fun previewVibration(pattern: VibratePattern, intensity: VibrateIntensity)
}

package me.fru1t.gitgood.core.testing.gateway

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern

/**
 * Pure-JVM [TimerServiceController] with deterministic [simulateTick] and full `pauseForHub` /
 * `pendingPauseOnRestZero` semantics.
 */
@Singleton
class FakeTimerServiceController(
  initialSnapshot: TimerSnapshot = TimerSnapshot(),
) : TimerServiceController {
  @Inject
  constructor() : this(TimerSnapshot())

  private val stateFlow = MutableStateFlow(initialSnapshot)
  override val timerState: StateFlow<TimerSnapshot> = stateFlow.asStateFlow()

  val previewedChimes = mutableListOf<Pair<ChimeSound, Float>>()
  val previewedVibrations = mutableListOf<Pair<VibratePattern, VibrateIntensity>>()

  val recordedCommands = mutableListOf<String>()

  override fun startWorkoutTimer(initialElapsedMs: Long) {
    recordedCommands.add("startWorkoutTimer($initialElapsedMs)")
    stateFlow.update { current ->
      current.copy(
        elapsedWorkoutMs = initialElapsedMs.coerceAtLeast(0L),
        isPaused = false,
        pendingPauseOnRestZero = false,
      )
    }
  }

  override fun startRestTimer(durationSec: Int) {
    recordedCommands.add("startRestTimer($durationSec)")
    val durationMs = durationSec.coerceAtLeast(0) * 1_000L
    stateFlow.update { current ->
      current.copy(
        timerMode = TimerMode.REST_COUNTDOWN,
        restDurationMs = durationMs,
        restRemainingMs = if (durationMs > 0L) durationMs else null,
        isPaused = false,
        pendingPauseOnRestZero = false,
      )
    }
  }

  override fun adjustRest(deltaSec: Int) {
    recordedCommands.add("adjustRest($deltaSec)")
    stateFlow.update { current ->
      val existing = current.restRemainingMs ?: 0L
      val updated = (existing + deltaSec * 1_000L).coerceAtLeast(0L)
      if (updated == 0L) {
        current.copy(
          restRemainingMs = null,
          isPaused = if (current.pendingPauseOnRestZero) true else current.isPaused,
          pendingPauseOnRestZero = false,
        )
      } else {
        current.copy(
          restRemainingMs = updated,
          restDurationMs = maxOf(current.restDurationMs, updated),
        )
      }
    }
  }

  override fun skipRest() {
    recordedCommands.add("skipRest()")
    stateFlow.update { current ->
      current.copy(
        restRemainingMs = null,
        restDurationMs = 0L,
        isPaused = if (current.pendingPauseOnRestZero) true else current.isPaused,
        pendingPauseOnRestZero = false,
      )
    }
  }

  override fun startStopwatch() {
    recordedCommands.add("startStopwatch()")
    stateFlow.update { current ->
      current.copy(
        timerMode = TimerMode.STOPWATCH,
        stopwatchRunning = true,
        isPaused = false,
      )
    }
  }

  override fun pauseStopwatch() {
    recordedCommands.add("pauseStopwatch()")
    stateFlow.update { current ->
      current.copy(stopwatchRunning = false)
    }
  }

  override fun resetStopwatch() {
    recordedCommands.add("resetStopwatch()")
    stateFlow.update { current ->
      current.copy(stopwatchMs = 0L, stopwatchRunning = false)
    }
  }

  override fun pauseForHub() {
    recordedCommands.add("pauseForHub()")
    stateFlow.update { current ->
      val hasActiveRest = (current.restRemainingMs ?: 0L) > 0L
      if (hasActiveRest) {
        current.copy(pendingPauseOnRestZero = true)
      } else {
        current.copy(
          isPaused = true,
          pendingPauseOnRestZero = false,
          stopwatchRunning = false,
        )
      }
    }
  }

  override fun resumeFromHub() {
    recordedCommands.add("resumeFromHub()")
    stateFlow.update { current ->
      current.copy(
        isPaused = false,
        pendingPauseOnRestZero = false,
      )
    }
  }

  override fun stopAll() {
    recordedCommands.add("stopAll()")
    stateFlow.value = TimerSnapshot()
  }

  override fun previewChime(sound: ChimeSound, volume: Float) {
    recordedCommands.add("previewChime($sound, $volume)")
    previewedChimes.add(sound to volume)
  }

  override fun previewVibration(pattern: VibratePattern, intensity: VibrateIntensity) {
    recordedCommands.add("previewVibration($pattern, $intensity)")
    previewedVibrations.add(pattern to intensity)
  }

  /** Deterministically advances active timers by [deltaMs] milliseconds. */
  fun simulateTick(deltaMs: Long) {
    val delta = deltaMs.coerceAtLeast(0L)
    if (delta == 0L) return
    stateFlow.update { current ->
      if (current.isPaused) return@update current
      val nextElapsed = current.elapsedWorkoutMs + delta
      val nextStopwatch = if (current.stopwatchRunning) current.stopwatchMs + delta else current.stopwatchMs
      val currentRest = current.restRemainingMs
      if (currentRest == null) {
        current.copy(
          elapsedWorkoutMs = nextElapsed,
          stopwatchMs = nextStopwatch,
        )
      } else {
        val nextRest = (currentRest - delta).coerceAtLeast(0L)
        if (nextRest == 0L) {
          val shouldPause = current.pendingPauseOnRestZero
          current.copy(
            elapsedWorkoutMs = nextElapsed,
            stopwatchMs = nextStopwatch,
            restRemainingMs = null,
            isPaused = shouldPause,
            pendingPauseOnRestZero = false,
            stopwatchRunning = if (shouldPause) false else current.stopwatchRunning,
          )
        } else {
          current.copy(
            elapsedWorkoutMs = nextElapsed,
            stopwatchMs = nextStopwatch,
            restRemainingMs = nextRest,
          )
        }
      }
    }
  }
}

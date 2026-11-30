package me.fru1t.gitgood.infra.timer

import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot

/** Result of applying a clock tick, command, or checkpoint restore in [TimerStateMachine]. */
data class TimerTransition(
  val snapshot: TimerSnapshot,
  val checkpoint: TimerCheckpoint?,
  val isSessionActive: Boolean,
  val restCompletedAlert: Boolean = false,
  val shouldRunTickLoop: Boolean = false,
)

internal fun TimerCheckpoint.toSnapshot(): TimerSnapshot = TimerSnapshot(
  elapsedWorkoutMs = accumulatedWorkoutMs,
  timerMode = timerMode,
  restRemainingMs = restRemainingAtAnchorMs,
  restDurationMs = restDurationMs,
  stopwatchMs = stopwatchAccumulatedMs,
  stopwatchRunning = stopwatchRunning,
  isPaused = isPaused,
  pendingPauseOnRestZero = pendingPauseOnRestZero,
)

internal fun emptyCheckpoint(
  nowElapsedMs: Long,
  nowUtcMs: Long,
  currentBootCount: Int?,
): TimerCheckpoint = TimerCheckpoint(
  utcAnchorMillis = nowUtcMs,
  elapsedAnchorMillis = nowElapsedMs,
  accumulatedWorkoutMs = 0L,
  timerMode = TimerMode.REST_COUNTDOWN,
  restEndUtcMillis = null,
  restRemainingAtAnchorMs = null,
  restDurationMs = 0L,
  stopwatchAccumulatedMs = 0L,
  stopwatchRunning = false,
  isPaused = false,
  pendingPauseOnRestZero = false,
  bootCount = currentBootCount,
)

internal fun advanceCheckpoint(
  base: TimerCheckpoint,
  deltaMs: Long,
  nowElapsedMs: Long,
  nowUtcMs: Long,
  bootCount: Int?,
): Pair<TimerCheckpoint, Boolean> {
  if (base.isPaused) {
    val anchored = base.copy(
      utcAnchorMillis = nowUtcMs,
      elapsedAnchorMillis = nowElapsedMs,
      bootCount = bootCount,
    )
    return anchored to false
  }

  val restAtAnchor = base.restRemainingAtAnchorMs
  val restCompleted = restAtAnchor != null && restAtAnchor > 0L && deltaMs >= restAtAnchor
  val activeDelta = if (base.pendingPauseOnRestZero && restAtAnchor != null) {
    minOf(deltaMs, restAtAnchor)
  } else {
    deltaMs
  }

  val nextWorkoutMs = base.accumulatedWorkoutMs + activeDelta
  val nextStopwatchMs = if (base.stopwatchRunning) {
    base.stopwatchAccumulatedMs + activeDelta
  } else {
    base.stopwatchAccumulatedMs
  }

  val nextRestRemaining: Long? = when {
    restAtAnchor == null -> null
    restCompleted -> null
    else -> (restAtAnchor - deltaMs).coerceAtLeast(0L).takeIf { it > 0L }
  }

  val shouldAutoPause = restCompleted && base.pendingPauseOnRestZero
  val anchored = base.copy(
    utcAnchorMillis = nowUtcMs,
    elapsedAnchorMillis = nowElapsedMs,
    accumulatedWorkoutMs = nextWorkoutMs,
    restRemainingAtAnchorMs = nextRestRemaining,
    restEndUtcMillis = nextRestRemaining?.let { nowUtcMs + it },
    stopwatchAccumulatedMs = nextStopwatchMs,
    stopwatchRunning = if (shouldAutoPause) false else base.stopwatchRunning,
    isPaused = if (shouldAutoPause) true else base.isPaused,
    pendingPauseOnRestZero = if (restCompleted) false else base.pendingPauseOnRestZero,
    bootCount = bootCount,
  )
  return anchored to restCompleted
}

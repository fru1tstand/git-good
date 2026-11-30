package me.fru1t.gitgood.infra.timer

import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot

/**
 * Pure monotonic-clock timer state machine with UTC reboot checkpoint reconstruction.
 *
 * Within a boot, active durations compute from [nowElapsedMs] against the anchored monotonic clock,
 * ignoring wall-clock/DST shifts. Across a reboot, elapsed time reconstructs from the UTC delta
 * and immediately re-anchors to the new boot's monotonic clock.
 */
class TimerStateMachine {
  private var state: TimerCheckpoint? = null

  val isActive: Boolean
    get() = state != null

  fun restore(
    checkpoint: TimerCheckpoint?,
    nowElapsedMs: Long,
    nowUtcMs: Long,
    currentBootCount: Int?,
  ): TimerTransition {
    if (checkpoint == null) {
      state = null
      return TimerTransition(snapshot = TimerSnapshot(), checkpoint = null, isSessionActive = false)
    }
    val rebooted = nowElapsedMs < checkpoint.elapsedAnchorMillis ||
      (currentBootCount != null && checkpoint.bootCount != null && currentBootCount != checkpoint.bootCount)
    val deltaMs = if (rebooted) {
      (nowUtcMs - checkpoint.utcAnchorMillis).coerceAtLeast(0L)
    } else {
      (nowElapsedMs - checkpoint.elapsedAnchorMillis).coerceAtLeast(0L)
    }
    val baseRestRemaining = if (rebooted) {
      checkpoint.restEndUtcMillis?.let { (it - checkpoint.utcAnchorMillis).coerceAtLeast(0L) }
        ?: checkpoint.restRemainingAtAnchorMs
    } else {
      checkpoint.restRemainingAtAnchorMs
    }
    val (anchored, restCompleted) = advanceCheckpoint(
      base = checkpoint.copy(restRemainingAtAnchorMs = baseRestRemaining),
      deltaMs = deltaMs,
      nowElapsedMs = nowElapsedMs,
      nowUtcMs = nowUtcMs,
      bootCount = currentBootCount ?: checkpoint.bootCount,
    )
    return commit(anchored, restCompletedAlert = restCompleted)
  }

  fun syncTick(nowElapsedMs: Long, nowUtcMs: Long, currentBootCount: Int?): TimerTransition {
    val current = state ?: return TimerTransition(TimerSnapshot(), null, isSessionActive = false)
    return restore(current, nowElapsedMs, nowUtcMs, currentBootCount)
  }

  fun startWorkoutTimer(
    initialElapsedMs: Long,
    nowElapsedMs: Long,
    nowUtcMs: Long,
    currentBootCount: Int?,
  ): TimerTransition {
    val synced = syncCurrentOrEmpty(nowElapsedMs, nowUtcMs, currentBootCount)
    return commit(
      synced.copy(
        utcAnchorMillis = nowUtcMs,
        elapsedAnchorMillis = nowElapsedMs,
        accumulatedWorkoutMs = initialElapsedMs.coerceAtLeast(0L),
        isPaused = false,
        pendingPauseOnRestZero = false,
        bootCount = currentBootCount,
      ),
    )
  }

  fun startRestTimer(
    durationSec: Int,
    nowElapsedMs: Long,
    nowUtcMs: Long,
    currentBootCount: Int?,
  ): TimerTransition {
    val synced = syncCurrentOrEmpty(nowElapsedMs, nowUtcMs, currentBootCount)
    val durationMs = durationSec.coerceAtLeast(0) * 1_000L
    val remaining = if (durationMs > 0L) durationMs else null
    return commit(
      synced.copy(
        utcAnchorMillis = nowUtcMs,
        elapsedAnchorMillis = nowElapsedMs,
        timerMode = TimerMode.REST_COUNTDOWN,
        restRemainingAtAnchorMs = remaining,
        restEndUtcMillis = remaining?.let { nowUtcMs + it },
        restDurationMs = durationMs,
        isPaused = false,
        pendingPauseOnRestZero = false,
        bootCount = currentBootCount,
      ),
    )
  }

  fun adjustRest(
    deltaSec: Int,
    nowElapsedMs: Long,
    nowUtcMs: Long,
    currentBootCount: Int?,
  ): TimerTransition {
    val synced = syncCurrentOrEmpty(nowElapsedMs, nowUtcMs, currentBootCount)
    val existing = synced.restRemainingAtAnchorMs ?: 0L
    val updated = (existing + deltaSec * 1_000L).coerceAtLeast(0L)
    val next = if (updated == 0L) {
      val shouldPause = synced.pendingPauseOnRestZero || synced.isPaused
      synced.copy(
        utcAnchorMillis = nowUtcMs,
        elapsedAnchorMillis = nowElapsedMs,
        restRemainingAtAnchorMs = null,
        restEndUtcMillis = null,
        isPaused = shouldPause,
        pendingPauseOnRestZero = false,
        stopwatchRunning = if (shouldPause) false else synced.stopwatchRunning,
        bootCount = currentBootCount,
      )
    } else {
      synced.copy(
        utcAnchorMillis = nowUtcMs,
        elapsedAnchorMillis = nowElapsedMs,
        restRemainingAtAnchorMs = updated,
        restEndUtcMillis = nowUtcMs + updated,
        restDurationMs = maxOf(synced.restDurationMs, updated),
        bootCount = currentBootCount,
      )
    }
    return commit(next)
  }

  fun skipRest(nowElapsedMs: Long, nowUtcMs: Long, currentBootCount: Int?): TimerTransition {
    val current = state ?: return TimerTransition(TimerSnapshot(), null, isSessionActive = false)
    val synced = restore(current, nowElapsedMs, nowUtcMs, currentBootCount).checkpoint ?: current
    val shouldPause = synced.pendingPauseOnRestZero || synced.isPaused
    return commit(
      synced.copy(
        utcAnchorMillis = nowUtcMs,
        elapsedAnchorMillis = nowElapsedMs,
        restRemainingAtAnchorMs = null,
        restEndUtcMillis = null,
        restDurationMs = 0L,
        isPaused = shouldPause,
        pendingPauseOnRestZero = false,
        stopwatchRunning = if (shouldPause) false else synced.stopwatchRunning,
        bootCount = currentBootCount,
      ),
    )
  }

  fun startStopwatch(nowElapsedMs: Long, nowUtcMs: Long, currentBootCount: Int?): TimerTransition {
    val synced = syncCurrentOrEmpty(nowElapsedMs, nowUtcMs, currentBootCount)
    return commit(
      synced.copy(
        utcAnchorMillis = nowUtcMs,
        elapsedAnchorMillis = nowElapsedMs,
        timerMode = TimerMode.STOPWATCH,
        stopwatchRunning = true,
        isPaused = false,
        bootCount = currentBootCount,
      ),
    )
  }

  fun pauseStopwatch(nowElapsedMs: Long, nowUtcMs: Long, currentBootCount: Int?): TimerTransition {
    val current = state ?: return TimerTransition(TimerSnapshot(), null, isSessionActive = false)
    val synced = restore(current, nowElapsedMs, nowUtcMs, currentBootCount).checkpoint ?: current
    return commit(
      synced.copy(
        utcAnchorMillis = nowUtcMs,
        elapsedAnchorMillis = nowElapsedMs,
        stopwatchRunning = false,
        bootCount = currentBootCount,
      ),
    )
  }

  fun resetStopwatch(nowElapsedMs: Long, nowUtcMs: Long, currentBootCount: Int?): TimerTransition {
    val current = state ?: return TimerTransition(TimerSnapshot(), null, isSessionActive = false)
    val synced = restore(current, nowElapsedMs, nowUtcMs, currentBootCount).checkpoint ?: current
    return commit(
      synced.copy(
        utcAnchorMillis = nowUtcMs,
        elapsedAnchorMillis = nowElapsedMs,
        stopwatchAccumulatedMs = 0L,
        stopwatchRunning = false,
        bootCount = currentBootCount,
      ),
    )
  }

  fun pauseForHub(nowElapsedMs: Long, nowUtcMs: Long, currentBootCount: Int?): TimerTransition {
    val synced = syncCurrentOrEmpty(nowElapsedMs, nowUtcMs, currentBootCount)
    val hasActiveRest = (synced.restRemainingAtAnchorMs ?: 0L) > 0L
    val next = if (hasActiveRest) {
      synced.copy(
        utcAnchorMillis = nowUtcMs,
        elapsedAnchorMillis = nowElapsedMs,
        pendingPauseOnRestZero = true,
        bootCount = currentBootCount,
      )
    } else {
      synced.copy(
        utcAnchorMillis = nowUtcMs,
        elapsedAnchorMillis = nowElapsedMs,
        isPaused = true,
        pendingPauseOnRestZero = false,
        stopwatchRunning = false,
        bootCount = currentBootCount,
      )
    }
    return commit(next)
  }

  fun resumeFromHub(nowElapsedMs: Long, nowUtcMs: Long, currentBootCount: Int?): TimerTransition {
    val synced = syncCurrentOrEmpty(nowElapsedMs, nowUtcMs, currentBootCount)
    return commit(
      synced.copy(
        utcAnchorMillis = nowUtcMs,
        elapsedAnchorMillis = nowElapsedMs,
        isPaused = false,
        pendingPauseOnRestZero = false,
        bootCount = currentBootCount,
      ),
    )
  }

  fun stopAll(): TimerTransition {
    state = null
    return TimerTransition(snapshot = TimerSnapshot(), checkpoint = null, isSessionActive = false)
  }

  private fun syncCurrentOrEmpty(
    nowElapsedMs: Long,
    nowUtcMs: Long,
    currentBootCount: Int?,
  ): TimerCheckpoint {
    val current = state ?: return emptyCheckpoint(nowElapsedMs, nowUtcMs, currentBootCount)
    return restore(current, nowElapsedMs, nowUtcMs, currentBootCount).checkpoint ?: current
  }

  private fun commit(
    checkpoint: TimerCheckpoint,
    restCompletedAlert: Boolean = false,
  ): TimerTransition {
    state = checkpoint
    val shouldTick = !checkpoint.isPaused || (checkpoint.restRemainingAtAnchorMs ?: 0L) > 0L
    return TimerTransition(
      snapshot = checkpoint.toSnapshot(),
      checkpoint = checkpoint,
      isSessionActive = true,
      restCompletedAlert = restCompletedAlert,
      shouldRunTickLoop = shouldTick,
    )
  }
}

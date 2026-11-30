package me.fru1t.gitgood.infra.timer

import android.content.Context
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import me.fru1t.gitgood.core.contracts.workout.TimerMode

/**
 * Lightweight persisted timer state used to survive process death and device reboots.
 *
 * Within a single boot, active durations are computed exclusively from [elapsedAnchorMillis]
 * against `ClockProvider.elapsedRealtimeMillis()` so DST or wall-clock jumps never distort timers.
 * Across a device reboot (detected via monotonic clock reset or boot-count change), elapsed deltas
 * are reconstructed from [utcAnchorMillis] and [restEndUtcMillis].
 */
data class TimerCheckpoint(
  val utcAnchorMillis: Long,
  val elapsedAnchorMillis: Long,
  val accumulatedWorkoutMs: Long,
  val timerMode: TimerMode,
  val restEndUtcMillis: Long?,
  val restRemainingAtAnchorMs: Long?,
  val restDurationMs: Long,
  val stopwatchAccumulatedMs: Long,
  val stopwatchRunning: Boolean,
  val isPaused: Boolean,
  val pendingPauseOnRestZero: Boolean,
  val bootCount: Int? = null,
)

/** Persistence port for [TimerCheckpoint]. */
interface TimerCheckpointStore {
  fun load(): TimerCheckpoint?
  fun save(checkpoint: TimerCheckpoint)
  fun clear()
}

/** Provides the device boot sequence counter when available, or `null` if unavailable. */
fun interface BootCountProvider {
  fun getBootCount(): Int?
}

@Singleton
class AndroidBootCountProvider @Inject constructor(
  @param:ApplicationContext private val context: Context,
) : BootCountProvider {
  override fun getBootCount(): Int? = runCatching {
    val count = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
    if (count >= 0) count else null
  }.getOrNull()
}

@Singleton
class SharedPreferencesTimerCheckpointStore @Inject constructor(
  @ApplicationContext context: Context,
) : TimerCheckpointStore {
  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun load(): TimerCheckpoint? {
    if (!prefs.getBoolean(KEY_ACTIVE, false)) return null
    val timerModeName = prefs.getString(KEY_TIMER_MODE, TimerMode.REST_COUNTDOWN.name)
    val timerMode = runCatching { TimerMode.valueOf(timerModeName ?: "") }
      .getOrDefault(TimerMode.REST_COUNTDOWN)
    val restEndUtc = if (prefs.contains(KEY_REST_END_UTC)) prefs.getLong(KEY_REST_END_UTC, 0L) else null
    val restRem = if (prefs.contains(KEY_REST_REM_ANCHOR)) {
      prefs.getLong(KEY_REST_REM_ANCHOR, 0L)
    } else {
      null
    }
    val bootCount = if (prefs.contains(KEY_BOOT_COUNT)) prefs.getInt(KEY_BOOT_COUNT, -1) else -1
    return TimerCheckpoint(
      utcAnchorMillis = prefs.getLong(KEY_UTC_ANCHOR, 0L),
      elapsedAnchorMillis = prefs.getLong(KEY_ELAPSED_ANCHOR, 0L),
      accumulatedWorkoutMs = prefs.getLong(KEY_ACCUMULATED_WORKOUT, 0L),
      timerMode = timerMode,
      restEndUtcMillis = restEndUtc,
      restRemainingAtAnchorMs = restRem,
      restDurationMs = prefs.getLong(KEY_REST_DURATION, 0L),
      stopwatchAccumulatedMs = prefs.getLong(KEY_STOPWATCH_ACCUMULATED, 0L),
      stopwatchRunning = prefs.getBoolean(KEY_STOPWATCH_RUNNING, false),
      isPaused = prefs.getBoolean(KEY_IS_PAUSED, false),
      pendingPauseOnRestZero = prefs.getBoolean(KEY_PENDING_PAUSE, false),
      bootCount = if (bootCount >= 0) bootCount else null,
    )
  }

  override fun save(checkpoint: TimerCheckpoint) {
    prefs.edit().apply {
      putBoolean(KEY_ACTIVE, true)
      putLong(KEY_UTC_ANCHOR, checkpoint.utcAnchorMillis)
      putLong(KEY_ELAPSED_ANCHOR, checkpoint.elapsedAnchorMillis)
      putLong(KEY_ACCUMULATED_WORKOUT, checkpoint.accumulatedWorkoutMs)
      putString(KEY_TIMER_MODE, checkpoint.timerMode.name)
      if (checkpoint.restEndUtcMillis != null) {
        putLong(KEY_REST_END_UTC, checkpoint.restEndUtcMillis)
      } else {
        remove(KEY_REST_END_UTC)
      }
      if (checkpoint.restRemainingAtAnchorMs != null) {
        putLong(KEY_REST_REM_ANCHOR, checkpoint.restRemainingAtAnchorMs)
      } else {
        remove(KEY_REST_REM_ANCHOR)
      }
      putLong(KEY_REST_DURATION, checkpoint.restDurationMs)
      putLong(KEY_STOPWATCH_ACCUMULATED, checkpoint.stopwatchAccumulatedMs)
      putBoolean(KEY_STOPWATCH_RUNNING, checkpoint.stopwatchRunning)
      putBoolean(KEY_IS_PAUSED, checkpoint.isPaused)
      putBoolean(KEY_PENDING_PAUSE, checkpoint.pendingPauseOnRestZero)
      if (checkpoint.bootCount != null) {
        putInt(KEY_BOOT_COUNT, checkpoint.bootCount)
      } else {
        remove(KEY_BOOT_COUNT)
      }
      apply()
    }
  }

  override fun clear() {
    prefs.edit().clear().apply()
  }

  private companion object {
    const val PREFS_NAME = "gitgood_timer_checkpoint"
    const val KEY_ACTIVE = "active"
    const val KEY_UTC_ANCHOR = "utc_anchor"
    const val KEY_ELAPSED_ANCHOR = "elapsed_anchor"
    const val KEY_ACCUMULATED_WORKOUT = "accumulated_workout"
    const val KEY_TIMER_MODE = "timer_mode"
    const val KEY_REST_END_UTC = "rest_end_utc"
    const val KEY_REST_REM_ANCHOR = "rest_rem_anchor"
    const val KEY_REST_DURATION = "rest_duration"
    const val KEY_STOPWATCH_ACCUMULATED = "stopwatch_accumulated"
    const val KEY_STOPWATCH_RUNNING = "stopwatch_running"
    const val KEY_IS_PAUSED = "is_paused"
    const val KEY_PENDING_PAUSE = "pending_pause"
    const val KEY_BOOT_COUNT = "boot_count"
  }
}

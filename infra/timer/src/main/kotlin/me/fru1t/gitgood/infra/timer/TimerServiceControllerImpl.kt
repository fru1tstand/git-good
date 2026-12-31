package me.fru1t.gitgood.infra.timer

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern

/**
 * Singleton [TimerServiceController] backed by [TimerStateMachine] (monotonic
 * `ClockProvider.elapsedRealtimeMillis()` + UTC reboot checkpoints), `WorkoutTimerForegroundService`,
 * and media-channel audio/haptics ([TimerAlertPlayer]).
 */
@Singleton
class TimerServiceControllerImpl @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val clockProvider: ClockProvider,
  private val dispatcherProvider: DispatcherProvider,
  private val preferencesStore: PreferencesStore,
  private val checkpointStore: TimerCheckpointStore,
  private val alertPlayer: TimerAlertPlayer,
  private val bootCountProvider: BootCountProvider,
) : TimerServiceController {

  private val stateLock = Any()
  private val stateMachine = TimerStateMachine()
  private val scope = CoroutineScope(SupervisorJob() + dispatcherProvider.default)
  private val _timerState = MutableStateFlow(TimerSnapshot())
  override val timerState: StateFlow<TimerSnapshot> = _timerState.asStateFlow()

  @Volatile
  private var latestPreferences: UserPreferences = UserPreferences()
  private var tickJob: Job? = null

  init {
    TimerEntryPointResolver.fallbackController = this
    observePreferences()
    recoverPersistedCheckpoint()
  }

  override fun startWorkoutTimer(initialElapsedMs: Long) {
    val transition = applyTransition { e, u, b -> startWorkoutTimer(initialElapsedMs, e, u, b) }
    if (transition.isSessionActive) startForegroundServiceSafely()
  }

  override fun startRestTimer(durationSec: Int) {
    val transition = applyTransition { e, u, b -> startRestTimer(durationSec, e, u, b) }
    if (transition.isSessionActive) startForegroundServiceSafely()
  }

  override fun adjustRest(deltaSec: Int) {
    applyTransition { e, u, b -> adjustRest(deltaSec, e, u, b) }
  }

  override fun skipRest() {
    applyTransition { e, u, b -> skipRest(e, u, b) }
  }

  override fun startStopwatch() {
    val transition = applyTransition { e, u, b -> startStopwatch(e, u, b) }
    if (transition.isSessionActive) startForegroundServiceSafely()
  }

  override fun pauseStopwatch() {
    applyTransition { e, u, b -> pauseStopwatch(e, u, b) }
  }

  override fun resetStopwatch() {
    applyTransition { e, u, b -> resetStopwatch(e, u, b) }
  }

  override fun pauseForHub() {
    applyTransition { e, u, b -> pauseForHub(e, u, b) }
  }

  override fun resumeFromHub() {
    val transition = applyTransition { e, u, b -> resumeFromHub(e, u, b) }
    if (transition.isSessionActive) startForegroundServiceSafely()
  }

  override fun stopAll() {
    synchronized(stateLock) {
      tickJob?.cancel()
      tickJob = null
      val transition = stateMachine.stopAll()
      checkpointStore.clear()
      _timerState.value = transition.snapshot
    }
    stopForegroundServiceSafely()
  }

  override fun previewChime(sound: ChimeSound, volume: Float) {
    alertPlayer.playChime(sound, volume.coerceIn(0f, 1f))
  }

  override fun previewVibration(pattern: VibratePattern, intensity: VibrateIntensity) {
    alertPlayer.playVibration(pattern, intensity)
  }

  internal fun hasActiveSession(): Boolean = synchronized(stateLock) { stateMachine.isActive }

  internal fun shutdownForTest() {
    synchronized(stateLock) {
      tickJob?.cancel()
      tickJob = null
    }
    scope.cancel()
  }

  internal fun tickNow() {
    applyTransition { e, u, b -> syncTick(e, u, b) }
  }

  private fun recoverPersistedCheckpoint() {
    val persisted = checkpointStore.load() ?: return
    val transition = applyTransition { e, u, b -> restore(persisted, e, u, b) }
    if (transition.shouldRunTickLoop) {
      startForegroundServiceSafely()
    }
  }

  private inline fun applyTransition(
    block: TimerStateMachine.(nowElapsedMs: Long, nowUtcMs: Long, bootCount: Int?) -> TimerTransition,
  ): TimerTransition {
    val transition = synchronized(stateLock) {
      val result = stateMachine.block(
        clockProvider.elapsedRealtimeMillis(),
        clockProvider.nowUtcMillis(),
        bootCountProvider.getBootCount(),
      )
      if (result.checkpoint != null) {
        checkpointStore.save(result.checkpoint)
      }
      _timerState.value = result.snapshot
      updateTickLoopLocked(result.shouldRunTickLoop)
      result
    }
    if (transition.restCompletedAlert) {
      triggerRestCompleteAlert()
    }
    return transition
  }

  private fun updateTickLoopLocked(shouldRun: Boolean) {
    if (!shouldRun) {
      tickJob?.cancel()
      tickJob = null
      return
    }
    if (tickJob?.isActive == true) return
    tickJob = scope.launch {
      while (isActive) {
        delay(TICK_INTERVAL_MS)
        tickNow()
      }
    }
  }

  private fun observePreferences() {
    scope.launch {
      runCatching {
        preferencesStore.observePreferences().collect { prefs ->
          latestPreferences = prefs
        }
      }
    }
  }

  private fun triggerRestCompleteAlert() {
    scope.launch {
      val prefs = runCatching { preferencesStore.getPreferences() }
        .getOrDefault(latestPreferences)
      alertPlayer.playRestCompleteAlert(prefs)
    }
  }

  private fun startForegroundServiceSafely() {
    runCatching {
      val intent = Intent(context, WorkoutTimerForegroundService::class.java)
      ContextCompat.startForegroundService(context, intent)
    }
  }

  private fun stopForegroundServiceSafely() {
    runCatching {
      context.stopService(Intent(context, WorkoutTimerForegroundService::class.java))
    }
  }

  private companion object {
    const val TICK_INTERVAL_MS = 1_000L
  }
}

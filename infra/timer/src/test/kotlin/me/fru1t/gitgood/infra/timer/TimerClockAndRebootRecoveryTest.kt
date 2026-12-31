package me.fru1t.gitgood.infra.timer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TimerClockAndRebootRecoveryTest {

  private lateinit var context: Context
  private lateinit var checkpointStore: SharedPreferencesTimerCheckpointStore
  private lateinit var clock: FakeClockProvider
  private val recordedAlerts = mutableListOf<UserPreferences>()
  private val createdControllers = mutableListOf<TimerServiceControllerImpl>()
  private var fakeBootCount: Int = 1

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    checkpointStore = SharedPreferencesTimerCheckpointStore(context)
    checkpointStore.clear()
    clock = FakeClockProvider(
      initialUtcMillis = 1_768_478_400_000L,
      initialElapsedRealtimeMs = 10_000L,
    )
    recordedAlerts.clear()
    fakeBootCount = 1
  }

  @After
  fun tearDown() {
    createdControllers.forEach { it.shutdownForTest() }
    createdControllers.clear()
  }

  private fun TestScope.createController(): TimerServiceControllerImpl {
    val scheduler = testScheduler
    val dispatchers = FakeDispatcherProvider(
      main = StandardTestDispatcher(scheduler),
      io = StandardTestDispatcher(scheduler),
      default = StandardTestDispatcher(scheduler),
    )
    return TimerServiceControllerImpl(
      context = context,
      clockProvider = clock,
      dispatcherProvider = dispatchers,
      preferencesStore = FakePreferencesStore(),
      checkpointStore = checkpointStore,
      alertPlayer = object : TimerAlertPlayer {
        override fun playRestCompleteAlert(preferences: UserPreferences) {
          recordedAlerts.add(preferences)
        }

        override fun playChime(sound: ChimeSound, volume: Float) = Unit

        override fun playVibration(pattern: VibratePattern, intensity: VibrateIntensity) = Unit
      },
      bootCountProvider = BootCountProvider { fakeBootCount },
    ).also { createdControllers.add(it) }
  }

  @Test
  fun dstAndWallClockShift_doesNotCorruptWorkoutOrRestTimers() = runTest {
    val controller = createController()
    runCurrent()

    controller.startWorkoutTimer(initialElapsedMs = 5_000L)
    controller.startRestTimer(durationSec = 60)

    // +1h DST / manual wall-clock shift while monotonic clock advances 10,000ms
    clock.utcMillis += 3_600_000L
    repeat(10) {
      clock.elapsedRealtimeMs += 1_000L
      advanceTimeBy(1_000L)
      runCurrent()
    }

    val stateAfterForwardShift = controller.timerState.value
    assertEquals(15_000L, stateAfterForwardShift.elapsedWorkoutMs)
    assertEquals(50_000L, stateAfterForwardShift.restRemainingMs)

    // -1h backward wall-clock shift while monotonic clock advances 5,000ms
    clock.utcMillis -= 3_600_000L
    repeat(5) {
      clock.elapsedRealtimeMs += 1_000L
      advanceTimeBy(1_000L)
      runCurrent()
    }

    val stateAfterBackwardShift = controller.timerState.value
    assertEquals(20_000L, stateAfterBackwardShift.elapsedWorkoutMs)
    assertEquals(45_000L, stateAfterBackwardShift.restRemainingMs)

    controller.stopAll()
  }

  @Test
  fun rebootCheckpointRecovery_reconstructsElapsedAndRemainingFromUtcDelta() = runTest {
    clock.elapsedRealtimeMs = 100_000L
    val initialUtc = clock.utcMillis
    val controllerBeforeReboot = createController()
    runCurrent()

    controllerBeforeReboot.startWorkoutTimer(initialElapsedMs = 20_000L)
    controllerBeforeReboot.startRestTimer(durationSec = 90)
    controllerBeforeReboot.shutdownForTest()

    checkpointStore.save(
      TimerCheckpoint(
        utcAnchorMillis = initialUtc,
        elapsedAnchorMillis = 100_000L,
        accumulatedWorkoutMs = 20_000L,
        timerMode = TimerMode.REST_COUNTDOWN,
        restEndUtcMillis = initialUtc + 90_000L,
        restRemainingAtAnchorMs = 90_000L,
        restDurationMs = 90_000L,
        stopwatchAccumulatedMs = 0L,
        stopwatchRunning = false,
        isPaused = false,
        pendingPauseOnRestZero = false,
        bootCount = 1,
      ),
    )

    // Reboot: elapsedRealtime resets lower (5,000ms) while UTC advanced 45,000ms
    clock.elapsedRealtimeMs = 5_000L
    clock.utcMillis = initialUtc + 45_000L
    fakeBootCount = 2

    val recoveredController = createController()
    runCurrent()

    val recovered = recoveredController.timerState.value
    assertEquals(65_000L, recovered.elapsedWorkoutMs)
    assertEquals(45_000L, recovered.restRemainingMs)
    assertFalse(recovered.isPaused)

    repeat(5) {
      clock.elapsedRealtimeMs += 1_000L
      clock.utcMillis += 1_000L
      advanceTimeBy(1_000L)
      runCurrent()
    }
    assertEquals(70_000L, recoveredController.timerState.value.elapsedWorkoutMs)
    assertEquals(40_000L, recoveredController.timerState.value.restRemainingMs)

    recoveredController.stopAll()
  }

  @Test
  fun rebootRecovery_withPendingPauseAndExpiredRest_freezesElapsedAtRestCompletion() = runTest {
    val initialUtc = clock.utcMillis
    checkpointStore.save(
      TimerCheckpoint(
        utcAnchorMillis = initialUtc,
        elapsedAnchorMillis = 80_000L,
        accumulatedWorkoutMs = 30_000L,
        timerMode = TimerMode.REST_COUNTDOWN,
        restEndUtcMillis = initialUtc + 60_000L,
        restRemainingAtAnchorMs = 60_000L,
        restDurationMs = 60_000L,
        stopwatchAccumulatedMs = 0L,
        stopwatchRunning = false,
        isPaused = false,
        pendingPauseOnRestZero = true,
        bootCount = 1,
      ),
    )

    clock.elapsedRealtimeMs = 4_000L
    clock.utcMillis = initialUtc + 100_000L
    fakeBootCount = 2

    val controller = createController()
    runCurrent()

    val state = controller.timerState.value
    assertTrue(state.isPaused)
    assertFalse(state.pendingPauseOnRestZero)
    assertNull(state.restRemainingMs)
    assertEquals(90_000L, state.elapsedWorkoutMs)
    assertEquals(1, recordedAlerts.size)

    controller.stopAll()
  }
}

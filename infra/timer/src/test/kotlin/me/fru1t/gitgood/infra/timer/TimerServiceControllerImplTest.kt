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
class TimerServiceControllerImplTest {

  private lateinit var context: Context
  private lateinit var checkpointStore: SharedPreferencesTimerCheckpointStore
  private lateinit var preferencesStore: FakePreferencesStore
  private lateinit var clock: FakeClockProvider
  private val recordedAlerts = mutableListOf<UserPreferences>()
  private val recordedChimePreviews = mutableListOf<Pair<ChimeSound, Float>>()
  private val recordedVibrationPreviews = mutableListOf<Pair<VibratePattern, VibrateIntensity>>()
  private val createdControllers = mutableListOf<TimerServiceControllerImpl>()

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    checkpointStore = SharedPreferencesTimerCheckpointStore(context)
    checkpointStore.clear()
    preferencesStore = FakePreferencesStore()
    clock = FakeClockProvider(initialElapsedRealtimeMs = 10_000L)
    recordedAlerts.clear()
    recordedChimePreviews.clear()
    recordedVibrationPreviews.clear()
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
      preferencesStore = preferencesStore,
      checkpointStore = checkpointStore,
      alertPlayer = object : TimerAlertPlayer {
        override fun playRestCompleteAlert(preferences: UserPreferences) {
          recordedAlerts.add(preferences)
        }

        override fun playChime(sound: ChimeSound, volume: Float) {
          recordedChimePreviews.add(sound to volume)
        }

        override fun playVibration(pattern: VibratePattern, intensity: VibrateIntensity) {
          recordedVibrationPreviews.add(pattern to intensity)
        }
      },
      bootCountProvider = BootCountProvider { 1 },
    ).also { createdControllers.add(it) }
  }

  private fun TestScope.advanceMonotonicAndTicks(seconds: Int) {
    repeat(seconds) {
      clock.elapsedRealtimeMs += 1_000L
      clock.utcMillis += 1_000L
      advanceTimeBy(1_000L)
      runCurrent()
    }
  }

  @Test
  fun pauseForHub_defersPauseWhileRestActive_autoPausesAndAlertsAtZero() = runTest {
    val controller = createController()
    runCurrent()

    controller.startWorkoutTimer(initialElapsedMs = 10_000L)
    controller.startRestTimer(durationSec = 90)
    controller.pauseForHub()

    val pending = controller.timerState.value
    assertFalse(pending.isPaused)
    assertTrue(pending.pendingPauseOnRestZero)
    assertEquals(90_000L, pending.restRemainingMs)

    advanceMonotonicAndTicks(30)
    val mid = controller.timerState.value
    assertFalse(mid.isPaused)
    assertTrue(mid.pendingPauseOnRestZero)
    assertEquals(40_000L, mid.elapsedWorkoutMs)
    assertEquals(60_000L, mid.restRemainingMs)
    assertEquals(0, recordedAlerts.size)

    advanceMonotonicAndTicks(60)
    val finished = controller.timerState.value
    assertTrue(finished.isPaused)
    assertFalse(finished.pendingPauseOnRestZero)
    assertNull(finished.restRemainingMs)
    assertEquals(100_000L, finished.elapsedWorkoutMs)
    assertEquals(1, recordedAlerts.size)

    advanceMonotonicAndTicks(10)
    assertEquals(100_000L, controller.timerState.value.elapsedWorkoutMs)

    controller.resumeFromHub()
    assertFalse(controller.timerState.value.isPaused)
    advanceMonotonicAndTicks(5)
    assertEquals(105_000L, controller.timerState.value.elapsedWorkoutMs)

    controller.stopAll()
  }

  @Test
  fun pauseForHub_withoutActiveRest_pausesImmediately() = runTest {
    val controller = createController()
    runCurrent()

    controller.startWorkoutTimer(initialElapsedMs = 5_000L)
    controller.pauseForHub()
    assertTrue(controller.timerState.value.isPaused)
    assertFalse(controller.timerState.value.pendingPauseOnRestZero)

    advanceMonotonicAndTicks(10)
    assertEquals(5_000L, controller.timerState.value.elapsedWorkoutMs)

    controller.stopAll()
  }

  @Test
  fun adjustRestClampsAtZero_skipRestHonorsPendingPause_andStopwatchControls() = runTest {
    val controller = createController()
    runCurrent()

    controller.startWorkoutTimer()
    controller.startRestTimer(durationSec = 20)
    controller.adjustRest(deltaSec = 30)
    assertEquals(50_000L, controller.timerState.value.restRemainingMs)
    assertEquals(50_000L, controller.timerState.value.restDurationMs)

    controller.adjustRest(deltaSec = -30)
    assertEquals(20_000L, controller.timerState.value.restRemainingMs)

    controller.adjustRest(deltaSec = -30)
    assertNull(controller.timerState.value.restRemainingMs)

    controller.startRestTimer(durationSec = 45)
    controller.pauseForHub()
    controller.skipRest()
    assertTrue(controller.timerState.value.isPaused)
    assertFalse(controller.timerState.value.pendingPauseOnRestZero)
    assertNull(controller.timerState.value.restRemainingMs)

    controller.resumeFromHub()
    controller.startStopwatch()
    assertEquals(TimerMode.STOPWATCH, controller.timerState.value.timerMode)
    advanceMonotonicAndTicks(4)
    assertEquals(4_000L, controller.timerState.value.stopwatchMs)

    controller.pauseStopwatch()
    advanceMonotonicAndTicks(3)
    assertEquals(4_000L, controller.timerState.value.stopwatchMs)

    controller.resetStopwatch()
    assertEquals(0L, controller.timerState.value.stopwatchMs)

    controller.previewChime(ChimeSound.BELL, 0.7f)
    assertEquals(listOf(ChimeSound.BELL to 0.7f), recordedChimePreviews)
    assertTrue(recordedVibrationPreviews.isEmpty())

    controller.previewVibration(VibratePattern.TRIPLE, VibrateIntensity.STRONG)
    assertEquals(listOf(VibratePattern.TRIPLE to VibrateIntensity.STRONG), recordedVibrationPreviews)
    assertEquals(1, recordedChimePreviews.size)

    controller.stopAll()
    assertNull(checkpointStore.load())
    assertEquals(0L, controller.timerState.value.elapsedWorkoutMs)
  }
}

package me.fru1t.gitgood.infra.timer

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Vibrator
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TimerNotificationAndServiceTest {

  private lateinit var context: Context
  private lateinit var checkpointStore: SharedPreferencesTimerCheckpointStore
  private lateinit var clock: FakeClockProvider

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    checkpointStore = SharedPreferencesTimerCheckpointStore(context)
    checkpointStore.clear()
    clock = FakeClockProvider(initialElapsedRealtimeMs = 1_000L)
  }

  private fun TestScope.createController(): TimerServiceControllerImpl {
    val dispatchers = FakeDispatcherProvider(
      main = StandardTestDispatcher(testScheduler),
      io = StandardTestDispatcher(testScheduler),
      default = StandardTestDispatcher(testScheduler),
    )
    return TimerServiceControllerImpl(
      context = context,
      clockProvider = clock,
      dispatcherProvider = dispatchers,
      preferencesStore = FakePreferencesStore(),
      checkpointStore = checkpointStore,
      alertPlayer = object : TimerAlertPlayer {
        override fun playRestCompleteAlert(preferences: UserPreferences) = Unit
        override fun playChime(sound: ChimeSound, volume: Float) = Unit
        override fun playVibration(pattern: VibratePattern, intensity: VibrateIntensity) = Unit
      },
      bootCountProvider = BootCountProvider { 1 },
    )
  }

  @Test
  fun notificationIncludesFormattedTimers_andAdd30sAndSkipBroadcastsMutateController() = runTest {
    val controller = createController()
    runCurrent()

    controller.startWorkoutTimer(initialElapsedMs = 65_000L)
    controller.startRestTimer(durationSec = 90)

    val notification = TimerNotificationFactory.buildNotification(context, controller.timerState.value)
    val shadowNotification = shadowOf(notification)
    assertEquals("Workout Active", shadowNotification.contentTitle)
    assertTrue(shadowNotification.contentText.toString().contains("Elapsed 01:05"))
    assertTrue(shadowNotification.contentText.toString().contains("Rest 01:30"))

    val actions = notification.actions.toList()
    assertEquals(2, actions.size)
    assertEquals("+30s", actions[0].title.toString())
    assertEquals("Skip", actions[1].title.toString())

    val receiver = TimerNotificationActionReceiver()
    receiver.onReceive(
      context,
      Intent(context, TimerNotificationActionReceiver::class.java).apply {
        action = TimerNotificationFactory.ACTION_ADD_30S
      },
    )
    assertEquals(120_000L, controller.timerState.value.restRemainingMs)
    assertEquals(120_000L, controller.timerState.value.restDurationMs)

    controller.pauseForHub()
    receiver.onReceive(
      context,
      Intent(context, TimerNotificationActionReceiver::class.java).apply {
        action = TimerNotificationFactory.ACTION_SKIP_REST
      },
    )
    assertNull(controller.timerState.value.restRemainingMs)
    assertTrue(controller.timerState.value.isPaused)
    assertFalse(controller.timerState.value.pendingPauseOnRestZero)

    controller.stopAll()
  }

  @Test
  fun foregroundServiceStartsForegroundAndStopsCleanly() = runTest {
    val controller = createController()
    runCurrent()
    controller.startWorkoutTimer(initialElapsedMs = 15_000L)

    val serviceController = Robolectric.buildService(WorkoutTimerForegroundService::class.java)
      .create()
      .startCommand(0, 0)
    val service = serviceController.get()
    val shadowService = shadowOf(service)
    assertNotNull(shadowService.lastForegroundNotification)
    assertEquals(TimerNotificationFactory.NOTIFICATION_ID, shadowService.lastForegroundNotificationId)

    val manager = context.getSystemService(NotificationManager::class.java)
    assertNotNull(manager.getNotificationChannel(TimerNotificationFactory.CHANNEL_ID))

    controller.stopAll()
    val stopIntent = Intent(context, WorkoutTimerForegroundService::class.java).apply {
      action = WorkoutTimerForegroundService.ACTION_STOP
    }
    val stoppedService = Robolectric.buildService(WorkoutTimerForegroundService::class.java, stopIntent)
      .create()
      .startCommand(0, 0)
      .get()
    assertTrue(shadowOf(stoppedService).isStoppedBySelf)
    controller.shutdownForTest()
  }

  @Test
  fun alertPlayerRespectsVibrationSettingsAndSynthesizesChime() {
    val dispatchers = FakeDispatcherProvider()
    val player = AndroidTimerAlertPlayer(context, dispatchers)

    val vibrator = context.getSystemService(Vibrator::class.java)
    val shadowVibrator = shadowOf(vibrator)
    shadowVibrator.setHasVibrator(true)
    shadowVibrator.setHasAmplitudeControl(true)

    player.triggerVibration(VibratePattern.DOUBLE, VibrateIntensity.STRONG)
    assertTrue(shadowVibrator.isVibrating)

    val disabledPrefs = UserPreferences(vibratePattern = VibratePattern.NONE, chimeSound = ChimeSound.NONE)
    vibrator.cancel()
    player.playRestCompleteAlert(disabledPrefs)
    assertFalse(shadowVibrator.isVibrating)

    player.playVibration(VibratePattern.NONE, VibrateIntensity.STRONG)
    assertFalse(shadowVibrator.isVibrating)
    assertEquals(0, AndroidTimerAlertPlayer.waveformTimings(VibratePattern.NONE).size)

    val pcmBell = AndroidTimerAlertPlayer.synthesizeChimePcm(ChimeSound.BELL, 0.8f)
    assertTrue(pcmBell.isNotEmpty())
    val pcmNone = AndroidTimerAlertPlayer.synthesizeChimePcm(ChimeSound.NONE, 0.8f)
    assertEquals(0, pcmNone.size)
  }
}

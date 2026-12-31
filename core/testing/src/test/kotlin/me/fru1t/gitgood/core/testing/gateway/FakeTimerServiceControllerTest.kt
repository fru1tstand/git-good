package me.fru1t.gitgood.core.testing.gateway

import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeTimerServiceControllerTest {
  @Test
  fun pauseForHub_defersPauseWhenRestCountdownActive_andPausesAtZero() {
    val controller = FakeTimerServiceController()
    controller.startWorkoutTimer(initialElapsedMs = 10_000L)
    controller.startRestTimer(durationSec = 90)

    controller.pauseForHub()
    val pending = controller.timerState.value
    assertFalse(pending.isPaused)
    assertTrue(pending.pendingPauseOnRestZero)
    assertEquals(90_000L, pending.restRemainingMs)

    controller.simulateTick(deltaMs = 30_000L)
    val midTick = controller.timerState.value
    assertFalse(midTick.isPaused)
    assertTrue(midTick.pendingPauseOnRestZero)
    assertEquals(60_000L, midTick.restRemainingMs)
    assertEquals(40_000L, midTick.elapsedWorkoutMs)

    // Rest completes on next tick -> transitions to paused
    controller.simulateTick(deltaMs = 60_000L)
    val finishedRest = controller.timerState.value
    assertTrue(finishedRest.isPaused)
    assertFalse(finishedRest.pendingPauseOnRestZero)
    assertNull(finishedRest.restRemainingMs)
    assertEquals(100_000L, finishedRest.elapsedWorkoutMs)

    // Further ticks while paused do not advance elapsedWorkoutMs
    controller.simulateTick(deltaMs = 10_000L)
    assertEquals(100_000L, controller.timerState.value.elapsedWorkoutMs)

    controller.resumeFromHub()
    assertFalse(controller.timerState.value.isPaused)
  }

  @Test
  fun pauseForHub_withoutActiveRest_pausesImmediately_andSkipRestHonorsPendingPause() {
    val controller = FakeTimerServiceController()
    controller.startWorkoutTimer()
    controller.pauseForHub()

    assertTrue(controller.timerState.value.isPaused)
    assertFalse(controller.timerState.value.pendingPauseOnRestZero)

    controller.resumeFromHub()
    controller.startRestTimer(durationSec = 60)
    controller.adjustRest(deltaSec = -30)
    assertEquals(30_000L, controller.timerState.value.restRemainingMs)

    controller.pauseForHub()
    controller.skipRest()
    assertTrue(controller.timerState.value.isPaused)
    assertFalse(controller.timerState.value.pendingPauseOnRestZero)
    assertNull(controller.timerState.value.restRemainingMs)
  }

  @Test
  fun stopwatchAndAlertAudioHaptics() {
    val controller = FakeTimerServiceController()
    controller.startStopwatch()
    controller.simulateTick(5_000L)
    assertEquals(TimerMode.STOPWATCH, controller.timerState.value.timerMode)
    assertEquals(5_000L, controller.timerState.value.stopwatchMs)

    controller.pauseStopwatch()
    controller.simulateTick(3_000L)
    assertEquals(5_000L, controller.timerState.value.stopwatchMs)

    controller.resetStopwatch()
    assertEquals(0L, controller.timerState.value.stopwatchMs)

    controller.previewChime(ChimeSound.BELL, 0.6f)
    controller.previewVibration(VibratePattern.PULSE, VibrateIntensity.STRONG)
    assertEquals(listOf(ChimeSound.BELL to 0.6f), controller.previewedChimes)
    assertEquals(listOf(VibratePattern.PULSE to VibrateIntensity.STRONG), controller.previewedVibrations)
  }
}

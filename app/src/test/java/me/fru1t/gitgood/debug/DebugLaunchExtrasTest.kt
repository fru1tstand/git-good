package me.fru1t.gitgood.debug

import android.content.Intent
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.LibraryTab
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef
import me.fru1t.gitgood.core.model.OriginType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebugLaunchExtrasTest {

  @Test
  fun parse_nullOrEmptyIntent_isNoOp() {
    assertFalse(DebugLaunchExtras.parse(null).hasAnyAction)
    assertFalse(DebugLaunchExtras.parse(Intent()).hasAnyAction)
  }

  @Test
  fun parse_allFiveExtras_extractsValuesCleanly() {
    val intent = Intent().apply {
      putExtra(DebugLaunchExtras.EXTRA_ROUTE, "active_workout")
      putExtra(DebugLaunchExtras.EXTRA_SCENARIO, "mid_workout_pr")
      putExtra(DebugLaunchExtras.EXTRA_SNAPSHOT_PATH, "/sdcard/Download/snapshot.json")
      putExtra(DebugLaunchExtras.EXTRA_CLOCK_DATE, "2026-03-15")
      putExtra(DebugLaunchExtras.EXTRA_WORKOUT_QUEUE_PATH, "/sdcard/Download/day_workout.json")
    }

    val request = DebugLaunchExtras.parse(intent)
    assertTrue(request.hasAnyAction)
    assertEquals("active_workout", request.rawRoute)
    assertEquals(DebugScenario.MID_WORKOUT_PR, request.scenario)
    assertEquals("/sdcard/Download/snapshot.json", request.snapshotPath)
    assertEquals(LocalDate.of(2026, 3, 15), request.clockDate)
    assertFalse(request.clearClock)
    assertEquals("/sdcard/Download/day_workout.json", request.workoutQueuePath)
    assertEquals(DebugWorkoutAction.QUEUE, request.workoutAction)
    assertTrue(request.warnings.isEmpty())
  }

  @Test
  fun parse_clockClearAndWorkoutActions_extractsCorrectly() {
    val intent = Intent().apply {
      putExtra(DebugLaunchExtras.EXTRA_CLOCK_CLEAR, "true")
      putExtra(DebugLaunchExtras.EXTRA_WORKOUT_ACTION, "finish_finalized")
    }
    val request = DebugLaunchExtras.parse(intent)
    assertTrue(request.hasAnyAction)
    assertTrue(request.clearClock)
    assertEquals(DebugWorkoutAction.FINISH_FINALIZED, request.workoutAction)
    assertTrue(request.warnings.isEmpty())

    val stageIntent = Intent().apply {
      putExtra(DebugLaunchExtras.EXTRA_WORKOUT_ACTION, "stage")
    }
    assertEquals(DebugWorkoutAction.STAGE, DebugLaunchExtras.parse(stageIntent).workoutAction)
  }

  @Test
  fun parse_overlayVisibleAndStatusReceiptExtras_extractsCorrectly() {
    val stringFalse = Intent().apply {
      putExtra(DebugLaunchExtras.EXTRA_OVERLAY_VISIBLE, "false")
      putExtra(DebugLaunchExtras.EXTRA_STATUS_OUT_PATH, " /sdcard/status.json ")
      putExtra(DebugLaunchExtras.EXTRA_STATUS_REQUEST_ID, " req_123 ")
    }
    val parsedFalse = DebugLaunchExtras.parse(stringFalse)
    assertTrue(parsedFalse.hasAnyAction)
    assertEquals(false, parsedFalse.overlayVisible)
    assertEquals("/sdcard/status.json", parsedFalse.statusOutPath)
    assertEquals("req_123", parsedFalse.statusRequestId)
    assertTrue(parsedFalse.warnings.isEmpty())

    val boolTrue = Intent().apply {
      putExtra(DebugLaunchExtras.EXTRA_OVERLAY_VISIBLE, true)
    }
    assertEquals(true, DebugLaunchExtras.parse(boolTrue).overlayVisible)

    val invalidOverlay = Intent().apply {
      putExtra(DebugLaunchExtras.EXTRA_OVERLAY_VISIBLE, "maybe")
    }
    val parsedInvalid = DebugLaunchExtras.parse(invalidOverlay)
    assertTrue(parsedInvalid.hasAnyAction)
    assertNull(parsedInvalid.overlayVisible)
    assertEquals(1, parsedInvalid.warnings.size)
  }

  @Test
  fun parse_fitnotesImportAndWipeDbExtras_extractsAndValidatesCleanly() {
    val stringIntent = Intent().apply {
      putExtra(DebugLaunchExtras.EXTRA_FITNOTES_IMPORT_PATH, " /sdcard/sim/test.fitnotes ")
      putExtra(DebugLaunchExtras.EXTRA_FITNOTES_WORKOUT_COUNT, "14")
      putExtra(DebugLaunchExtras.EXTRA_FITNOTES_OVERWRITE_DATES, "false")
      putExtra(DebugLaunchExtras.EXTRA_WIPE_DB, "true")
    }
    val parsedStr = DebugLaunchExtras.parse(stringIntent)
    assertTrue(parsedStr.hasAnyAction)
    assertEquals("/sdcard/sim/test.fitnotes", parsedStr.fitnotesImportPath)
    assertEquals(14, parsedStr.fitnotesWorkoutCount)
    assertFalse(parsedStr.fitnotesOverwriteDates)
    assertTrue(parsedStr.wipeDb)
    assertTrue(parsedStr.warnings.isEmpty())

    val intAndBoolIntent = Intent().apply {
      putExtra(DebugLaunchExtras.EXTRA_FITNOTES_WORKOUT_COUNT, 7)
      putExtra(DebugLaunchExtras.EXTRA_FITNOTES_OVERWRITE_DATES, false)
      putExtra(DebugLaunchExtras.EXTRA_WIPE_DB, true)
    }
    val parsedTyped = DebugLaunchExtras.parse(intAndBoolIntent)
    assertEquals(7, parsedTyped.fitnotesWorkoutCount)
    assertFalse(parsedTyped.fitnotesOverwriteDates)
    assertTrue(parsedTyped.wipeDb)
    assertTrue(parsedTyped.warnings.isEmpty())

    val defaultIntent = Intent().apply {
      putExtra(DebugLaunchExtras.EXTRA_FITNOTES_IMPORT_PATH, "/sdcard/sim/test.fitnotes")
    }
    val parsedDefault = DebugLaunchExtras.parse(defaultIntent)
    assertNull(parsedDefault.fitnotesWorkoutCount)
    assertTrue(parsedDefault.fitnotesOverwriteDates)
    assertFalse(parsedDefault.wipeDb)

    val invalidZero = Intent().apply {
      putExtra(DebugLaunchExtras.EXTRA_FITNOTES_WORKOUT_COUNT, 0)
    }
    val parsedZero = DebugLaunchExtras.parse(invalidZero)
    assertNull(parsedZero.fitnotesWorkoutCount)
    assertEquals(1, parsedZero.warnings.size)

    val invalidAlpha = Intent().apply {
      putExtra(DebugLaunchExtras.EXTRA_FITNOTES_WORKOUT_COUNT, "abc")
    }
    val parsedAlpha = DebugLaunchExtras.parse(invalidAlpha)
    assertNull(parsedAlpha.fitnotesWorkoutCount)
    assertEquals(1, parsedAlpha.warnings.size)
  }

  @Test
  fun parse_invalidDateScenarioAndAction_collectWarningsWithoutThrowing() {
    val intent = Intent().apply {
      putExtra(DebugLaunchExtras.EXTRA_CLOCK_DATE, "not-a-date")
      putExtra(DebugLaunchExtras.EXTRA_SCENARIO, "nonexistent_mode")
      putExtra(DebugLaunchExtras.EXTRA_WORKOUT_ACTION, "bad_action")
    }

    val request = DebugLaunchExtras.parse(intent)
    assertTrue(request.hasAnyAction)
    assertNull(request.clockDate)
    assertNull(request.scenario)
    assertEquals(DebugWorkoutAction.QUEUE, request.workoutAction)
    assertEquals(3, request.warnings.size)
  }

  @Test
  fun parseRoute_resolvesAliasesAndContextualIds() {
    val pending = PendingDebriefRef(
      commitId = "commit_42",
      segmentId = "seg_99",
      localDate = LocalDate.of(2026, 3, 15),
      originType = OriginType.TEMPLATE,
    )
    val context = DebugRouteContext(
      activeDraftId = "draft_abc",
      firstDraftSetId = "set_123",
      pendingDebrief = pending,
      latestCommitId = "commit_latest",
    )

    assertEquals(NavRoute.TodayHub, DebugLaunchExtras.parseRoute("gg_route:TodayHub", context))
    assertEquals(NavRoute.ActiveWorkout, DebugLaunchExtras.parseRoute("active-workout", context))
    assertEquals(NavRoute.StaleDraftModal("draft_abc"), DebugLaunchExtras.parseRoute("stale_draft", context))
    assertEquals(
      NavRoute.Debrief("commit_42", "seg_99", DebriefLaunchMode.LIVE),
      DebugLaunchExtras.parseRoute("Debrief", context),
    )
    assertEquals(
      NavRoute.Debrief("commit_latest", "debug_segment", DebriefLaunchMode.LIVE),
      DebugLaunchExtras.parseRoute("Debrief", context.copy(pendingDebrief = null)),
    )
    assertEquals(NavRoute.SmartSwap("set_123"), DebugLaunchExtras.parseRoute("smart_swap", context))
    assertEquals(NavRoute.DataLabOverview, DebugLaunchExtras.parseRoute("datalab", context))
    assertEquals(NavRoute.WorkoutHistory(), DebugLaunchExtras.parseRoute("history", context))
    assertEquals(NavRoute.CharacterSheet, DebugLaunchExtras.parseRoute("character", context))
    assertEquals(NavRoute.Library(LibraryTab.ROTATIONS), DebugLaunchExtras.parseRoute("library", context))
    assertEquals(NavRoute.Library(LibraryTab.ROTATIONS), DebugLaunchExtras.parseRoute("branches", context))
    assertEquals(NavRoute.Library(LibraryTab.WORKOUTS), DebugLaunchExtras.parseRoute("workouts", context))
    assertEquals(NavRoute.Library(LibraryTab.EXERCISES), DebugLaunchExtras.parseRoute("exercises", context))
    assertEquals(NavRoute.TemplatePicker(), DebugLaunchExtras.parseRoute("templates", context))
    assertEquals(
      NavRoute.Settings(SettingsSection.GEMINI_API_KEY),
      DebugLaunchExtras.parseRoute("settings_gemini", context),
    )
    assertNull(DebugLaunchExtras.parseRoute("unknown_screen", context))
  }
}

package me.fru1t.gitgood.debug

import android.content.Intent
import java.time.LocalDate
import java.time.format.DateTimeParseException
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.LibraryTab
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.contracts.nav.SubRegionCallerView
import me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef
import me.fru1t.gitgood.core.model.MajorMuscleGroup

/** Canned synthetic debug scenarios seeded through real Stores and UseCases. */
internal enum class DebugScenario(val key: String) {
  EMPTY("empty"),
  MID_WORKOUT_PR("mid_workout_pr"),
  STALE_DRAFT("stale_draft"),
  PENDING_DEBRIEF("pending_debrief");

  companion object {
    fun fromKey(raw: String): DebugScenario? {
      val normalized = raw.trim().lowercase().replace('-', '_')
      return entries.firstOrNull { it.key == normalized }
    }
  }
}

/** Action applied when `debug_workout_queue_path` is passed on launch. */
internal enum class DebugWorkoutAction(val key: String) {
  QUEUE("queue"),
  STAGE("stage"),
  FINISH_FINALIZED("finish_finalized");

  companion object {
    fun fromKey(raw: String): DebugWorkoutAction? {
      val normalized = raw.trim().lowercase().replace('-', '_')
      return entries.firstOrNull { it.key == normalized }
    }
  }
}

/** Dynamic IDs supplied when deep-linking into parameterized routes after seeding or launch. */
internal data class DebugRouteContext(
  val activeDraftId: String? = null,
  val firstDraftSetId: String? = null,
  val pendingDebrief: PendingDebriefRef? = null,
  val latestCommitId: String? = null,
)

/** Parsed representation of `adb shell am start` debug launch extras. */
internal data class DebugLaunchRequest(
  val rawRoute: String? = null,
  val scenario: DebugScenario? = null,
  val snapshotPath: String? = null,
  val clockDate: LocalDate? = null,
  val clearClock: Boolean = false,
  val workoutQueuePath: String? = null,
  val workoutAction: DebugWorkoutAction = DebugWorkoutAction.QUEUE,
  val fitnotesImportPath: String? = null,
  val fitnotesWorkoutCount: Int? = null,
  val fitnotesOverwriteDates: Boolean = true,
  val wipeDb: Boolean = false,
  val overlayVisible: Boolean? = null,
  val statusOutPath: String? = null,
  val statusRequestId: String? = null,
  val warnings: List<String> = emptyList(),
) {
  val hasAnyAction: Boolean
    get() = rawRoute != null ||
      scenario != null ||
      snapshotPath != null ||
      clockDate != null ||
      clearClock ||
      workoutQueuePath != null ||
      fitnotesImportPath != null ||
      wipeDb ||
      overlayVisible != null ||
      warnings.isNotEmpty()
}

/** Parses `adb` Intent extras for Time-Machine clock pinning, scenarios, snapshots, and routes. */
internal object DebugLaunchExtras {
  const val EXTRA_ROUTE = "debug_route"
  const val EXTRA_SCENARIO = "debug_scenario"
  const val EXTRA_SNAPSHOT_PATH = "debug_snapshot_path"
  const val EXTRA_CLOCK_DATE = "debug_clock_date"
  const val EXTRA_CLOCK_CLEAR = "debug_clock_clear"
  const val EXTRA_WORKOUT_QUEUE_PATH = "debug_workout_queue_path"
  const val EXTRA_WORKOUT_ACTION = "debug_workout_action"
  const val EXTRA_FITNOTES_IMPORT_PATH = "debug_fitnotes_import_path"
  const val EXTRA_FITNOTES_WORKOUT_COUNT = "debug_fitnotes_workout_count"
  const val EXTRA_FITNOTES_OVERWRITE_DATES = "debug_fitnotes_overwrite_dates"
  const val EXTRA_WIPE_DB = "debug_wipe_db"
  const val EXTRA_OVERLAY_VISIBLE = "debug_overlay_visible"
  const val EXTRA_STATUS_OUT_PATH = "debug_status_out_path"
  const val EXTRA_STATUS_REQUEST_ID = "debug_status_request_id"

  fun parse(intent: Intent?): DebugLaunchRequest {
    if (intent == null) return DebugLaunchRequest()
    val warnings = mutableListOf<String>()

    val rawRoute = intent.getStringExtra(EXTRA_ROUTE)?.trim()?.takeIf { it.isNotEmpty() }
    val rawScenario = intent.getStringExtra(EXTRA_SCENARIO)?.trim()?.takeIf { it.isNotEmpty() }
    val scenario = rawScenario?.let { value ->
      DebugScenario.fromKey(value).also { parsed ->
        if (parsed == null) warnings += "Unknown debug_scenario '$value'."
      }
    }
    val snapshotPath = intent.getStringExtra(EXTRA_SNAPSHOT_PATH)?.trim()?.takeIf { it.isNotEmpty() }
    val rawDate = intent.getStringExtra(EXTRA_CLOCK_DATE)?.trim()?.takeIf { it.isNotEmpty() }
    val clockDate = rawDate?.let { value ->
      try {
        LocalDate.parse(value)
      } catch (_: DateTimeParseException) {
        warnings += "Invalid debug_clock_date '$value' (expected YYYY-MM-DD)."
        null
      }
    }
    val clearClock = intent.getBooleanExtra(EXTRA_CLOCK_CLEAR, false) ||
      intent.getStringExtra(EXTRA_CLOCK_CLEAR)?.trim()?.equals("true", ignoreCase = true) == true
    val workoutQueuePath = intent.getStringExtra(EXTRA_WORKOUT_QUEUE_PATH)
      ?.trim()
      ?.takeIf { it.isNotEmpty() }
    val rawAction = intent.getStringExtra(EXTRA_WORKOUT_ACTION)?.trim()?.takeIf { it.isNotEmpty() }
    val workoutAction = if (rawAction == null) {
      DebugWorkoutAction.QUEUE
    } else {
      DebugWorkoutAction.fromKey(rawAction) ?: run {
        warnings += "Unknown debug_workout_action '$rawAction'."
        DebugWorkoutAction.QUEUE
      }
    }
    val fitnotesImportPath = intent.getStringExtra(EXTRA_FITNOTES_IMPORT_PATH)
      ?.trim()
      ?.takeIf { it.isNotEmpty() }
    val fitnotesWorkoutCount = parseWorkoutCount(intent, warnings)
    val fitnotesOverwriteDates = parseOptionalBoolean(intent, EXTRA_FITNOTES_OVERWRITE_DATES, warnings) ?: true
    val wipeDb = parseOptionalBoolean(intent, EXTRA_WIPE_DB, warnings) ?: false
    val overlayVisible = parseOptionalBoolean(intent, EXTRA_OVERLAY_VISIBLE, warnings)
    val statusOutPath = intent.getStringExtra(EXTRA_STATUS_OUT_PATH)?.trim()?.takeIf { it.isNotEmpty() }
    val statusRequestId = intent.getStringExtra(EXTRA_STATUS_REQUEST_ID)?.trim()?.takeIf { it.isNotEmpty() }

    return DebugLaunchRequest(
      rawRoute = rawRoute,
      scenario = scenario,
      snapshotPath = snapshotPath,
      clockDate = clockDate,
      clearClock = clearClock,
      workoutQueuePath = workoutQueuePath,
      workoutAction = workoutAction,
      fitnotesImportPath = fitnotesImportPath,
      fitnotesWorkoutCount = fitnotesWorkoutCount,
      fitnotesOverwriteDates = fitnotesOverwriteDates,
      wipeDb = wipeDb,
      overlayVisible = overlayVisible,
      statusOutPath = statusOutPath,
      statusRequestId = statusRequestId,
      warnings = warnings,
    )
  }

  private fun parseWorkoutCount(intent: Intent, warnings: MutableList<String>): Int? {
    if (!intent.hasExtra(EXTRA_FITNOTES_WORKOUT_COUNT)) return null
    val rawString = intent.getStringExtra(EXTRA_FITNOTES_WORKOUT_COUNT)
    val parsed = if (rawString != null) {
      val trimmed = rawString.trim()
      if (trimmed.isEmpty()) return null
      trimmed.toIntOrNull().also { value ->
        if (value == null || value < 1) {
          warnings += "Invalid $EXTRA_FITNOTES_WORKOUT_COUNT '$trimmed' (expected integer >= 1)."
        }
      }
    } else {
      val intVal = intent.getIntExtra(EXTRA_FITNOTES_WORKOUT_COUNT, Int.MIN_VALUE)
      if (intVal == Int.MIN_VALUE) {
        warnings += "Invalid $EXTRA_FITNOTES_WORKOUT_COUNT extra type (expected integer >= 1)."
        null
      } else if (intVal < 1) {
        warnings += "Invalid $EXTRA_FITNOTES_WORKOUT_COUNT '$intVal' (expected integer >= 1)."
        null
      } else {
        intVal
      }
    }
    return parsed?.takeIf { it >= 1 }?.coerceIn(1, 365)
  }

  private fun parseOptionalBoolean(
    intent: Intent,
    extraKey: String,
    warnings: MutableList<String>,
  ): Boolean? {
    val rawString = intent.getStringExtra(extraKey)
    if (rawString != null) {
      val trimmed = rawString.trim()
      if (trimmed.isEmpty()) return null
      return when (trimmed.lowercase()) {
        "true" -> true
        "false" -> false
        else -> {
          warnings += "Invalid $extraKey '$trimmed' (expected true/false)."
          null
        }
      }
    }
    if (!intent.hasExtra(extraKey)) return null
    val asTrue = intent.getBooleanExtra(extraKey, true)
    val asFalse = intent.getBooleanExtra(extraKey, false)
    if (asTrue == asFalse) return asTrue
    warnings += "Invalid $extraKey extra type (expected true/false)."
    return null
  }

  /** Maps a `debug_route` extra string (case-insensitive, ignoring `_`/`-`) to a [NavRoute]. */
  fun parseRoute(
    raw: String,
    context: DebugRouteContext = DebugRouteContext(),
  ): NavRoute? {
    val key = raw.trim()
      .removePrefix("gg_route:")
      .lowercase()
      .replace("_", "")
      .replace("-", "")
    val pending = context.pendingDebrief

    return when (key) {
      "todayhub", "today" -> NavRoute.TodayHub
      "staledraftmodal", "staledraft" -> NavRoute.StaleDraftModal(
        draftId = context.activeDraftId ?: "debug_draft",
      )
      "templatepicker", "templates" -> NavRoute.TemplatePicker()
      "quickbodyweightmodal", "bodyweight", "quickbodyweight" -> NavRoute.QuickBodyweightModal(
        callerContext = BodyweightCallerContext.TODAY_HUB,
      )
      "activeworkout", "workout" -> NavRoute.ActiveWorkout
      "debrief" -> NavRoute.Debrief(
        commitId = pending?.commitId ?: context.latestCommitId ?: "debug_commit",
        segmentId = pending?.segmentId ?: "debug_segment",
        mode = DebriefLaunchMode.LIVE,
      )
      "library", "branches", "brancheshub", "rotations", "libraryrotations" -> NavRoute.Library(LibraryTab.ROTATIONS)
      "workouts", "libraryworkouts" -> NavRoute.Library(LibraryTab.WORKOUTS)
      "exercises", "exerciselibrary", "libraryexercises" -> NavRoute.Library(LibraryTab.EXERCISES)
      "manualtemplatebuilder", "templatebuilder" -> NavRoute.ManualTemplateBuilder()
      "manualbranchbuilder", "branchbuilder" -> NavRoute.ManualBranchBuilder()
      "competingplanner", "planner" -> NavRoute.CompetingPlanner()
      "aibrancharchitect", "aibranch", "architect" -> NavRoute.AiBranchArchitect
      "datalaboverview", "datalab" -> NavRoute.DataLabOverview
      "muscledeepdive", "deepdive" -> NavRoute.MuscleDeepDive(MajorMuscleGroup.CHEST)
      "customchartbuilder", "chartbuilder", "charts" -> NavRoute.CustomChartBuilder()
      "recoverywindowmanager", "recovery" -> NavRoute.RecoveryWindowManager()
      "workouthistory", "history" -> NavRoute.WorkoutHistory()
      "commitdetail", "commit" -> NavRoute.CommitDetail(
        commitId = context.latestCommitId ?: pending?.commitId ?: "debug_commit",
      )
      "retroactivelogger", "retro", "retrologger" -> NavRoute.RetroactiveLogger()
      "fitnotesimportwizard", "fitnotes", "fitnotesimport" -> NavRoute.FitNotesImportWizard
      "charactersheet", "character" -> NavRoute.CharacterSheet
      "subregionoverlay", "subregion" -> NavRoute.SubRegionOverlay(
        muscleId = MajorMuscleGroup.CHEST,
        callerView = SubRegionCallerView.TODAY_HUB,
      )
      "quarterlyrewind", "rewind" -> NavRoute.QuarterlyRewind()
      "exerciseeditor" -> NavRoute.ExerciseEditor()
      "stationpresetsheet", "stationsheet" -> NavRoute.StationPresetSheet(
        mode = StationSheetMode.LIBRARY_MANAGE,
      )
      "exerciseselector" -> NavRoute.ExerciseSelector(
        mode = ExerciseSelectorMode.TEMPLATE_BUILDER,
      )
      "smartswap" -> NavRoute.SmartSwap(draftSetId = context.firstDraftSetId ?: "debug_set")
      "settings" -> NavRoute.Settings()
      "settingsunits" -> NavRoute.Settings(SettingsSection.UNITS)
      "settingsaudio" -> NavRoute.Settings(SettingsSection.AUDIO_HAPTICS)
      "settingsprofile" -> NavRoute.Settings(SettingsSection.UNITS)
      "settingsdata" -> NavRoute.Settings(SettingsSection.DATA_PORTABILITY)
      "settingsgemini" -> NavRoute.Settings(SettingsSection.GEMINI_API_KEY)
      else -> null
    }
  }
}

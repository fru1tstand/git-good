package me.fru1t.gitgood.core.contracts.nav

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import org.junit.Assert.assertEquals
import org.junit.Test

class NavRouteSerializationTest {

  private val json = Json

  @Test
  fun allNavRouteVariantsRoundTripThroughJson() {
    val routes: List<NavRoute> = listOf(
      NavRoute.TodayHub,
      NavRoute.StaleDraftModal(draftId = "draft-123"),
      NavRoute.TemplatePicker(),
      NavRoute.TemplatePicker(preselectedTemplateId = "tpl-1"),
      NavRoute.QuickBodyweightModal(
        editRecordId = "bw-1",
        callerContext = BodyweightCallerContext.ACTIVE_WORKOUT,
      ),
      NavRoute.ActiveWorkout,
      NavRoute.Debrief(
        commitId = "c-1",
        segmentId = "seg-1",
        mode = DebriefLaunchMode.PENDING_LOOTBOX,
      ),
      NavRoute.Library(),
      NavRoute.Library(initialTab = LibraryTab.WORKOUTS),
      NavRoute.ManualTemplateBuilder(),
      NavRoute.ManualTemplateBuilder(templateId = "tpl-2"),
      NavRoute.ManualTemplateBuilder(
        templateId = "tpl-2",
        branchId = "br-1",
        contextTemplateIdsCsv = "tpl-1,tpl-2",
      ),
      NavRoute.ManualTemplateBuilder(
        templateId = null,
        branchId = null,
        contextTemplateIdsCsv = null,
        fromRotationBuilder = true,
        contextRotationName = "Upper / Lower",
      ),
      NavRoute.ManualBranchBuilder(branchId = "br-1", fromProposalKey = "prop-1"),
      NavRoute.CompetingPlanner(),
      NavRoute.CompetingPlanner(initialEffortSlider = 8),
      NavRoute.AiBranchArchitect,
      NavRoute.DataLabOverview,
      NavRoute.MuscleDeepDive(
        muscleId = MajorMuscleGroup.BACK,
        initialExerciseId = "ex-pullup",
      ),
      NavRoute.CustomChartBuilder(chartId = "chart-7"),
      NavRoute.RecoveryWindowManager(focusCheckinWindowId = "rw-1"),
      NavRoute.WorkoutHistory(pickerMode = true, filterLocalDate = "2026-11-29"),
      NavRoute.CommitDetail(commitId = "c-2", startInAmendMode = true),
      NavRoute.RetroactiveLogger(initialLocalDate = "2026-11-28"),
      NavRoute.FitNotesImportWizard,
      NavRoute.CharacterSheet,
      NavRoute.SubRegionOverlay(
        muscleId = MajorMuscleGroup.SHOULDERS,
        callerView = SubRegionCallerView.TODAY_HUB,
      ),
      NavRoute.QuarterlyRewind(seasonId = "2026-Q3"),
      NavRoute.Library(initialTab = LibraryTab.EXERCISES),
      NavRoute.ExerciseEditor(
        exerciseId = "ex-1",
        seedName = "Incline Press",
        seedMuscleId = MajorMuscleGroup.CHEST,
        isMidWorkout = true,
      ),
      NavRoute.StationPresetSheet(
        mode = StationSheetMode.DRAFT_APPLY,
        draftExerciseId = "de-1",
      ),
      NavRoute.StationPresetSheet(
        mode = StationSheetMode.DEFAULT_PICK,
        exerciseId = "ex-1",
        equipmentType = EquipmentType.DUMBBELL,
        initialPresetId = "preset_dumbbell",
        exerciseName = "Dumbbell Curl",
        loadMode = LoadMode.SYMMETRIC_PER_SIDE,
        implementCount = 2,
      ),
      NavRoute.ExerciseSelector(mode = ExerciseSelectorMode.TEMPLATE_BUILDER),
      NavRoute.ExerciseSelector(
        mode = ExerciseSelectorMode.RETRO_LOGGER,
        initialMuscleFilter = MajorMuscleGroup.CHEST,
        lockMuscleFilter = true,
      ),
      NavRoute.SmartSwap(draftSetId = "ds-1"),
      NavRoute.Settings(focusSection = SettingsSection.DATA_PORTABILITY),
      NavRoute.Settings(),
    )

    for (route in routes) {
      val encoded = json.encodeToString<NavRoute>(route)
      val decoded = json.decodeFromString<NavRoute>(encoded)
      assertEquals(route, decoded)
    }
  }

  @Test
  fun navResultKeysAreUniqueAndMuscleSlotResultRoundTrips() {
    val keys = listOf(
      NavResultKeys.RESULT_SELECTED_EXERCISE_ID,
      NavResultKeys.RESULT_SELECTED_MUSCLE_SLOT,
      NavResultKeys.RESULT_CREATED_EXERCISE_ID,
      NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT,
      NavResultKeys.RESULT_PICKED_COMMIT_ID,
      NavResultKeys.RESULT_BODYWEIGHT_SAVED,
      NavResultKeys.RESULT_BODYWEIGHT_CHECKIN_XP,
      NavResultKeys.RESULT_SAVED_TEMPLATE_ID,
    )
    assertEquals(keys.size, keys.toSet().size)

    val slot = SelectedMuscleSlotResult(
      majorMuscle = MajorMuscleGroup.LEGS,
      subRegion = MuscleSubRegion.QUADS,
      movementVerb = MovementVerb.COMPOUND,
    )
    val encoded = json.encodeToString(slot)
    val decoded = json.decodeFromString<SelectedMuscleSlotResult>(encoded)
    assertEquals(slot, decoded)
  }
}

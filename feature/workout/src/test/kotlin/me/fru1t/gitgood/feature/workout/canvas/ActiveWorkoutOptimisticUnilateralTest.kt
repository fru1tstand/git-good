package me.fru1t.gitgood.feature.workout.canvas

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.feature.workout.sampleActiveDraftExercise
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSection
import me.fru1t.gitgood.feature.workout.sampleActiveDraftState
import me.fru1t.gitgood.feature.workout.sampleExerciseScrimContext
import me.fru1t.gitgood.feature.workout.scrim.ScrimSetOverlayMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM verification for Item 2 unilateral split optimistic completion & formatting. */
class ActiveWorkoutOptimisticUnilateralTest {

  private val station = StationSnapshot()

  @Test
  fun applyOptimisticCompletions_symmetricUnilateralSplit_preservesSplitWithoutScalarFlash() {
    val splitSet = ActiveDraftSetItem(
      setId = "set_sym",
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseCanonicalName = "Single-Arm Row",
      exerciseVersionId = "ex_1_v1",
      sequenceIndex = 0,
      isCompleted = false,
      plannedAnchor = 50.0,
      plannedReactive = 9,
      isUnilateralSplit = true,
      plannedReactiveLeft = 9,
      plannedReactiveRight = 9,
      stationSnapshot = station,
    )
    val ex = buildExercise(listOf(splitSet))
    val projected = projectSingleSet(ex, splitSet)

    assertTrue(projected.isCompleted)
    assertEquals(9, projected.actualReactiveLeft)
    assertEquals(9, projected.actualReactiveRight)
    assertEquals(9, projected.actualReactive)
    assertEquals("9:9", ActiveWorkoutFormatters.formatReactiveValueOnly(projected, ex))
    assertEquals("✓ 9:9", ActiveWorkoutFormatters.formatAchievedBoxLabel(projected, ex))
    assertEquals("L 9 : R 9 reps", ActiveWorkoutFormatters.formatReactiveText(projected, ex))
  }

  @Test
  fun applyOptimisticCompletions_asymmetricUnilateralSplit_populatesBothSidesAndFormatsSplit() {
    val splitSet = ActiveDraftSetItem(
      setId = "set_asym",
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseCanonicalName = "Single-Arm Row",
      exerciseVersionId = "ex_1_v1",
      sequenceIndex = 0,
      isCompleted = false,
      plannedAnchor = 50.0,
      plannedReactive = 10,
      isUnilateralSplit = true,
      plannedReactiveLeft = 10,
      plannedReactiveRight = 9,
      stationSnapshot = station,
    )
    val ex = buildExercise(listOf(splitSet))
    val projected = projectSingleSet(ex, splitSet)

    assertTrue(projected.isCompleted)
    assertEquals(10, projected.actualReactiveLeft)
    assertEquals(9, projected.actualReactiveRight)
    assertEquals("10:9", ActiveWorkoutFormatters.formatReactiveValueOnly(projected, ex))
    assertEquals("✓ 10:9", ActiveWorkoutFormatters.formatAchievedBoxLabel(projected, ex))
    assertEquals("L 10 : R 9 reps", ActiveWorkoutFormatters.formatReactiveText(projected, ex))
  }

  @Test
  fun formattersAndScrimMapper_completedUnilateralWithNullActualSides_fallBackToPlannedSides() {
    val staleCompleted = ActiveDraftSetItem(
      setId = "set_fallback",
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseCanonicalName = "Single-Arm Row",
      exerciseVersionId = "ex_1_v1",
      sequenceIndex = 0,
      isCompleted = true,
      plannedAnchor = 50.0,
      plannedReactive = 9,
      actualAnchor = 50.0,
      actualReactive = 9,
      isUnilateralSplit = true,
      plannedReactiveLeft = 10,
      plannedReactiveRight = 9,
      actualReactiveLeft = null,
      actualReactiveRight = null,
      stationSnapshot = station,
    )
    val ex = buildExercise(listOf(staleCompleted))

    assertEquals("10:9", ActiveWorkoutFormatters.formatReactiveValueOnly(staleCompleted, ex))
    assertEquals("✓ 10:9", ActiveWorkoutFormatters.formatAchievedBoxLabel(staleCompleted, ex))
    assertEquals("L 10 : R 9 reps", ActiveWorkoutFormatters.formatReactiveText(staleCompleted, ex))

    val (_, version) = SyntheticFixtures.exerciseWithVersion()
    val scrimCtx = sampleExerciseScrimContext(
      canonicalName = "Single-Arm Row",
      activeVersion = version,
      stationSnapshot = station,
      isEffortLocked = true,
      todaySets = listOf(staleCompleted),
    )
    val mapped = ScrimSetOverlayMapper.mapTodaySet(staleCompleted, 1, scrimCtx, UnitSystem.IMPERIAL)
    assertEquals("10:9", mapped.reactiveValueText)
    assertEquals("✓ 10:9", mapped.achievedBoxLabel)
    assertEquals("L:R", mapped.reactiveUnitText)
  }

  private fun buildExercise(sets: List<ActiveDraftSetItem>): ActiveDraftExerciseItem =
    sampleActiveDraftExercise(
      canonicalName = "Single-Arm Row",
      restSecondsEffective = 90,
      stationSnapshot = station,
      sets = sets,
    )

  private fun projectSingleSet(
    ex: ActiveDraftExerciseItem,
    set: ActiveDraftSetItem,
  ): ActiveDraftSetItem {
    val draft = sampleActiveDraftState(
      originLocalDate = LocalDate.of(2026, 1, 15),
      effortSlider = 5,
      isEffortLocked = true,
      sections = listOf(sampleActiveDraftSection(exercises = listOf(ex))),
    )
    val flags = ActiveWorkoutOptimisticHelper.markOptimisticComplete(
      flags = CanvasInteractionFlags(),
      setId = set.setId,
      orderSeq = 1L,
    )
    return ActiveWorkoutOptimisticHelper.applyOptimisticCompletions(draft, flags)
      .sections.single().completedSets.single()
  }
}

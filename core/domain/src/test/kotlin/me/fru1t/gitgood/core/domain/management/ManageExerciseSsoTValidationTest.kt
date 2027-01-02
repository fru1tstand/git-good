package me.fru1t.gitgood.core.domain.management

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.RetroDraft
import me.fru1t.gitgood.core.contracts.history.RetroExerciseDraft
import me.fru1t.gitgood.core.contracts.history.RetroSetDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseEditDraft
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManageExerciseSsoTValidationTest {

  @Test
  fun enforcesThreeTierSinglePrimaryCostBoundsAndBodyweightTiers() = runTest {
    val h = ManagementTestHarness()
    h.seedDefaultCatalog()
    val pressFam = h.exerciseStore.observeFamilies().first().first { it.primaryMuscle == MajorMuscleGroup.CHEST }

    fun baseDraft() = ExerciseEditDraft(
      canonicalName = "Synthetic Custom DB Press",
      movementVerb = MovementVerb.PRESS,
      equipmentType = EquipmentType.DUMBBELL,
      defaultLoadMode = LoadMode.SYMMETRIC_PER_SIDE,
      bodyweightFraction = 0.0,
      fixtures = listOf(FixtureTag.FLAT_BENCH),
      familyId = pressFam.id,
      majorSubregionRatios = MajorSubregionRatios(
        majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.5),
      ),
      measurementProfile = MeasurementProfile.P01,
      systemicCostFactor = 1.0,
    )

    // Rejects non-tier 0.35 credit
    val badTier = h.manageExerciseUseCase.saveExercise(
      baseDraft().copy(
        majorSubregionRatios = MajorSubregionRatios(
          majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.35),
        ),
      ),
    )
    assertTrue(badTier is AppResult.Err && badTier.error is AppError.ValidationError)

    // Rejects multi-primary
    val multiPrimary = h.manageExerciseUseCase.saveExercise(
      baseDraft().copy(
        majorSubregionRatios = MajorSubregionRatios(
          majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 1.0),
        ),
      ),
    )
    assertTrue(multiPrimary is AppResult.Err && multiPrimary.error is AppError.ValidationError)

    // Rejects mismatched primary vs family.primaryMuscle
    val mismatchedPrimary = h.manageExerciseUseCase.saveExercise(
      baseDraft().copy(
        majorSubregionRatios = MajorSubregionRatios(
          majorWeights = mapOf(MajorMuscleGroup.BACK to 1.0),
        ),
      ),
    )
    assertTrue(mismatchedPrimary is AppResult.Err && mismatchedPrimary.error is AppError.ValidationError)

    // Rejects systemicCostFactor outside [0.5, 2.0]
    val lowCost = h.manageExerciseUseCase.saveExercise(baseDraft().copy(systemicCostFactor = 0.4))
    val highCost = h.manageExerciseUseCase.saveExercise(baseDraft().copy(systemicCostFactor = 2.1))
    assertTrue(lowCost is AppResult.Err && lowCost.error is AppError.ValidationError)
    assertTrue(highCost is AppResult.Err && highCost.error is AppError.ValidationError)

    // Rejects non-canonical bodyweightFraction tier
    val badBwFrac = h.manageExerciseUseCase.saveExercise(baseDraft().copy(bodyweightFraction = 0.45))
    assertTrue(badBwFrac is AppResult.Err && badBwFrac.error is AppError.ValidationError)

    // Valid save sets isUserEdited = true and persists LoadMode/bodyweightFraction/fixtures
    val okReceipt = (h.manageExerciseUseCase.saveExercise(baseDraft()) as AppResult.Ok).value
    val saved = h.exerciseStore.getExerciseWithVersions(okReceipt.exerciseId)!!
    assertTrue(saved.exercise.isUserEdited)
    assertEquals(LoadMode.SYMMETRIC_PER_SIDE, saved.exercise.defaultLoadMode)
    assertEquals(listOf(FixtureTag.FLAT_BENCH), saved.exercise.fixtures)

    // Log a commit, then change activeLimbDivisor (SYMMETRIC_PER_SIDE -> INDEPENDENT_PER_SIDE) -> v2 & calibration reset
    h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = h.clock.currentLocalDate(),
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = okReceipt.exerciseId,
            sets = listOf(RetroSetDraft(rawAnchor = 25.0, rawReactive = 10, stationSnapshot = SyntheticFixtures.stationSnapshot())),
          ),
        ),
      ),
    )
    val loadModeReceipt = (
      h.manageExerciseUseCase.saveExercise(
        baseDraft().copy(
          exerciseId = okReceipt.exerciseId,
          defaultLoadMode = LoadMode.INDEPENDENT_PER_SIDE,
        ),
      ) as AppResult.Ok
      ).value
    assertTrue(loadModeReceipt.createdNewVersion)
    assertEquals(2, loadModeReceipt.versionNum)
    assertFalse(loadModeReceipt.calibrationCarriedOver)

    // Rejects defaultImplementCount outside 1..2
    val badImpl = h.manageExerciseUseCase.saveExercise(baseDraft().copy(defaultImplementCount = 3))
    assertTrue(badImpl is AppResult.Err && badImpl.error is AppError.ValidationError)

    // Changing defaultImplementCount (1 -> 2) with unchanged LoadMode resets calibration too
    val implReceipt = (
      h.manageExerciseUseCase.saveExercise(
        baseDraft().copy(
          exerciseId = okReceipt.exerciseId,
          defaultLoadMode = LoadMode.INDEPENDENT_PER_SIDE,
          defaultImplementCount = 2,
        ),
      ) as AppResult.Ok
      ).value
    assertTrue(implReceipt.createdNewVersion)
    assertEquals(3, implReceipt.versionNum)
    assertFalse(implReceipt.calibrationCarriedOver)
    assertEquals(2, h.exerciseStore.getExerciseWithVersions(okReceipt.exerciseId)!!.exercise.defaultImplementCount)
  }
}

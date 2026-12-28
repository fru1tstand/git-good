package me.fru1t.gitgood.feature.workout.selector

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleCreditTier
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakeRecoveryStore
import me.fru1t.gitgood.core.testing.usecase.FakeMutateDraftUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseSelectorFocusTierViewModelTest {

  private fun seedFocusTierStore(): FakeExerciseStore {
    val pressFamily = SyntheticFixtures.exerciseFamily(id = "fam_press", name = "Horizontal Press")
    val dipFamily = SyntheticFixtures.exerciseFamily(id = "fam_dip", name = "Dips")
    val flyFamily = SyntheticFixtures.exerciseFamily(id = "fam_fly", name = "Rear Fly")

    val (bench, benchV) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_bench",
      canonicalName = "Synthetic Barbell Bench",
      movementVerb = MovementVerb.PRESS,
      equipmentType = EquipmentType.BARBELL,
      familyId = pressFamily.id,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.5)),
    )
    val (hiddenFloor, hiddenFloorV) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_hidden_floor",
      canonicalName = "Synthetic Hidden Floor Press",
      movementVerb = MovementVerb.PRESS,
      equipmentType = EquipmentType.BARBELL,
      isHidden = true,
      familyId = pressFamily.id,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CHEST to 1.0)),
    )
    val (dip, dipV) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_dip",
      canonicalName = "Synthetic Tricep Dip",
      movementVerb = MovementVerb.PRESS,
      equipmentType = EquipmentType.BODYWEIGHT,
      familyId = dipFamily.id,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.TRICEPS to 1.0, MajorMuscleGroup.CHEST to 0.5)),
    )
    val (rearFly, rearFlyV) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_rear_fly",
      canonicalName = "Synthetic Rear Delt Fly",
      movementVerb = MovementVerb.FLY,
      equipmentType = EquipmentType.DUMBBELL,
      familyId = flyFamily.id,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.SHOULDERS to 1.0, MajorMuscleGroup.CHEST to 0.25)),
    )
    return FakeExerciseStore(
      initialExercises = listOf(bench, hiddenFloor, dip, rearFly),
      initialVersions = listOf(benchV, hiddenFloorV, dipV, rearFlyV),
      initialFamilies = listOf(pressFamily, dipFamily, flyFamily),
    ).apply {
      setCommitUsageCounts(
        byExerciseId = mapOf(
          "ex_bench" to 4,
          "ex_hidden_floor" to 3,
          "ex_dip" to 2,
          "ex_rear_fly" to 1,
        ),
      )
    }
  }

  private fun createViewModel(
    mode: ExerciseSelectorMode = ExerciseSelectorMode.ACTIVE_WORKOUT,
    exerciseStore: FakeExerciseStore = seedFocusTierStore(),
    mutateDraft: FakeMutateDraftUseCase = FakeMutateDraftUseCase(),
    dispatcher: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): ExerciseSelectorViewModel = ExerciseSelectorViewModel(
    exerciseStore = exerciseStore,
    mutateDraftUseCase = mutateDraft,
    recoveryStore = FakeRecoveryStore(),
    clockProvider = FakeClockProvider(),
    dispatchers = dispatcher,
    savedStateHandle = SavedStateHandle(mapOf("mode" to mode)),
  )

  @Test
  fun catalogGroupsRowsIntoFamiliesWithMuscleMatchAndToggleExpansion() = runTest {
    val vm = createViewModel(dispatcher = FakeDispatcherProvider(StandardTestDispatcher(testScheduler)))
    advanceUntilIdle()
    vm.onEvent(ExerciseSelectorUiEvent.MuscleFilterToggled(MajorMuscleGroup.CHEST))
    advanceUntilIdle()

    val pressFamily = (vm.uiState.value.loadState as UiLoadState.Success).data.families
      .first { it.familyId == "fam_press" }
    assertTrue(pressFamily.isMuscleMatch)

    vm.onEvent(ExerciseSelectorUiEvent.FamilyToggled("fam_press"))
    assertTrue("fam_press" in vm.uiState.value.expandedFamilyIds)
    vm.onEvent(ExerciseSelectorUiEvent.FamilyToggled("fam_press"))
    assertFalse("fam_press" in vm.uiState.value.expandedFamilyIds)
  }

  @Test
  fun muscleFilterBuildsThreeFocusSectionsOmitsEmptyTiersAndSumsHiddenCommits() = runTest {
    val vm = createViewModel(dispatcher = FakeDispatcherProvider(StandardTestDispatcher(testScheduler)))
    advanceUntilIdle()

    vm.onEvent(ExerciseSelectorUiEvent.MuscleFilterToggled(MajorMuscleGroup.CHEST))
    advanceUntilIdle()

    val chestCatalog = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(
      listOf(MuscleCreditTier.PRIMARY, MuscleCreditTier.SYNERGIST, MuscleCreditTier.STABILIZER),
      chestCatalog.focusSections.map { it.tier },
    )
    assertEquals(listOf("fam_press"), chestCatalog.focusSections[0].families.map { it.familyId })
    assertEquals(listOf("fam_dip"), chestCatalog.focusSections[1].families.map { it.familyId })
    assertEquals(listOf("fam_fly"), chestCatalog.focusSections[2].families.map { it.familyId })

    // Family totalCommitsCount sums visible (4) + hidden (3) = 7
    val pressFamily = chestCatalog.focusSections[0].families.single()
    assertEquals(7, pressFamily.totalCommitsCount)

    // Filtering by TRICEPS omits STABILIZER (only PRIMARY fam_dip and SYNERGIST fam_press match)
    vm.onEvent(ExerciseSelectorUiEvent.MuscleFilterToggled(MajorMuscleGroup.TRICEPS))
    advanceUntilIdle()
    val tricepsCatalog = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(
      listOf(MuscleCreditTier.PRIMARY, MuscleCreditTier.SYNERGIST),
      tricepsCatalog.focusSections.map { it.tier },
    )
  }

  @Test
  fun createdExerciseReturnedEventSelectsInBothActiveWorkoutAndTemplateBuilder() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    val mutateDraft = FakeMutateDraftUseCase()
    val activeVm = createViewModel(
      mode = ExerciseSelectorMode.ACTIVE_WORKOUT,
      mutateDraft = mutateDraft,
      dispatcher = FakeDispatcherProvider(testDispatcher),
    )
    activeVm.effects.test {
      advanceUntilIdle()
      activeVm.onEvent(ExerciseSelectorUiEvent.CreatedExerciseReturned("ex_created"))
      advanceUntilIdle()
      assertEquals(listOf("addExerciseSection(ex_created)"), mutateDraft.recordedCalls)
      assertEquals(
        ExerciseSelectorUiEffect.AddedToActiveWorkout("ex_created", "sec_new_1"),
        awaitItem(),
      )
    }

    val templateVm = createViewModel(
      mode = ExerciseSelectorMode.TEMPLATE_BUILDER,
      dispatcher = FakeDispatcherProvider(testDispatcher),
    )
    templateVm.effects.test {
      advanceUntilIdle()
      templateVm.onEvent(ExerciseSelectorUiEvent.CreatedExerciseReturned("ex_created"))
      assertEquals(ExerciseSelectorUiEffect.ReturnSelectedExerciseId("ex_created"), awaitItem())
    }
  }
}

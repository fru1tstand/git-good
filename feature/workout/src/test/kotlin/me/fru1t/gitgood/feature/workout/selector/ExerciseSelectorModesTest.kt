package me.fru1t.gitgood.feature.workout.selector

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.SelectedMuscleSlotResult
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakeRecoveryStore
import me.fru1t.gitgood.core.testing.usecase.FakeMutateDraftUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseSelectorModesTest {

  private fun seedStore(): FakeExerciseStore {
    val family = SyntheticFixtures.exerciseFamily(id = "fam_1", name = "Presses")
    val (bench, benchV) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_bench",
      canonicalName = "Synthetic Barbell Bench",
      movementVerb = MovementVerb.PRESS,
      equipmentType = EquipmentType.BARBELL,
      familyId = family.id,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CHEST to 1.0)),
    )
    return FakeExerciseStore(
      initialExercises = listOf(bench),
      initialVersions = listOf(benchV),
      initialFamilies = listOf(family),
    )
  }

  private fun createViewModel(
    mode: ExerciseSelectorMode,
    mutateDraft: FakeMutateDraftUseCase = FakeMutateDraftUseCase(),
    dispatcher: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): ExerciseSelectorViewModel = ExerciseSelectorViewModel(
    exerciseStore = seedStore(),
    mutateDraftUseCase = mutateDraft,
    recoveryStore = FakeRecoveryStore(),
    clockProvider = FakeClockProvider(),
    dispatchers = dispatcher,
    savedStateHandle = SavedStateHandle(mapOf("mode" to mode)),
  )

  @Test
  fun activeWorkoutModeCallsMutateDraftAndHidesMuscleSlot() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    val mutateDraft = FakeMutateDraftUseCase()
    val vm = createViewModel(
      mode = ExerciseSelectorMode.ACTIVE_WORKOUT,
      mutateDraft = mutateDraft,
      dispatcher = FakeDispatcherProvider(testDispatcher),
    )
    assertFalse(vm.uiState.value.showMuscleSlotOption)

    vm.effects.test {
      advanceUntilIdle()
      vm.onEvent(ExerciseSelectorUiEvent.ToggleMuscleSlotPanel)
      assertFalse(vm.uiState.value.isMuscleSlotPanelExpanded)
      vm.onEvent(ExerciseSelectorUiEvent.ExerciseClicked("ex_bench"))
      advanceUntilIdle()
      assertEquals(listOf("addExerciseSection(ex_bench)"), mutateDraft.recordedCalls)
      assertEquals(
        ExerciseSelectorUiEffect.AddedToActiveWorkout("ex_bench", "sec_new_1"),
        awaitItem(),
      )
    }
  }

  @Test
  fun templateBuilderModeExposesMuscleSlotAndReturnsExactOrSlotResult() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    val mutateDraft = FakeMutateDraftUseCase()
    val vm = createViewModel(
      mode = ExerciseSelectorMode.TEMPLATE_BUILDER,
      mutateDraft = mutateDraft,
      dispatcher = FakeDispatcherProvider(testDispatcher),
    )
    assertTrue(vm.uiState.value.showMuscleSlotOption)

    vm.effects.test {
      advanceUntilIdle()
      vm.onEvent(ExerciseSelectorUiEvent.ExerciseClicked("ex_bench"))
      assertEquals(ExerciseSelectorUiEffect.ReturnSelectedExerciseId("ex_bench"), awaitItem())
      assertTrue(mutateDraft.recordedCalls.isEmpty())

      vm.onEvent(ExerciseSelectorUiEvent.ToggleMuscleSlotPanel)
      vm.onEvent(ExerciseSelectorUiEvent.SlotMajorMuscleSelected(MajorMuscleGroup.BACK))
      vm.onEvent(ExerciseSelectorUiEvent.SlotSubRegionSelected(MuscleSubRegion.LATS))
      vm.onEvent(ExerciseSelectorUiEvent.SlotMovementVerbSelected(MovementVerb.PULLDOWN))
      vm.onEvent(ExerciseSelectorUiEvent.ConfirmMuscleSlotClicked)

      val slotEffect = awaitItem() as ExerciseSelectorUiEffect.ReturnMuscleSlot
      val decoded = Json.decodeFromString(
        SelectedMuscleSlotResult.serializer(),
        slotEffect.serializedJson,
      )
      assertEquals(
        SelectedMuscleSlotResult(
          majorMuscle = MajorMuscleGroup.BACK,
          subRegion = MuscleSubRegion.LATS,
          movementVerb = MovementVerb.PULLDOWN,
        ),
        decoded,
      )

      vm.onEvent(ExerciseSelectorUiEvent.ConfirmFamilySlotClicked("fam_1"))
      assertEquals(ExerciseSelectorUiEffect.ReturnFamilySlot("fam_1"), awaitItem())
    }
  }

  @Test
  fun retroAmendAndFitNotesModesReturnSelectedExerciseWithoutMuscleSlot() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    listOf(
      ExerciseSelectorMode.RETRO_LOGGER,
      ExerciseSelectorMode.AMEND_COMMIT,
      ExerciseSelectorMode.FITNOTES_MAP,
    ).forEach { callerMode ->
      val mutate = FakeMutateDraftUseCase()
      val vm = createViewModel(
        mode = callerMode,
        mutateDraft = mutate,
        dispatcher = FakeDispatcherProvider(testDispatcher),
      )
      assertFalse(vm.uiState.value.showMuscleSlotOption)
      vm.effects.test {
        advanceUntilIdle()
        vm.onEvent(ExerciseSelectorUiEvent.ExerciseClicked("ex_bench"))
        assertEquals(ExerciseSelectorUiEffect.ReturnSelectedExerciseId("ex_bench"), awaitItem())
        assertTrue(mutate.recordedCalls.isEmpty())
      }
    }
  }
}

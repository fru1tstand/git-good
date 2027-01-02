package me.fru1t.gitgood.core.domain.management

import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.library.SaveStationPresetOutcome
import me.fru1t.gitgood.core.contracts.library.StationTemplateRef
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.UnitIncrementSteps
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManageStationPresetUseCaseImplTest {

  private fun harnessWithUseCase(): Pair<ManagementTestHarness, ManageStationPresetUseCaseImpl> {
    val h = ManagementTestHarness()
    val useCase = ManageStationPresetUseCaseImpl(
      exerciseStore = h.exerciseStore,
      transactionRunner = h.transactionRunner,
    )
    return h to useCase
  }

  @Test
  fun deleteBlockedWhenLoggedSetsExistAndHideClearsExerciseDefaults() = runTest {
    val (h, useCase) = harnessWithUseCase()
    h.seedDefaultCatalog()

    val preset = SyntheticFixtures.stationPreset(
      id = "preset_cable_custom",
      name = "Cable Stack 2:1",
      pulleyRatio = 0.5,
      equipmentCategory = StationEquipmentCategory.CABLES,
      supportedEquipmentTypes = setOf(EquipmentType.CABLE),
    )
    h.exerciseStore.upsertStationPreset(preset)
    val ex = h.exerciseStore.getExerciseWithVersions("ex_press_1")!!
    h.exerciseStore.upsertExerciseAndVersion(
      ex.exercise.copy(defaultStationPresetId = preset.id),
      ex.activeVersion,
    )
    h.exerciseStore.stationLoggedSetCounts[preset.id] = 4
    h.exerciseStore.stationTemplateRefs[preset.id] = listOf(
      StationTemplateRef("tpl_push", "Push Day"),
    )

    val usage = useCase.inspectUsage(preset.id)
    assertEquals(4, usage.loggedSetCount)
    assertEquals(listOf("ex_press_1"), usage.defaultExerciseIds)
    assertEquals(1, usage.templateOverrideRefs.size)

    val deleteBlocked = useCase.deletePresetIfUnused(preset.id)
    assertTrue(deleteBlocked is AppResult.Err)
    assertTrue((deleteBlocked as AppResult.Err).error is AppError.InvariantBlocked)

    assertTrue(useCase.hidePreset(preset.id) is AppResult.Ok)
    val hiddenPreset = h.exerciseStore.getAllStationPresets().first { it.id == preset.id }
    assertTrue(hiddenPreset.isHidden)

    val exAfterHide = h.exerciseStore.getExerciseWithVersions("ex_press_1")!!.exercise
    assertNull(exAfterHide.defaultStationPresetId)
    assertTrue(exAfterHide.needsStationDefaultPrompt)

    assertTrue(useCase.assignExerciseDefaultStation("ex_press_1", preset.id) is AppResult.Ok)
    val exAfterAssign = h.exerciseStore.getExerciseWithVersions("ex_press_1")!!.exercise
    assertEquals(preset.id, exAfterAssign.defaultStationPresetId)
    assertFalse(exAfterAssign.needsStationDefaultPrompt)
  }

  @Test
  fun deleteSucceedsWhenZeroLoggedSetsExist() = runTest {
    val (h, useCase) = harnessWithUseCase()
    h.seedDefaultCatalog()

    val preset = SyntheticFixtures.stationPreset(
      id = "preset_unused",
      name = "Unused Rack",
    )
    h.exerciseStore.upsertStationPreset(preset)
    val ex = h.exerciseStore.getExerciseWithVersions("ex_press_1")!!
    h.exerciseStore.upsertExerciseAndVersion(
      ex.exercise.copy(defaultStationPresetId = preset.id),
      ex.activeVersion,
    )

    assertTrue(useCase.deletePresetIfUnused(preset.id) is AppResult.Ok)
    assertTrue(h.exerciseStore.getAllStationPresets().none { it.id == preset.id })
    val exAfterDelete = h.exerciseStore.getExerciseWithVersions("ex_press_1")!!.exercise
    assertNull(exAfterDelete.defaultStationPresetId)
    assertTrue(exAfterDelete.needsStationDefaultPrompt)
  }

  @Test
  fun saveOrDeduplicateRestoresHiddenMatchAndReusesActiveMatch() = runTest {
    val (h, useCase) = harnessWithUseCase()

    val hidden = StationPreset(
      id = "preset_db_hidden",
      name = "Hidden Dumbbell",
      pulleyRatio = 1.0,
      baseWeightSi = 0.0,
      stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(fine = 2.5, large = 5.0)),
      equipmentCategory = StationEquipmentCategory.DUMBBELLS,
      supportedEquipmentTypes = setOf(EquipmentType.DUMBBELL),
      isHidden = true,
    )
    h.exerciseStore.upsertStationPreset(hidden)

    val candidateMatchingHidden = hidden.copy(id = "preset_new_1", name = "My Dumbbell Copy", isHidden = false)
    val restoredRes = (useCase.saveOrDeduplicatePreset(candidateMatchingHidden, isEditingExisting = false) as AppResult.Ok).value
    assertEquals(SaveStationPresetOutcome.RESTORED_HIDDEN, restoredRes.outcome)
    assertEquals("preset_db_hidden", restoredRes.preset.id)
    assertFalse(restoredRes.preset.isHidden)
    assertEquals(1, h.exerciseStore.getAllStationPresets().size)

    val candidateMatchingActive = hidden.copy(id = "preset_new_2", name = "Duplicate DB", isHidden = false)
    val matchedRes = (useCase.saveOrDeduplicatePreset(candidateMatchingActive, isEditingExisting = false) as AppResult.Ok).value
    assertEquals(SaveStationPresetOutcome.MATCHED_EXISTING, matchedRes.outcome)
    assertEquals("preset_db_hidden", matchedRes.preset.id)
    assertEquals(1, h.exerciseStore.getAllStationPresets().size)

    val distinct = hidden.copy(
      id = "preset_new_3",
      name = "Micro DB",
      stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(fine = 1.25, large = 5.0)),
      isHidden = false,
    )
    val createdRes = (useCase.saveOrDeduplicatePreset(distinct, isEditingExisting = false) as AppResult.Ok).value
    assertEquals(SaveStationPresetOutcome.CREATED, createdRes.outcome)
    assertEquals(2, h.exerciseStore.getAllStationPresets().size)

    val conflictingEdit = distinct.copy(
      stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(fine = 2.5, large = 5.0)),
    )
    val conflictRes = useCase.saveOrDeduplicatePreset(conflictingEdit, isEditingExisting = true)
    assertTrue(conflictRes is AppResult.Err)
    assertTrue((conflictRes as AppResult.Err).error is AppError.ValidationError)
  }
}

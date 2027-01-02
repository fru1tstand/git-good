package me.fru1t.gitgood.core.domain.workout

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.domain.finalization.ManageBranchCycleUseCaseImpl
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.UnitIncrementSteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateItemStationAndNotesOverrideTest {

  @Test
  fun duplicateExercisesInTemplateKeepIndependentStationAndNotesOverrides() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val defaultPreset = StationPreset(
      id = "preset_barbell",
      name = "Standard Barbell",
      pulleyRatio = 1.0,
      stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(fine = 5.0, large = 45.0)),
    )
    val smithPreset = StationPreset(
      id = "preset_smith",
      name = "Smith Machine",
      pulleyRatio = 1.0,
      baseWeightSi = 11.3398,
      stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(fine = 2.5, large = 25.0)),
    )
    harness.exerciseStore.upsertStationPreset(defaultPreset)
    harness.exerciseStore.upsertStationPreset(smithPreset)

    val origEx = harness.exerciseStore.getExerciseWithVersions("ex_press_1")!!.exercise
    harness.exerciseStore.upsertExerciseAndVersion(
      origEx.copy(
        defaultStationPresetId = defaultPreset.id,
        setupNotes = "Global bench cue",
      ),
      harness.exerciseStore.getExerciseWithVersions("ex_press_1")!!.activeVersion,
    )

    val manageBranch = ManageBranchCycleUseCaseImpl(
      harness.branchTemplateStore,
      harness.exerciseStore,
      harness.preferencesStore,
      harness.transactionRunner,
      harness.clock,
    )
    val templateId = (manageBranch.saveTemplate(
      TemplateDraft(
        name = "Dual Bench Day",
        items = listOf(
          TemplateItemDraft(
            itemType = TemplateItemType.EXACT_EXERCISE,
            exerciseId = "ex_press_1",
            targetSetCount = 2,
            reactiveGoalMin = 6,
            reactiveGoalMax = 8,
            stationPresetOverrideId = smithPreset.id,
            setupNotesOverride = "J-hook pin 4, pause",
          ),
          TemplateItemDraft(
            itemType = TemplateItemType.EXACT_EXERCISE,
            exerciseId = "ex_press_1",
            targetSetCount = 2,
            reactiveGoalMin = 10,
            reactiveGoalMax = 12,
            stationPresetOverrideId = null,
            setupNotesOverride = null,
          ),
        ),
      ),
    ) as AppResult.Ok).value

    // Global canonical Exercise remains untouched.
    val canonicalAfterSave = harness.exerciseStore.getExerciseWithVersions("ex_press_1")!!.exercise
    assertEquals(defaultPreset.id, canonicalAfterSave.defaultStationPresetId)
    assertEquals("Global bench cue", canonicalAfterSave.setupNotes)

    assertTrue(harness.startDraftUseCase.start(LaunchSource.FromTemplate(templateId)) is AppResult.Ok)
    val active = harness.observeActiveDraftUseCase.observe().first()!!
    val firstEx = active.sections[0].exercises.single()
    val secondEx = active.sections[1].exercises.single()

    assertEquals(smithPreset.id, firstEx.stationSnapshot.presetId)
    assertEquals("J-hook pin 4, pause", firstEx.setupNotes)
    assertEquals(defaultPreset.id, secondEx.stationSnapshot.presetId)
    assertEquals("Global bench cue", secondEx.setupNotes)

    val scrim1 = harness.observeExerciseScrimUseCase.observe(firstEx.draftExerciseId).first()!!
    val scrim2 = harness.observeExerciseScrimUseCase.observe(secondEx.draftExerciseId).first()!!
    assertTrue(scrim1.hasSetupNotesOverride)
    assertEquals("J-hook pin 4, pause", scrim1.setupNotes)
    assertFalse(scrim2.hasSetupNotesOverride)
    assertEquals("Global bench cue", scrim2.setupNotes)

    // Updating draft override never mutates canonical Exercise.setupNotes.
    assertTrue(
      harness.mutateDraftUseCase.setExerciseSetupNotesOverride(firstEx.draftExerciseId, "Pin 5") is AppResult.Ok,
    )
    assertEquals("Pin 5", harness.observeExerciseScrimUseCase.observe(firstEx.draftExerciseId).first()!!.setupNotes)
    assertEquals("Global bench cue", harness.exerciseStore.getExerciseWithVersions("ex_press_1")!!.exercise.setupNotes)

    // Clearing override falls back cleanly to null on DraftExercise (and canonical setupNotes in UI).
    assertTrue(
      harness.mutateDraftUseCase.setExerciseSetupNotesOverride(firstEx.draftExerciseId, "   ") is AppResult.Ok,
    )
    val afterClear = harness.draftStore.getActiveDraft()!!.sections[0].exercises.single().exercise
    assertNull(afterClear.setupNotesOverride)

    // Exercise.needsStationDefaultPrompt flows onto ActiveDraftExerciseItem and clears on assignment.
    val flaggedEx = harness.exerciseStore.getExerciseWithVersions("ex_press_1")!!
    harness.exerciseStore.upsertExerciseAndVersion(
      flaggedEx.exercise.copy(defaultStationPresetId = null, needsStationDefaultPrompt = true),
      flaggedEx.activeVersion,
    )
    assertTrue(harness.observeActiveDraftUseCase.observe().first()!!.sections[0].exercises.single().needsStationDefaultPrompt)
    harness.exerciseStore.updateExerciseDefaultStation("ex_press_1", defaultPreset.id, clearPrompt = true)
    assertFalse(harness.observeActiveDraftUseCase.observe().first()!!.sections[0].exercises.single().needsStationDefaultPrompt)
  }
}

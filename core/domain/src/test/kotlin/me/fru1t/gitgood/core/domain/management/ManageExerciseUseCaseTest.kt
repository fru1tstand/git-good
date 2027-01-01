package me.fru1t.gitgood.core.domain.management

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.RetroDraft
import me.fru1t.gitgood.core.contracts.history.RetroExerciseDraft
import me.fru1t.gitgood.core.contracts.history.RetroSetDraft
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ConsolidationAction
import me.fru1t.gitgood.core.contracts.library.ExerciseEditDraft
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManageExerciseUseCaseTest {

  @Test
  fun saveExercise_versioningRulesAndMidWorkoutUncompletedOnly() = runTest {
    val h = ManagementTestHarness()
    h.seedDefaultCatalog()

    // 0 commits: structural edit mutates v1 in place.
    val detailBefore = h.exerciseStore.getExerciseWithVersions("ex_press_1")!!
    val editZeroCommits = ExerciseEditDraft(
      exerciseId = "ex_press_1",
      canonicalName = detailBefore.exercise.canonicalName,
      movementVerb = detailBefore.exercise.movementVerb,
      equipmentType = detailBefore.exercise.equipmentType,
      familyId = detailBefore.activeVersion.familyId,
      majorSubregionRatios = detailBefore.activeVersion.majorSubregionRatios,
      measurementProfile = detailBefore.activeVersion.measurementProfile,
      systemicCostFactor = 1.15,
    )
    val zeroCommitReceipt = (h.manageExerciseUseCase.saveExercise(editZeroCommits) as AppResult.Ok).value
    assertFalse(zeroCommitReceipt.createdNewVersion)
    assertEquals(1, zeroCommitReceipt.versionNum)

    // Log 1 commit so exercise has >= 1 commit.
    h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = h.clock.currentLocalDate(),
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_press_1",
            sets = listOf(RetroSetDraft(rawAnchor = 185.0, rawReactive = 5, stationSnapshot = SyntheticFixtures.stationSnapshot())),
          ),
        ),
      ),
    )

    // >= 1 commit + metadata-only edit -> NO new version.
    val metadataReceipt = (h.manageExerciseUseCase.saveExercise(
      editZeroCommits.copy(canonicalName = "Synthetic Flat Barbell Bench", setupNotes = "Retract scapulae"),
    ) as AppResult.Ok).value
    assertFalse(metadataReceipt.createdNewVersion)
    assertEquals(1, metadataReceipt.versionNum)

    // Stage an active workout draft with 1 completed set and 1 uncompleted set.
    val draft = SyntheticFixtures.draftAggregate(
      exerciseId = "ex_press_1",
      exerciseVersionId = metadataReceipt.versionId,
      completedSetCount = 1,
      plannedSetCount = 1,
    )
    h.draftStore.upsertDraft(draft)

    // >= 1 commit + structural systemicCostFactor change mid-workout -> creates v2, carries calibration,
    // updates ONLY uncompleted DraftSet.
    val structuralReceipt = (h.manageExerciseUseCase.saveExercise(
      draft = editZeroCommits.copy(systemicCostFactor = 1.35),
      isMidWorkout = true,
    ) as AppResult.Ok).value
    assertTrue(structuralReceipt.createdNewVersion)
    assertEquals(2, structuralReceipt.versionNum)
    assertTrue(structuralReceipt.calibrationCarriedOver)
    assertTrue(structuralReceipt.appliedMidWorkoutFutureOnly)

    val updatedDraft = h.draftStore.getActiveDraft()!!
    val draftSets = updatedDraft.sections.first().exercises.first().sets
    assertEquals(metadataReceipt.versionId, draftSets.first { it.isCompleted }.exerciseVersionId)
    assertEquals(structuralReceipt.versionId, draftSets.first { !it.isCompleted }.exerciseVersionId)
  }

  @Test
  fun deleteExercise_blocksUsedWithCommitsAndReplacesTemplateWhenUnused() = runTest {
    val h = ManagementTestHarness()
    h.seedDefaultCatalog()

    // Reference ex_press_1 in a commit -> delete MUST be blocked.
    h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = h.clock.currentLocalDate(),
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_press_1",
            sets = listOf(RetroSetDraft(rawAnchor = 135.0, rawReactive = 8, stationSnapshot = SyntheticFixtures.stationSnapshot())),
          ),
        ),
      ),
    )
    val blocked = h.manageExerciseUseCase.deleteExercise("ex_press_1")
    assertTrue(blocked is AppResult.Err)
    assertTrue((blocked as AppResult.Err).error is AppError.InvariantBlocked)

    // ex_squat_1 has 0 commits, referenced in a template -> requires replacement, then deletes cleanly.
    h.branchTemplateStore.upsertTemplate(
      SyntheticFixtures.workoutTemplate(
        id = "tpl_legs",
        name = "Synthetic Leg Day",
        items = listOf(
          TemplateItem(
            id = "ti_1",
            templateId = "tpl_legs",
            sortOrder = 0,
            itemType = TemplateItemType.EXACT_EXERCISE,
            exerciseId = "ex_squat_1",
            targetSetCount = 3,
            reactiveGoalMin = 8,
            reactiveGoalMax = 12,
          ),
        ),
      ),
    )
    val needsReplacement = h.manageExerciseUseCase.deleteExercise("ex_squat_1", replacementForTemplatesId = null)
    assertTrue(needsReplacement is AppResult.Err)
    assertTrue((needsReplacement as AppResult.Err).error is AppError.ValidationError)

    val replaced = h.manageExerciseUseCase.deleteExercise("ex_squat_1", replacementForTemplatesId = "ex_press_1")
    assertTrue(replaced is AppResult.Ok)
    assertNull(h.exerciseStore.getExerciseWithVersions("ex_squat_1"))
    assertEquals("ex_press_1", h.branchTemplateStore.getTemplate("tpl_legs")!!.items.single().exerciseId)
  }

  @Test
  fun mergeExercises_blocksIncompatibleReactiveAndResetsCalibrationOnDifferingAnchor() = runTest {
    val h = ManagementTestHarness()
    h.seedDefaultCatalog()

    // Incompatible ReactiveDimension: REPS (ex_press_1) vs DURATION (ex_plank_1).
    val previewBad = h.manageExerciseUseCase.previewMerge("ex_press_1", "ex_plank_1")
    assertFalse(previewBad.reactiveCompatible)
    assertNotNull(previewBad.blockingReason)

    val mergeBlocked = h.manageExerciseUseCase.mergeExercises("ex_press_1", "ex_plank_1")
    assertTrue(mergeBlocked is AppResult.Err)
    assertTrue((mergeBlocked as AppResult.Err).error is AppError.InvariantBlocked)

    // Create a Keiser PSI press exercise in same REPS reactive dimension, different AnchorUnitClass.
    val famPress = h.exerciseStore.observeFamilies().first().first { it.reactiveDimension == ReactiveDimension.REPS }
    val (keiserPress, keiserV1) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_keiser_press",
      canonicalName = "Synthetic Keiser Chest Press",
      familyId = famPress.id,
      equipmentType = EquipmentType.CABLE,
      profile = MeasurementProfile.P04,
    )
    h.exerciseStore.upsertExerciseAndVersion(keiserPress, keiserV1)
    h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = h.clock.currentLocalDate(),
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_keiser_press",
            sets = listOf(RetroSetDraft(rawAnchor = 50.0, rawReactive = 10, stationSnapshot = SyntheticFixtures.stationSnapshot())),
          ),
        ),
      ),
    )

    val previewCompatible = h.manageExerciseUseCase.previewMerge("ex_keiser_press", "ex_press_1")
    assertTrue(previewCompatible.reactiveCompatible)
    assertFalse(previewCompatible.anchorUnitClassCompatible)
    assertTrue(previewCompatible.calibrationResetWarning)

    val merged = h.manageExerciseUseCase.mergeExercises("ex_keiser_press", "ex_press_1")
    assertTrue(merged is AppResult.Ok)
    assertNull(h.exerciseStore.getExerciseWithVersions("ex_keiser_press"))
    val targetAfter = h.exerciseStore.getExerciseWithVersions("ex_press_1")!!
    assertTrue("Synthetic Keiser Chest Press" in targetAfter.exercise.synonyms)
    assertEquals(1, h.exerciseStore.migratedReferences.size)
  }

  @Test
  fun consolidationAndGeminiAssist_findHiddenDuplicatesOffline() = runTest {
    val h = ManagementTestHarness()
    h.seedDefaultCatalog()

    // Add a hidden duplicate matching synonym "Bench Press" in same family.
    val famPress = h.exerciseStore.observeFamilies().first().first { it.reactiveDimension == ReactiveDimension.REPS }
    val (dupEx, dupV1) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_dup_bench",
      canonicalName = "Bench Press",
      synonyms = emptyList(),
      familyId = famPress.id,
      isHidden = true,
      createdAtUtc = 9_999_999_999_999L,
    )
    h.exerciseStore.upsertExerciseAndVersion(dupEx, dupV1)

    val suggestions = h.manageExerciseUseCase.observeConsolidationSuggestions().first()
    assertTrue(suggestions.any { it.exerciseId == "ex_dup_bench" })

    // RenameMine updates canonicalName in place without bumping version.
    h.manageExerciseUseCase.applyConsolidation(
      ConsolidationAction.RenameMine("ex_dup_bench", "Bench Press Custom"),
    )
    assertEquals(
      "Bench Press Custom",
      h.exerciseStore.getExerciseWithVersions("ex_dup_bench")!!.exercise.canonicalName,
    )

    // Gemini offline degrades gracefully while still surfacing local enabled + hidden duplicates.
    h.geminiGateway.forcedError = AppError.Offline
    val seedDraft = ExerciseEditDraft(
      canonicalName = "Bench Press",
      movementVerb = MovementVerb.PRESS,
      equipmentType = EquipmentType.BARBELL,
      familyId = famPress.id,
      majorSubregionRatios = SyntheticFixtures.exerciseWithVersion().second.majorSubregionRatios,
      measurementProfile = SyntheticFixtures.exerciseWithVersion().second.measurementProfile,
      systemicCostFactor = 1.0,
    )
    val assistOffline = h.manageExerciseUseCase.assistExerciseWithGemini(seedDraft, "flat bench")
    assertTrue(assistOffline is AppResult.Ok)
    val dupIds = (assistOffline as AppResult.Ok).value.matchingLocalDuplicates.map { it.exercise.uuid }
    assertTrue("ex_press_1" in dupIds)
    assertTrue("ex_dup_bench" in dupIds)
    assertNull(assistOffline.value.suggestedDraft)

    // Ignore consolidation dismissal removes suggestion.
    h.manageExerciseUseCase.applyConsolidation(
      ConsolidationAction.Ignore("ex_dup_bench", "Synthetic Barbell Bench Press"),
    )
    assertTrue(h.manageExerciseUseCase.observeConsolidationSuggestions().first().none { it.exerciseId == "ex_dup_bench" })

    // Online Gemini assist returns suggestedDraft.
    h.geminiGateway.forcedError = null
    val assistOnline = h.manageExerciseUseCase.assistExerciseWithGemini(seedDraft, "dumbbell press") as AppResult.Ok
    assertNotNull(assistOnline.value.suggestedDraft)
    assertTrue(h.exerciseStore.observeCatalog(CatalogFilter(showHidden = true)).first().isNotEmpty())
  }

  @Test
  fun saveExercise_preferredSpeedUnitPersistsWithoutVersionBumpOrCalibrationReset() = runTest {
    val h = ManagementTestHarness()
    h.seedDefaultCatalog()

    h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = h.clock.currentLocalDate(),
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_press_1",
            sets = listOf(RetroSetDraft(rawAnchor = 185.0, rawReactive = 5, stationSnapshot = SyntheticFixtures.stationSnapshot())),
          ),
        ),
      ),
    )
    val before = h.exerciseStore.getExerciseWithVersions("ex_press_1")!!
    val receipt = (h.manageExerciseUseCase.saveExercise(
      ExerciseEditDraft(
        exerciseId = "ex_press_1",
        canonicalName = before.exercise.canonicalName,
        movementVerb = before.exercise.movementVerb,
        equipmentType = before.exercise.equipmentType,
        familyId = before.activeVersion.familyId,
        majorSubregionRatios = before.activeVersion.majorSubregionRatios,
        measurementProfile = before.activeVersion.measurementProfile,
        systemicCostFactor = before.activeVersion.systemicCostFactor,
        preferredSpeedUnit = SpeedDisplayUnit.MPH,
      ),
    ) as AppResult.Ok).value

    assertFalse(receipt.createdNewVersion)
    assertTrue(receipt.calibrationCarriedOver)
    assertEquals(1, receipt.versionNum)
    assertEquals(SpeedDisplayUnit.MPH, h.exerciseStore.getExerciseWithVersions("ex_press_1")!!.exercise.preferredSpeedUnit)
  }
}

package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.FitNotesBodyweightRow
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.history.FitNotesSource
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow
import me.fru1t.gitgood.core.contracts.history.ImportDisambiguationKind
import me.fru1t.gitgood.core.contracts.history.ImportExerciseMapping
import me.fru1t.gitgood.core.contracts.history.ImportPlan
import me.fru1t.gitgood.core.contracts.history.MatchConfidence
import me.fru1t.gitgood.core.domain.finalization.ReferenceAndAchievementBuilders
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FitNotesProfileAndCounterweightTest {

  @Test
  fun assistedBwCounterweightInversionAutoUnhideAndCardioProfilesImportCleanly() = runTest {
    val today = LocalDate.of(2026, 2, 10)
    val h = ManagementTestHarness(initialDate = today)
    h.seedDefaultCatalog()

    val backFam = h.exerciseStore.createFamily("Synthetic Pullup", MajorMuscleGroup.BACK, ReactiveDimension.REPS)
    val cardioFam = h.exerciseStore.createFamily("Synthetic Run", MajorMuscleGroup.CARDIO, ReactiveDimension.DURATION)

    val (pullup, pullupV1) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_pull_up",
      canonicalName = "Pull-Up",
      familyId = backFam.id,
      movementVerb = MovementVerb.PULLDOWN,
      equipmentType = EquipmentType.BODYWEIGHT,
      bodyweightFraction = 1.0,
      isHidden = true,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.BACK to 1.0, MajorMuscleGroup.BICEPS to 0.5)),
    )
    val (treadmill, treadmillV1) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_treadmill",
      canonicalName = "Treadmill Run",
      familyId = cardioFam.id,
      movementVerb = MovementVerb.CONDITIONING,
      equipmentType = EquipmentType.TREADMILL,
      isHidden = true,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CARDIO to 1.0)),
      profile = MeasurementProfile.P06,
    )
    h.exerciseStore.upsertExerciseAndVersion(pullup, pullupV1)
    h.exerciseStore.upsertExerciseAndVersion(treadmill, treadmillV1)

    val d = today.minusDays(2)
    val bundle = FitNotesParsedBundle(
      sourceFormat = FitNotesSourceFormat.FITNOTES_SQLITE,
      workoutRows = listOf(
        // Assisted Pull-Up: +50 kg counterweight (eff = 80 - 50 = 30 kg < 65% of 70 kg) then +10 kg (eff = 70 kg)
        FitNotesWorkoutRow(
          localDate = d,
          exerciseName = "Assisted Pull-Up Machine",
          exerciseTypeId = 0,
          rawWeight = 50.0,
          weightUnit = WeightUnit.KG,
          reps = 8,
          orderInWorkout = 0,
        ),
        FitNotesWorkoutRow(
          localDate = d,
          exerciseName = "Assisted Pull-Up Machine",
          exerciseTypeId = 0,
          rawWeight = 10.0,
          weightUnit = WeightUnit.KG,
          reps = 6,
          orderInWorkout = 1,
        ),
        // P06 Speed x Duration: 3.0 km in 900s -> 3.333 m/s x 900s
        FitNotesWorkoutRow(
          localDate = d,
          exerciseName = "Treadmill Run",
          exerciseTypeId = 7,
          distance = 3.0,
          distanceUnit = DistanceUnit.KM,
          durationSeconds = 900,
          orderInWorkout = 2,
        ),
      ),
      bodyweightRows = listOf(
        FitNotesBodyweightRow(localDate = d, rawValue = 80.0, unit = WeightUnit.KG),
      ),
    )
    h.fitNotesReader.setResultForUri("content://synthetic/assisted.fitnotes", AppResult.Ok(bundle))

    val preview = (h.importFitNotesUseCase.inspect(
      FitNotesSource.SqliteBackup("content://synthetic/assisted.fitnotes"),
    ) as AppResult.Ok).value

    val pullCand = preview.exerciseCandidates.first { it.importedName == "Assisted Pull-Up Machine" }
    assertEquals(0, pullCand.importedExerciseTypeId)
    // Unmatched by canonical/synonym name, so disambiguation awaits manual mapping; when mapped directly, test inversion:
    val treadCand = preview.exerciseCandidates.first { it.importedName == "Treadmill Run" }
    assertEquals("ex_treadmill", treadCand.matchedExerciseId)

    // Verify match candidate detects COUNTERWEIGHT_ASSISTED_BW when name contains "assisted" and matches BW exercise
    val (assistedEx, assistedVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_assisted_pullup_alias",
      canonicalName = "Assisted Pull-Up Machine",
      familyId = backFam.id,
      equipmentType = EquipmentType.PIN_STACK_MACHINE,
      bodyweightFraction = 1.0,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.BACK to 1.0)),
    )
    h.exerciseStore.upsertExerciseAndVersion(assistedEx, assistedVer)
    val previewMatched = (h.importFitNotesUseCase.inspect(
      FitNotesSource.SqliteBackup("content://synthetic/assisted.fitnotes"),
    ) as AppResult.Ok).value
    val matchedPullCand = previewMatched.exerciseCandidates.first { it.importedName == "Assisted Pull-Up Machine" }
    assertEquals(ImportDisambiguationKind.COUNTERWEIGHT_ASSISTED_BW, matchedPullCand.disambiguationKind)
    assertTrue(matchedPullCand.suggestedInvertWeightSign)
    assertEquals(1, previewMatched.warmupCandidates.size)
    assertEquals(-50.0, previewMatched.warmupCandidates.single().rawWeight, 1e-6)

    // Commit atomic import onto hidden Pull-Up & hidden Treadmill with invertWeightSign = true
    h.importFitNotesUseCase.runAtomicImport(
      ImportPlan(
        bundle = bundle,
        exerciseMappings = mapOf(
          "Assisted Pull-Up Machine" to ImportExerciseMapping.MapToExisting("ex_pull_up", invertWeightSign = true),
          "Treadmill Run" to ImportExerciseMapping.MapToExisting("ex_treadmill"),
        ),
        warmupRowKeys = previewMatched.warmupCandidates.mapTo(HashSet()) { it.rowKey },
      ),
    ).toList()

    // Both hidden catalog exercises were auto-unhidden
    assertFalse(h.exerciseStore.getExerciseWithVersions("ex_pull_up")!!.exercise.isHidden)
    assertFalse(h.exerciseStore.getExerciseWithVersions("ex_treadmill")!!.exercise.isHidden)

    val commit = h.commitStore.getCommitsByDate(d).single()
    val exercises = commit.segments.single().sections.flatMap { it.exercises }
    val pullSets = exercises.first { it.exercise.exerciseId == "ex_pull_up" }.sets
    assertEquals(-50.0, pullSets[0].rawAnchor, 1e-6)
    assertEquals(30.0, pullSets[0].effectiveLoadSi, 1e-6)
    assertEquals(-10.0, pullSets[1].rawAnchor, 1e-6)
    assertEquals(70.0, pullSets[1].effectiveLoadSi, 1e-6)

    val treadSet = exercises.first { it.exercise.exerciseId == "ex_treadmill" }.sets.single()
    assertEquals(3000.0 / 900.0, treadSet.rawAnchor, 1e-6)
    assertEquals(900, treadSet.rawReactive)
    assertEquals(3000.0, commit.segments.single().let {
      ReferenceAndAchievementBuilders.computeSetCardioDistanceSi(treadSet, treadmillV1)
    }, 1e-4)
  }

  @Test
  fun cableChestPressMatchesCanonicalAndSynonymAndAutoUnhides() = runTest {
    val today = LocalDate.of(2026, 2, 10)
    val h = ManagementTestHarness(initialDate = today)
    val chestFam = h.exerciseStore.createFamily("Horizontal Chest Press", MajorMuscleGroup.CHEST, ReactiveDimension.REPS)
    val (cablePress, cablePressV1) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_cable_chest_press",
      canonicalName = "Cable Chest Press",
      synonyms = listOf("Standing Cable Chest Press", "Seated Cable Chest Press", "Chest Press (Cable)"),
      familyId = chestFam.id,
      movementVerb = MovementVerb.PRESS,
      equipmentType = EquipmentType.CABLE,
      defaultLoadMode = LoadMode.SYMMETRIC_PER_SIDE,
      isHidden = true,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.5)),
    )
    h.exerciseStore.upsertExerciseAndVersion(cablePress, cablePressV1)

    val allExercises = h.exerciseStore.getAllExercises()
    val d = today.minusDays(1)
    val bundle = FitNotesParsedBundle(
      sourceFormat = FitNotesSourceFormat.FITNOTES_SQLITE,
      workoutRows = listOf(
        FitNotesWorkoutRow(
          localDate = d,
          exerciseName = "Cable Chest Press",
          exerciseTypeId = 0,
          rawWeight = 20.0,
          weightUnit = WeightUnit.KG,
          reps = 10,
          orderInWorkout = 0,
        ),
        FitNotesWorkoutRow(
          localDate = d,
          exerciseName = "Standing Cable Chest Press",
          exerciseTypeId = 0,
          rawWeight = 22.5,
          weightUnit = WeightUnit.KG,
          reps = 8,
          orderInWorkout = 1,
        ),
      ),
    )

    val candidates = FitNotesImportHelpers.buildMatchCandidates(bundle, allExercises).associateBy { it.importedName }
    assertEquals(MatchConfidence.EXACT, candidates.getValue("Cable Chest Press").confidence)
    assertEquals("ex_cable_chest_press", candidates.getValue("Cable Chest Press").matchedExerciseId)
    assertEquals(MatchConfidence.SYNONYM, candidates.getValue("Standing Cable Chest Press").confidence)
    assertEquals("ex_cable_chest_press", candidates.getValue("Standing Cable Chest Press").matchedExerciseId)

    h.importFitNotesUseCase.runAtomicImport(
      ImportPlan(
        bundle = bundle,
        exerciseMappings = mapOf(
          "Cable Chest Press" to ImportExerciseMapping.MapToExisting("ex_cable_chest_press"),
          "Standing Cable Chest Press" to ImportExerciseMapping.MapToExisting("ex_cable_chest_press"),
        ),
      ),
    ).toList()

    assertFalse(h.exerciseStore.getExerciseWithVersions("ex_cable_chest_press")!!.exercise.isHidden)
  }
}

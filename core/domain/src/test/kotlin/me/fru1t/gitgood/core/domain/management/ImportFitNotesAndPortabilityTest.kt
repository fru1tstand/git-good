package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.FitNotesBodyweightRow
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.history.FitNotesSource
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutComment
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutTimeSession
import me.fru1t.gitgood.core.contracts.history.ImportExerciseMapping
import me.fru1t.gitgood.core.contracts.history.ImportPlan
import me.fru1t.gitgood.core.contracts.history.ImportStage
import me.fru1t.gitgood.core.contracts.history.MatchConfidence
import me.fru1t.gitgood.core.contracts.history.RetroDraft
import me.fru1t.gitgood.core.contracts.history.RetroExerciseDraft
import me.fru1t.gitgood.core.contracts.history.RetroSetDraft
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.VibratePattern
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportFitNotesAndPortabilityTest {

  @Test
  fun fitNotes_inspectWarmupInferenceAndDeduplicationAndAtomicReplay() = runTest {
    val today = LocalDate.of(2026, 2, 10)
    val h = ManagementTestHarness(initialDate = today)
    h.seedDefaultCatalog()

    // Existing commit on day1 matching 1 set of Bench Press 100 kg x 5 (220.46 lb) -> should dedup.
    val closedDate = LocalDate.of(2025, 11, 10)
    val activeDate = LocalDate.of(2026, 2, 5)
    h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = activeDate,
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_press_1",
            sets = listOf(
              RetroSetDraft(
                rawAnchor = 100.0,
                rawReactive = 5,
                stationSnapshot = SyntheticFixtures.stationSnapshot(
                  inputUnit = me.fru1t.gitgood.core.model.InputUnit.KG,
                ),
              ),
            ),
          ),
        ),
      ),
    )

    val bundle = FitNotesParsedBundle(
      sourceFormat = FitNotesSourceFormat.FITNOTES_SQLITE,
      workoutRows = listOf(
        // Closed-season day: 60 kg (<65% of 100 kg) warmup + 100 kg working set
        FitNotesWorkoutRow(
          localDate = closedDate,
          exerciseName = "Bench Press",
          rawWeight = 60.0,
          weightUnit = WeightUnit.KG,
          reps = 8,
          orderInWorkout = 0,
        ),
        FitNotesWorkoutRow(
          localDate = closedDate,
          exerciseName = "Bench Press",
          rawWeight = 100.0,
          weightUnit = WeightUnit.KG,
          reps = 5,
          orderInWorkout = 1,
        ),
        // Active-season day: 100 kg x 5 (duplicate) + 105 kg x 5 (new)
        FitNotesWorkoutRow(
          localDate = activeDate,
          exerciseName = "Synthetic Barbell Bench Press",
          rawWeight = 100.0,
          weightUnit = WeightUnit.KG,
          reps = 5,
          orderInWorkout = 0,
        ),
        FitNotesWorkoutRow(
          localDate = activeDate,
          exerciseName = "Synthetic Barbell Bench Press",
          rawWeight = 105.0,
          weightUnit = WeightUnit.KG,
          reps = 5,
          orderInWorkout = 1,
        ),
      ),
      workoutTimes = listOf(
        FitNotesWorkoutTimeSession(
          localDate = closedDate,
          startedAtUtc = 1_762_776_000_000L,
          endedAtUtc = 1_762_778_700_000L,
          elapsedDurationMs = 2_700_000L,
        ),
      ),
      workoutComments = listOf(
        FitNotesWorkoutComment(localDate = closedDate, comment = "Solid synthetic session"),
      ),
      bodyweightRows = listOf(
        FitNotesBodyweightRow(localDate = closedDate, rawValue = 80.0, unit = WeightUnit.KG),
      ),
      ignoredNonBodyweightRowCount = 3,
    )
    h.fitNotesReader.setResultForUri("content://synthetic/backup.fitnotes", AppResult.Ok(bundle))

    val preview = (h.importFitNotesUseCase.inspect(
      FitNotesSource.SqliteBackup("content://synthetic/backup.fitnotes"),
    ) as AppResult.Ok).value

    assertEquals(1, preview.duplicateSetsCount)
    assertEquals(3, preview.ignoredNonBodyweightRowsCount)
    assertEquals(1, preview.warmupCandidates.size)
    assertEquals(60.0, preview.warmupCandidates.single().rawWeight, 1e-6)
    assertEquals(MatchConfidence.SYNONYM, preview.exerciseCandidates.first { it.importedName == "Bench Press" }.confidence)

    val emissions = h.importFitNotesUseCase.runAtomicImport(
      ImportPlan(
        bundle = preview.parsedBundle,
        exerciseMappings = mapOf(
          "Bench Press" to ImportExerciseMapping.MapToExisting("ex_press_1"),
          "Synthetic Barbell Bench Press" to ImportExerciseMapping.MapToExisting("ex_press_1"),
        ),
        warmupRowKeys = preview.warmupCandidates.mapTo(HashSet()) { it.rowKey },
        skipDuplicates = true,
      ),
    ).toList()

    assertEquals(ImportStage.PARSING, emissions.first().stage)
    assertTrue(emissions.any { it.stage == ImportStage.DEDUPLICATING })
    assertTrue(emissions.any { it.stage == ImportStage.REPLAYING })
    assertTrue(emissions.any { it.stage == ImportStage.REBUILDING_CACHE })
    val completed = emissions.last()
    assertEquals(ImportStage.COMPLETED, completed.stage)
    val summary = completed.summaryCard!!
    assertEquals(2, summary.importedCommitsCount)
    assertEquals(3, summary.importedSetsCount)
    assertEquals(1, summary.skippedDuplicatesCount)
    assertEquals(3, summary.ignoredNonBodyweightRowsCount)
    assertEquals(1, summary.importedBodyweightCount)
    assertEquals(1, summary.importedTimedSessionsCount)

    // Closed-season imported commit is FINALIZED with lootboxOpened = true and countsTowardSeasonal = false.
    val closedCommit = h.commitStore.getCommitsByDate(closedDate).single()
    val closedSeg = closedCommit.segments.single()
    assertEquals(OriginType.IMPORT, closedSeg.segment.originType)
    assertEquals(FinalizationStatus.FINALIZED, closedSeg.segment.finalizationStatus)
    assertTrue(closedSeg.segment.lootboxOpened)
    assertTrue(closedSeg.sections.first().exercises.first().sets.first().attributes.warmup)

    val closedLedger = h.ledgerStore.getEntriesForCommit(closedCommit.commit.id)
    assertTrue(closedLedger.isNotEmpty())
    assertTrue(closedLedger.all { !it.countsTowardSeasonal })

    // Active-season imported segment counts toward current seasonal XP.
    val currentSeason = SeasonId.fromLocalDate(today)
    val totals = h.ledgerStore.getTotalsByMuscleAndSeason(currentSeason)
    assertTrue(totals.athleteSeasonalXp > 0)
  }

  @Test
  fun fitNotes_cancellationInsideTransactionRollsBackCleanly() = runTest {
    val today = LocalDate.of(2026, 2, 10)
    val h = ManagementTestHarness(initialDate = today)
    h.seedDefaultCatalog()

    val bundle = FitNotesParsedBundle(
      sourceFormat = FitNotesSourceFormat.FITNOTES_CSV,
      workoutRows = listOf(
        FitNotesWorkoutRow(localDate = today.minusDays(3), exerciseName = "Bench Press", rawWeight = 80.0, weightUnit = WeightUnit.KG, reps = 8),
        FitNotesWorkoutRow(localDate = today.minusDays(2), exerciseName = "Bench Press", rawWeight = 85.0, weightUnit = WeightUnit.KG, reps = 8),
        FitNotesWorkoutRow(localDate = today.minusDays(1), exerciseName = "Bench Press", rawWeight = 90.0, weightUnit = WeightUnit.KG, reps = 8),
      ),
      bodyweightRows = listOf(
        FitNotesBodyweightRow(localDate = today.minusDays(3), rawValue = 80.0, unit = WeightUnit.KG),
      ),
    )

    val plan = ImportPlan(
      bundle = bundle,
      exerciseMappings = mapOf("Bench Press" to ImportExerciseMapping.MapToExisting("ex_press_1")),
    )

    // Collect only first 3 emissions (PARSING, DEDUPLICATING, REPLAYING 0/3) -> flow cancels mid-transaction.
    runCatching {
      h.importFitNotesUseCase.runAtomicImport(plan).take(3).collect { }
    }

    // Wait: take(3) cancels upstream by throwing AbortFlowException (a CancellationException)!
    assertEquals(1, h.transactionRunner.rolledBackCount)
    assertTrue(h.commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1)).isEmpty())
    assertTrue(h.bodyweightStore.getBodyweightPage().items.isEmpty())
    assertTrue(h.ledgerStore.getLedgerPage().items.isEmpty())
  }

  @Test
  fun portability_exportExcludesApiKeyAndRestoreOverwritesWhilePreservingKey() = runTest {
    val today = LocalDate.of(2026, 2, 10)
    val h = ManagementTestHarness(initialDate = today)
    h.seedDefaultCatalog()
    h.preferencesStore.updatePreferences {
      it.copy(
        unitSystem = UnitSystem.METRIC,
        playerVisualMode = PlayerVisualMode.FEMALE,
        vibratePattern = VibratePattern.NONE,
      )
    }
    h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = today.minusDays(1),
        note = "Exported workout",
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_press_1",
            sets = listOf(RetroSetDraft(rawAnchor = 100.0, rawReactive = 5, stationSnapshot = SyntheticFixtures.stationSnapshot())),
          ),
        ),
      ),
    )

    val exportUri = "content://synthetic/export.json"
    val exportReceipt = (h.exportDataFileUseCase.exportToUri(exportUri) as AppResult.Ok).value
    assertEquals(1, exportReceipt.commitCount)
    assertEquals(exportReceipt.exportedAtUtc, h.preferencesStore.getPreferences().lastExportAtUtc)
    val written = h.portabilityGateway.getFile(exportUri)!!
    assertEquals(1, written.commits.size)

    // Reject unsupported newer schemaVersion without touching stores or timer.
    val futureUri = "content://synthetic/future.json"
    h.portabilityGateway.seedFile(
      futureUri,
      FullDataSnapshot(
        schemaVersion = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION + 1,
        exportedAtUtc = 999L,
        appVersion = "9.0.0",
      ),
    )
    h.draftStore.upsertDraft(SyntheticFixtures.draftAggregate())
    h.timerController.startWorkoutTimer(10_000L)
    val badRestore = h.importDataFileUseCase.restoreOverwrite(futureUri)
    assertTrue(badRestore is AppResult.Err)
    assertTrue((badRestore as AppResult.Err).error is AppError.UnsupportedSchemaVersion)
    assertNotNull(h.draftStore.getActiveDraft())
    assertFalse("stopAll()" in h.timerController.recordedCommands)

    // Mutate local state heavily, then overwrite-restore from exportUri.
    h.preferencesStore.updatePreferences {
      it.copy(
        unitSystem = UnitSystem.IMPERIAL,
        playerVisualMode = PlayerVisualMode.STICK,
        vibratePattern = VibratePattern.PULSE,
      )
    }
    h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = today,
        note = "Should be wiped by restore",
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_squat_1",
            sets = listOf(RetroSetDraft(rawAnchor = 140.0, rawReactive = 5, stationSnapshot = SyntheticFixtures.stationSnapshot())),
          ),
        ),
      ),
    )
    assertEquals(2, h.commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1)).size)

    val restoreReceipt = (h.importDataFileUseCase.restoreOverwrite(exportUri) as AppResult.Ok).value
    assertEquals(1, restoreReceipt.restoredCommitCount)
    assertTrue("stopAll()" in h.timerController.recordedCommands)
    assertEquals(null, h.draftStore.getActiveDraft())
    assertEquals(1, h.commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1)).size)
    assertEquals(UnitSystem.METRIC, h.preferencesStore.getPreferences().unitSystem)
    assertEquals(PlayerVisualMode.FEMALE, h.preferencesStore.getPreferences().playerVisualMode)
    assertEquals(VibratePattern.NONE, h.preferencesStore.getPreferences().vibratePattern)
    // Gemini API key in CredentialStore MUST remain completely untouched.
    assertEquals("secret-test-key-never-export", h.credentialStore.getGeminiApiKey())
  }
}

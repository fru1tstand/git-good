package me.fru1t.gitgood.feature.history.importwizard

import androidx.lifecycle.SavedStateHandle
import java.time.LocalDate
import kotlinx.coroutines.test.TestDispatcher
import me.fru1t.gitgood.core.contracts.history.ExerciseMatchCandidate
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.ImportFitNotesUseCase
import me.fru1t.gitgood.core.contracts.history.ImportPreview
import me.fru1t.gitgood.core.contracts.history.MatchConfidence
import me.fru1t.gitgood.core.contracts.history.WarmupCandidateRow
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeImportFitNotesUseCase

internal object FitNotesImportWizardTestFixtures {

  fun createHarness(
    importUseCase: ImportFitNotesUseCase = FakeImportFitNotesUseCase(),
    dispatcher: TestDispatcher,
  ): Pair<FitNotesImportWizardViewModel, SavedStateHandle> {
    val (ex1, ver1) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_press_1",
      canonicalName = "Synthetic Barbell Bench Press",
    )
    val (ex2, ver2) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_row_1",
      canonicalName = "Synthetic Cable Row",
    )
    val (ex3, ver3) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_custom_1",
      canonicalName = "Synthetic Incline Press",
    )
    val fam = SyntheticFixtures.exerciseFamily()
    val savedStateHandle = SavedStateHandle()
    val vm = FitNotesImportWizardViewModel(
      importFitNotesUseCase = importUseCase,
      exerciseStore = FakeExerciseStore(
        initialExercises = listOf(ex1, ex2, ex3),
        initialVersions = listOf(ver1, ver2, ver3),
        initialFamilies = listOf(fam),
      ),
      preferencesStore = FakePreferencesStore(),
      clockProvider = FakeClockProvider(),
      dispatchers = FakeDispatcherProvider(dispatcher),
      savedStateHandle = savedStateHandle,
    )
    return vm to savedStateHandle
  }

  fun buildSyntheticPreview(
    duplicateSetsCount: Int = 0,
    totalSets: Int = 4,
    totalBodyweightRows: Int = 2,
    candidates: List<ExerciseMatchCandidate> = defaultCandidates(),
    warmups: List<WarmupCandidateRow> = defaultWarmups(),
  ): ImportPreview {
    val bundle = SyntheticFixtures.fitNotesParsedBundle()
    return ImportPreview(
      sourceFormat = FitNotesSourceFormat.FITNOTES_SQLITE,
      earliestLocalDate = LocalDate.of(2026, 1, 8),
      latestLocalDate = LocalDate.of(2026, 1, 10),
      totalExercises = candidates.size,
      totalSets = totalSets,
      totalBodyweightRows = totalBodyweightRows,
      ignoredNonBodyweightRowsCount = 3,
      timedSessionsCount = 1,
      commentsCount = 2,
      exerciseCandidates = candidates,
      duplicateSetsCount = duplicateSetsCount,
      duplicateCommitsCount = if (duplicateSetsCount >= totalSets) 2 else 0,
      warmupCandidates = warmups,
      parsedBundle = bundle,
    )
  }

  fun defaultCandidates(): List<ExerciseMatchCandidate> = listOf(
    ExerciseMatchCandidate(
      importedName = "Synthetic Barbell Bench Press",
      importedCategory = "Chest",
      matchedExerciseId = "ex_press_1",
      matchedCanonicalName = "Synthetic Barbell Bench Press",
      confidence = MatchConfidence.EXACT,
      occurrenceCount = 2,
    ),
    ExerciseMatchCandidate(
      importedName = "Synthetic Seated Cable Row",
      importedCategory = "Back",
      matchedExerciseId = "ex_row_1",
      matchedCanonicalName = "Synthetic Cable Row",
      confidence = MatchConfidence.SYNONYM,
      consolidationSuggestedName = "Synthetic Cable Row",
      occurrenceCount = 1,
    ),
    ExerciseMatchCandidate(
      importedName = "Synthetic Incline DB",
      importedCategory = "Chest",
      matchedExerciseId = null,
      matchedCanonicalName = null,
      confidence = MatchConfidence.UNMATCHED,
      importedSetupNotes = "30 degree bench",
      importedDefaultRestSeconds = 90,
      occurrenceCount = 1,
    ),
  )

  fun defaultWarmups(): List<WarmupCandidateRow> = listOf(
    WarmupCandidateRow(
      rowKey = "w_bench_1",
      localDate = LocalDate.of(2026, 1, 8),
      importedExerciseName = "Synthetic Barbell Bench Press",
      rawWeight = 85.0,
      weightUnit = WeightUnit.LB,
      reps = 10,
      sessionTopWeight = 155.0,
      inferredWarmup = true,
    ),
    WarmupCandidateRow(
      rowKey = "w_bench_2",
      localDate = LocalDate.of(2026, 1, 8),
      importedExerciseName = "Synthetic Barbell Bench Press",
      rawWeight = 95.0,
      weightUnit = WeightUnit.LB,
      reps = 6,
      sessionTopWeight = 155.0,
      inferredWarmup = true,
    ),
    WarmupCandidateRow(
      rowKey = "w_row_1",
      localDate = LocalDate.of(2026, 1, 8),
      importedExerciseName = "Synthetic Seated Cable Row",
      rawWeight = 60.0,
      weightUnit = WeightUnit.LB,
      reps = 12,
      sessionTopWeight = 120.0,
      inferredWarmup = true,
    ),
  )
}

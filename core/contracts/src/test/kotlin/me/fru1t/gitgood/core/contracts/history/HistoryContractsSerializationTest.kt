package me.fru1t.gitgood.core.contracts.history

import java.time.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.WorkoutSentiment
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryContractsSerializationTest {

  private val json = Json

  @Test
  fun commitAggregateAndFilterRoundTrip() {
    val station = StationSnapshot(
      presetId = "st-barbell",
      presetName = "Olympic Barbell",
      loadMode = LoadMode.COMBINED_BILATERAL,
      inputUnit = InputUnit.KG,
    )
    val aggregate = CommitAggregate(
      commit = Commit(
        id = "c-1",
        localDate = LocalDate.of(2026, 11, 20),
        timestampUtc = 1_795_100_000_000L,
        createdAtUtc = 1_795_100_000_000L,
        utcOffsetMinutes = -480,
        ianaZoneId = "America/Los_Angeles",
        seasonId = SeasonId.parse("2026-Q4"),
        note = "Synthetic commit",
      ),
      segments = listOf(
        CommitSegmentAggregate(
          segment = CommitSegment(
            id = "seg-1",
            commitId = "c-1",
            segmentIndex = 1,
            originType = OriginType.TEMPLATE,
            workoutTemplateId = "tpl-1",
            branchId = "br-1",
            cycleId = "cyc-1",
            effortSlider = 7,
            overallSentiment = WorkoutSentiment.GOOD,
            startedAtUtc = 1_795_096_400_000L,
            finishedAtUtc = 1_795_100_000_000L,
            elapsedDurationMs = 3_600_000L,
            templateCompletionStatus = TemplateCompletionStatus.COMPLETE,
            finalizationStatus = FinalizationStatus.FINALIZED,
            lootboxOpened = true,
          ),
          sections = listOf(
            CommitSectionAggregate(
              section = CommitSection(id = "sec-1", segmentId = "seg-1", sortOrder = 0),
              exercises = listOf(
                CommitExerciseAggregate(
                  exercise = CommitExercise(
                    id = "ce-1",
                    sectionId = "sec-1",
                    exerciseId = "ex-1",
                    exerciseVersionId = "ev-1",
                    canonicalNameSnapshot = "Synthetic Row",
                    sortOrder = 0,
                    restSecondsUsed = 90,
                    rirFeedback = RirFeedback.MODERATE,
                  ),
                  sets = listOf(
                    CommitSet(
                      id = "cs-1",
                      commitExerciseId = "ce-1",
                      sequenceIndex = 0,
                      exerciseVersionId = "ev-1",
                      rawAnchor = 60.0,
                      rawReactive = 10,
                      stationSnapshot = station,
                      effectiveLoadSi = 60.0,
                      completedAtUtc = 1_795_097_000_000L,
                      setStimulus = 0.42,
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    )
    assertEquals(aggregate, json.decodeFromString<CommitAggregate>(json.encodeToString(aggregate)))

    val filter = CommitFilter(
      muscleId = MajorMuscleGroup.BACK,
      originType = OriginType.TEMPLATE,
      recoveryMode = EffectiveRecoveryMode.DELOAD,
      fromLocalDate = LocalDate.of(2026, 11, 1),
      toLocalDate = LocalDate.of(2026, 11, 30),
    )
    assertEquals(filter, json.decodeFromString<CommitFilter>(json.encodeToString(filter)))
  }

  @Test
  fun amendRetroAndFitNotesImportContractsRoundTrip() {
    val station = StationSnapshot(inputUnit = InputUnit.KG)
    val amend = AmendPatch(
      commitNote = "Updated synthetic note",
      segments = listOf(
        AmendSegmentPatch(
          segmentId = "seg-1",
          overallSentiment = WorkoutSentiment.GREAT,
          sections = listOf(
            AmendSectionDraft(
              existingSectionId = "sec-1",
              exercises = listOf(
                AmendExerciseDraft(
                  exerciseId = "ex-1",
                  exerciseVersionId = "ev-1",
                  canonicalNameSnapshot = "Synthetic Press",
                  sets = listOf(
                    AmendSetDraft(
                      exerciseVersionId = "ev-1",
                      rawAnchor = 50.0,
                      rawReactive = 8,
                      pinnedValues = mapOf(MetricDimension.TEMPO to 3.0),
                      stationSnapshot = station,
                      attributes = SetAttributes(failure = true),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    )
    assertEquals(amend, json.decodeFromString<AmendPatch>(json.encodeToString(amend)))

    val retro = RetroDraft(
      localDate = LocalDate.of(2026, 10, 15),
      elapsedDurationMinutes = 40,
      effortSlider = 6,
      exercises = listOf(
        RetroExerciseDraft(
          exerciseId = "ex-1",
          sets = listOf(
            RetroSetDraft(
              rawAnchor = 40.0,
              rawReactive = 12,
              stationSnapshot = station,
            ),
          ),
        ),
      ),
    )
    assertEquals(retro, json.decodeFromString<RetroDraft>(json.encodeToString(retro)))

    val bundle = FitNotesParsedBundle(
      sourceFormat = FitNotesSourceFormat.FITNOTES_SQLITE,
      workoutRows = listOf(
        FitNotesWorkoutRow(
          sourceRowId = 1L,
          localDate = LocalDate.of(2026, 9, 5),
          exerciseName = "Synthetic Cardio Run",
          category = "Cardio",
          distance = 5.0,
          distanceUnit = DistanceUnit.KM,
          durationSeconds = 1500,
        ),
      ),
      bodyweightRows = listOf(
        FitNotesBodyweightRow(
          localDate = LocalDate.of(2026, 9, 5),
          rawValue = 75.0,
          unit = WeightUnit.KG,
        ),
      ),
      ignoredNonBodyweightRowCount = 3,
    )
    val plan = ImportPlan(
      bundle = bundle,
      exerciseMappings = mapOf(
        "Synthetic Cardio Run" to ImportExerciseMapping.MapToExisting("ex-run", invertWeightSign = false),
        "Synthetic Assisted Pull-Up" to ImportExerciseMapping.MapToExisting("ex-pullup", invertWeightSign = true),
        "Skipped Move" to ImportExerciseMapping.Skip,
      ),
      warmupRowKeys = setOf("row-1"),
    )
    assertEquals(plan, json.decodeFromString<ImportPlan>(json.encodeToString(plan)))

    val progress = ImportProgress(
      stage = ImportStage.COMPLETED,
      completedItems = 1,
      totalItems = 1,
      summaryCard = ImportSummaryCard(
        sourceFormat = FitNotesSourceFormat.FITNOTES_SQLITE,
        importedCommitsCount = 1,
        importedSetsCount = 1,
        importedCommentsCount = 0,
        importedBodyweightCount = 1,
        importedTimedSessionsCount = 1,
        skippedDuplicatesCount = 0,
        ignoredNonBodyweightRowsCount = 3,
        musclesExitingColdStart = listOf(MajorMuscleGroup.CARDIO),
        resultingLifetimeAthleteLevel = 4,
        resultingCurrentSeasonalAthleteLevel = 2,
      ),
    )
    assertEquals(progress, json.decodeFromString<ImportProgress>(json.encodeToString(progress)))
  }
}

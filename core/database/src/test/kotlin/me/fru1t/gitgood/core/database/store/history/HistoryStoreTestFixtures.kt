package me.fru1t.gitgood.core.database.store.history

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.FrozenLoads
import me.fru1t.gitgood.core.model.FrozenMuscleLoad
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.PredictionTelemetry
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.XpBucket

internal object HistoryStoreTestFixtures {
  fun createInMemoryDb(): GitGoodDatabase {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return Room.inMemoryDatabaseBuilder(context, GitGoodDatabase::class.java)
      .allowMainThreadQueries()
      .build()
  }

  fun commitAggregate(
    commitId: String,
    localDate: LocalDate,
    createdAtUtc: Long,
    utcOffsetMinutes: Int = 0,
    ianaZoneId: String = "UTC",
    branchId: String? = null,
    templateId: String? = null,
    originType: OriginType = OriginType.BLANK,
    finalizationStatus: FinalizationStatus = FinalizationStatus.FINALIZED,
    lootboxOpened: Boolean = true,
    muscle: MajorMuscleGroup = MajorMuscleGroup.CHEST,
    capacityHigh: Boolean = false,
    hasPr: Boolean = false,
    exerciseId: String = "ex_bench",
  ): CommitAggregate {
    val segmentId = "seg_$commitId"
    val sectionId = "sec_$commitId"
    val commitExerciseId = "cex_$commitId"
    val setId = "set_$commitId"
    return CommitAggregate(
      commit = Commit(
        id = commitId,
        localDate = localDate,
        timestampUtc = createdAtUtc,
        createdAtUtc = createdAtUtc,
        utcOffsetMinutes = utcOffsetMinutes,
        ianaZoneId = ianaZoneId,
        seasonId = SeasonId.fromLocalDate(localDate),
      ),
      segments = listOf(
        CommitSegmentAggregate(
          segment = CommitSegment(
            id = segmentId,
            commitId = commitId,
            segmentIndex = 0,
            originType = originType,
            workoutTemplateId = templateId,
            branchId = branchId,
            effortSlider = 7,
            startedAtUtc = createdAtUtc - 1_800_000L,
            finishedAtUtc = createdAtUtc,
            elapsedDurationMs = 1_800_000L,
            templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
            finalizationStatus = finalizationStatus,
            lootboxOpened = lootboxOpened,
            frozenLoads = FrozenLoads(
              muscleLoads = listOf(
                FrozenMuscleLoad(
                  muscleId = muscle,
                  sessionLoad = 120.0,
                  expectedLoad = 100.0,
                  isCapacityHigh = capacityHigh,
                ),
              ),
              systemicLoad = 150.0,
            ),
          ),
          sections = listOf(
            CommitSectionAggregate(
              section = CommitSection(
                id = sectionId,
                segmentId = segmentId,
                sortOrder = 0,
              ),
              exercises = listOf(
                CommitExerciseAggregate(
                  exercise = CommitExercise(
                    id = commitExerciseId,
                    sectionId = sectionId,
                    exerciseId = exerciseId,
                    exerciseVersionId = "${exerciseId}_v1",
                    canonicalNameSnapshot = "Synthetic Press",
                    sortOrder = 0,
                    restSecondsUsed = 90,
                  ),
                  sets = listOf(
                    CommitSet(
                      id = setId,
                      commitExerciseId = commitExerciseId,
                      sequenceIndex = 0,
                      exerciseVersionId = "${exerciseId}_v1",
                      rawAnchor = 80.0,
                      rawReactive = 8,
                      stationSnapshot = StationSnapshot(inputUnit = InputUnit.KG),
                      effectiveLoadSi = 80.0,
                      completedAtUtc = createdAtUtc,
                      setStimulus = 45.0,
                      prFlags = if (hasPr) PrFlags(setOf(PrType.ESTIMATED_MAX)) else PrFlags(),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    )
  }

  fun ledgerEntry(
    id: String,
    localDate: LocalDate,
    createdAtUtc: Long,
    xpDelta: Int,
    bucket: XpBucket = XpBucket.A,
    muscleId: MajorMuscleGroup? = MajorMuscleGroup.CHEST,
    countsTowardSeasonal: Boolean = true,
    sourceType: LedgerSourceType = LedgerSourceType.COMMIT,
    commitId: String? = null,
    segmentId: String? = null,
  ): LedgerEntry = LedgerEntry(
    id = id,
    localDate = localDate,
    createdAtUtc = createdAtUtc,
    seasonId = SeasonId.fromLocalDate(localDate),
    countsTowardSeasonal = countsTowardSeasonal,
    sourceType = sourceType,
    bucket = bucket,
    xpDelta = xpDelta,
    muscleId = muscleId,
    commitId = commitId,
    segmentId = segmentId,
    description = "Synthetic XP",
  )

  fun telemetry(
    id: String,
    commitSetId: String?,
  ): PredictionTelemetry = PredictionTelemetry(
    id = id,
    commitSetId = commitSetId,
    exerciseId = "ex_bench",
    exerciseVersionId = "ex_bench_v1",
    predictedAnchor = 80.0,
    predictedReactive = 8,
    predictionTier = 1,
    actualAnchor = 80.0,
    actualReactive = 8,
    effortSlider = 7,
    intraSessionFatigue = 0.0,
    recordedAtUtc = 1_770_000_000_000L,
  )
}

package me.fru1t.gitgood.core.domain.workout

import java.util.UUID
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.TemplateCompletionStatus

/** Persists completed sets of an active or stale [DraftAggregate] as a raw `PENDING_DEBRIEF` segment. */
class PendingDebriefCommitBuilder @Inject constructor(
  private val commitStore: CommitStore,
  private val clockProvider: ClockProvider,
) {

  suspend fun persistCompletedSetsAsPendingDebrief(
    draftAgg: DraftAggregate,
    catalogByExerciseId: Map<String, ExerciseWithActiveVersion>,
    bwEffKg: Double?,
    defaultRestSeconds: Int,
  ): Pair<CommitAggregate, PendingDebriefRef> {
    val draft = draftAgg.draft
    val originDate = draft.originLocalDate
    val offsetMin = clockProvider.currentUtcOffsetMinutes()
    val zoneId = clockProvider.currentZoneId()
    val nowUtc = clockProvider.nowUtcMillis()

    val existingCommit = commitStore.getCommitByDateAndZone(originDate, offsetMin, zoneId)
    val commitId = existingCommit?.commit?.id ?: "commit_${UUID.randomUUID()}"
    val segmentIndex = existingCommit?.segments?.size ?: 0
    val segmentId = "${commitId}_seg_$segmentIndex"

    val startedAtUtc = draft.firstSetTimestampUtc ?: draft.startedAtUtc
    val finishedAtUtc = draft.lastActivityAtUtc.coerceAtLeast(startedAtUtc)
    val elapsedMs = draft.elapsedMs.coerceAtLeast(finishedAtUtc - startedAtUtc)

    val commitSections = buildCommitSections(
      draftAgg = draftAgg,
      segmentId = segmentId,
      catalogByExerciseId = catalogByExerciseId,
      bwEffKg = bwEffKg,
      defaultRestSeconds = defaultRestSeconds,
      fallbackCompletedAtUtc = finishedAtUtc,
    )

    val newSegmentAgg = CommitSegmentAggregate(
      segment = CommitSegment(
        id = segmentId,
        commitId = commitId,
        segmentIndex = segmentIndex,
        originType = draft.originType,
        workoutTemplateId = draft.workoutTemplateId,
        branchId = draft.branchId,
        effortSlider = draft.effortSlider,
        startedAtUtc = startedAtUtc,
        finishedAtUtc = finishedAtUtc,
        elapsedDurationMs = elapsedMs,
        templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
        finalizationStatus = FinalizationStatus.PENDING_DEBRIEF,
        lootboxOpened = false,
      ),
      sections = commitSections,
    )

    val updatedCommitAgg = if (existingCommit != null) {
      existingCommit.copy(segments = existingCommit.segments + newSegmentAgg)
    } else {
      CommitAggregate(
        commit = Commit(
          id = commitId,
          localDate = originDate,
          timestampUtc = startedAtUtc,
          createdAtUtc = nowUtc,
          utcOffsetMinutes = offsetMin,
          ianaZoneId = zoneId,
          seasonId = SeasonId.fromLocalDate(originDate),
        ),
        segments = listOf(newSegmentAgg),
      )
    }

    commitStore.upsertCommitAggregate(updatedCommitAgg)
    val ref = PendingDebriefRef(
      commitId = commitId,
      segmentId = segmentId,
      localDate = originDate,
      originType = draft.originType,
    )
    return updatedCommitAgg to ref
  }

  private fun buildCommitSections(
    draftAgg: DraftAggregate,
    segmentId: String,
    catalogByExerciseId: Map<String, ExerciseWithActiveVersion>,
    bwEffKg: Double?,
    defaultRestSeconds: Int,
    fallbackCompletedAtUtc: Long,
  ): List<CommitSectionAggregate> {
    var secOrder = 0
    return draftAgg.sections.mapNotNull { secAgg ->
      val sectionId = "csec_${UUID.randomUUID()}"
      var exOrder = 0
      val commitExercises = secAgg.exercises.mapNotNull { exAgg ->
        val completedSets = exAgg.sets.filter { it.isCompleted }.sortedBy { it.sequenceIndex }
        if (completedSets.isEmpty()) return@mapNotNull null
        val commitExId = "cex_${UUID.randomUUID()}"
        val exInfo = catalogByExerciseId[exAgg.exercise.exerciseId]
        val unitClass = exInfo?.activeVersion?.measurementProfile?.anchorUnitClass ?: AnchorUnitClass.MASS_KG
        val bwFrac = exInfo?.exercise?.bodyweightFraction ?: exAgg.exercise.stationSnapshot.bodyweightFraction
        val restUsed = exAgg.exercise.restSecondsOverride
          ?: exInfo?.exercise?.defaultRestSeconds
          ?: defaultRestSeconds

        val commitSets = completedSets.mapIndexed { idx, dSet ->
          val rawAnchor = dSet.actualAnchor ?: dSet.plannedAnchor ?: 0.0
          val rawReactive = dSet.actualReactive ?: dSet.plannedReactive ?: 0
          val dual = WorkoutAnalyticsHelpers.resolveDualEffectiveLoadSi(
            rawAnchor = rawAnchor,
            station = dSet.stationSnapshot,
            anchorUnitClass = unitClass,
            bodyweightFraction = bwFrac,
            bwEffKg = bwEffKg,
          )
          CommitSet(
            id = "cset_${UUID.randomUUID()}",
            commitExerciseId = commitExId,
            sequenceIndex = idx,
            exerciseVersionId = dSet.exerciseVersionId,
            pinnedTupleKey = dSet.pinnedTupleKey,
            pinnedValues = dSet.pinnedValues,
            rawAnchor = rawAnchor,
            rawReactive = rawReactive,
            isUnilateralSplit = dSet.isUnilateralSplit,
            actualReactiveLeft = dSet.actualReactiveLeft,
            actualReactiveRight = dSet.actualReactiveRight,
            stationSnapshot = dSet.stationSnapshot,
            effectiveLoadSi = dual.totalEffectiveLoadSi,
            perSideEffectiveLoadSi = dual.perSideEffectiveLoadSi,
            targetZone = dSet.targetZone ?: exAgg.exercise.targetZone,
            attributes = dSet.attributes,
            note = dSet.note,
            completedAtUtc = dSet.completedAtUtc ?: fallbackCompletedAtUtc,
            setStimulus = 0.0,
          )
        }

        CommitExerciseAggregate(
          exercise = CommitExercise(
            id = commitExId,
            sectionId = sectionId,
            exerciseId = exAgg.exercise.exerciseId,
            exerciseVersionId = exAgg.exercise.exerciseVersionId,
            canonicalNameSnapshot = exInfo?.exercise?.canonicalName ?: exAgg.exercise.exerciseId,
            customSectionTitle = exAgg.exercise.customSectionTitle,
            sortOrder = exOrder++,
            restSecondsUsed = restUsed,
            rirFeedback = exAgg.exercise.rirFeedback,
            isCutShort = exAgg.exercise.isCutShort,
            wasSwapped = completedSets.any { it.wasSwapped },
          ),
          sets = commitSets,
        )
      }
      if (commitExercises.isEmpty()) return@mapNotNull null
      CommitSectionAggregate(
        section = CommitSection(
          id = sectionId,
          segmentId = segmentId,
          sortOrder = secOrder++,
          isSupersetGroup = secAgg.section.isSupersetGroup && commitExercises.size >= 2,
        ),
        exercises = commitExercises,
      )
    }
  }
}

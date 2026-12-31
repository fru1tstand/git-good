package me.fru1t.gitgood.core.domain.workout

import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSectionAggregate
import me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef
import me.fru1t.gitgood.core.model.Draft
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.StationSnapshot

/**
 * Shared helper for building standalone `COPY` [DraftAggregate]s from [CommitAggregate]s or
 * remaining unlogged sets of a stale draft, delegating `PENDING_DEBRIEF` persistence to
 * [PendingDebriefCommitBuilder].
 */
class CommitCopyHelper @Inject constructor(
  private val pendingDebriefCommitBuilder: PendingDebriefCommitBuilder,
) {

  suspend fun persistCompletedSetsAsPendingDebrief(
    draftAgg: DraftAggregate,
    catalogByExerciseId: Map<String, ExerciseWithActiveVersion>,
    bwEffKg: Double?,
    defaultRestSeconds: Int,
  ): Pair<CommitAggregate, PendingDebriefRef> =
    pendingDebriefCommitBuilder.persistCompletedSetsAsPendingDebrief(
      draftAgg = draftAgg,
      catalogByExerciseId = catalogByExerciseId,
      bwEffKg = bwEffKg,
      defaultRestSeconds = defaultRestSeconds,
    )

  fun buildCopyDraftFromRemaining(
    staleDraft: DraftAggregate,
    copiedFromTemplateName: String?,
    todayLocalDate: LocalDate,
    nowUtc: Long,
  ): DraftAggregate {
    val draftId = newId("draft")
    var secOrder = 0
    val newSections = staleDraft.sections.mapNotNull { secAgg ->
      val newSectionId = newId("sec")
      var exOrder = 0
      val newExercises = secAgg.exercises.mapNotNull { exAgg ->
        val remainingSets = exAgg.sets.filter { !it.isCompleted }.sortedBy { it.sequenceIndex }
        if (remainingSets.isEmpty()) return@mapNotNull null
        val newExId = newId("dex")
        val clonedSets = remainingSets.mapIndexed { idx, s ->
          s.copy(
            id = newId("dset"),
            draftExerciseId = newExId,
            sequenceIndex = idx,
            actualAnchor = null,
            actualReactive = null,
            isCompleted = false,
            completedAtUtc = null,
            autoFailureTriggered = false,
            attributes = s.attributes.copy(failure = false),
          )
        }
        DraftExerciseAggregate(
          exercise = exAgg.exercise.copy(
            id = newExId,
            sectionId = newSectionId,
            sortOrder = exOrder++,
            rirFeedback = null,
            isCutShort = false,
          ),
          sets = clonedSets,
        )
      }
      if (newExercises.isEmpty()) return@mapNotNull null
      DraftTransformHelpers.resequenceSectionSets(
        DraftSectionAggregate(
          section = DraftSection(
            id = newSectionId,
            draftId = draftId,
            sortOrder = secOrder++,
            isSupersetGroup = newExercises.size >= 2 && secAgg.section.isSupersetGroup,
          ),
          exercises = newExercises,
        ),
      )
    }

    return DraftAggregate(
      draft = Draft(
        id = draftId,
        state = DraftState.DRAFT,
        originType = OriginType.COPY,
        originLocalDate = todayLocalDate,
        workoutTemplateId = null,
        branchId = null,
        copiedFromTemplateName = copiedFromTemplateName,
        effortSlider = staleDraft.draft.effortSlider,
        startedAtUtc = nowUtc,
        lastActivityAtUtc = nowUtc,
        firstSetTimestampUtc = null,
        elapsedMs = 0L,
        setCountMode = staleDraft.draft.setCountMode,
      ),
      sections = newSections,
      muscleSlots = staleDraft.muscleSlots,
    )
  }

  fun buildCopyDraftFromCommit(
    commitAgg: CommitAggregate,
    copiedFromTemplateName: String?,
    effortSlider: Int,
    todayLocalDate: LocalDate,
    nowUtc: Long,
  ): DraftAggregate {
    val draftId = newId("draft")
    var secOrder = 0
    val sections = commitAgg.segments
      .flatMap { it.sections }
      .mapNotNull { commitSec ->
        if (commitSec.exercises.isEmpty()) return@mapNotNull null
        val newSectionId = newId("sec")
        val exercises = commitSec.exercises.mapIndexed { exIdx, commitEx ->
          val newExId = newId("dex")
          val defaultStation = commitEx.sets.firstOrNull()?.stationSnapshot ?: StationSnapshot()
          val clonedSets = commitEx.sets.sortedBy { it.sequenceIndex }.mapIndexed { setIdx, cSet ->
            DraftSet(
              id = newId("dset"),
              draftExerciseId = newExId,
              sequenceIndex = setIdx,
              exerciseVersionId = cSet.exerciseVersionId,
              pinnedTupleKey = cSet.pinnedTupleKey,
              pinnedValues = cSet.pinnedValues,
              plannedAnchor = cSet.rawAnchor,
              plannedReactive = cSet.rawReactive,
              isCompleted = false,
              isUnilateralSplit = cSet.isUnilateralSplit,
              plannedReactiveLeft = if (cSet.isUnilateralSplit) cSet.actualReactiveLeft else null,
              plannedReactiveRight = if (cSet.isUnilateralSplit) cSet.actualReactiveRight else null,
              stationSnapshot = cSet.stationSnapshot,
              targetZone = cSet.targetZone,
              attributes = cSet.attributes.copy(failure = false),
              autoFailureTriggered = false,
              wasSwapped = false,
              predictionTier = 1,
            )
          }
          DraftExerciseAggregate(
            exercise = DraftExercise(
              id = newExId,
              sectionId = newSectionId,
              exerciseId = commitEx.exercise.exerciseId,
              exerciseVersionId = commitEx.exercise.exerciseVersionId,
              sortOrder = exIdx,
              customSectionTitle = commitEx.exercise.customSectionTitle,
              restSecondsOverride = commitEx.exercise.restSecondsUsed,
              stationSnapshot = defaultStation,
              targetZone = commitEx.sets.firstOrNull { it.targetZone != null }?.targetZone,
            ),
            sets = clonedSets,
          )
        }
        DraftTransformHelpers.resequenceSectionSets(
          DraftSectionAggregate(
            section = DraftSection(
              id = newSectionId,
              draftId = draftId,
              sortOrder = secOrder++,
              isSupersetGroup = commitSec.section.isSupersetGroup && exercises.size >= 2,
            ),
            exercises = exercises,
          ),
        )
      }

    return DraftAggregate(
      draft = Draft(
        id = draftId,
        state = DraftState.DRAFT,
        originType = OriginType.COPY,
        originLocalDate = todayLocalDate,
        workoutTemplateId = null,
        branchId = null,
        copiedFromTemplateName = copiedFromTemplateName,
        effortSlider = EffortLevelSpec.clamp(effortSlider),
        startedAtUtc = nowUtc,
        lastActivityAtUtc = nowUtc,
        firstSetTimestampUtc = null,
        elapsedMs = 0L,
      ),
      sections = sections,
    )
  }

  private fun newId(prefix: String): String = "${prefix}_${UUID.randomUUID()}"
}

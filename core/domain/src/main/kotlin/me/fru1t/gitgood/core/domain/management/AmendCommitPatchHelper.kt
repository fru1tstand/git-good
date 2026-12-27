package me.fru1t.gitgood.core.domain.management

import java.util.UUID
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.history.AmendSegmentPatch
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.PrFlags

/** Validation and tree-reconstruction helpers for [AmendCommitUseCaseImpl]. */
internal object AmendCommitPatchHelper {

  suspend fun validateSegmentPatch(
    segPatch: AmendSegmentPatch,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    versionsById: MutableMap<String, ExerciseVersion>,
    exerciseStore: ExerciseStore,
  ): AppError? {
    for (sec in segPatch.sections) {
      for (ex in sec.exercises) {
        val cat = exercisesById[ex.exerciseId]
        if (ex.exerciseVersionId !in versionsById) {
          exerciseStore.getExerciseWithVersions(ex.exerciseId)?.versions?.forEach {
            versionsById[it.id] = it
          }
        }
        val isBwRel = cat?.exercise?.isBodyweightRelative ?: false
        for (set in ex.sets) {
          if (set.rawReactive < 0) {
            return AppError.ValidationError("rawReactive", "Reactive value must be >= 0.")
          }
          if ((set.actualReactiveLeft ?: 0) < 0 || (set.actualReactiveRight ?: 0) < 0) {
            return AppError.ValidationError("actualReactive", "Unilateral reps must be >= 0.")
          }
          if (set.rawAnchor < 0.0 && !isBwRel) {
            return AppError.ValidationError("rawAnchor", "Anchor cannot be negative.")
          }
        }
      }
    }
    return null
  }

  fun rebuildSegmentFromPatch(
    existingSegAgg: CommitSegmentAggregate,
    patch: AmendSegmentPatch,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    versionsById: Map<String, ExerciseVersion>,
    bwEffKg: Double?,
    fallbackUtc: Long,
  ): CommitSegmentAggregate {
    val seg = existingSegAgg.segment
    val builtSections = patch.sections.mapIndexed { secIdx, secDraft ->
      val sectionId = secDraft.existingSectionId
        ?: "${seg.id}_sec_${secIdx}_${UUID.randomUUID().toString().take(6)}"
      val builtExercises = secDraft.exercises.mapIndexed { exIdx, exDraft ->
        val exId = exDraft.existingCommitExerciseId
          ?: "${sectionId}_ex_${exIdx}_${UUID.randomUUID().toString().take(6)}"
        val catalog = exercisesById[exDraft.exerciseId]
        val builtSets = exDraft.sets.mapIndexed { setIdx, setDraft ->
          val version = versionsById[setDraft.exerciseVersionId] ?: catalog?.activeVersion
          val bwFrac = catalog?.exercise?.bodyweightFraction ?: setDraft.stationSnapshot.bodyweightFraction
          val dualLoad = HistoryMutationHelpers.computeDualEffectiveLoadSi(
            rawAnchor = setDraft.rawAnchor,
            stationSnapshot = setDraft.stationSnapshot,
            version = version,
            bodyweightFraction = bwFrac,
            bwEffKg = bwEffKg,
          )
          CommitSet(
            id = setDraft.existingSetId
              ?: "${exId}_set_${setIdx}_${UUID.randomUUID().toString().take(6)}",
            commitExerciseId = exId,
            sequenceIndex = setIdx,
            exerciseVersionId = setDraft.exerciseVersionId,
            pinnedTupleKey = setDraft.pinnedTupleKey,
            pinnedValues = setDraft.pinnedValues,
            rawAnchor = setDraft.rawAnchor,
            rawReactive = setDraft.rawReactive,
            isUnilateralSplit = setDraft.isUnilateralSplit,
            actualReactiveLeft = setDraft.actualReactiveLeft,
            actualReactiveRight = setDraft.actualReactiveRight,
            stationSnapshot = setDraft.stationSnapshot,
            effectiveLoadSi = dualLoad.totalEffectiveLoadSi,
            perSideEffectiveLoadSi = dualLoad.perSideEffectiveLoadSi,
            attributes = setDraft.attributes,
            note = setDraft.note,
            completedAtUtc = setDraft.completedAtUtc ?: fallbackUtc,
            setStimulus = 0.0,
            prFlags = PrFlags(),
          )
        }
        CommitExerciseAggregate(
          exercise = CommitExercise(
            id = exId,
            sectionId = sectionId,
            exerciseId = exDraft.exerciseId,
            exerciseVersionId = exDraft.exerciseVersionId,
            canonicalNameSnapshot = exDraft.canonicalNameSnapshot,
            customSectionTitle = exDraft.customSectionTitle,
            sortOrder = exIdx,
            restSecondsUsed = exDraft.restSecondsUsed,
            rirFeedback = exDraft.rirFeedback,
            isCutShort = exDraft.isCutShort,
            wasSwapped = exDraft.wasSwapped,
          ),
          sets = builtSets,
        )
      }
      CommitSectionAggregate(
        section = CommitSection(
          id = sectionId,
          segmentId = seg.id,
          sortOrder = secIdx,
          isSupersetGroup = secDraft.isSupersetGroup && builtExercises.size > 1,
        ),
        exercises = builtExercises,
      )
    }
    return existingSegAgg.copy(
      segment = seg.copy(
        overallSentiment = patch.overallSentiment ?: seg.overallSentiment,
        debriefNote = patch.debriefNote,
      ),
      sections = builtSections,
    )
  }
}

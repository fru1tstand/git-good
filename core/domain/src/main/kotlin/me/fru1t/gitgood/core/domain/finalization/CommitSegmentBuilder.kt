package me.fru1t.gitgood.core.domain.finalization

import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.EffectiveLoad
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.SiConversions

/** Converts completed [DraftAggregate] sets into raw `PENDING_DEBRIEF` [CommitSectionAggregate] trees. */
internal object CommitSegmentBuilder {

  fun buildCommitSections(
    draftAggregate: DraftAggregate,
    segmentId: String,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    defaultRestSeconds: Int,
    bwEffKg: Double?,
    fallbackCompletedAtUtc: Long,
  ): List<CommitSectionAggregate> {
    var sectionSortOrder = 0
    return draftAggregate.sections.mapNotNull { draftSectionAgg ->
      val commitSectionId = "${segmentId}_sec_$sectionSortOrder"
      var exSortOrder = 0
      val commitExercises = draftSectionAgg.exercises.mapNotNull { draftExAgg ->
        val completed = draftExAgg.sets.filter { it.isCompleted }
        if (completed.isEmpty()) return@mapNotNull null

        val catalogEntry = exercisesById[draftExAgg.exercise.exerciseId]
        val commitExId = "${commitSectionId}_ex_$exSortOrder"
        val restUsed = draftExAgg.exercise.restSecondsOverride
          ?: catalogEntry?.exercise?.defaultRestSeconds
          ?: defaultRestSeconds

        val commitSets = completed.mapIndexed { setIdx, draftSet ->
          toRawCommitSet(
            draftSet = draftSet,
            exerciseTargetZone = draftExAgg.exercise.targetZone,
            commitExerciseId = commitExId,
            sequenceIndex = setIdx,
            catalogEntry = catalogEntry,
            bwEffKg = bwEffKg,
            fallbackCompletedAtUtc = fallbackCompletedAtUtc,
          )
        }

        val exAgg = CommitExerciseAggregate(
          exercise = CommitExercise(
            id = commitExId,
            sectionId = commitSectionId,
            exerciseId = draftExAgg.exercise.exerciseId,
            exerciseVersionId = draftExAgg.exercise.exerciseVersionId,
            canonicalNameSnapshot = catalogEntry?.exercise?.canonicalName
              ?: draftExAgg.exercise.customSectionTitle
              ?: draftExAgg.exercise.exerciseId,
            customSectionTitle = draftExAgg.exercise.customSectionTitle,
            sortOrder = exSortOrder,
            restSecondsUsed = restUsed,
            rirFeedback = draftExAgg.exercise.rirFeedback,
            isCutShort = draftExAgg.exercise.isCutShort,
            wasSwapped = completed.any { it.wasSwapped },
          ),
          sets = commitSets,
        )
        exSortOrder += 1
        exAgg
      }

      if (commitExercises.isEmpty()) return@mapNotNull null
      val secAgg = CommitSectionAggregate(
        section = CommitSection(
          id = commitSectionId,
          segmentId = segmentId,
          sortOrder = sectionSortOrder,
          isSupersetGroup = draftSectionAgg.section.isSupersetGroup && commitExercises.size > 1,
        ),
        exercises = commitExercises,
      )
      sectionSortOrder += 1
      secAgg
    }
  }

  private fun toRawCommitSet(
    draftSet: DraftSet,
    exerciseTargetZone: me.fru1t.gitgood.core.model.CardioZone?,
    commitExerciseId: String,
    sequenceIndex: Int,
    catalogEntry: ExerciseWithActiveVersion?,
    bwEffKg: Double?,
    fallbackCompletedAtUtc: Long,
  ): CommitSet {
    val rawAnchor = draftSet.actualAnchor ?: draftSet.plannedAnchor ?: 0.0
    val rawReactive = resolveRawReactive(draftSet)
    val unitClass = catalogEntry?.activeVersion?.measurementProfile?.anchorUnitClass
      ?: AnchorUnitClass.MASS_KG
    val bwFrac = catalogEntry?.exercise?.bodyweightFraction ?: draftSet.stationSnapshot.bodyweightFraction
    val (effectiveLoadSi, perSideEffectiveLoadSi) = if (unitClass == AnchorUnitClass.MASS_KG) {
      val rawInputSi = SiConversions.inputToSi(rawAnchor, draftSet.stationSnapshot.inputUnit)
      val dual = EffectiveLoad.computeDual(
        rawInputSi = rawInputSi,
        pulleyRatio = draftSet.stationSnapshot.pulleyRatio,
        implementCount = draftSet.stationSnapshot.implementCount,
        baseWeightSi = draftSet.stationSnapshot.baseWeightSi,
        loadMode = draftSet.stationSnapshot.loadMode,
        bodyweightFraction = bwFrac,
        bwEffKg = bwEffKg,
      )
      dual.totalEffectiveLoadSi to dual.perSideEffectiveLoadSi
    } else {
      val nonNeg = rawAnchor.coerceAtLeast(0.0)
      nonNeg to nonNeg
    }

    return CommitSet(
      id = draftSet.id,
      commitExerciseId = commitExerciseId,
      sequenceIndex = sequenceIndex,
      exerciseVersionId = draftSet.exerciseVersionId,
      pinnedTupleKey = draftSet.pinnedTupleKey,
      pinnedValues = draftSet.pinnedValues,
      rawAnchor = rawAnchor,
      rawReactive = rawReactive,
      isUnilateralSplit = draftSet.isUnilateralSplit,
      actualReactiveLeft = draftSet.actualReactiveLeft,
      actualReactiveRight = draftSet.actualReactiveRight,
      stationSnapshot = draftSet.stationSnapshot,
      effectiveLoadSi = effectiveLoadSi,
      perSideEffectiveLoadSi = perSideEffectiveLoadSi,
      targetZone = draftSet.targetZone ?: exerciseTargetZone,
      attributes = draftSet.attributes,
      note = draftSet.note,
      completedAtUtc = draftSet.completedAtUtc ?: fallbackCompletedAtUtc,
      setStimulus = 0.0,
      prFlags = PrFlags(),
    )
  }

  private fun resolveRawReactive(set: DraftSet): Int {
    if (set.actualReactive != null) return set.actualReactive!!.coerceAtLeast(0)
    val left = set.actualReactiveLeft
    val right = set.actualReactiveRight
    if (set.isUnilateralSplit && left != null && right != null) {
      return ((left + right) / 2).coerceAtLeast(0)
    }
    return (set.plannedReactive ?: 0).coerceAtLeast(0)
  }
}

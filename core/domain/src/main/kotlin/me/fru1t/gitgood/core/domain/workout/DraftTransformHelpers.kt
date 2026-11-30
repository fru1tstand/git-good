package me.fru1t.gitgood.core.domain.workout

import kotlin.math.min
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSectionAggregate
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.SetAttributes

internal data class SetLocation(
  val sectionIndex: Int,
  val exerciseIndex: Int,
  val setIndex: Int,
  val sectionAgg: DraftSectionAggregate,
  val exerciseAgg: DraftExerciseAggregate,
  val set: DraftSet,
)

internal data class ExerciseLocation(
  val sectionIndex: Int,
  val exerciseIndex: Int,
  val sectionAgg: DraftSectionAggregate,
  val exerciseAgg: DraftExerciseAggregate,
)

internal data class AutoFailureEvaluation(
  val attributes: SetAttributes,
  val autoFailureTriggered: Boolean,
  val didTriggerNow: Boolean,
)

/** Pure immutable tree lookup and transformation helpers for [DraftAggregate]. */
internal object DraftTransformHelpers {

  fun findSetLocation(draft: DraftAggregate, setId: String): SetLocation? {
    draft.sections.forEachIndexed { secIdx, secAgg ->
      secAgg.exercises.forEachIndexed { exIdx, exAgg ->
        exAgg.sets.forEachIndexed { setIdx, set ->
          if (set.id == setId) {
            return SetLocation(secIdx, exIdx, setIdx, secAgg, exAgg, set)
          }
        }
      }
    }
    return null
  }

  fun findExerciseLocation(draft: DraftAggregate, draftExerciseId: String): ExerciseLocation? {
    draft.sections.forEachIndexed { secIdx, secAgg ->
      secAgg.exercises.forEachIndexed { exIdx, exAgg ->
        if (exAgg.exercise.id == draftExerciseId) {
          return ExerciseLocation(secIdx, exIdx, secAgg, exAgg)
        }
      }
    }
    return null
  }

  fun updateSetInDraft(
    draft: DraftAggregate,
    setId: String,
    transform: (DraftSet) -> DraftSet,
  ): DraftAggregate = draft.copy(
    sections = draft.sections.map { secAgg ->
      secAgg.copy(
        exercises = secAgg.exercises.map { exAgg ->
          if (exAgg.sets.none { it.id == setId }) {
            exAgg
          } else {
            exAgg.copy(sets = exAgg.sets.map { if (it.id == setId) transform(it) else it })
          }
        },
      )
    },
  )

  fun updateExerciseInDraft(
    draft: DraftAggregate,
    draftExerciseId: String,
    transform: (DraftExerciseAggregate) -> DraftExerciseAggregate,
  ): DraftAggregate = draft.copy(
    sections = draft.sections.map { secAgg ->
      if (secAgg.exercises.none { it.exercise.id == draftExerciseId }) {
        secAgg
      } else {
        secAgg.copy(
          exercises = secAgg.exercises.map { exAgg ->
            if (exAgg.exercise.id == draftExerciseId) transform(exAgg) else exAgg
          },
        )
      }
    },
  )

  /**
   * Partitions all sets in [sectionAgg] into Completed Block (above) and Remaining Planned Block
   * (below), placing [newlyCompletedSetId] at the bottom of the completed block when completing
   * a row out of order, and reassigns contiguous `sequenceIndex = 0..n-1`.
   */
  fun resequenceSectionSets(
    sectionAgg: DraftSectionAggregate,
    newlyCompletedSetId: String? = null,
  ): DraftSectionAggregate {
    val allEntries = sectionAgg.exercises.flatMap { exAgg ->
      exAgg.sets.map { set -> exAgg.exercise.id to set }
    }
    val orderedExisting = allEntries.sortedWith(
      compareBy<Pair<String, DraftSet>> { it.second.sequenceIndex }
        .thenBy { it.second.id },
    )

    val priorCompleted = orderedExisting.filter { (_, set) ->
      set.isCompleted && set.id != newlyCompletedSetId
    }
    val newlyCompleted = orderedExisting.filter { (_, set) ->
      set.isCompleted && set.id == newlyCompletedSetId
    }
    val remainingPlanned = orderedExisting.filter { (_, set) -> !set.isCompleted }

    val combined = priorCompleted + newlyCompleted + remainingPlanned
    val indexBySetId = HashMap<String, Int>(combined.size)
    combined.forEachIndexed { idx, (_, set) -> indexBySetId[set.id] = idx }

    return sectionAgg.copy(
      exercises = sectionAgg.exercises.map { exAgg ->
        exAgg.copy(
          sets = exAgg.sets
            .map { set -> set.copy(sequenceIndex = indexBySetId[set.id] ?: set.sequenceIndex) }
            .sortedBy { it.sequenceIndex },
        )
      },
    )
  }

  /**
   * Merges [sourceSection] into [targetSection] as a superset group (`isSupersetGroup = true`),
   * placing completed sets above planned sets and riffle-inserting planned sets across exercises
   * (`A1, B1, A2, B2, ...` with uneven tails trailing cleanly).
   */
  fun riffleMergeSections(
    targetSection: DraftSectionAggregate,
    sourceSection: DraftSectionAggregate,
  ): DraftSectionAggregate {
    val combinedExercises = (targetSection.exercises + sourceSection.exercises)
      .mapIndexed { idx, exAgg ->
        exAgg.copy(
          exercise = exAgg.exercise.copy(
            sectionId = targetSection.section.id,
            sortOrder = idx,
          ),
        )
      }

    val completedOrdered = combinedExercises
      .flatMap { it.sets }
      .filter { it.isCompleted }
      .sortedWith(compareBy<DraftSet> { it.completedAtUtc ?: 0L }.thenBy { it.sequenceIndex }.thenBy { it.id })

    val plannedQueues = combinedExercises.map { exAgg ->
      exAgg.sets.filter { !it.isCompleted }.sortedBy { it.sequenceIndex }
    }
    val maxPlannedLen = plannedQueues.maxOfOrNull { it.size } ?: 0
    val riffledPlanned = ArrayList<DraftSet>()
    for (roundIdx in 0 until maxPlannedLen) {
      for (queue in plannedQueues) {
        if (roundIdx < queue.size) {
          riffledPlanned.add(queue[roundIdx])
        }
      }
    }

    val indexBySetId = HashMap<String, Int>(completedOrdered.size + riffledPlanned.size)
    (completedOrdered + riffledPlanned).forEachIndexed { idx, set -> indexBySetId[set.id] = idx }

    val updatedExercises = combinedExercises.map { exAgg ->
      exAgg.copy(
        sets = exAgg.sets
          .map { set -> set.copy(sequenceIndex = indexBySetId[set.id] ?: set.sequenceIndex) }
          .sortedBy { it.sequenceIndex },
      )
    }

    return targetSection.copy(
      section = targetSection.section.copy(isSupersetGroup = updatedExercises.size >= 2),
      exercises = updatedExercises,
    )
  }

  /**
   * Extracts [draftExerciseId] from [sectionId] into a standalone [DraftSectionAggregate] placed
   * immediately after the original section, downgrading [sectionId] to standalone if 1 exercise remains.
   */
  fun extractExerciseFromSection(
    draft: DraftAggregate,
    sectionId: String,
    draftExerciseId: String,
    newSectionId: String,
  ): DraftAggregate {
    val secIdx = draft.sections.indexOfFirst { it.section.id == sectionId }
    if (secIdx < 0) return draft
    val secAgg = draft.sections[secIdx]
    val extractedEx = secAgg.exercises.firstOrNull { it.exercise.id == draftExerciseId } ?: return draft
    val remainingExs = secAgg.exercises
      .filterNot { it.exercise.id == draftExerciseId }
      .mapIndexed { idx, exAgg -> exAgg.copy(exercise = exAgg.exercise.copy(sortOrder = idx)) }

    val updatedOriginalSection = resequenceSectionSets(
      secAgg.copy(
        section = secAgg.section.copy(isSupersetGroup = remainingExs.size >= 2),
        exercises = remainingExs,
      ),
    )

    val standaloneSection = resequenceSectionSets(
      DraftSectionAggregate(
        section = DraftSection(
          id = newSectionId,
          draftId = draft.draft.id,
          sortOrder = secIdx + 1,
          isSupersetGroup = false,
        ),
        exercises = listOf(
          extractedEx.copy(
            exercise = extractedEx.exercise.copy(
              sectionId = newSectionId,
              sortOrder = 0,
            ),
          ),
        ),
      ),
    )

    val nextSections = ArrayList<DraftSectionAggregate>(draft.sections.size + 1)
    draft.sections.forEachIndexed { idx, existing ->
      if (idx == secIdx) {
        if (updatedOriginalSection.exercises.isNotEmpty()) {
          nextSections.add(updatedOriginalSection)
        }
        nextSections.add(standaloneSection)
      } else {
        nextSections.add(existing)
      }
    }

    return draft.copy(
      sections = nextSections.mapIndexed { idx, item ->
        item.copy(section = item.section.copy(sortOrder = idx))
      },
    )
  }

  /**
   * Evaluates at-most-once automatic `[F]` failure inference per Set Tag & Attribute Matrix:
   * never fires if `autoFailureTriggered == true`, `isCutShort == true`, or attribute is excluded
   * (`warmup`, `dropSet`, `restPause`, `finisher`). Unilateral uses `min(L, R)`.
   */
  fun evaluateAutoFailure(
    set: DraftSet,
    isCutShort: Boolean,
    actualReactive: Int,
    actualReactiveLeft: Int? = set.actualReactiveLeft,
    actualReactiveRight: Int? = set.actualReactiveRight,
  ): AutoFailureEvaluation {
    if (set.autoFailureTriggered || isCutShort || !set.attributes.isEligibleForFailureInference) {
      return AutoFailureEvaluation(
        attributes = set.attributes,
        autoFailureTriggered = set.autoFailureTriggered,
        didTriggerNow = false,
      )
    }

    val effectiveReactive = if (
      set.isUnilateralSplit && actualReactiveLeft != null && actualReactiveRight != null
    ) {
      min(actualReactiveLeft, actualReactiveRight)
    } else {
      actualReactive
    }

    val planned = set.plannedReactive
    val isShortfallOrZero = effectiveReactive == 0 || (planned != null && effectiveReactive < planned)
    return if (isShortfallOrZero) {
      AutoFailureEvaluation(
        attributes = set.attributes.copy(failure = true),
        autoFailureTriggered = true,
        didTriggerNow = true,
      )
    } else {
      AutoFailureEvaluation(
        attributes = set.attributes,
        autoFailureTriggered = false,
        didTriggerNow = false,
      )
    }
  }
}

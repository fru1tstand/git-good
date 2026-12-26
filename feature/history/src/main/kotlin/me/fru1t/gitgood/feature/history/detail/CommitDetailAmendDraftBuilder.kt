package me.fru1t.gitgood.feature.history.detail

import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion

/** Builds an editable [AmendDraftState] from a persisted [CommitAggregate]. */
internal fun buildCommitAmendDraft(
  aggregate: CommitAggregate,
  exercisesById: Map<String, ExerciseWithActiveVersion>,
): AmendDraftState = AmendDraftState(
  commitNote = aggregate.commit.note.orEmpty(),
  segments = aggregate.segments.mapIndexed { segIdx, segAgg ->
    val seg = segAgg.segment
    AmendSegmentEditUi(
      segmentId = seg.id,
      segmentNumber = segIdx + 1,
      overallSentiment = seg.overallSentiment,
      debriefNote = seg.debriefNote.orEmpty(),
      sections = segAgg.sections.map { secAgg ->
        AmendSectionEditUi(
          localKey = secAgg.section.id,
          existingSectionId = secAgg.section.id,
          isSupersetGroup = secAgg.section.isSupersetGroup,
          exercises = secAgg.exercises.map { exAgg ->
            val ex = exAgg.exercise
            val isBwRel = exercisesById[ex.exerciseId]?.exercise?.isBodyweightRelative ?: false
            AmendExerciseEditUi(
              localKey = ex.id,
              existingCommitExerciseId = ex.id,
              exerciseId = ex.exerciseId,
              exerciseVersionId = ex.exerciseVersionId,
              canonicalName = ex.canonicalNameSnapshot,
              customSectionTitle = ex.customSectionTitle,
              restSecondsUsed = ex.restSecondsUsed,
              rirFeedback = ex.rirFeedback,
              isCutShort = ex.isCutShort,
              wasSwapped = ex.wasSwapped,
              isBodyweightRelative = isBwRel,
              sets = exAgg.sets.map { set ->
                AmendSetEditUi(
                  localKey = set.id,
                  existingSetId = set.id,
                  exerciseVersionId = set.exerciseVersionId,
                  pinnedTupleKey = set.pinnedTupleKey,
                  pinnedValues = set.pinnedValues,
                  rawAnchorText = CommitDetailUiMapper.formatCleanDecimal(set.rawAnchor),
                  rawReactiveText = set.rawReactive.toString(),
                  isUnilateralSplit = set.isUnilateralSplit,
                  leftText = set.actualReactiveLeft?.toString().orEmpty(),
                  rightText = set.actualReactiveRight?.toString().orEmpty(),
                  stationSnapshot = set.stationSnapshot,
                  attributes = set.attributes,
                  note = set.note.orEmpty(),
                  completedAtUtc = set.completedAtUtc,
                )
              },
            )
          },
        )
      },
    )
  },
)

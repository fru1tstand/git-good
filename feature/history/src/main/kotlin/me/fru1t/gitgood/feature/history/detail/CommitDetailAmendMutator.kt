package me.fru1t.gitgood.feature.history.detail

import java.util.UUID
import me.fru1t.gitgood.core.contracts.history.AmendExerciseDraft
import me.fru1t.gitgood.core.contracts.history.AmendPatch
import me.fru1t.gitgood.core.contracts.history.AmendSectionDraft
import me.fru1t.gitgood.core.contracts.history.AmendSegmentPatch
import me.fru1t.gitgood.core.contracts.history.AmendSetDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseDetail
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.feature.history.common.HistoryStationSnapshotHelper

/** Pure immutable state transformations and patch building for inline `git commit --amend`. */
internal object CommitDetailAmendMutator {

  fun updateSegment(
    draft: AmendDraftState,
    segmentId: String,
    transform: (AmendSegmentEditUi) -> AmendSegmentEditUi,
  ): AmendDraftState = draft.copy(
    segments = draft.segments.map { seg ->
      if (seg.segmentId == segmentId) transform(seg) else seg
    },
  )

  fun updateExercise(
    draft: AmendDraftState,
    segmentId: String,
    exerciseKey: String,
    transform: (AmendExerciseEditUi) -> AmendExerciseEditUi,
  ): AmendDraftState = updateSegment(draft, segmentId) { seg ->
    seg.copy(
      sections = seg.sections.map { sec ->
        sec.copy(
          exercises = sec.exercises.map { ex ->
            if (ex.localKey == exerciseKey) transform(ex) else ex
          },
        )
      },
    )
  }

  fun updateSet(
    draft: AmendDraftState,
    segmentId: String,
    exerciseKey: String,
    setKey: String,
    transform: (AmendSetEditUi) -> AmendSetEditUi,
  ): AmendDraftState = updateExercise(draft, segmentId, exerciseKey) { ex ->
    ex.copy(
      sets = ex.sets.map { set ->
        if (set.localKey == setKey) transform(set) else set
      },
    )
  }

  fun addSet(
    draft: AmendDraftState,
    segmentId: String,
    exerciseKey: String,
    unitSystem: UnitSystem,
  ): AmendDraftState = updateExercise(draft, segmentId, exerciseKey) { ex ->
    val template = ex.sets.lastOrNull()
    val defaultUnit = if (unitSystem == UnitSystem.METRIC) InputUnit.KG else InputUnit.LB
    val defaultSplit = template?.isUnilateralSplit ?: (ex.defaultLoadMode == LoadMode.INDEPENDENT_PER_SIDE)
    val newSet = AmendSetEditUi(
      localKey = "new_set_${UUID.randomUUID().toString().take(8)}",
      existingSetId = null,
      exerciseVersionId = ex.exerciseVersionId,
      pinnedTupleKey = template?.pinnedTupleKey ?: "",
      pinnedValues = template?.pinnedValues ?: emptyMap(),
      rawAnchorText = template?.rawAnchorText ?: "0",
      rawReactiveText = template?.rawReactiveText ?: "8",
      isUnilateralSplit = defaultSplit,
      leftText = template?.leftText ?: if (defaultSplit) "8" else "",
      rightText = template?.rightText ?: if (defaultSplit) "8" else "",
      stationSnapshot = template?.stationSnapshot ?: StationSnapshot(
        loadMode = ex.defaultLoadMode,
        inputUnit = defaultUnit,
      ),
      attributes = template?.attributes?.copy(failure = false) ?: me.fru1t.gitgood.core.model.SetAttributes(),
      note = "",
      completedAtUtc = template?.completedAtUtc,
    )
    ex.copy(sets = ex.sets + newSet)
  }

  fun deleteSet(
    draft: AmendDraftState,
    segmentId: String,
    exerciseKey: String,
    setKey: String,
  ): AmendDraftState = updateExercise(draft, segmentId, exerciseKey) { ex ->
    ex.copy(sets = ex.sets.filterNot { it.localKey == setKey })
  }

  fun moveSet(
    draft: AmendDraftState,
    segmentId: String,
    exerciseKey: String,
    setKey: String,
    delta: Int,
  ): AmendDraftState = updateExercise(draft, segmentId, exerciseKey) { ex ->
    val idx = ex.sets.indexOfFirst { it.localKey == setKey }
    val targetIdx = idx + delta
    if (idx < 0 || targetIdx !in ex.sets.indices) {
      ex
    } else {
      val mutable = ex.sets.toMutableList()
      val moved = mutable.removeAt(idx)
      mutable.add(targetIdx, moved)
      ex.copy(sets = mutable)
    }
  }

  fun removeExercise(
    draft: AmendDraftState,
    segmentId: String,
    exerciseKey: String,
  ): AmendDraftState = updateSegment(draft, segmentId) { seg ->
    val updatedSections = seg.sections.mapNotNull { sec ->
      val remaining = sec.exercises.filterNot { it.localKey == exerciseKey }
      if (remaining.isEmpty()) null else sec.copy(exercises = remaining)
    }
    seg.copy(sections = updatedSections)
  }

  fun appendExerciseToSegment(
    draft: AmendDraftState,
    segmentId: String,
    detail: ExerciseDetail,
    defaultPreset: StationPreset?,
    unitSystem: UnitSystem,
  ): AmendDraftState {
    val station = HistoryStationSnapshotHelper.build(
      exercise = detail.exercise,
      activeVersion = detail.activeVersion,
      defaultPreset = defaultPreset,
      unitSystem = unitSystem,
    )
    val isUnilateral = detail.exercise.defaultLoadMode == LoadMode.INDEPENDENT_PER_SIDE
    val exKey = "new_ex_${UUID.randomUUID().toString().take(8)}"
    val setKey = "new_set_${UUID.randomUUID().toString().take(8)}"
    val newExercise = AmendExerciseEditUi(
      localKey = exKey,
      existingCommitExerciseId = null,
      exerciseId = detail.exercise.uuid,
      exerciseVersionId = detail.activeVersion.id,
      canonicalName = detail.exercise.canonicalName,
      restSecondsUsed = detail.exercise.defaultRestSeconds ?: 120,
      isBodyweightRelative = detail.exercise.isBodyweightRelative,
      defaultLoadMode = detail.exercise.defaultLoadMode,
      anchorDimension = detail.activeVersion.measurementProfile.anchorDimension,
      reactiveDimension = detail.activeVersion.measurementProfile.reactiveDimension,
      equipmentType = detail.exercise.equipmentType,
      sets = listOf(
        AmendSetEditUi(
          localKey = setKey,
          existingSetId = null,
          exerciseVersionId = detail.activeVersion.id,
          rawAnchorText = "0",
          rawReactiveText = "8",
          isUnilateralSplit = isUnilateral,
          leftText = if (isUnilateral) "8" else "",
          rightText = if (isUnilateral) "8" else "",
          stationSnapshot = station,
        ),
      ),
    )
    val newSection = AmendSectionEditUi(
      localKey = "new_sec_${UUID.randomUUID().toString().take(8)}",
      existingSectionId = null,
      isSupersetGroup = false,
      exercises = listOf(newExercise),
    )
    return updateSegment(draft, segmentId) { seg ->
      seg.copy(sections = seg.sections + newSection)
    }
  }

  fun toggleAttribute(
    set: AmendSetEditUi,
    attribute: AmendSetAttribute,
  ): AmendSetEditUi {
    val attr = set.attributes
    val updated = when (attribute) {
      AmendSetAttribute.WARMUP -> attr.copy(warmup = !attr.warmup)
      AmendSetAttribute.DROP_SET -> attr.copy(dropSet = !attr.dropSet)
      AmendSetAttribute.FAILURE -> attr.copy(failure = !attr.failure)
      AmendSetAttribute.FINISHER -> attr.copy(finisher = !attr.finisher)
      AmendSetAttribute.REST_PAUSE -> attr.copy(restPause = !attr.restPause)
    }
    return set.copy(attributes = updated)
  }

  sealed interface PatchBuildResult {
    data class Valid(val patch: AmendPatch) : PatchBuildResult
    data class Invalid(val message: String, val isZeroSetError: Boolean = false) : PatchBuildResult
  }

  fun buildAmendPatch(draft: AmendDraftState): PatchBuildResult {
    if (draft.totalSetCount == 0) {
      return PatchBuildResult.Invalid(
        message = "A Commit must contain at least 1 set — use Delete Commit instead.",
        isZeroSetError = true,
      )
    }
    val segments = draft.segments.map { seg ->
      val sections = seg.sections.mapNotNull { sec ->
        val exercises = sec.exercises.mapNotNull { ex ->
          if (ex.sets.isEmpty()) return@mapNotNull null
          val sets = ex.sets.map { set ->
            val anchor = set.rawAnchorText.trim().toDoubleOrNull()
              ?.takeIf { it.isFinite() }
              ?: return PatchBuildResult.Invalid("Invalid load/anchor for ${ex.canonicalName}.")
            if (anchor < 0.0 && !ex.isBodyweightRelative) {
              return PatchBuildResult.Invalid("Load/anchor cannot be negative for ${ex.canonicalName}.")
            }
            val (reactive, left, right) = if (set.isUnilateralSplit) {
              val l = set.leftText.trim().toIntOrNull()
              val r = set.rightText.trim().toIntOrNull()
              if (l == null || r == null || l < 0 || r < 0) {
                return PatchBuildResult.Invalid("Unilateral L/R reps must be >= 0 for ${ex.canonicalName}.")
              }
              Triple(minOf(l, r), l, r)
            } else {
              val rep = set.rawReactiveText.trim().toIntOrNull()
              if (rep == null || rep < 0) {
                return PatchBuildResult.Invalid("Reps/reactive must be a whole number >= 0 for ${ex.canonicalName}.")
              }
              Triple(rep, null, null)
            }
            AmendSetDraft(
              existingSetId = set.existingSetId,
              exerciseVersionId = set.exerciseVersionId,
              pinnedTupleKey = set.pinnedTupleKey,
              pinnedValues = set.pinnedValues,
              rawAnchor = anchor,
              rawReactive = reactive,
              isUnilateralSplit = set.isUnilateralSplit,
              actualReactiveLeft = left,
              actualReactiveRight = right,
              stationSnapshot = set.stationSnapshot,
              attributes = set.attributes,
              note = set.note.trim().ifBlank { null },
              completedAtUtc = set.completedAtUtc,
            )
          }
          AmendExerciseDraft(
            existingCommitExerciseId = ex.existingCommitExerciseId,
            exerciseId = ex.exerciseId,
            exerciseVersionId = ex.exerciseVersionId,
            canonicalNameSnapshot = ex.canonicalName,
            customSectionTitle = ex.customSectionTitle,
            restSecondsUsed = ex.restSecondsUsed,
            rirFeedback = ex.rirFeedback,
            isCutShort = ex.isCutShort,
            wasSwapped = ex.wasSwapped,
            sets = sets,
          )
        }
        if (exercises.isEmpty()) return@mapNotNull null
        AmendSectionDraft(
          existingSectionId = sec.existingSectionId,
          isSupersetGroup = sec.isSupersetGroup && exercises.size > 1,
          exercises = exercises,
        )
      }
      AmendSegmentPatch(
        segmentId = seg.segmentId,
        overallSentiment = seg.overallSentiment,
        debriefNote = seg.debriefNote.trim().ifBlank { null },
        sections = sections,
      )
    }
    return PatchBuildResult.Valid(
      AmendPatch(
        commitNote = draft.commitNote.trim().ifBlank { null },
        segments = segments,
      ),
    )
  }
}

package me.fru1t.gitgood.core.testing.usecase

import javax.inject.Inject
import javax.inject.Singleton
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.UndoToken
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.CanvasOrderEntry
import me.fru1t.gitgood.core.contracts.workout.MetricPatch
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.contracts.workout.SetMetricEffortPreview
import me.fru1t.gitgood.core.contracts.workout.TargetPropagationResult
import me.fru1t.gitgood.core.contracts.workout.UnilateralSplitPatch
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.MuscleId
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures

@Singleton
class FakeMutateDraftUseCase : MutateDraftUseCase {
  @Inject
  constructor()

  var nextAddSectionResult: AppResult<String> = AppResult.Ok("sec_new_1")
  var nextAddMuscleSlotResult: AppResult<String> = AppResult.Ok("mslot_new_1")
  var nextFillMuscleSlotResult: AppResult<String> = AppResult.Ok("sec_filled_1")
  var nextAddSetsResult: AppResult<List<String>> = AppResult.Ok(listOf("set_new_1"))
  var nextPropagateTargetResult: AppResult<TargetPropagationResult> = AppResult.Ok(
    TargetPropagationResult(
      updatedSetIds = listOf("set_2"),
      anchorChangedSetIds = setOf("set_2"),
    ),
  )
  var nextUnitResult: AppResult<Unit> = AppResult.Ok(Unit)
  var nextUndoTokenResult: AppResult<UndoToken>? = null
  var nextMetricPreviewResult: AppResult<SetMetricEffortPreview>? = null
  var nextMetricPreviewProvider: ((
    setId: String,
    anchorOverride: Double?,
    reactiveOverride: Int?,
    leftOverride: Int?,
    rightOverride: Int?,
    isAnchorManual: Boolean,
    isReactiveManual: Boolean,
  ) -> SetMetricEffortPreview)? = null

  val recordedCalls = mutableListOf<String>()
  val reorderedCanvasItems = mutableListOf<List<CanvasOrderEntry>>()

  override suspend fun addExerciseSection(exerciseId: String): AppResult<String> {
    recordedCalls.add("addExerciseSection($exerciseId)")
    return nextAddSectionResult
  }

  override suspend fun addPlannedSets(
    draftExerciseId: String,
    request: AddSetsRequest,
  ): AppResult<List<String>> {
    recordedCalls.add("addPlannedSets($draftExerciseId, $request)")
    return nextAddSetsResult
  }

  override suspend fun editSetMetrics(setId: String, patch: MetricPatch): AppResult<Unit> {
    recordedCalls.add("editSetMetrics($setId, $patch)")
    return nextUnitResult
  }

  override suspend fun toggleSetAttribute(setId: String, attribute: SetAttribute): AppResult<Unit> {
    recordedCalls.add("toggleSetAttribute($setId, $attribute)")
    return nextUnitResult
  }

  override suspend fun splitUnilateral(setId: String, split: UnilateralSplitPatch): AppResult<Unit> {
    recordedCalls.add("splitUnilateral($setId, $split)")
    return nextUnitResult
  }

  override suspend fun deleteSetWithUndo(setId: String): AppResult<UndoToken> {
    recordedCalls.add("deleteSetWithUndo($setId)")
    return nextUndoTokenResult ?: AppResult.Ok(
      UndoToken(
        id = "undo_${recordedCalls.size}",
        draftSetId = setId,
        expiresAtUtcMillis = SyntheticFixtures.DEFAULT_UTC_MILLIS + 10_000L,
      ),
    )
  }

  override suspend fun restoreDeletedSet(token: UndoToken): AppResult<Unit> {
    recordedCalls.add("restoreDeletedSet(${token.id})")
    return nextUnitResult
  }

  override suspend fun reorderSections(orderedSectionIds: List<String>): AppResult<Unit> {
    recordedCalls.add("reorderSections($orderedSectionIds)")
    return nextUnitResult
  }

  override suspend fun reorderCanvasItems(orderedItems: List<CanvasOrderEntry>): AppResult<Unit> {
    reorderedCanvasItems.add(orderedItems)
    recordedCalls.add("reorderCanvasItems($orderedItems)")
    return nextUnitResult
  }

  override suspend fun reorderRowsInSection(
    sectionId: String,
    orderedSetIds: List<String>,
  ): AppResult<Unit> {
    recordedCalls.add("reorderRowsInSection($sectionId, $orderedSetIds)")
    return nextUnitResult
  }

  override suspend fun mergeSuperset(
    sourceSectionId: String,
    targetSectionId: String,
  ): AppResult<Unit> {
    recordedCalls.add("mergeSuperset($sourceSectionId, $targetSectionId)")
    return nextUnitResult
  }

  override suspend fun extractFromSuperset(
    sectionId: String,
    draftExerciseId: String,
  ): AppResult<Unit> {
    recordedCalls.add("extractFromSuperset($sectionId, $draftExerciseId)")
    return nextUnitResult
  }

  override suspend fun applyLiveAdjustmentChip(setId: String): AppResult<Unit> {
    recordedCalls.add("applyLiveAdjustmentChip($setId)")
    return nextUnitResult
  }

  override suspend fun dismissLiveAdjustmentChip(setId: String): AppResult<Unit> {
    recordedCalls.add("dismissLiveAdjustmentChip($setId)")
    return nextUnitResult
  }

  override suspend fun setEffortSlider(value0to10: Int): AppResult<Unit> {
    recordedCalls.add("setEffortSlider($value0to10)")
    return nextUnitResult
  }

  override suspend fun setEffortLocked(locked: Boolean): AppResult<Unit> {
    recordedCalls.add("setEffortLocked($locked)")
    return nextUnitResult
  }

  override suspend fun lockAndApplyEffortGoal(value0to10: Int): AppResult<Unit> {
    recordedCalls.add("lockAndApplyEffortGoal($value0to10)")
    return nextUnitResult
  }

  override suspend fun setExerciseSetupNotesOverride(
    draftExerciseId: String,
    notes: String?,
  ): AppResult<Unit> {
    recordedCalls.add("setExerciseSetupNotesOverride($draftExerciseId, $notes)")
    return nextUnitResult
  }

  override suspend fun setExerciseRir(draftExerciseId: String, rir: RirFeedback?): AppResult<Unit> {
    recordedCalls.add("setExerciseRir($draftExerciseId, $rir)")
    return nextUnitResult
  }

  override suspend fun setExerciseCutShort(draftExerciseId: String, cutShort: Boolean): AppResult<Unit> {
    recordedCalls.add("setExerciseCutShort($draftExerciseId, $cutShort)")
    return nextUnitResult
  }

  override suspend fun setDraftRestOverride(
    draftExerciseId: String,
    restSeconds: Int?,
  ): AppResult<Unit> {
    recordedCalls.add("setDraftRestOverride($draftExerciseId, $restSeconds)")
    return nextUnitResult
  }

  override suspend fun applyStationToDraft(
    draftExerciseId: String,
    stationSnapshot: StationSnapshot,
  ): AppResult<Unit> {
    recordedCalls.add("applyStationToDraft($draftExerciseId, $stationSnapshot)")
    return nextUnitResult
  }

  override suspend fun savePlannedSetTarget(
    setId: String, anchor: Double?, reactive: Int?, left: Int?, right: Int?,
    pinAnchor: Boolean, pinReactive: Boolean, unpinAnchor: Boolean, unpinReactive: Boolean,
    targetReactiveMin: Int?, targetReactiveMax: Int?,
  ): AppResult<Unit> {
    val unpinSuffix = if (unpinAnchor || unpinReactive) ", unpinAnchor=$unpinAnchor, unpinReactive=$unpinReactive" else ""
    val rangeSuffix = rangeLogSuffix(targetReactiveMin, targetReactiveMax)
    recordedCalls.add(
      "savePlannedSetTarget($setId, anchor=$anchor, reactive=$reactive, left=$left, right=$right, pinAnchor=$pinAnchor, pinReactive=$pinReactive$unpinSuffix$rangeSuffix)",
    )
    return nextUnitResult
  }

  override suspend fun previewSetMetricForEffort(
    setId: String, anchorOverride: Double?, reactiveOverride: Int?, leftOverride: Int?, rightOverride: Int?,
    isAnchorManual: Boolean, isReactiveManual: Boolean, targetReactiveMin: Int?, targetReactiveMax: Int?,
  ): AppResult<SetMetricEffortPreview> {
    val rangeSuffix = rangeLogSuffix(targetReactiveMin, targetReactiveMax)
    recordedCalls.add(
      "previewSetMetricForEffort($setId, anchor=$anchorOverride, reactive=$reactiveOverride, left=$leftOverride, right=$rightOverride, anchorManual=$isAnchorManual, reactiveManual=$isReactiveManual$rangeSuffix)",
    )
    nextMetricPreviewResult?.let { return it }
    nextMetricPreviewProvider?.let { p ->
      return AppResult.Ok(p(setId, anchorOverride, reactiveOverride, leftOverride, rightOverride, isAnchorManual, isReactiveManual))
    }
    return AppResult.Ok(SetMetricEffortPreview(anchorOverride, reactiveOverride, leftOverride, rightOverride))
  }

  override suspend fun propagatePlannedTargetToRemainingSets(
    sourceSetId: String, anchor: Double?, reactive: Int?, left: Int?, right: Int?,
    pinAnchor: Boolean, pinReactive: Boolean, targetReactiveMin: Int?, targetReactiveMax: Int?,
  ): AppResult<TargetPropagationResult> {
    val rangeSuffix = rangeLogSuffix(targetReactiveMin, targetReactiveMax)
    recordedCalls.add(
      "propagatePlannedTargetToRemainingSets($sourceSetId, anchor=$anchor, reactive=$reactive, left=$left, right=$right, pinAnchor=$pinAnchor, pinReactive=$pinReactive$rangeSuffix)",
    )
    return nextPropagateTargetResult
  }

  private fun rangeLogSuffix(min: Int?, max: Int?): String =
    if (min != null || max != null) ", range=$min..$max" else ""

  override suspend fun resetManualPins(): AppResult<Unit> {
    recordedCalls.add("resetManualPins()")
    return nextUnitResult
  }

  override suspend fun setSetCountMode(mode: DraftSetCountMode): AppResult<Unit> {
    recordedCalls.add("setSetCountMode($mode)")
    return nextUnitResult
  }

  override suspend fun addMuscleSlot(
    muscleId: MuscleId,
    targetWorkingSets: Int,
  ): AppResult<String> {
    recordedCalls.add("addMuscleSlot($muscleId, $targetWorkingSets)")
    return nextAddMuscleSlotResult
  }

  override suspend fun removeMuscleSlot(slotId: String): AppResult<Unit> {
    recordedCalls.add("removeMuscleSlot($slotId)")
    return nextUnitResult
  }

  override suspend fun fillMuscleSlot(
    slotId: String,
    exerciseId: String?,
  ): AppResult<String> {
    recordedCalls.add("fillMuscleSlot($slotId, $exerciseId)")
    return nextFillMuscleSlotResult
  }

  override suspend fun setExercisePreferredSpeedUnit(
    exerciseId: String,
    unit: SpeedDisplayUnit?,
  ): AppResult<Unit> {
    recordedCalls.add("setExercisePreferredSpeedUnit($exerciseId, $unit)")
    return nextUnitResult
  }

  override suspend fun discardDraft(): AppResult<Unit> {
    recordedCalls.add("discardDraft()")
    return nextUnitResult
  }
}

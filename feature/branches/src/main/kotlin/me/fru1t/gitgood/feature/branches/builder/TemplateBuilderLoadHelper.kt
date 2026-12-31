package me.fru1t.gitgood.feature.branches.builder

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.XpEconomyConfig

internal data class TemplateBuilderSeed(
  val exercisesById: Map<String, ExerciseWithActiveVersion>,
  val familiesById: Map<String, ExerciseFamily>,
  val defaultRestSeconds: Int,
  val existing: WorkoutTemplateWithItems?,
  val rotationContext: TemplateBuilderRotationHelper.RotationContext?,
  val stationPresetsById: Map<String, StationPreset> = emptyMap(),
)

internal object TemplateBuilderLoadHelper {

  suspend fun loadSeed(
    routeArgs: TemplateBuilderRotationHelper.RouteArgs,
    branchTemplateStore: BranchTemplateStore,
    exerciseStore: ExerciseStore,
    preferencesStore: PreferencesStore,
  ): TemplateBuilderSeed {
    val exMap = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
    val famMap = exerciseStore.observeFamilies().first().associateBy { it.id }
    val presetMap = exerciseStore.observeStationPresets().first().associateBy { it.id }
    val restSec = XpEconomyConfig.Default.fallbackRestSeconds
    val existing = routeArgs.templateId?.let { branchTemplateStore.getTemplate(it) }
    val rotCtx = TemplateBuilderRotationHelper.resolveRotationContext(
      args = routeArgs,
      branchTemplateStore = branchTemplateStore,
      preferencesStore = preferencesStore,
    )
    return TemplateBuilderSeed(exMap, famMap, restSec, existing, rotCtx, presetMap)
  }

  fun decodeStationSnapshot(rawJson: String): StationSnapshot? = runCatching {
    Json.decodeFromString(StationSnapshot.serializer(), rawJson)
  }.getOrNull()

  fun applyStationSnapshot(
    items: List<EditableTemplateItem>,
    localId: String,
    snapshot: StationSnapshot,
  ): List<EditableTemplateItem> = items.map { item ->
    if (item.localId == localId) item.copy(stationPresetOverrideId = snapshot.presetId) else item
  }

  suspend fun fetchExerciseEntry(
    exerciseStore: ExerciseStore,
    exerciseId: String,
  ): Pair<ExerciseWithActiveVersion, ExerciseFamily>? =
    exerciseStore.getExerciseWithVersions(exerciseId)?.let { d ->
      ExerciseWithActiveVersion(d.exercise, d.activeVersion, d.family) to d.family
    }

  /** Returns `(updatedItems, recomputeBalance)` or `null` if [event] is not an item mutation. */
  fun applyItemMutation(
    event: TemplateBuilderUiEvent,
    items: List<EditableTemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion> = emptyMap(),
    allocateSupersetId: () -> String,
  ): Pair<List<EditableTemplateItem>, Boolean>? {
    fun updateOne(localId: String, transform: (EditableTemplateItem) -> EditableTemplateItem) =
      items.map { if (it.localId == localId) transform(it) else it }

    return when (event) {
      is TemplateBuilderUiEvent.ItemCustomTitleChanged ->
        updateOne(event.localId) { it.copy(customSectionTitle = event.title) } to false
      is TemplateBuilderUiEvent.ItemSetCountChanged ->
        updateOne(event.localId) { TemplateBuilderSetMutator.adjustSetCount(it, event.delta) } to true
      is TemplateBuilderUiEvent.ItemSetCountSet ->
        updateOne(event.localId) { TemplateBuilderSetMutator.setSetCount(it, event.count) } to true
      is TemplateBuilderUiEvent.ItemAddSetClicked ->
        updateOne(event.localId) { TemplateBuilderSetMutator.adjustSetCount(it, 1) } to true
      is TemplateBuilderUiEvent.ItemSetRowDeleted ->
        TemplateBuilderSetMutator.removeSetRow(items, event.localId, event.rowIndex) to true
      is TemplateBuilderUiEvent.ItemWarmupCountChanged ->
        updateOne(event.localId) { TemplateBuilderSetMutator.adjustWarmupCount(it, event.delta) } to true
      is TemplateBuilderUiEvent.ItemWarmupCountSet ->
        updateOne(event.localId) { TemplateBuilderSetMutator.setWarmupCount(it, event.count) } to true
      is TemplateBuilderUiEvent.ItemReactiveMinChanged ->
        updateOne(event.localId) { it.copy(reactiveGoalMinText = event.text) } to true
      is TemplateBuilderUiEvent.ItemReactiveMaxChanged ->
        updateOne(event.localId) { it.copy(reactiveGoalMaxText = event.text) } to true
      is TemplateBuilderUiEvent.ItemTargetZoneChanged ->
        updateOne(event.localId) { it.copy(targetZone = event.zone) } to true
      is TemplateBuilderUiEvent.ItemClearStationOverride ->
        updateOne(event.localId) { it.copy(stationPresetOverrideId = null) } to false
      is TemplateBuilderUiEvent.ItemSetupNotesChanged ->
        updateOne(event.localId) { it.copy(setupNotesOverride = event.text.ifEmpty { null }) } to false
      is TemplateBuilderUiEvent.ItemRestOverrideSet ->
        updateOne(event.localId) { it.copy(restSecondsOverride = event.seconds.coerceIn(0, 3600)) } to false
      is TemplateBuilderUiEvent.ItemRestOverrideCleared ->
        updateOne(event.localId) { it.copy(restSecondsOverride = null) } to false
      is TemplateBuilderUiEvent.ItemToggleSupersetWithNext ->
        TemplateBuilderItemMutator.toggleSupersetWithNext(items, event.localId, allocateSupersetId) to false
      is TemplateBuilderUiEvent.ItemUngroupSuperset ->
        TemplateBuilderItemMutator.ungroupSuperset(items, event.localId) to false
      is TemplateBuilderUiEvent.ItemMoveUp ->
        TemplateBuilderItemMutator.moveItem(items, event.localId, -1) to false
      is TemplateBuilderUiEvent.ItemMoveDown ->
        TemplateBuilderItemMutator.moveItem(items, event.localId, 1) to false
      is TemplateBuilderUiEvent.ItemsReordered ->
        TemplateBuilderItemMutator.reorderItems(items, event.orderedLocalIds) to false
      is TemplateBuilderUiEvent.ItemRemoved ->
        TemplateBuilderItemMutator.removeItem(items, event.localId) to true
      is TemplateBuilderUiEvent.ClearExerciseToSlot ->
        TemplateBuilderItemMutator.clearExerciseToSlot(items, event.localId, exercisesById) to true
      is TemplateBuilderUiEvent.MuscleSlotMuscleChanged ->
        updateOne(event.localId) { TemplateBuilderItemMutator.updateSlotMuscle(it, event.muscle) } to true
      else -> null
    }
  }

  suspend fun saveTemplateSafely(
    manageBranchCycleUseCase: ManageBranchCycleUseCase,
    draft: TemplateDraft,
  ): AppResult<String> = try {
    manageBranchCycleUseCase.saveTemplate(draft)
  } catch (ce: CancellationException) {
    throw ce
  } catch (t: Throwable) {
    AppResult.Err(
      AppError.InvariantBlocked(
        code = "SAVE_FAILED",
        reason = t.message ?: "Failed to save workout.",
      ),
    )
  }

  fun validateDraftOrError(
    templateId: String?,
    name: String,
    items: List<EditableTemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
    currentUiState: me.fru1t.gitgood.core.ui.UiLoadState<TemplateBuilderContent>,
  ): Pair<me.fru1t.gitgood.core.contracts.branches.TemplateDraft?, String?> {
    val draft = TemplateBuilderUiMapper.toDraft(templateId, name, items, exercisesById, familiesById)
    if (draft != null) return draft to null
    val summary = (currentUiState as? me.fru1t.gitgood.core.ui.UiLoadState.Success)?.data?.validationErrorSummary
      ?: "Fix workout validation errors before saving."
    return null to summary
  }

  fun buildContent(
    name: String,
    items: List<EditableTemplateItem>,
    initialName: String,
    initialItems: List<EditableTemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
    defaultRestSeconds: Int,
    isSubmitting: Boolean,
    workoutPreview: me.fru1t.gitgood.core.contracts.branches.BalancePreview?,
    rotationPreview: me.fru1t.gitgood.core.contracts.branches.BalancePreview?,
    rotationContext: TemplateBuilderRotationHelper.RotationContext?,
    isComputingPreview: Boolean,
    stationPresetsById: Map<String, StationPreset> = emptyMap(),
    stationLabelsFallback: Map<String, String> = emptyMap(),
  ): TemplateBuilderContent = TemplateBuilderUiMapper.mapContent(
    name = name,
    items = items,
    exercisesById = exercisesById,
    familiesById = familiesById,
    defaultRestSeconds = defaultRestSeconds,
    hasUnsavedChanges = name != initialName || items != initialItems,
    isSubmitting = isSubmitting,
    workoutBalancePreview = workoutPreview,
    rotationBalancePreview = rotationPreview,
    rotationContextName = rotationContext?.name,
    hasRotationContext = rotationContext != null,
    isComputingPreview = isComputingPreview,
    stationPresetsById = stationPresetsById,
    stationLabelsFallback = stationLabelsFallback,
  )
}

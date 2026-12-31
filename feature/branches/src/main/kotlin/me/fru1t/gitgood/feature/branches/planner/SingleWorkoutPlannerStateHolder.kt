package me.fru1t.gitgood.feature.branches.planner

import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.contracts.workout.WorkoutPlanProposal
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UiLoadState

internal class SingleWorkoutPlannerStateHolder(initialEffort: Int) {
  var targetDurationMinutes: Int = SingleWorkoutPlannerUiMapper.DEFAULT_DURATION_MINUTES
  var selectedMuscles: Set<MajorMuscleGroup> = emptySet()
  var selectedEquipment: Set<EquipmentType> = emptySet()
  var effortSlider: Int = EffortLevelSpec.clamp(initialEffort)
  var catalogScope: CatalogScope = CatalogScope.ENABLED_ONLY
  var refinementPrompt: String = ""
  var displayMode: PlannerDisplayMode = PlannerDisplayMode.SIDE_BY_SIDE
  var lockedExerciseIds: Set<String> = emptySet()

  var unitSystem: UnitSystem = UnitSystem.IMPERIAL
  var isGeminiConfigured: Boolean = false
  var hasTriggeredInitialGemini: Boolean = false

  var latestLocalProposal: WorkoutPlanProposal? = null
  var isLocalLoading: Boolean = false
  var latestGeminiProposal: WorkoutPlanProposal? = null
  var geminiPanelState: GeminiPlanPanelState = GeminiPlanPanelState.Idle

  fun applyConstraintOrDisplayEvent(event: SingleWorkoutPlannerUiEvent): Boolean = when (event) {
    is SingleWorkoutPlannerUiEvent.ToggleMuscleFilter -> {
      toggleMuscle(event.muscle)
      true
    }
    is SingleWorkoutPlannerUiEvent.ToggleEquipmentFilter -> {
      toggleEquipment(event.equipment)
      true
    }
    is SingleWorkoutPlannerUiEvent.DurationChanged -> {
      targetDurationMinutes = event.minutes.coerceIn(
        SingleWorkoutPlannerUiMapper.MIN_DURATION_MINUTES,
        SingleWorkoutPlannerUiMapper.MAX_DURATION_MINUTES,
      )
      true
    }
    is SingleWorkoutPlannerUiEvent.EffortSliderChanged -> {
      effortSlider = EffortLevelSpec.clamp(event.value)
      true
    }
    is SingleWorkoutPlannerUiEvent.CatalogScopeChanged -> {
      catalogScope = event.scope
      true
    }
    is SingleWorkoutPlannerUiEvent.RefinementPromptChanged -> {
      refinementPrompt = event.prompt
      true
    }
    is SingleWorkoutPlannerUiEvent.DisplayModeChanged -> {
      displayMode = event.mode
      true
    }
    is SingleWorkoutPlannerUiEvent.ToggleLockExercise -> {
      toggleLock(event.exerciseId)
      true
    }
    else -> false
  }

  fun toggleMuscle(muscle: MajorMuscleGroup) {
    selectedMuscles = if (muscle in selectedMuscles) selectedMuscles - muscle else selectedMuscles + muscle
  }

  fun toggleEquipment(equipment: EquipmentType) {
    selectedEquipment = if (equipment in selectedEquipment) {
      selectedEquipment - equipment
    } else {
      selectedEquipment + equipment
    }
  }

  fun toggleLock(exerciseId: String) {
    lockedExerciseIds = if (exerciseId in lockedExerciseIds) {
      lockedExerciseIds - exerciseId
    } else {
      lockedExerciseIds + exerciseId
    }
  }

  fun buildConstraints(excludedIds: Set<String> = emptySet()): PlannerConstraints =
    PlannerConstraints(
      targetDurationMinutes = targetDurationMinutes,
      targetMuscles = selectedMuscles,
      availableEquipment = selectedEquipment,
      effortSlider = effortSlider,
      catalogScope = catalogScope,
      lockedExerciseIds = lockedExerciseIds,
      excludedExerciseIds = excludedIds,
    )

  fun currentUnlockedLocalIds(): Set<String> = latestLocalProposal?.exercises
    ?.map { it.exerciseId }
    ?.filter { it !in lockedExerciseIds }
    ?.toSet()
    .orEmpty()

  fun proposalFor(source: PlanSource): WorkoutPlanProposal? = when (source) {
    PlanSource.LOCAL -> latestLocalProposal
    PlanSource.AI -> latestGeminiProposal
  }

  fun applyLocalSuccess(
    previousProposal: WorkoutPlanProposal?,
    generated: WorkoutPlanProposal,
    lockedIds: Set<String>,
  ) {
    latestLocalProposal = SingleWorkoutPlannerUiMapper.mergePreservingLocked(
      previousProposal = previousProposal,
      regeneratedProposal = generated,
      lockedExerciseIds = lockedIds,
    )
    isLocalLoading = false
  }

  fun applyGeminiSuccess(
    previousProposal: WorkoutPlanProposal?,
    generated: WorkoutPlanProposal,
    lockedIds: Set<String>,
  ) {
    val merged = SingleWorkoutPlannerUiMapper.mergePreservingLocked(
      previousProposal = previousProposal,
      regeneratedProposal = generated,
      lockedExerciseIds = lockedIds,
    )
    latestGeminiProposal = merged
    geminiPanelState = GeminiPlanPanelState.Success(
      SingleWorkoutPlannerUiMapper.mapProposal(
        proposal = merged,
        source = PlanSource.AI,
        lockedExerciseIds = lockedExerciseIds,
        unitSystem = unitSystem,
      ),
    )
  }

  fun applyGeminiError(error: AppError) {
    geminiPanelState = SingleWorkoutPlannerUiMapper.mapGeminiError(error)
  }

  fun cancelGeminiOrRestorePrior() {
    val prior = latestGeminiProposal
    geminiPanelState = if (prior != null) {
      GeminiPlanPanelState.Success(
        SingleWorkoutPlannerUiMapper.mapProposal(
          proposal = prior,
          source = PlanSource.AI,
          lockedExerciseIds = lockedExerciseIds,
          unitSystem = unitSystem,
        ),
      )
    } else {
      GeminiPlanPanelState.Idle
    }
  }

  fun toContent(): SingleWorkoutPlannerContent {
    val localState: UiLoadState<WorkoutPlanProposalUi> = when {
      isLocalLoading -> UiLoadState.Loading
      latestLocalProposal == null -> UiLoadState.Empty(
        message = "Tap Generate to build a Local Deterministic plan.",
        actionLabel = "Generate",
      )
      else -> {
        val local = latestLocalProposal
        if (local == null || local.exercises.isEmpty()) {
          UiLoadState.Empty(
            message = "No matching exercises for current muscle/equipment filters.",
            actionLabel = "Generate",
          )
        } else {
          UiLoadState.Success(
            SingleWorkoutPlannerUiMapper.mapProposal(
              proposal = local,
              source = PlanSource.LOCAL,
              lockedExerciseIds = lockedExerciseIds,
              unitSystem = unitSystem,
            ),
          )
        }
      }
    }

    val refreshedGemini = when (val panel = geminiPanelState) {
      is GeminiPlanPanelState.Success -> {
        val raw = latestGeminiProposal
        if (raw != null) {
          GeminiPlanPanelState.Success(
            SingleWorkoutPlannerUiMapper.mapProposal(
              proposal = raw,
              source = PlanSource.AI,
              lockedExerciseIds = lockedExerciseIds,
              unitSystem = unitSystem,
            ),
          )
        } else {
          panel
        }
      }
      else -> panel
    }
    geminiPanelState = refreshedGemini

    return SingleWorkoutPlannerContent(
      targetDurationMinutes = targetDurationMinutes,
      selectedMuscles = selectedMuscles,
      selectedEquipment = selectedEquipment,
      effortSlider = effortSlider,
      catalogScope = catalogScope,
      refinementPrompt = refinementPrompt,
      displayMode = displayMode,
      isGeminiKeyConfigured = isGeminiConfigured,
      lockedExerciseIds = lockedExerciseIds,
      localPlanState = localState,
      geminiPlanState = refreshedGemini,
    )
  }
}

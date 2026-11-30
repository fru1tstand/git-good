package me.fru1t.gitgood.feature.today.picker

import java.util.Locale
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerItem
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerState
import me.fru1t.gitgood.feature.today.hub.TodayHubUiMapper

internal object TemplatePickerUiMapper {

  fun isEmptyTemplates(state: TemplatePickerState): Boolean =
    state.nextExpectedTemplate == null &&
      state.bestFitTemplate == null &&
      state.branchTemplates.isEmpty() &&
      state.standaloneTemplates.isEmpty()

  fun formatEffortTarget(effortSlider: Int): String {
    val clamped = effortSlider.coerceIn(0, 10)
    val overloadPct = clamped * 0.4
    val targetRir = (3.0 - clamped * 0.3).coerceAtLeast(0.0)
    val overloadLabel = if (overloadPct == 0.0) {
      "0.0% overload"
    } else {
      String.format(Locale.US, "+%.1f%% overload", overloadPct)
    }
    return String.format(Locale.US, "Effort %d/10 • %s • %.1f RIR", clamped, overloadLabel, targetRir)
  }

  fun map(
    state: TemplatePickerState,
    effortSlider: Int,
    preselectedTemplateId: String?,
    isLaunching: Boolean,
    launchError: String?,
  ): TemplatePickerContent {
    val clampedEffort = effortSlider.coerceIn(0, 10)
    val nextExpected = if (state.activeBranchId != null) {
      state.nextExpectedTemplate?.let { mapItem(it, preselectedTemplateId) }
    } else {
      null
    }
    return TemplatePickerContent(
      effortSlider = clampedEffort,
      effortTargetLabel = formatEffortTarget(clampedEffort),
      activeBranchId = state.activeBranchId,
      preselectedTemplateId = preselectedTemplateId,
      nextExpectedTemplate = nextExpected,
      bestFitTemplate = state.bestFitTemplate?.let { mapItem(it, preselectedTemplateId) },
      branchTemplates = state.branchTemplates.map { mapItem(it, preselectedTemplateId) },
      standaloneTemplates = state.standaloneTemplates.map { mapItem(it, preselectedTemplateId) },
      activeDeload = state.activeDeload,
      injuredMuscleLabels = state.injuredMuscleIds.map { TodayHubUiMapper.formatMuscleName(it) },
      hasAnyCommitsForCopy = state.hasAnyCommitsForCopy,
      isLaunching = isLaunching,
      launchError = launchError,
    )
  }

  private fun mapItem(
    item: TemplatePickerItem,
    preselectedTemplateId: String?,
  ): TemplateCardUi {
    val muscles = if (item.targetedMuscleIds.isEmpty()) {
      "General"
    } else {
      item.targetedMuscleIds.joinToString(", ") { TodayHubUiMapper.formatMuscleName(it) }
    }
    return TemplateCardUi(
      templateId = item.templateId,
      name = item.name,
      musclesLabel = muscles,
      exerciseCount = item.exerciseCount,
      hasMuscleSlots = item.hasMuscleSlots,
      estimatedDurationMinutes = item.estimatedDurationMinutes,
      cycleStatus = item.cycleStatus,
      isPreselected = item.templateId == preselectedTemplateId,
    )
  }
}

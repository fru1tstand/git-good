package me.fru1t.gitgood.feature.branches.builder

import me.fru1t.gitgood.core.contracts.branches.BranchDraft
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup

/** Pure sequence and validation helpers for [BranchBuilderViewModel]. */
internal object BranchBuilderSequenceHelper {

  fun attachTemplate(
    orderedIds: List<String>,
    templateId: String,
  ): List<String> {
    if (orderedIds.size >= BranchBuilderUiMapper.MAX_TEMPLATES || templateId in orderedIds) {
      return orderedIds
    }
    return orderedIds + templateId
  }

  fun moveTemplate(
    orderedIds: List<String>,
    templateId: String,
    offset: Int,
  ): List<String> {
    val idx = orderedIds.indexOf(templateId)
    if (idx < 0) return orderedIds
    val targetIdx = idx + offset
    if (targetIdx !in orderedIds.indices) return orderedIds
    val mutable = orderedIds.toMutableList()
    val moved = mutable.removeAt(idx)
    mutable.add(targetIdx, moved)
    return mutable
  }

  fun updateFocusOverride(
    current: Map<MajorMuscleGroup, FocusPriority>,
    muscle: MajorMuscleGroup,
    priority: FocusPriority,
  ): Map<MajorMuscleGroup, FocusPriority> {
    val next = current.toMutableMap()
    if (priority == FocusPriority.NORMAL) {
      next.remove(muscle)
    } else {
      next[muscle] = priority
    }
    return next
  }

  fun validateDraftOrError(
    branchId: String?,
    name: String,
    orderedTemplateIds: List<String>,
    focusOverrides: Map<MajorMuscleGroup, FocusPriority>,
  ): Pair<BranchDraft?, String?> {
    if (name.isBlank()) return null to "Branch name is required."
    if (orderedTemplateIds.size !in BranchBuilderUiMapper.MIN_TEMPLATES..BranchBuilderUiMapper.MAX_TEMPLATES) {
      return null to "Branch must contain between 2 and 7 Workout Templates."
    }
    val draft = BranchDraft(
      branchId = branchId,
      name = name.trim(),
      orderedTemplateIds = orderedTemplateIds,
      perMuscleFocusOverrides = focusOverrides,
    )
    return draft to null
  }
}

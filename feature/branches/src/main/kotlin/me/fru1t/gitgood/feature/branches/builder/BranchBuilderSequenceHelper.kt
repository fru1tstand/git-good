package me.fru1t.gitgood.feature.branches.builder

import me.fru1t.gitgood.core.contracts.branches.BranchDraft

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

  fun validateDraftOrError(
    branchId: String?,
    name: String,
    orderedTemplateIds: List<String>,
  ): Pair<BranchDraft?, String?> {
    if (name.isBlank()) return null to "Rotation name is required."
    if (orderedTemplateIds.size !in BranchBuilderUiMapper.MIN_TEMPLATES..BranchBuilderUiMapper.MAX_TEMPLATES) {
      return null to "Rotation must contain between 2 and 7 workouts."
    }
    val draft = BranchDraft(
      branchId = branchId,
      name = name.trim(),
      orderedTemplateIds = orderedTemplateIds,
      perMuscleFocusOverrides = emptyMap(),
    )
    return draft to null
  }
}

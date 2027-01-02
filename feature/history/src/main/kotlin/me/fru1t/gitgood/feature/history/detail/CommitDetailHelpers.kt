package me.fru1t.gitgood.feature.history.detail

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.ui.components.displayName

internal data class CommitDetailRouteArgs(
  val commitId: String,
  val startInAmendMode: Boolean,
)

internal fun extractCommitDetailArgs(savedStateHandle: SavedStateHandle): CommitDetailRouteArgs {
  val route = runCatching { savedStateHandle.toRoute<NavRoute.CommitDetail>() }.getOrNull()
  val commitId = savedStateHandle.get<String>("commitId") ?: route?.commitId ?: ""
  val startInAmendMode = savedStateHandle.get<Boolean>("startInAmendMode")
    ?: route?.startInAmendMode
    ?: false
  return CommitDetailRouteArgs(commitId = commitId, startInAmendMode = startInAmendMode)
}

internal suspend fun resolveCommitBranchAndTemplateNames(
  agg: CommitAggregate,
  branchTemplateStore: BranchTemplateStore,
): Pair<Map<String, String>, Map<String, String>> {
  val branches = mutableMapOf<String, String>()
  val templates = mutableMapOf<String, String>()
  for (seg in agg.segments) {
    seg.segment.branchId?.let { id ->
      if (id !in branches) branchTemplateStore.getBranch(id)?.branch?.name?.let { branches[id] = it }
    }
    seg.segment.workoutTemplateId?.let { id ->
      if (id !in templates) branchTemplateStore.getTemplate(id)?.template?.name?.let { templates[id] = it }
    }
  }
  return branches to templates
}

internal fun applyAmendMutationEvent(
  event: CommitDetailUiEvent,
  draft: AmendDraftState,
  unitSystem: UnitSystem,
): AmendDraftState? = when (event) {
  is CommitDetailUiEvent.AmendCommitNoteChanged -> draft.copy(commitNote = event.note)
  is CommitDetailUiEvent.AmendSegmentNoteChanged -> CommitDetailAmendMutator.updateSegment(
    draft, event.segmentId,
  ) { it.copy(debriefNote = event.note) }
  is CommitDetailUiEvent.AmendSegmentSentimentSelected -> CommitDetailAmendMutator.updateSegment(
    draft, event.segmentId,
  ) { it.copy(overallSentiment = event.sentiment) }
  is CommitDetailUiEvent.AmendExerciseRirSelected -> CommitDetailAmendMutator.updateExercise(
    draft, event.segmentId, event.exerciseKey,
  ) { it.copy(rirFeedback = event.rir) }
  is CommitDetailUiEvent.AmendAddSet -> CommitDetailAmendMutator.addSet(
    draft, event.segmentId, event.exerciseKey, unitSystem,
  )
  is CommitDetailUiEvent.AmendDeleteSet -> CommitDetailAmendMutator.deleteSet(
    draft, event.segmentId, event.exerciseKey, event.setKey,
  )
  is CommitDetailUiEvent.AmendMoveSet -> CommitDetailAmendMutator.moveSet(
    draft, event.segmentId, event.exerciseKey, event.setKey, event.delta,
  )
  is CommitDetailUiEvent.AmendSetAnchorChanged -> CommitDetailAmendMutator.updateSet(
    draft, event.segmentId, event.exerciseKey, event.setKey,
  ) { it.copy(rawAnchorText = event.value) }
  is CommitDetailUiEvent.AmendSetReactiveChanged -> CommitDetailAmendMutator.updateSet(
    draft, event.segmentId, event.exerciseKey, event.setKey,
  ) { it.copy(rawReactiveText = event.value) }
  is CommitDetailUiEvent.AmendSetUnilateralSplitToggled -> CommitDetailAmendMutator.updateSet(
    draft, event.segmentId, event.exerciseKey, event.setKey,
  ) { s ->
    val nextSplit = !s.isUnilateralSplit
    s.copy(
      isUnilateralSplit = nextSplit,
      leftText = if (nextSplit && s.leftText.isBlank()) s.rawReactiveText else s.leftText,
      rightText = if (nextSplit && s.rightText.isBlank()) s.rawReactiveText else s.rightText,
    )
  }
  is CommitDetailUiEvent.AmendSetLeftChanged -> CommitDetailAmendMutator.updateSet(
    draft, event.segmentId, event.exerciseKey, event.setKey,
  ) { it.copy(leftText = event.value) }
  is CommitDetailUiEvent.AmendSetRightChanged -> CommitDetailAmendMutator.updateSet(
    draft, event.segmentId, event.exerciseKey, event.setKey,
  ) { it.copy(rightText = event.value) }
  is CommitDetailUiEvent.AmendSetAttributeToggled -> CommitDetailAmendMutator.updateSet(
    draft, event.segmentId, event.exerciseKey, event.setKey,
  ) { CommitDetailAmendMutator.toggleAttribute(it, event.attribute) }
  is CommitDetailUiEvent.AmendRemoveExercise -> CommitDetailAmendMutator.removeExercise(
    draft, event.segmentId, event.exerciseKey,
  )
  else -> null
}

internal fun formatCommitDetailError(error: AppError): String = when (error) {
  is AppError.ValidationError -> error.reason
  is AppError.InvariantBlocked -> error.reason
  is AppError.Conflict -> error.details
  is AppError.NotFound -> "${error.entity} not found (${error.id})."
  else -> "Operation failed ($error)."
}

internal fun buildCommitNetXpSummaries(entries: List<LedgerEntry>): List<NetXpSummaryRow> {
  if (entries.isEmpty()) return emptyList()
  val grouped = entries.groupBy { it.bucket to it.muscleId }
  val muscleRows = grouped.entries
    .filter { (key, _) -> key.first == XpBucket.A && key.second != null }
    .mapNotNull { (key, list) ->
      val muscle = key.second ?: return@mapNotNull null
      val net = list.sumOf { it.xpDelta }
      NetXpSummaryRow(
        key = "a_${muscle.name}",
        label = "${muscle.displayName} XP",
        muscleId = muscle,
        netXp = net,
        signedXpLabel = CommitDetailUiMapper.formatSignedXp(net),
        isBucketB = false,
      )
    }
    .sortedWith(compareByDescending<NetXpSummaryRow> { it.netXp }.thenBy { it.muscleId?.ordinal ?: 0 })

  val generalBucketARows = grouped[XpBucket.A to null]?.let { list ->
    val net = list.sumOf { it.xpDelta }
    listOf(
      NetXpSummaryRow(
        key = "a_general",
        label = "Base Stimulus XP",
        netXp = net,
        signedXpLabel = CommitDetailUiMapper.formatSignedXp(net),
        isBucketB = false,
      ),
    )
  }.orEmpty()

  val (cycleBonusEntries, sessionConsistencyEntries) = entries
    .filter { it.bucket == XpBucket.B }
    .partition { entry ->
      entry.id.contains("_b_cycle_") ||
        entry.description.contains("Cycle Completion", ignoreCase = true)
    }

  val sessionConsistencyRows = buildBucketBSummaryRow(
    key = "b_bonuses",
    label = "Session & Consistency",
    entries = sessionConsistencyEntries,
  )
  val cycleBonusRows = buildBucketBSummaryRow(
    key = "b_cycle_bonus",
    label = "Rotation Cycle Bonus",
    entries = cycleBonusEntries,
  )

  return muscleRows + generalBucketARows + sessionConsistencyRows + cycleBonusRows
}

private fun buildBucketBSummaryRow(
  key: String,
  label: String,
  entries: List<LedgerEntry>,
): List<NetXpSummaryRow> {
  val net = entries.takeIf { it.isNotEmpty() }?.sumOf { it.xpDelta }?.takeIf { it != 0 }
    ?: return emptyList()
  return listOf(
    NetXpSummaryRow(
      key = key,
      label = label,
      netXp = net,
      signedXpLabel = CommitDetailUiMapper.formatSignedXp(net),
      isBucketB = true,
    ),
  )
}

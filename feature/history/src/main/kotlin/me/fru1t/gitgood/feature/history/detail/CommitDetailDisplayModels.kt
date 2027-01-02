package me.fru1t.gitgood.feature.history.detail

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.FrozenMuscleLoad
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.components.MuscleSetCount

/** Read-only display item for a single frozen [me.fru1t.gitgood.core.model.CommitSet]. */
@Immutable
data class CommitSetDisplayUi(
  val setId: String,
  val setNumber: Int,
  val rawLabel: String,
  val effectiveLoadLabel: String,
  val reactiveLabel: String,
  val attributeTags: List<String>,
  val prTypes: Set<PrType>,
  val stimulusLabel: String,
  val attributes: SetAttributes = SetAttributes(),
  val anchorValueLabel: String = rawLabel,
  val anchorUnitLabel: String = "",
  val reactiveValueLabel: String = reactiveLabel,
  val reactiveUnitLabel: String = "reps",
  val achievedBoxLabel: String = "✓ $reactiveLabel",
  val isUnilateralSplit: Boolean = false,
  val showEffectiveLoadHint: Boolean = false,
  val effectiveLoadHint: String? = null,
)

/** Read-only display item for a frozen [me.fru1t.gitgood.core.model.CommitExercise]. */
@Immutable
data class CommitExerciseDisplayUi(
  val commitExerciseId: String,
  val exerciseId: String,
  val displayName: String,
  val rirFeedback: RirFeedback? = null,
  val isCutShort: Boolean = false,
  val wasSwapped: Boolean = false,
  val restSecondsUsed: Int = 120,
  val sets: List<CommitSetDisplayUi>,
  val primaryMuscles: List<MajorMuscleGroup> = emptyList(),
  val stationPresetName: String? = null,
)

/** Read-only display item for a frozen [me.fru1t.gitgood.core.model.CommitSection]. */
@Immutable
data class CommitSectionDisplayUi(
  val sectionId: String,
  val isSupersetGroup: Boolean,
  val exercises: List<CommitExerciseDisplayUi>,
)

/** Read-only display item for one [me.fru1t.gitgood.core.model.CommitSegment]. */
@Immutable
data class CommitSegmentDisplayUi(
  val segmentId: String,
  val segmentNumber: Int,
  val totalSegments: Int,
  val originType: OriginType,
  val templateName: String? = null,
  val branchName: String? = null,
  val effortSlider: Int,
  val sentiment: WorkoutSentiment? = null,
  val debriefNote: String? = null,
  val durationLabel: String,
  val templateCompletionStatus: TemplateCompletionStatus,
  val finalizationStatus: FinalizationStatus,
  val lootboxOpened: Boolean,
  val muscleLoadLabels: List<String>,
  val systemicLoadLabel: String? = null,
  val sections: List<CommitSectionDisplayUi>,
  val muscleLoads: List<FrozenMuscleLoad> = emptyList(),
  val muscleSetCounts: List<MuscleSetCount> = emptyList(),
  val prMuscles: Set<MajorMuscleGroup> = emptySet(),
  val peakMuscles: Set<MajorMuscleGroup> = emptySet(),
  val totalSetsCount: Int = sections.sumOf { sec -> sec.exercises.sumOf { it.sets.size } },
  val prCount: Int = sections.sumOf { sec ->
    sec.exercises.sumOf { ex -> ex.sets.count { it.prTypes.isNotEmpty() } }
  },
)

/** Display row for an associated [me.fru1t.gitgood.core.model.LedgerEntry]. */
@Immutable
data class LedgerEntryUi(
  val id: String,
  val description: String,
  val signedXpLabel: String,
  val countsTowardSeasonal: Boolean,
)

/** Net post-reward XP summary grouped by muscle or Bucket B session bonuses. */
@Immutable
data class NetXpSummaryRow(
  val key: String,
  val label: String,
  val muscleId: MajorMuscleGroup? = null,
  val netXp: Int,
  val signedXpLabel: String,
  val isBucketB: Boolean = false,
)

/** Editable set row inside inline `git commit --amend` mode. */
@Immutable
data class AmendSetEditUi(
  val localKey: String,
  val existingSetId: String? = null,
  val exerciseVersionId: String,
  val pinnedTupleKey: String = "",
  val pinnedValues: Map<MetricDimension, Double> = emptyMap(),
  val rawAnchorText: String,
  val rawReactiveText: String,
  val isUnilateralSplit: Boolean = false,
  val leftText: String = "",
  val rightText: String = "",
  val stationSnapshot: StationSnapshot,
  val attributes: SetAttributes = SetAttributes(),
  val completedAtUtc: Long? = null,
)

/** Editable exercise inside inline `git commit --amend` mode. */
@Immutable
data class AmendExerciseEditUi(
  val localKey: String,
  val existingCommitExerciseId: String? = null,
  val exerciseId: String,
  val exerciseVersionId: String,
  val canonicalName: String,
  val customSectionTitle: String? = null,
  val restSecondsUsed: Int = 120,
  val rirFeedback: RirFeedback? = null,
  val isCutShort: Boolean = false,
  val wasSwapped: Boolean = false,
  val isBodyweightRelative: Boolean = false,
  val defaultLoadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
  val anchorDimension: AnchorDimension = AnchorDimension.WEIGHT,
  val reactiveDimension: ReactiveDimension = ReactiveDimension.REPS,
  val equipmentType: EquipmentType? = null,
  val preferredSpeedUnit: SpeedDisplayUnit? = null,
  val sets: List<AmendSetEditUi>,
)

/** Editable section inside an [AmendSegmentEditUi]. */
@Immutable
data class AmendSectionEditUi(
  val localKey: String,
  val existingSectionId: String? = null,
  val isSupersetGroup: Boolean = false,
  val exercises: List<AmendExerciseEditUi>,
)

/** Editable segment inside [AmendDraftState]. */
@Immutable
data class AmendSegmentEditUi(
  val segmentId: String,
  val segmentNumber: Int,
  val overallSentiment: WorkoutSentiment? = null,
  val debriefNote: String = "",
  val sections: List<AmendSectionEditUi>,
)

/** Complete mutable draft state for inline `git commit --amend`. */
@Immutable
data class AmendDraftState(
  val commitNote: String = "",
  val segments: List<AmendSegmentEditUi> = emptyList(),
) {
  val totalSetCount: Int
    get() = segments.sumOf { seg -> seg.sections.sumOf { sec -> sec.exercises.sumOf { it.sets.size } } }
}

/** Success payload rendered by [CommitDetailScreen] (`View 22`). */
@Immutable
data class CommitDetailContent(
  val commitId: String,
  val localDate: LocalDate,
  val localDateLabel: String,
  val headerTitleLabel: String = localDateLabel,
  val amendHeaderTitleLabel: String = "Amend · $localDateLabel",
  val zoneLabel: String,
  val seasonIdLabel: String,
  val isClosedSeason: Boolean,
  val totalDurationLabel: String,
  val totalXpLabel: String,
  val commitNote: String? = null,
  val segments: List<CommitSegmentDisplayUi> = emptyList(),
  val ledgerEntries: List<LedgerEntryUi> = emptyList(),
  val netXpSummaries: List<NetXpSummaryRow> = emptyList(),
  val hasAmendDeltas: Boolean = false,
  val hasLifetimeOnlyEntries: Boolean = false,
  val totalSetsCount: Int = segments.sumOf { it.totalSetsCount },
  val totalPrCount: Int = segments.sumOf { it.prCount },
  val unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  val isAmendMode: Boolean = false,
  val amendDraft: AmendDraftState? = null,
  val isSavingAmend: Boolean = false,
  val isDeleting: Boolean = false,
  val isCopying: Boolean = false,
  val amendValidationError: String? = null,
  val actionError: String? = null,
  val statusNotice: String? = null,
  val showDeleteConfirmDialog: Boolean = false,
  val showCopyConflictDialog: Boolean = false,
)

package me.fru1t.gitgood.core.model

import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Per-muscle training focus priority override configured on a [Branch]. */
@Serializable
enum class FocusPriority(val relativeWeight: Double) {
  MAINTENANCE(0.5),
  NORMAL(1.0),
  FOCUS(1.5),
}

/** Named, ordered collection of 2-7 [WorkoutTemplate]s representing a training block. */
@Serializable
data class Branch(
  val id: String,
  val name: String,
  val perMuscleFocusOverrides: Map<MajorMuscleGroup, FocusPriority> = emptyMap(),
  val createdAtUtc: Long,
  val updatedAtUtc: Long,
)

/** Reusable single-session workout blueprint. */
@Serializable
data class WorkoutTemplate(
  val id: String,
  val name: String,
  val createdAtUtc: Long,
  val updatedAtUtc: Long,
)

/** Ordered membership link between a [Branch] and a [WorkoutTemplate]. */
@Serializable
data class BranchTemplateLink(
  val branchId: String,
  val templateId: String,
  val sortOrder: Int,
)

/** Whether a [TemplateItem] pins an exact exercise, an auto-filled muscle slot, or a family slot. */
@Serializable
enum class TemplateItemType {
  EXACT_EXERCISE,
  MUSCLE_SLOT,
  FAMILY_SLOT,
}

/** Ordered entry inside a [WorkoutTemplate]. */
@Serializable
data class TemplateItem(
  val id: String,
  val templateId: String,
  val sortOrder: Int,
  val itemType: TemplateItemType,
  val exerciseId: String? = null,
  val slotFamilyId: String? = null,
  val slotMajorMuscleId: MajorMuscleGroup? = null,
  val slotSubRegionId: MuscleSubRegion? = null,
  val slotMovementVerb: MovementVerb? = null,
  val customSectionTitle: String? = null,
  val targetSetCount: Int,
  val reactiveGoalMin: Int,
  val reactiveGoalMax: Int,
  val warmupSetCount: Int = 0,
  val warmupFlags: List<Boolean> = emptyList(),
  val restSecondsOverride: Int? = null,
  val supersetGroupId: String? = null,
  val targetZone: CardioZone? = null,
  val stationPresetOverrideId: String? = null,
  val setupNotesOverride: String? = null,
  val needsStationDefaultPrompt: Boolean = false,
)

/** Lifecycle status of a [BranchCycle]. */
@Serializable
enum class CycleStatus {
  OPEN,
  CLOSED,
}

/** Single traversal of a [Branch]'s templates. */
@Serializable
data class BranchCycle(
  val id: String,
  val branchId: String,
  val status: CycleStatus,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val startedLocalDate: LocalDate,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val closedLocalDate: LocalDate? = null,
  val sequenceIntact: Boolean = true,
)

/** Completion status of one template within a [BranchCycle]. */
@Serializable
enum class CycleTemplateStatus {
  PENDING,
  COMPLETE,
  SKIPPED,
}

/** Tracks completion of a specific [WorkoutTemplate] inside a [BranchCycle]. */
@Serializable
data class CycleTemplateState(
  val cycleId: String,
  val templateId: String,
  val status: CycleTemplateStatus,
  val completedSegmentId: String? = null,
)

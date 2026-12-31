package me.fru1t.gitgood.core.contracts.workout

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.BodyweightEffSource
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.WeightUnit

/** Launch-ready template item displayed on the Workout Template Picker (`View 3`). */
@Serializable
data class TemplatePickerItem(
  val templateId: String,
  val name: String,
  val targetedMuscleIds: List<MajorMuscleGroup>,
  val exerciseCount: Int,
  val hasMuscleSlots: Boolean,
  val estimatedDurationMinutes: Int,
  val cycleStatus: CycleTemplateStatus? = null,
  val muscleSetCounts: Map<MajorMuscleGroup, Int> = emptyMap(),
)

/** Inactive rotation branch summary with its ordered templates for `View 3` Rotations mode. */
@Serializable
data class InactiveBranchPickerGroup(
  val branchId: String,
  val branchName: String,
  val templates: List<TemplatePickerItem> = emptyList(),
)

/** Complete state for the Workout Template Picker (`View 3`). */
@Serializable
data class TemplatePickerState(
  val activeBranchId: String? = null,
  val nextExpectedTemplate: TemplatePickerItem? = null,
  val bestFitTemplate: TemplatePickerItem? = null,
  val branchTemplates: List<TemplatePickerItem> = emptyList(),
  val standaloneTemplates: List<TemplatePickerItem> = emptyList(),
  val activeDeload: Boolean = false,
  val injuredMuscleIds: Set<MajorMuscleGroup> = emptySet(),
  val defaultEffortSlider: Int = 5,
  val hasAnyCommitsForCopy: Boolean = false,
  val activeBranchName: String? = null,
  val inactiveBranches: List<InactiveBranchPickerGroup> = emptyList(),
  val muscleReadinessPct: Map<MajorMuscleGroup, Int> = emptyMap(),
  val muscleSummaries: List<MuscleHubSummary> = emptyList(),
  val playerVisualMode: PlayerVisualMode = PlayerVisualMode.MALE,
)

/** Streams ranked and grouped workout templates for session launch (`View 3`). */
interface ObserveTemplatePickerUseCase {
  fun observe(): Flow<TemplatePickerState>
}

/** Confirmation receipt returned after persisting or editing a [BodyweightRecord]. */
@Serializable
data class BodyweightWriteReceipt(
  val record: BodyweightRecord,
  val awardedCheckinXp: Int,
  val updatedBwEffKg: Double,
)

/** Summary of current effective bodyweight, latest entry, and daily check-in XP eligibility. */
@Serializable
data class BodyweightSummary(
  val bwEffKg: Double? = null,
  val bwEffSource: BodyweightEffSource? = null,
  val trailing7dSampleCount: Int = 0,
  val latest: BodyweightRecord? = null,
  val todayCheckinLogged: Boolean = false,
  val preferredWeightUnit: WeightUnit = WeightUnit.LB,
)

/** Handles Quick Bodyweight Entry (`View 4`) saves, deletes (reversing same-day XP), and summaries. */
interface LogBodyweightUseCase {
  suspend fun save(
    recordId: String? = null,
    rawValue: Double,
    unit: WeightUnit,
    localDate: LocalDate,
  ): AppResult<BodyweightWriteReceipt>

  suspend fun delete(recordId: String): AppResult<Unit>

  fun observeSummary(): Flow<BodyweightSummary>
}

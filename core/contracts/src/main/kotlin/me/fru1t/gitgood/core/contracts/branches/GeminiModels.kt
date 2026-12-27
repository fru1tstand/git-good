package me.fru1t.gitgood.core.contracts.branches

import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItemType

/** Optional user-entered seed fields forwarded to Gemini Exercise Creation Assist (`View 29`). */
@Serializable
data class ExerciseSeedFields(
  val name: String? = null,
  val movementVerb: MovementVerb? = null,
  val equipmentType: EquipmentType? = null,
  val primaryMuscle: MajorMuscleGroup? = null,
)

/** Reference benchmark exercise from the local catalog anchoring Gemini's parameter estimates. */
@Serializable
data class CatalogBenchmarkRef(
  val exerciseId: String,
  val canonicalName: String,
  val movementVerb: MovementVerb,
  val equipmentType: EquipmentType,
  val majorSubregionRatios: MajorSubregionRatios,
  val measurementProfile: MeasurementProfile,
  val systemicCostFactor: Double,
)

/** Structured exercise definition proposed by Gemini AI (`View 29` or `FULL_CATALOG_AND_WEB`). */
@Serializable
data class ExerciseAssistDto(
  val canonicalName: String,
  val synonyms: List<String> = emptyList(),
  val movementVerb: MovementVerb,
  val equipmentType: EquipmentType,
  val defaultLoadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
  val bodyweightFraction: Double = 0.0,
  val fixtures: List<FixtureTag> = emptyList(),
  val majorSubregionRatios: MajorSubregionRatios,
  val measurementProfile: MeasurementProfile,
  val systemicCostFactor: Double,
  val setupNotes: String? = null,
  val defaultRestSeconds: Int? = 90,
  val rationale: String? = null,
)

/** Anonymized catalog entry passed inside [AnonymizedTrainingState] (zero PII or raw logs). */
@Serializable
data class AnonymizedCatalogExercise(
  val exerciseId: String,
  val canonicalName: String,
  val movementVerb: MovementVerb,
  val equipmentType: EquipmentType,
  val primaryMuscles: Set<MajorMuscleGroup>,
  val secondaryMuscles: Set<MajorMuscleGroup> = emptySet(),
  val reactiveDimension: ReactiveDimension,
  val isHidden: Boolean = false,
)

/**
 * Strictly anonymized training context sent to Gemini AI (muscle freshness/neglect ratios,
 * active recovery/injury flags, and enabled catalog metadata — zero PII, dates, or raw sets).
 */
@Serializable
data class AnonymizedTrainingState(
  val muscleFreshness: Map<MajorMuscleGroup, Double>,
  val muscleNeglectRatios: Map<MajorMuscleGroup, Double>,
  val injuredMuscles: Set<MajorMuscleGroup> = emptySet(),
  val deloadActive: Boolean = false,
  val catalogExercises: List<AnonymizedCatalogExercise> = emptyList(),
)

/** Single exercise item returned inside [WorkoutPlanDto]. */
@Serializable
data class WorkoutPlanItemDto(
  val exerciseId: String? = null,
  val proposedNewExercise: ExerciseAssistDto? = null,
  val displayName: String,
  val targetSetCount: Int,
  val warmupSetCount: Int = 0,
  val reactiveGoalMin: Int,
  val reactiveGoalMax: Int,
  val restSeconds: Int = 120,
  val supersetGroupIndex: Int? = null,
  val rationale: String? = null,
)

/** Structured single-workout plan returned by Gemini AI (`View 16`). */
@Serializable
data class WorkoutPlanDto(
  val title: String,
  val estimatedDurationMinutes: Int,
  val exercises: List<WorkoutPlanItemDto>,
  val targetedMuscles: Set<MajorMuscleGroup>,
  val rationale: String,
)

/** Output granularity requested in AI Branch Architect (`View 17`). */
@Serializable
enum class BranchOutputMode {
  BRANCH_SKELETON,
  COMPLETE_BRANCH,
}

/** User brief passed to Gemini AI Branch Architect (`View 17`). */
@Serializable
data class BranchPrompt(
  val outputMode: BranchOutputMode,
  val templateCount: Int,
  val catalogScope: CatalogScope = CatalogScope.ENABLED_ONLY,
  val goalPrompt: String,
  val focusOverrides: Map<MajorMuscleGroup, FocusPriority> = emptyMap(),
) {
  init {
    require(templateCount in 2..7) {
      "BranchPrompt templateCount must be in 2..7, was $templateCount."
    }
  }
}

/** Single template item returned inside a [BranchTemplateDto]. */
@Serializable
data class BranchTemplateItemDto(
  val itemType: TemplateItemType,
  val exerciseId: String? = null,
  val proposedNewExercise: ExerciseAssistDto? = null,
  val slotFamilyId: String? = null,
  val slotMajorMuscleId: MajorMuscleGroup? = null,
  val slotSubRegionId: MuscleSubRegion? = null,
  val slotMovementVerb: MovementVerb? = null,
  val customSectionTitle: String? = null,
  val targetSetCount: Int,
  val reactiveGoalMin: Int,
  val reactiveGoalMax: Int,
  val warmupSetCount: Int = 0,
  val restSecondsOverride: Int? = null,
  val supersetGroupIndex: Int? = null,
  val targetZone: CardioZone? = null,
)

/** Single template definition inside a Gemini-generated [BranchProposalDto]. */
@Serializable
data class BranchTemplateDto(
  val name: String,
  val estimatedDurationMinutes: Int,
  val targetedMuscles: Set<MajorMuscleGroup>,
  val items: List<BranchTemplateItemDto>,
  val rationale: String? = null,
)

/** Structured `2..7` template branch proposal returned by Gemini AI (`View 17`). */
@Serializable
data class BranchProposalDto(
  val branchName: String,
  val outputMode: BranchOutputMode,
  val templates: List<BranchTemplateDto>,
  val focusOverrides: Map<MajorMuscleGroup, FocusPriority> = emptyMap(),
  val rationale: String,
)

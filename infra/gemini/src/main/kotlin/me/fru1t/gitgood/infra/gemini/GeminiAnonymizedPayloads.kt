package me.fru1t.gitgood.infra.gemini

import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.branches.BranchOutputMode
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension

@Serializable
internal data class AnonymizedBenchmarkPayload(
  val exerciseId: String,
  val canonicalName: String,
  val movementVerb: MovementVerb,
  val equipmentType: EquipmentType,
  val majorSubregionRatios: MajorSubregionRatios,
  val measurementProfile: MeasurementProfile,
  val systemicCostFactor: Double,
)

@Serializable
internal data class AnonymizedExerciseAssistPayload(
  val seedName: String? = null,
  val movementVerb: MovementVerb? = null,
  val equipmentType: EquipmentType? = null,
  val primaryMuscle: MajorMuscleGroup? = null,
  val freeformDescription: String,
  val benchmarks: List<AnonymizedBenchmarkPayload>,
)

@Serializable
internal data class AnonymizedCatalogItemPayload(
  val exerciseId: String,
  val canonicalName: String,
  val movementVerb: MovementVerb,
  val equipmentType: EquipmentType,
  val primaryMuscles: Set<MajorMuscleGroup>,
  val secondaryMuscles: Set<MajorMuscleGroup>,
  val reactiveDimension: ReactiveDimension,
)

@Serializable
internal data class AnonymizedWorkoutPlanPayload(
  val targetDurationMinutes: Int,
  val targetMuscles: Set<MajorMuscleGroup>,
  val availableEquipment: Set<EquipmentType>,
  val effortSlider: Int,
  val catalogScope: CatalogScope,
  val lockedExerciseIds: Set<String>,
  val excludedExerciseIds: Set<String>,
  val muscleFreshness: Map<MajorMuscleGroup, Double>,
  val muscleNeglectRatios: Map<MajorMuscleGroup, Double>,
  val injuredMuscles: Set<MajorMuscleGroup>,
  val deloadActive: Boolean,
  val catalogExercises: List<AnonymizedCatalogItemPayload>,
  val refinement: String? = null,
)

@Serializable
internal data class AnonymizedBranchProposalPayload(
  val outputMode: BranchOutputMode,
  val templateCount: Int,
  val catalogScope: CatalogScope,
  val goalPrompt: String,
  val focusOverrides: Map<MajorMuscleGroup, FocusPriority>,
  val muscleFreshness: Map<MajorMuscleGroup, Double>,
  val muscleNeglectRatios: Map<MajorMuscleGroup, Double>,
  val injuredMuscles: Set<MajorMuscleGroup>,
  val deloadActive: Boolean,
  val catalogExercises: List<AnonymizedCatalogItemPayload>,
  val refinement: String? = null,
)

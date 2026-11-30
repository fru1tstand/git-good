package me.fru1t.gitgood.core.model

import kotlinx.serialization.Serializable

/** Provenance of a workout draft or commit segment. */
@Serializable
enum class OriginType {
  TEMPLATE,
  BLANK,
  AI,
  LOCAL_PLAN,
  COPY,
  RETRO,
  IMPORT,
}

/** Primary movement archetype used for two-path exercise discovery and slot matching. */
@Serializable
enum class MovementVerb {
  PRESS,
  ROW,
  FLY,
  CURL,
  EXTENSION,
  RAISE,
  PULLDOWN,
  COMPOUND,
  CONDITIONING,
}

/** Equipment category associated with an [Exercise]. */
@Serializable
enum class EquipmentType {
  BARBELL,
  DUMBBELL,
  KETTLEBELL,
  CABLE,
  MACHINE,
  BODYWEIGHT,
  BAND,
  SMITH_MACHINE,
  TRAP_BAR,
  EZ_BAR,
  PLATE,
  CARDIO_MACHINE,
  SLED,
  SANDBAG,
  SUSPENSION,
  OTHER,
}

/** Reactive (x-axis) metric dimension governing compatibility within an [ExerciseFamily]. */
@Serializable
enum class ReactiveDimension {
  REPS,
  DURATION,
  DISTANCE,
  CYCLES,
}

/** Anchor (y-axis) primary effort dimension for a [MeasurementProfile]. */
@Serializable
enum class AnchorDimension {
  LOAD,
  REPS,
  DURATION,
  DISTANCE,
  SPEED,
  INCLINE,
  LEVEL,
  RESISTANCE_PSI,
  TEMPO,
}

/** Canonical unit class used to group compatible Muscle Strength Index benchmarks. */
@Serializable
enum class AnchorUnitClass {
  MASS_KG,
  PRESSURE_PSI,
  MACHINE_LEVEL,
  DURATION_S,
  DISTANCE_M,
  SPEED_MPS,
  INCLINE_PCT,
  REPS_COUNT,
}

/** Individual metric dimension tracked in pinned/tracked exercise tuples. */
@Serializable
enum class MetricDimension(val key: String) {
  LOAD_KG("load_kg"),
  REPS("reps"),
  DURATION_S("duration_s"),
  DISTANCE_M("distance_m"),
  INCLINE_PCT("incline_pct"),
  SPEED_MPS("speed_mps"),
  LEVEL("level"),
  TEMPO_S("tempo_s"),
  PRESSURE_PSI("pressure_psi");

  companion object {
    private val byKey: Map<String, MetricDimension> = entries.associateBy { it.key }

    fun fromKey(key: String): MetricDimension? = byKey[key]
  }
}

/** Modular `1 Anchor x 1 Reactive + 0..N Pinned/Tracked` profile for an [ExerciseVersion]. */
@Serializable
data class MeasurementProfile(
  val anchorDimension: AnchorDimension,
  val anchorUnitClass: AnchorUnitClass,
  val reactiveDimension: ReactiveDimension,
  val pinnedTrackedDimensions: List<MetricDimension> = emptyList(),
)

/** How raw entered weight translates to canonical effective load. */
@Serializable
enum class LoadMode {
  TOTAL,
  PER_HAND,
  UNILATERAL,
}

/** Raw user input unit configured on a [StationPreset]. */
@Serializable
enum class InputUnit {
  LB,
  KG,
  PSI,
  LEVEL,
}

/** Reusable equipment station configuration. */
@Serializable
data class StationPreset(
  val id: String,
  val name: String,
  val pulleyRatio: Double = 1.0,
  val loadMode: LoadMode = LoadMode.TOTAL,
  val baseWeight: Double = 0.0,
  val incrementStep: Double = 2.5,
  val inputUnit: InputUnit = InputUnit.LB,
)

/** Immutable station configuration frozen onto draft/commit sets. */
@Serializable
data class StationSnapshot(
  val presetId: String? = null,
  val presetName: String? = null,
  val pulleyRatio: Double = 1.0,
  val loadMode: LoadMode = LoadMode.TOTAL,
  val baseWeightSi: Double = 0.0,
  val incrementStep: Double = 2.5,
  val inputUnit: InputUnit = InputUnit.LB,
)

/** Analytical grouping of movement variants sharing a pattern and [ReactiveDimension]. */
@Serializable
data class ExerciseFamily(
  val id: String,
  val name: String,
  val reactiveDimension: ReactiveDimension,
)

/** Canonical exercise definition in the catalog. */
@Serializable
data class Exercise(
  val uuid: String,
  val canonicalName: String,
  val synonyms: List<String> = emptyList(),
  val activeVersionId: String,
  val movementVerb: MovementVerb,
  val equipmentType: EquipmentType,
  val isHidden: Boolean = false,
  val setupNotes: String? = null,
  val defaultRestSeconds: Int? = null,
  val defaultStationPresetId: String? = null,
  val isBodyweightRelative: Boolean = false,
  val createdAtUtc: Long,
)

/** Immutable version snapshot of an exercise's stimulus/profile/cost parameters. */
@Serializable
data class ExerciseVersion(
  val id: String,
  val exerciseId: String,
  val versionNum: Int,
  val majorSubregionRatios: MajorSubregionRatios,
  val measurementProfile: MeasurementProfile,
  val familyId: String,
  val systemicCostFactor: Double,
  val createdAtUtc: Long,
)

/** Record suppressing a soft canonical-name consolidation suggestion for an exercise. */
@Serializable
data class SoftConsolidationDismissal(
  val id: String,
  val exerciseId: String,
  val suggestedCanonicalName: String,
  val dismissedAtUtc: Long,
)

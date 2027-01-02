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

/** Equipment category associated with an [Exercise] (24 canonical values). */
@Serializable
enum class EquipmentType {
  // Free Weights (6)
  BARBELL,
  EZ_BAR,
  TRAP_BAR,
  DUMBBELL,
  KETTLEBELL,
  PLATE,

  // Strength Machines (4)
  PIN_STACK_MACHINE,
  PLATE_LOADED_MACHINE,
  PNEUMATIC_MACHINE,
  SMITH_MACHINE,

  // Cables (1)
  CABLE,

  // Cardio Machines (7)
  TREADMILL,
  ELLIPTICAL,
  ROWING_MACHINE,
  SKI_MACHINE,
  STATIONARY_BIKE,
  AIR_BIKE,
  STAIR_CLIMBER,

  // Bodyweight & Elastic (3)
  BODYWEIGHT,
  SUSPENSION,
  BAND,

  // Specialty / Other (3)
  SLED,
  SANDBAG,
  OTHER,
}

/** Equipment grouping displayed in Station Picker and Station Manager (`Views 9`). */
@Serializable
enum class StationEquipmentCategory(val displayName: String) {
  BARBELLS("Barbells"),
  DUMBBELLS("Dumbbells"),
  KETTLEBELLS("Kettlebells"),
  CABLES("Cables"),
  MACHINES("Machines"),
  PNEUMATIC("Pneumatic (PSI)"),
  BODYWEIGHT_BELT("Bodyweight & Belt"),
  OTHER("Other"),
}

/** Maps an [EquipmentType] to its canonical [StationEquipmentCategory]. */
fun EquipmentType.defaultStationCategory(): StationEquipmentCategory = when (this) {
  EquipmentType.BARBELL, EquipmentType.EZ_BAR, EquipmentType.TRAP_BAR ->
    StationEquipmentCategory.BARBELLS
  EquipmentType.DUMBBELL -> StationEquipmentCategory.DUMBBELLS
  EquipmentType.KETTLEBELL -> StationEquipmentCategory.KETTLEBELLS
  EquipmentType.CABLE -> StationEquipmentCategory.CABLES
  EquipmentType.PIN_STACK_MACHINE,
  EquipmentType.PLATE_LOADED_MACHINE,
  EquipmentType.SMITH_MACHINE,
  EquipmentType.SLED -> StationEquipmentCategory.MACHINES
  EquipmentType.PNEUMATIC_MACHINE -> StationEquipmentCategory.PNEUMATIC
  EquipmentType.BODYWEIGHT, EquipmentType.PLATE, EquipmentType.SUSPENSION ->
    StationEquipmentCategory.BODYWEIGHT_BELT
  else -> StationEquipmentCategory.OTHER
}

/** Secondary non-resistance apparatus tags associated with an [Exercise]. */
@Serializable
enum class FixtureTag {
  FLAT_BENCH,
  INCLINE_BENCH,
  DECLINE_BENCH,
  PREACHER_BENCH,
  PULL_UP_BAR,
  DIP_BARS,
  GHD,
  BACK_EXTENSION_BENCH,
  BOX,
}

/** Reactive (x-axis) metric dimension governing compatibility within an [ExerciseFamily]. */
@Serializable
enum class ReactiveDimension {
  REPS,
  DURATION,
  DISTANCE,
  CYCLES;

  fun toMetricDimension(): MetricDimension = when (this) {
    REPS -> MetricDimension.REPS
    DURATION -> MetricDimension.DURATION
    DISTANCE -> MetricDimension.DISTANCE
    CYCLES -> MetricDimension.CYCLES
  }
}

/** Anchor (y-axis) primary effort dimension for a [MeasurementProfile]. */
@Serializable
enum class AnchorDimension {
  WEIGHT,
  PRESSURE,
  INTENSITY,
  REPS,
  DURATION,
  DISTANCE,
  SPEED,
  INCLINE,
  TEMPO;

  fun toMetricDimension(): MetricDimension = when (this) {
    WEIGHT -> MetricDimension.WEIGHT
    PRESSURE -> MetricDimension.PRESSURE
    INTENSITY -> MetricDimension.INTENSITY
    REPS -> MetricDimension.REPS
    DURATION -> MetricDimension.DURATION
    DISTANCE -> MetricDimension.DISTANCE
    SPEED -> MetricDimension.SPEED
    INCLINE -> MetricDimension.INCLINE
    TEMPO -> MetricDimension.TEMPO
  }
}

/** Canonical unit class used to group compatible Muscle Strength Index benchmarks. */
@Serializable
enum class AnchorUnitClass {
  MASS_KG,
  PRESSURE_PSI,
  INTENSITY_DIAL,
  DURATION_S,
  DISTANCE_M,
  SPEED_MPS,
  INCLINE_PCT,
  REPS_COUNT,
}

/** Unit-less metric dimension tracked across profiles and pinned exercise tuples. */
@Serializable
enum class MetricDimension(val key: String) {
  WEIGHT("weight"),
  PRESSURE("pressure"),
  INTENSITY("intensity"),
  REPS("reps"),
  DURATION("duration"),
  DISTANCE("distance"),
  SPEED("speed"),
  INCLINE("incline"),
  TEMPO("tempo"),
  CYCLES("cycles");

  companion object {
    private val legacyAliases: Map<String, MetricDimension> = mapOf(
      "load_kg" to WEIGHT,
      "pressure_psi" to PRESSURE,
      "level" to INTENSITY,
      "duration_s" to DURATION,
      "distance_m" to DISTANCE,
      "speed_mps" to SPEED,
      "incline_pct" to INCLINE,
      "tempo_s" to TEMPO,
    )

    private val byKey: Map<String, MetricDimension> =
      entries.associateBy { it.key } + legacyAliases

    fun fromKey(key: String): MetricDimension? = byKey[key]
  }
}

/**
 * How an [Exercise]'s external + bodyweight load divides per active limb and whether L/R rep
 * split tracking is supported.
 */
@Serializable
enum class LoadMode(
  val activeLimbDivisor: Double,
  val supportsLrSplit: Boolean,
) {
  COMBINED_BILATERAL(activeLimbDivisor = 2.0, supportsLrSplit = false),
  SYMMETRIC_PER_SIDE(activeLimbDivisor = 2.0, supportsLrSplit = false),
  INDEPENDENT_PER_SIDE(activeLimbDivisor = 1.0, supportsLrSplit = true),
  WHOLE_BODY(activeLimbDivisor = 1.0, supportsLrSplit = false),
}

/** Raw user input unit configured on a [StationPreset]. */
@Serializable
enum class InputUnit {
  LB,
  KG,
  PSI,
  INTENSITY,
}

/** Display and input unit for `AnchorDimension.SPEED` (canonical storage stays SI `m/s`). */
@Serializable
enum class SpeedDisplayUnit(
  val label: String,
  val shortLabel: String,
  val isInversePace: Boolean,
) {
  MIN_PER_MILE(label = "min/mi", shortLabel = "/mi", isInversePace = true),
  MIN_PER_KM(label = "min/km", shortLabel = "/km", isInversePace = true),
  MPH(label = "mph", shortLabel = "mph", isInversePace = false),
  KMH(label = "km/h", shortLabel = "km/h", isInversePace = false);

  fun fromSpeedMps(speedMps: Double): Double = when (this) {
    MIN_PER_MILE -> SiConversions.speedMpsToPaceSecPerMile(speedMps)
    MIN_PER_KM -> SiConversions.speedMpsToPaceSecPerKm(speedMps)
    MPH -> SiConversions.speedMpsToMph(speedMps)
    KMH -> SiConversions.speedMpsToKmh(speedMps)
  }

  fun toSpeedMps(displayValue: Double): Double = when (this) {
    MIN_PER_MILE -> SiConversions.paceSecPerMileToSpeedMps(displayValue)
    MIN_PER_KM -> SiConversions.paceSecPerKmToSpeedMps(displayValue)
    MPH -> SiConversions.mphToSpeedMps(displayValue)
    KMH -> SiConversions.kmhToSpeedMps(displayValue)
  }
}

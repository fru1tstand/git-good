package me.fru1t.gitgood.core.model

import kotlinx.serialization.Serializable

/** Fine and optional large stepper increments for one [InputUnit] on a [StationPreset]. */
@Serializable
data class UnitIncrementSteps(
  val fine: Double,
  val large: Double? = null,
)

/** Modular `1 Anchor x 1 Reactive + 0..N Pinned/Tracked` profile for an [ExerciseVersion]. */
@Serializable
data class MeasurementProfile(
  val id: String = "P01",
  val name: String = "Weight × Reps",
  val anchorDimension: AnchorDimension = AnchorDimension.WEIGHT,
  val anchorUnitClass: AnchorUnitClass = AnchorUnitClass.MASS_KG,
  val reactiveDimension: ReactiveDimension = ReactiveDimension.REPS,
  val pinnedTrackedDimensions: List<MetricDimension> = emptyList(),
) {
  val isSteadyStateCardio: Boolean
    get() = id in STEADY_STATE_CARDIO_PROFILE_IDS ||
      id == "P08" ||
      (reactiveDimension == ReactiveDimension.DURATION &&
        anchorUnitClass in STEADY_STATE_CARDIO_UNIT_CLASSES)

  val isCycleConditioning: Boolean
    get() = id == "P05" ||
      (anchorUnitClass == AnchorUnitClass.DURATION_S &&
        reactiveDimension == ReactiveDimension.CYCLES)

  companion object {
    val P01 = MeasurementProfile(
      id = "P01",
      name = "Weight × Reps",
      anchorDimension = AnchorDimension.WEIGHT,
      anchorUnitClass = AnchorUnitClass.MASS_KG,
      reactiveDimension = ReactiveDimension.REPS,
    )
    val P02 = MeasurementProfile(
      id = "P02",
      name = "Weight × Duration",
      anchorDimension = AnchorDimension.WEIGHT,
      anchorUnitClass = AnchorUnitClass.MASS_KG,
      reactiveDimension = ReactiveDimension.DURATION,
    )
    val P03 = MeasurementProfile(
      id = "P03",
      name = "Weight × Distance (Tracked Duration)",
      anchorDimension = AnchorDimension.WEIGHT,
      anchorUnitClass = AnchorUnitClass.MASS_KG,
      reactiveDimension = ReactiveDimension.DISTANCE,
      pinnedTrackedDimensions = listOf(MetricDimension.DURATION),
    )
    val P04 = MeasurementProfile(
      id = "P04",
      name = "Pressure (PSI) × Reps",
      anchorDimension = AnchorDimension.PRESSURE,
      anchorUnitClass = AnchorUnitClass.PRESSURE_PSI,
      reactiveDimension = ReactiveDimension.REPS,
    )
    val P05 = MeasurementProfile(
      id = "P05",
      name = "Duration × Cycles",
      anchorDimension = AnchorDimension.DURATION,
      anchorUnitClass = AnchorUnitClass.DURATION_S,
      reactiveDimension = ReactiveDimension.CYCLES,
    )
    val P06 = MeasurementProfile(
      id = "P06",
      name = "Speed × Duration",
      anchorDimension = AnchorDimension.SPEED,
      anchorUnitClass = AnchorUnitClass.SPEED_MPS,
      reactiveDimension = ReactiveDimension.DURATION,
    )
    val P07 = MeasurementProfile(
      id = "P07",
      name = "Intensity × Duration",
      anchorDimension = AnchorDimension.INTENSITY,
      anchorUnitClass = AnchorUnitClass.INTENSITY_DIAL,
      reactiveDimension = ReactiveDimension.DURATION,
    )
    val P08 = MeasurementProfile(
      id = "P08",
      name = "Speed × Distance",
      anchorDimension = AnchorDimension.SPEED,
      anchorUnitClass = AnchorUnitClass.SPEED_MPS,
      reactiveDimension = ReactiveDimension.DISTANCE,
    )
    val P09 = MeasurementProfile(
      id = "P09",
      name = "Speed × Duration (Pinned Incline)",
      anchorDimension = AnchorDimension.SPEED,
      anchorUnitClass = AnchorUnitClass.SPEED_MPS,
      reactiveDimension = ReactiveDimension.DURATION,
      pinnedTrackedDimensions = listOf(MetricDimension.INCLINE),
    )
    val P10 = MeasurementProfile(
      id = "P10",
      name = "Distance × Duration",
      anchorDimension = AnchorDimension.DISTANCE,
      anchorUnitClass = AnchorUnitClass.DISTANCE_M,
      reactiveDimension = ReactiveDimension.DURATION,
    )
    val P11 = MeasurementProfile(
      id = "P11",
      name = "Weight × Reps (Tracked Distance)",
      anchorDimension = AnchorDimension.WEIGHT,
      anchorUnitClass = AnchorUnitClass.MASS_KG,
      reactiveDimension = ReactiveDimension.REPS,
      pinnedTrackedDimensions = listOf(MetricDimension.DISTANCE),
    )
    val P12 = MeasurementProfile(
      id = "P12",
      name = "Weight × Reps (Tracked Duration)",
      anchorDimension = AnchorDimension.WEIGHT,
      anchorUnitClass = AnchorUnitClass.MASS_KG,
      reactiveDimension = ReactiveDimension.REPS,
      pinnedTrackedDimensions = listOf(MetricDimension.DURATION),
    )

    val STANDARD_PROFILES: List<MeasurementProfile> = listOf(
      P01, P02, P03, P04, P05, P06, P07, P08, P09, P10, P11, P12,
    )

    private val STEADY_STATE_CARDIO_PROFILE_IDS = setOf("P06", "P07", "P08", "P09", "P10")
    private val STEADY_STATE_CARDIO_UNIT_CLASSES = setOf(
      AnchorUnitClass.SPEED_MPS,
      AnchorUnitClass.INTENSITY_DIAL,
      AnchorUnitClass.DISTANCE_M,
    )
    private val BY_ID = STANDARD_PROFILES.associateBy { it.id }

    fun byId(id: String): MeasurementProfile? = BY_ID[id]
  }
}

/** Hardware-only physical station rigging configuration (zero [LoadMode] or bodyweight). */
@Serializable
data class StationPreset(
  val id: String,
  val name: String,
  val pulleyRatio: Double = 1.0,
  val baseWeightSi: Double = 0.0,
  val stepsByUnit: Map<InputUnit, UnitIncrementSteps> = mapOf(
    InputUnit.LB to UnitIncrementSteps(fine = 2.5, large = 10.0),
    InputUnit.KG to UnitIncrementSteps(fine = 1.25, large = 5.0),
  ),
  val equipmentCategory: StationEquipmentCategory = StationEquipmentCategory.OTHER,
  val supportedEquipmentTypes: Set<EquipmentType> = emptySet(),
  val isHidden: Boolean = false,
) {
  fun stepsFor(unit: InputUnit): UnitIncrementSteps =
    stepsByUnit[unit] ?: stepsByUnit.values.firstOrNull() ?: UnitIncrementSteps(fine = 2.5)

  fun supportsEquipment(equipmentType: EquipmentType): Boolean =
    if (supportedEquipmentTypes.isNotEmpty()) {
      equipmentType in supportedEquipmentTypes
    } else {
      equipmentType.defaultStationCategory() == equipmentCategory
    }
}

/** Immutable station + exercise load configuration frozen onto draft and commit sets. */
@Serializable
data class StationSnapshot(
  val presetId: String? = null,
  val presetName: String? = null,
  val pulleyRatio: Double = 1.0,
  val implementCount: Int = 1,
  val loadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
  val bodyweightFraction: Double = 0.0,
  val baseWeightSi: Double = 0.0,
  val incrementStep: Double = 2.5,
  val largeIncrementStep: Double? = null,
  val inputUnit: InputUnit = InputUnit.LB,
)

/**
 * Analytical grouping of movement variants sharing a single [primaryMuscle],
 * [reactiveDimension], and default sub-region shares.
 */
@Serializable
data class ExerciseFamily(
  val id: String,
  val name: String,
  val primaryMuscle: MajorMuscleGroup,
  val reactiveDimension: ReactiveDimension,
  val defaultSubRegionShares: Map<MuscleSubRegion, Double> =
    MuscleSubRegion.defaultSharesForGroup(primaryMuscle),
)

/** Canonical exercise/variant definition in the catalog. */
@Serializable
data class Exercise(
  val uuid: String,
  val canonicalName: String,
  val catalogSlug: String? = null,
  val synonyms: List<String> = emptyList(),
  val activeVersionId: String,
  val movementVerb: MovementVerb,
  val equipmentType: EquipmentType,
  val defaultLoadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
  val bodyweightFraction: Double = 0.0,
  val fixtures: List<FixtureTag> = emptyList(),
  val isHidden: Boolean = false,
  val isUserEdited: Boolean = false,
  val setupNotes: String? = null,
  val defaultRestSeconds: Int? = 90,
  val defaultStationPresetId: String? = null,
  val createdAtUtc: Long,
  val preferredSpeedUnit: SpeedDisplayUnit? = null,
  val defaultImplementCount: Int = 1,
  val needsStationDefaultPrompt: Boolean = false,
) {
  val isBodyweightRelative: Boolean get() = bodyweightFraction > 0.0
}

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

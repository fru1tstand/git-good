package me.fru1t.gitgood.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Pure-JVM `@Serializable` DTOs and parser for `default_catalog.json` (`schemaVersion: 3`)
 * and `default_starter_plans.json` (`schemaVersion: 1`), shared across `:core:database`,
 * `:tools:sim`, and catalog validation tests.
 */
@Serializable
data class DefaultCatalogPayload(
  val schemaVersion: Int,
  val stationPresets: List<CatalogStationPresetDto>,
  val measurementProfiles: List<MeasurementProfile>,
  val exerciseFamilies: List<CatalogFamilyDto>,
  val exercises: List<CatalogExerciseDto>,
)

@Serializable
data class CatalogStationPresetDto(
  val id: String,
  val name: String,
  val pulleyRatio: Double = 1.0,
  val baseWeightSi: Double = 0.0,
  val stepsByUnit: Map<InputUnit, UnitIncrementSteps>,
  val equipmentCategory: StationEquipmentCategory = StationEquipmentCategory.OTHER,
  val supportedEquipmentTypes: Set<EquipmentType> = emptySet(),
) {
  fun toDomain(): StationPreset = StationPreset(
    id = id,
    name = name,
    pulleyRatio = pulleyRatio,
    baseWeightSi = baseWeightSi,
    stepsByUnit = stepsByUnit,
    equipmentCategory = equipmentCategory,
    supportedEquipmentTypes = supportedEquipmentTypes,
  )
}

@Serializable
data class CatalogFamilyDto(
  val id: String,
  val name: String,
  val primaryMuscle: MajorMuscleGroup,
  val reactiveDimension: ReactiveDimension,
  val defaultSubRegionShares: Map<MuscleSubRegion, Double>,
) {
  fun toDomain(): ExerciseFamily = ExerciseFamily(
    id = id,
    name = name,
    primaryMuscle = primaryMuscle,
    reactiveDimension = reactiveDimension,
    defaultSubRegionShares = defaultSubRegionShares,
  )
}

@Serializable
data class CatalogExerciseDto(
  val id: String,
  val uuid: String,
  val canonicalName: String,
  val familyId: String,
  val measurementProfileId: String,
  val equipmentType: EquipmentType,
  val defaultStationPresetId: String? = null,
  val defaultLoadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
  val bodyweightFraction: Double = 0.0,
  val fixtures: List<FixtureTag> = emptyList(),
  val movementVerb: MovementVerb,
  val muscleCredits: Map<MajorMuscleGroup, Double>,
  val subRegionOverrides: Map<MuscleSubRegion, Double>? = null,
  val setupNotes: String? = null,
  val defaultRestSeconds: Int? = 90,
  val systemicCostFactor: Double = 1.0,
  val enabledByDefault: Boolean = true,
  val aliases: List<String> = emptyList(),
  val preferredSpeedUnit: SpeedDisplayUnit? = null,
  val defaultImplementCount: Int = 1,
) {
  fun toExerciseAndVersion(
    family: ExerciseFamily,
    profile: MeasurementProfile,
    createdAtUtc: Long = 0L,
  ): Pair<Exercise, ExerciseVersion> {
    val versionId = "${uuid}_v1"
    val exercise = Exercise(
      uuid = uuid,
      canonicalName = canonicalName,
      catalogSlug = id,
      synonyms = aliases,
      activeVersionId = versionId,
      movementVerb = movementVerb,
      equipmentType = equipmentType,
      defaultLoadMode = defaultLoadMode,
      bodyweightFraction = bodyweightFraction,
      fixtures = fixtures,
      isHidden = !enabledByDefault,
      isUserEdited = false,
      setupNotes = setupNotes,
      defaultRestSeconds = defaultRestSeconds,
      defaultStationPresetId = defaultStationPresetId,
      createdAtUtc = createdAtUtc,
      preferredSpeedUnit = preferredSpeedUnit,
      defaultImplementCount = defaultImplementCount,
    )
    val subShares = mapOf(
      family.primaryMuscle to (subRegionOverrides ?: family.defaultSubRegionShares),
    )
    val version = ExerciseVersion(
      id = versionId,
      exerciseId = uuid,
      versionNum = 1,
      majorSubregionRatios = MajorSubregionRatios(
        majorWeights = muscleCredits,
        subRegionShares = subShares,
      ),
      measurementProfile = profile,
      familyId = familyId,
      systemicCostFactor = systemicCostFactor,
      createdAtUtc = createdAtUtc,
    )
    return exercise to version
  }
}

@Serializable
data class DefaultStarterPlansPayload(
  val schemaVersion: Int,
  val workouts: List<StarterWorkoutDto>,
  val rotations: List<StarterRotationDto>,
)

@Serializable
data class StarterWorkoutDto(
  val id: String,
  val name: String,
  val items: List<StarterWorkoutItemDto>,
)

@Serializable
data class StarterWorkoutItemDto(
  val itemType: TemplateItemType = TemplateItemType.EXACT_EXERCISE,
  val exerciseSlug: String? = null,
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
  val supersetGroupId: String? = null,
  val targetZone: CardioZone? = null,
)

@Serializable
data class StarterRotationDto(
  val id: String,
  val name: String,
  val perMuscleFocusOverrides: Map<MajorMuscleGroup, FocusPriority> = emptyMap(),
  val workoutIds: List<String>,
  val enabledByDefault: Boolean = true,
)

object DefaultCatalogParser {
  private val json = Json { ignoreUnknownKeys = true }

  fun parseCatalog(rawJson: String): DefaultCatalogPayload =
    json.decodeFromString<DefaultCatalogPayload>(rawJson)

  fun parseStarterPlans(rawJson: String): DefaultStarterPlansPayload =
    json.decodeFromString<DefaultStarterPlansPayload>(rawJson)
}

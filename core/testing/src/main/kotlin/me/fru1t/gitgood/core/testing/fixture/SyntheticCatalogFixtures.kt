package me.fru1t.gitgood.core.testing.fixture

import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType

internal fun buildExerciseFamily(
  id: String,
  name: String,
  primaryMuscle: MajorMuscleGroup,
  reactiveDimension: ReactiveDimension,
  defaultSubRegionShares: Map<MuscleSubRegion, Double>,
): ExerciseFamily = ExerciseFamily(
  id = id,
  name = name,
  primaryMuscle = primaryMuscle,
  reactiveDimension = reactiveDimension,
  defaultSubRegionShares = defaultSubRegionShares,
)

internal fun defaultPressRatios(): MajorSubregionRatios = MajorSubregionRatios(
  majorWeights = mapOf(
    MajorMuscleGroup.CHEST to 1.0,
    MajorMuscleGroup.SHOULDERS to 0.5,
    MajorMuscleGroup.TRICEPS to 0.5,
  ),
  subRegionShares = mapOf(
    MajorMuscleGroup.CHEST to mapOf(
      MuscleSubRegion.MID_CHEST to 0.55,
      MuscleSubRegion.UPPER_CHEST to 0.30,
      MuscleSubRegion.LOWER_CHEST to 0.15,
    ),
  ),
)

internal fun defaultLoadRepsProfile(): MeasurementProfile = MeasurementProfile(
  id = "P01",
  name = "Weight × Reps",
  anchorDimension = AnchorDimension.WEIGHT,
  anchorUnitClass = AnchorUnitClass.MASS_KG,
  reactiveDimension = ReactiveDimension.REPS,
)

internal fun buildExerciseWithVersion(
  id: String,
  canonicalName: String,
  synonyms: List<String>,
  movementVerb: MovementVerb,
  equipmentType: EquipmentType,
  defaultLoadMode: LoadMode,
  bodyweightFraction: Double,
  fixtures: List<FixtureTag>,
  isHidden: Boolean,
  familyId: String,
  versionId: String,
  versionNum: Int,
  ratios: MajorSubregionRatios,
  profile: MeasurementProfile,
  systemicCostFactor: Double,
  createdAtUtc: Long,
  defaultImplementCount: Int = 1,
): Pair<Exercise, ExerciseVersion> {
  val exercise = Exercise(
    uuid = id,
    canonicalName = canonicalName,
    synonyms = synonyms,
    activeVersionId = versionId,
    movementVerb = movementVerb,
    equipmentType = equipmentType,
    defaultLoadMode = defaultLoadMode,
    bodyweightFraction = bodyweightFraction,
    fixtures = fixtures,
    isHidden = isHidden,
    defaultRestSeconds = 120,
    createdAtUtc = createdAtUtc,
    defaultImplementCount = defaultImplementCount,
  )
  val version = ExerciseVersion(
    id = versionId,
    exerciseId = id,
    versionNum = versionNum,
    majorSubregionRatios = ratios,
    measurementProfile = profile,
    familyId = familyId,
    systemicCostFactor = systemicCostFactor,
    createdAtUtc = createdAtUtc,
  )
  return exercise to version
}

internal fun defaultTemplateItems(templateId: String): List<TemplateItem> = listOf(
  TemplateItem(
    id = "${templateId}_item_0",
    templateId = templateId,
    sortOrder = 0,
    itemType = TemplateItemType.EXACT_EXERCISE,
    exerciseId = "ex_press_1",
    targetSetCount = 3,
    reactiveGoalMin = 8,
    reactiveGoalMax = 12,
    warmupSetCount = 1,
    warmupFlags = listOf(true, false, false, false),
  ),
)

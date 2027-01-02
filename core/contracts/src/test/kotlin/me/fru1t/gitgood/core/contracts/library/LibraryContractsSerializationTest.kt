package me.fru1t.gitgood.core.contracts.library

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.model.StationPreset
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryContractsSerializationTest {

  private val json = Json

  @Test
  fun catalogAndExerciseEditorDtosRoundTrip() {
    val filter = CatalogFilter(
      query = "row",
      muscleId = MajorMuscleGroup.BACK,
      movementVerb = MovementVerb.ROW,
      equipmentType = EquipmentType.CABLE,
      familyId = "fam-row",
      showHidden = true,
    )
    assertEquals(filter, json.decodeFromString<CatalogFilter>(json.encodeToString(filter)))

    val exercise = Exercise(
      uuid = "ex-1",
      canonicalName = "Synthetic Cable Row",
      synonyms = listOf("Seated Row"),
      activeVersionId = "ev-1",
      movementVerb = MovementVerb.ROW,
      equipmentType = EquipmentType.CABLE,
      createdAtUtc = 1_700_000_000_000L,
    )
    val version = ExerciseVersion(
      id = "ev-1",
      exerciseId = "ex-1",
      versionNum = 1,
      majorSubregionRatios = MajorSubregionRatios(
        majorWeights = mapOf(MajorMuscleGroup.BACK to 1.0, MajorMuscleGroup.BICEPS to 0.5),
      ),
      measurementProfile = MeasurementProfile(
        anchorDimension = AnchorDimension.WEIGHT,
        anchorUnitClass = AnchorUnitClass.MASS_KG,
        reactiveDimension = ReactiveDimension.REPS,
      ),
      familyId = "fam-row",
      systemicCostFactor = 1.1,
      createdAtUtc = 1_700_000_000_000L,
    )
    val family = ExerciseFamily("fam-row", "Horizontal Row", MajorMuscleGroup.BACK, ReactiveDimension.REPS)

    val listItem = ExerciseListItem(
      exercise = exercise,
      activeVersion = version,
      familyName = family.name,
      totalCommitsCount = 3,
      referencedByTemplateIds = listOf("tpl-pull"),
    )
    assertEquals(listItem, json.decodeFromString<ExerciseListItem>(json.encodeToString(listItem)))

    val detail = ExerciseDetail(
      exercise = exercise,
      activeVersion = version,
      family = family,
      versions = listOf(version),
      totalCommitsCount = 3,
      commitsPerVersionId = mapOf("ev-1" to 3),
      referencedByTemplateIds = listOf("tpl-pull"),
    )
    assertEquals(detail, json.decodeFromString<ExerciseDetail>(json.encodeToString(detail)))

    val draft = ExerciseEditDraft(
      exerciseId = "ex-1",
      canonicalName = "Synthetic Cable Row",
      movementVerb = MovementVerb.ROW,
      equipmentType = EquipmentType.CABLE,
      familyId = "fam-row",
      majorSubregionRatios = version.majorSubregionRatios,
      measurementProfile = version.measurementProfile,
      systemicCostFactor = 1.1,
    )
    val assist = ExerciseAssistResult(
      matchingLocalDuplicates = listOf(listItem),
      suggestedDraft = draft,
      rationale = "Matched existing horizontal row variant",
    )
    assertEquals(assist, json.decodeFromString<ExerciseAssistResult>(json.encodeToString(assist)))
  }

  @Test
  fun consolidationActionsAndMergeDtosRoundTrip() {
    val actions: List<ConsolidationAction> = listOf(
      ConsolidationAction.Ignore("ex-1", "Barbell Row"),
      ConsolidationAction.RenameMine("ex-1", "Barbell Bent-Over Row"),
      ConsolidationAction.BatchRenameFamily("fam-row", mapOf("ex-1" to "Cable Row (Seated)")),
    )
    for (action in actions) {
      val encoded = json.encodeToString<ConsolidationAction>(action)
      assertEquals(action, json.decodeFromString<ConsolidationAction>(encoded))
    }

    val mergePreview = MergePreview(
      sourceExerciseId = "ex-old",
      sourceName = "Old Row",
      targetExerciseId = "ex-new",
      targetName = "Canonical Row",
      historicalSetCount = 24,
      affectedTemplateCount = 2,
      reactiveCompatible = true,
      anchorUnitClassCompatible = false,
      calibrationResetWarning = true,
      blockingReason = null,
    )
    assertEquals(mergePreview, json.decodeFromString<MergePreview>(json.encodeToString(mergePreview)))

    val receipt = ExerciseSaveReceipt(
      exerciseId = "ex-1",
      versionId = "ev-2",
      versionNum = 2,
      createdNewVersion = true,
      calibrationCarriedOver = true,
      appliedMidWorkoutFutureOnly = true,
    )
    assertEquals(receipt, json.decodeFromString<ExerciseSaveReceipt>(json.encodeToString(receipt)))

    val usage = StationPresetUsage(
      presetId = "preset_dumbbell",
      loggedSetCount = 4,
      defaultExerciseIds = listOf("ex-1"),
      defaultExerciseNames = listOf("Dumbbell Curl"),
      templateOverrideRefs = listOf(StationTemplateRef("tpl-1", "Upper A")),
    )
    assertEquals(usage, json.decodeFromString<StationPresetUsage>(json.encodeToString(usage)))

    val savePreset = SaveStationPresetResult(
      preset = StationPreset(
        id = "preset_dumbbell",
        name = "Dumbbell",
        equipmentCategory = StationEquipmentCategory.DUMBBELLS,
        supportedEquipmentTypes = setOf(EquipmentType.DUMBBELL),
      ),
      outcome = SaveStationPresetOutcome.RESTORED_HIDDEN,
    )
    assertEquals(savePreset, json.decodeFromString<SaveStationPresetResult>(json.encodeToString(savePreset)))
  }
}

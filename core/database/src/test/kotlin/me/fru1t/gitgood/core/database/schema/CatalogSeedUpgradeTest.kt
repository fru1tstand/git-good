package me.fru1t.gitgood.core.database.schema

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.entity.AppMetadataEntity
import me.fru1t.gitgood.core.database.entity.StationPresetEntity
import me.fru1t.gitgood.core.database.entity.TemplateItemEntity
import me.fru1t.gitgood.core.database.entity.WorkoutTemplateEntity
import me.fru1t.gitgood.core.database.seedloader.CatalogSeedLoader
import me.fru1t.gitgood.core.model.CatalogExerciseDto
import me.fru1t.gitgood.core.model.CatalogFamilyDto
import me.fru1t.gitgood.core.model.CatalogStationPresetDto
import me.fru1t.gitgood.core.model.DefaultCatalogPayload
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.UnitIncrementSteps
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CatalogSeedUpgradeTest {
  private lateinit var db: GitGoodDatabase
  private lateinit var seedLoader: CatalogSeedLoader
  private val json = Json { encodeDefaults = true }

  @Before
  fun setup() {
    db = GitGoodDatabaseTestHelper.createInMemoryDb()
    seedLoader = CatalogSeedLoader(
      db = db,
      catalogDao = db.catalogDao(),
      planningDao = db.planningDao(),
      clockProvider = FakeClockProvider(),
      dispatcherProvider = FakeDispatcherProvider(),
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun catalogUpgradePreservesHiddenPresetsRemapsLegacyIdsAndPreservesClearedDefaults() = runBlocking {
    val catalogDao = db.catalogDao()
    val planningDao = db.planningDao()

    // Simulate pre-v3 database state: legacy presets, hidden preset, user-edited exercise, flagged exercise, template supersets.
    catalogDao.upsertStationPresets(
      listOf(
        StationPresetEntity(
          id = "preset_dumbbell_pair",
          name = "Dumbbell Pair",
          pulleyRatio = 1.0,
          baseWeightSi = 0.0,
          stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(2.5, 5.0)),
          equipmentCategory = StationEquipmentCategory.DUMBBELLS,
          supportedEquipmentTypes = setOf(EquipmentType.DUMBBELL),
          isHidden = false,
        ),
        StationPresetEntity(
          id = "preset_barbell_standard",
          name = "Barbell Standard",
          pulleyRatio = 1.0,
          baseWeightSi = 0.0,
          stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(5.0, 50.0)),
          equipmentCategory = StationEquipmentCategory.BARBELLS,
          supportedEquipmentTypes = setOf(EquipmentType.BARBELL),
          isHidden = true,
        ),
      ),
    )
    catalogDao.upsertFamily(GitGoodDatabaseTestHelper.family("fam_press"))
    catalogDao.upsertExerciseAndVersion(
      GitGoodDatabaseTestHelper.exercise("ex_edited", "Custom DB Press", defaultPresetId = "preset_dumbbell_pair")
        .copy(isUserEdited = true),
      GitGoodDatabaseTestHelper.version("ex_edited", 1, "fam_press"),
    )
    catalogDao.upsertExerciseAndVersion(
      GitGoodDatabaseTestHelper.exercise("ex_flagged", "Flagged DB Curl", defaultPresetId = null)
        .copy(isUserEdited = false, needsStationDefaultPrompt = true),
      GitGoodDatabaseTestHelper.version("ex_flagged", 1, "fam_press"),
    )
    planningDao.replaceTemplateAndItems(
      WorkoutTemplateEntity("tpl_1", "Upper", 1L, 1L),
      listOf(
        TemplateItemEntity(
          id = "ti_1", templateId = "tpl_1", sortOrder = 0, itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = "ex_edited", slotMajorMuscleId = null, slotSubRegionId = null, slotMovementVerb = null,
          customSectionTitle = null, targetSetCount = 3, reactiveGoalMin = 8, reactiveGoalMax = 12,
          warmupSetCount = 0, warmupFlags = emptyList(), restSecondsOverride = null, supersetGroupId = "SS1",
          stationPresetOverrideId = "preset_dumbbell_pair",
        ),
      ),
    )
    catalogDao.upsertMetadata(AppMetadataEntity("applied_catalog_version", "2"))
    catalogDao.upsertMetadata(AppMetadataEntity("starter_plans_seeded", "true"))

    val v3Payload = DefaultCatalogPayload(
      schemaVersion = 3,
      stationPresets = listOf(
        CatalogStationPresetDto(
          id = "preset_barbell_standard",
          name = "Barbell Standard",
          stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(5.0, 50.0)),
          equipmentCategory = StationEquipmentCategory.BARBELLS,
          supportedEquipmentTypes = setOf(EquipmentType.BARBELL),
        ),
        CatalogStationPresetDto(
          id = "preset_dumbbell",
          name = "Dumbbell",
          stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(2.5, 5.0)),
          equipmentCategory = StationEquipmentCategory.DUMBBELLS,
          supportedEquipmentTypes = setOf(EquipmentType.DUMBBELL),
        ),
      ),
      measurementProfiles = listOf(MeasurementProfile.P01),
      exerciseFamilies = listOf(
        CatalogFamilyDto(
          id = "fam_press",
          name = "Chest Press",
          primaryMuscle = MajorMuscleGroup.CHEST,
          reactiveDimension = ReactiveDimension.REPS,
          defaultSubRegionShares = MuscleSubRegion.defaultSharesForGroup(MajorMuscleGroup.CHEST),
        ),
      ),
      exercises = listOf(
        CatalogExerciseDto(
          id = "ex_edited_slug", uuid = "ex_edited", canonicalName = "DB Press",
          familyId = "fam_press", measurementProfileId = "P01", equipmentType = EquipmentType.DUMBBELL,
          defaultStationPresetId = "preset_dumbbell", defaultLoadMode = LoadMode.SYMMETRIC_PER_SIDE,
          movementVerb = MovementVerb.PRESS, muscleCredits = mapOf(MajorMuscleGroup.CHEST to 1.0),
          defaultImplementCount = 2,
        ),
        CatalogExerciseDto(
          id = "ex_flagged_slug", uuid = "ex_flagged", canonicalName = "Flagged DB Curl",
          familyId = "fam_press", measurementProfileId = "P01", equipmentType = EquipmentType.DUMBBELL,
          defaultStationPresetId = "preset_dumbbell", defaultLoadMode = LoadMode.INDEPENDENT_PER_SIDE,
          movementVerb = MovementVerb.CURL, muscleCredits = mapOf(MajorMuscleGroup.CHEST to 1.0),
          defaultImplementCount = 2,
        ),
      ),
    )

    seedLoader.seedFromJson(json.encodeToString(v3Payload))

    // 1. Existing isHidden on preset_barbell_standard is preserved.
    assertTrue(catalogDao.getAllStationPresets().first { it.id == "preset_barbell_standard" }.isHidden)
    // 2. Legacy preset deleted; user-edited exercise & template override remapped to preset_dumbbell + implement=2.
    assertNull(catalogDao.getAllStationPresets().firstOrNull { it.id == "preset_dumbbell_pair" })
    val editedAfter = catalogDao.getExerciseById("ex_edited")!!
    assertEquals("preset_dumbbell", editedAfter.defaultStationPresetId)
    assertEquals(2, editedAfter.defaultImplementCount)
    val itemAfter = planningDao.getItemsForTemplate("tpl_1").single()
    assertEquals("preset_dumbbell", itemAfter.stationPresetOverrideId)
    assertNull(itemAfter.supersetGroupId)

    // 3. Flagged exercise preserves cleared defaultStationPresetId and needsStationDefaultPrompt while getting defaultImplementCount=2.
    val flaggedAfter = catalogDao.getExerciseById("ex_flagged")!!
    assertNull(flaggedAfter.defaultStationPresetId)
    assertTrue(flaggedAfter.needsStationDefaultPrompt)
    assertEquals(2, flaggedAfter.defaultImplementCount)

    // 4. Even when appliedVersion >= schemaVersion, missing starter_supersets_cleared_v1 clears template supersets once.
    planningDao.replaceTemplateAndItems(
      WorkoutTemplateEntity("tpl_2", "Lower", 1L, 1L),
      listOf(
        TemplateItemEntity(
          id = "ti_2", templateId = "tpl_2", sortOrder = 0, itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = "ex_edited", slotMajorMuscleId = null, slotSubRegionId = null, slotMovementVerb = null,
          customSectionTitle = null, targetSetCount = 3, reactiveGoalMin = 8, reactiveGoalMax = 12,
          warmupSetCount = 0, warmupFlags = emptyList(), restSecondsOverride = null, supersetGroupId = "SS2",
        ),
      ),
    )
    seedLoader.seedFromJson(json.encodeToString(v3Payload))
    assertEquals("SS2", planningDao.getItemsForTemplate("tpl_2").single().supersetGroupId)
  }
}

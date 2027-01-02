package me.fru1t.gitgood.core.database.schema

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.entity.DraftEntity
import me.fru1t.gitgood.core.database.entity.DraftExerciseEntity
import me.fru1t.gitgood.core.database.entity.DraftSectionEntity
import me.fru1t.gitgood.core.database.entity.DraftSetEntity
import me.fru1t.gitgood.core.database.entity.ExerciseCalibrationEntity
import me.fru1t.gitgood.core.database.entity.ExerciseMuscleScaleEntity
import me.fru1t.gitgood.core.database.entity.MuscleStrengthIndexEntity
import me.fru1t.gitgood.core.database.entity.StationPresetEntity
import me.fru1t.gitgood.core.database.entity.TemplateItemEntity
import me.fru1t.gitgood.core.database.entity.WorkoutTemplateEntity
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.commit
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.commitExercise
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.commitSet
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.section
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.segment
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.telemetry
import me.fru1t.gitgood.core.database.seedloader.CatalogSeedLoader
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CatalogExerciseDto
import me.fru1t.gitgood.core.model.CatalogFamilyDto
import me.fru1t.gitgood.core.model.CatalogStationPresetDto
import me.fru1t.gitgood.core.model.DefaultCatalogPayload
import me.fru1t.gitgood.core.model.DefaultStarterPlansPayload
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StarterRotationDto
import me.fru1t.gitgood.core.model.StarterWorkoutDto
import me.fru1t.gitgood.core.model.StarterWorkoutItemDto
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.UnitIncrementSteps
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CatalogAndSeedLoaderSchemaTest {
  private lateinit var db: GitGoodDatabase
  private lateinit var seedLoader: CatalogSeedLoader
  private lateinit var clock: FakeClockProvider
  private val json = Json { encodeDefaults = true }

  @Before
  fun setup() {
    db = GitGoodDatabaseTestHelper.createInMemoryDb()
    clock = FakeClockProvider()
    seedLoader = CatalogSeedLoader(
      db = db,
      catalogDao = db.catalogDao(),
      planningDao = db.planningDao(),
      clockProvider = clock,
      dispatcherProvider = FakeDispatcherProvider(),
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun catalogSeedLoaderIsIdempotentRefreshesNonEditedAndPreservesUserEdits() = runBlocking {
    val basePayload = DefaultCatalogPayload(
      schemaVersion = 2,
      stationPresets = listOf(
        CatalogStationPresetDto(
          id = "preset_cable",
          name = "Dual Cable",
          pulleyRatio = 0.5,
          baseWeightSi = 0.0,
          stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(2.5, 10.0)),
          equipmentCategory = StationEquipmentCategory.CABLES,
          supportedEquipmentTypes = setOf(EquipmentType.CABLE),
        ),
      ),
      measurementProfiles = listOf(MeasurementProfile.P01),
      exerciseFamilies = listOf(
        CatalogFamilyDto(
          id = "fam_1",
          name = "Chest Press",
          primaryMuscle = MajorMuscleGroup.CHEST,
          reactiveDimension = ReactiveDimension.REPS,
          defaultSubRegionShares = MuscleSubRegion.defaultSharesForGroup(MajorMuscleGroup.CHEST),
        ),
      ),
      exercises = listOf(
        CatalogExerciseDto(
          id = "ex_bench_slug", uuid = "ex_bench", canonicalName = "Barbell Bench Press",
          familyId = "fam_1", measurementProfileId = "P01", equipmentType = EquipmentType.BARBELL,
          defaultStationPresetId = "preset_cable", defaultLoadMode = LoadMode.COMBINED_BILATERAL,
          fixtures = listOf(FixtureTag.FLAT_BENCH), movementVerb = MovementVerb.PRESS,
          muscleCredits = mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.5),
          defaultRestSeconds = 180, systemicCostFactor = 1.2, enabledByDefault = true,
          aliases = listOf("Flat Bench"),
        ),
        CatalogExerciseDto(
          id = "ex_db_slug", uuid = "ex_db", canonicalName = "Dumbbell Bench Press",
          familyId = "fam_1", measurementProfileId = "P01", equipmentType = EquipmentType.DUMBBELL,
          defaultLoadMode = LoadMode.SYMMETRIC_PER_SIDE, fixtures = listOf(FixtureTag.FLAT_BENCH),
          movementVerb = MovementVerb.PRESS, muscleCredits = mapOf(MajorMuscleGroup.CHEST to 1.0),
          defaultRestSeconds = 120, systemicCostFactor = 1.1, enabledByDefault = true,
        ),
      ),
    )
    val starterPlans = DefaultStarterPlansPayload(
      schemaVersion = 1,
      workouts = listOf(
        StarterWorkoutDto(
          id = "wkt_1", name = "Upper A",
          items = listOf(StarterWorkoutItemDto(exerciseSlug = "ex_bench_slug", targetSetCount = 3, reactiveGoalMin = 6, reactiveGoalMax = 8, warmupSetCount = 1)),
        ),
      ),
      rotations = listOf(StarterRotationDto(id = "rot_1", name = "Starter Rotation", workoutIds = listOf("wkt_1"))),
    )

    val firstResult = seedLoader.seedFromJson(
      json.encodeToString(basePayload),
      json.encodeToString(starterPlans),
    )
    assertTrue(firstResult.loaded)
    assertEquals(1, firstResult.stationPresetsInserted)
    assertEquals(1, firstResult.familiesInserted)
    assertEquals(2, firstResult.exercisesInserted)
    assertEquals(1, firstResult.starterWorkoutsInserted)
    assertEquals(1, firstResult.starterRotationsInserted)

    // User edits ex_bench (isUserEdited = true), leaves ex_db untouched (isUserEdited = false).
    val catalogDao = db.catalogDao()
    val existingEdited = catalogDao.getExerciseById("ex_bench")!!
    catalogDao.upsertExercise(
      existingEdited.copy(canonicalName = "My Custom Bench", setupNotes = "Pin 4", isUserEdited = true),
    )

    // Same version re-run is a fast no-op.
    val secondResult = seedLoader.seedFromJson(
      json.encodeToString(basePayload),
      json.encodeToString(starterPlans),
    )
    assertTrue(secondResult.loaded)
    assertEquals(0, secondResult.exercisesInserted)
    assertEquals(0, secondResult.starterWorkoutsInserted)

    // Version bump to schemaVersion = 3 refreshes non-user-edited ex_db without touching ex_bench or versions FK.
    val upgradedPayload = basePayload.copy(
      schemaVersion = 3,
      exercises = basePayload.exercises.map {
        when (it.uuid) {
          "ex_bench" -> it.copy(canonicalName = "Renamed Upstream Bench")
          "ex_db" -> it.copy(canonicalName = "Flat Dumbbell Press", aliases = listOf("DB Bench"))
          else -> it
        }
      },
    )
    val upgradeResult = seedLoader.seedFromJson(json.encodeToString(upgradedPayload))
    assertTrue(upgradeResult.loaded)
    assertEquals(0, upgradeResult.exercisesInserted)

    val benchAfter = catalogDao.getExerciseById("ex_bench")!!
    assertEquals("My Custom Bench", benchAfter.canonicalName)
    assertEquals("Pin 4", benchAfter.setupNotes)
    assertEquals(1, catalogDao.getVersionsForExercise("ex_bench").size)

    val dbAfter = catalogDao.getExerciseById("ex_db")!!
    assertEquals("Flat Dumbbell Press", dbAfter.canonicalName)
    assertEquals(listOf("DB Bench"), dbAfter.synonyms)
    assertEquals(1, catalogDao.getVersionsForExercise("ex_db").size)
  }

  @Test
  fun seedFromAssetsIfPresentReturnsNotLoadedWhenMissing() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val result = seedLoader.seedFromAssetsIfPresent(context, "catalog/nonexistent_seed.json")
    assertFalse(result.loaded)
  }

  @Test
  fun deletingStationPresetSetsExerciseDefaultPresetIdNull() = runBlocking {
    val catalogDao = db.catalogDao()
    catalogDao.upsertStationPreset(
      StationPresetEntity(
        id = "p_1",
        name = "Cable",
        pulleyRatio = 0.5,
        baseWeightSi = 0.0,
        stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(2.5)),
        equipmentCategory = StationEquipmentCategory.CABLES,
        supportedEquipmentTypes = setOf(EquipmentType.CABLE),
      ),
    )
    catalogDao.upsertExercise(GitGoodDatabaseTestHelper.exercise(uuid = "ex_p", defaultPresetId = "p_1"))

    catalogDao.deleteStationPresetById("p_1")

    val loaded = catalogDao.getExerciseById("ex_p")
    assertNotNull(loaded)
    assertNull(loaded!!.defaultStationPresetId)
  }

  @Test
  fun migrateExerciseReferencesUpdatesAllReferencingTables() = runBlocking {
    val catalogDao = db.catalogDao()
    val planningDao = db.planningDao()
    val draftDao = db.draftDao()
    val commitDao = db.commitDao()
    val cacheDao = db.calibrationCacheDao()
    val date = LocalDate.of(2026, 1, 15)

    catalogDao.upsertFamily(GitGoodDatabaseTestHelper.family("fam_p"))
    catalogDao.upsertExerciseAndVersion(
      GitGoodDatabaseTestHelper.exercise("ex_src"),
      GitGoodDatabaseTestHelper.version("ex_src", 1, "fam_p"),
    )
    catalogDao.upsertExerciseAndVersion(
      GitGoodDatabaseTestHelper.exercise("ex_dst"),
      GitGoodDatabaseTestHelper.version("ex_dst", 1, "fam_p"),
    )

    planningDao.replaceTemplateAndItems(
      WorkoutTemplateEntity("tpl_1", "Push", 1L, 1L),
      listOf(
        TemplateItemEntity(
          id = "ti_1", templateId = "tpl_1", sortOrder = 0, itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = "ex_src", slotMajorMuscleId = null, slotSubRegionId = null, slotMovementVerb = null,
          customSectionTitle = null, targetSetCount = 3, reactiveGoalMin = 8, reactiveGoalMax = 12,
          warmupSetCount = 0, warmupFlags = emptyList(), restSecondsOverride = null, supersetGroupId = null,
        ),
      ),
    )

    draftDao.replaceActiveDraftTree(
      draft = DraftEntity("dr_1", DraftState.ACTIVE, OriginType.BLANK, date, null, null, null, 7, 1L, 1L, null, 0L),
      sections = listOf(DraftSectionEntity("ds_1", "dr_1", 0, false)),
      exercises = listOf(
        DraftExerciseEntity("de_1", "ds_1", "ex_src", "ex_src_v1", 0, null, null, StationSnapshot(), null, false, null, null),
      ),
      sets = listOf(
        DraftSetEntity("dset_1", "de_1", 0, "ex_src_v1", "", emptyMap(), 80.0, 8, null, null, false, null, false, null, null, StationSnapshot(), null, SetAttributes(), false, false, 0),
      ),
    )

    commitDao.upsertCommitAggregateTree(
      commit = commit("c_m", date, 1L),
      segments = listOf(segment("seg_m", "c_m")),
      sections = listOf(section("sec_m", "seg_m")),
      exercises = listOf(commitExercise("ce_m", "sec_m", exerciseId = "ex_src")),
      sets = listOf(commitSet("cset_m", "ce_m", exerciseVersionId = "ex_src_v1")),
    )
    commitDao.insertPredictionTelemetry(telemetry("tel_m", "cset_m", exerciseId = "ex_src"))

    // Seed overlapping target calibration + non-overlapping source calibration to verify collision safety.
    cacheDao.upsertCalibrationState(
      calibrations = listOf(
        ExerciseCalibrationEntity("ex_dst", "", 0.03, 5, 1L),
        ExerciseCalibrationEntity("ex_src", "", 0.04, 2, 1L),
        ExerciseCalibrationEntity("ex_src", "distance=10", 0.05, 1, 1L),
      ),
      scales = listOf(
        ExerciseMuscleScaleEntity("ex_src", "distance=10", MajorMuscleGroup.CHEST, 1.1, 1L),
      ),
      indices = listOf(
        MuscleStrengthIndexEntity(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG, "ex_src", 100.0, false, 1L),
      ),
    )

    catalogDao.migrateExerciseReferences(
      sourceExerciseId = "ex_src",
      targetExerciseId = "ex_dst",
      targetActiveVersionId = "ex_dst_v1",
    )

    assertEquals("ex_dst", planningDao.getItemsForTemplate("tpl_1").single().exerciseId)
    assertEquals("ex_dst", draftDao.getExercisesForDraft("dr_1").single().exerciseId)
    assertEquals("ex_dst_v1", draftDao.getSetsForDraft("dr_1").single().exerciseVersionId)
    assertEquals("ex_dst", commitDao.getExercisesForSectionIds(listOf("sec_m")).single().exerciseId)
    assertEquals("ex_dst_v1", commitDao.getSetsForExerciseIds(listOf("ce_m")).single().exerciseVersionId)
    assertEquals("ex_dst", commitDao.getTelemetryById("tel_m")!!.exerciseId)
    assertEquals("ex_dst", cacheDao.getMuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG)!!.referenceExerciseId)
    assertEquals(0.03, cacheDao.getExerciseCalibration("ex_dst", "")!!.ke, 1e-9)
    assertEquals(0.05, cacheDao.getExerciseCalibration("ex_dst", "distance=10")!!.ke, 1e-9)
    assertNull(cacheDao.getExerciseCalibration("ex_src", ""))
  }
}

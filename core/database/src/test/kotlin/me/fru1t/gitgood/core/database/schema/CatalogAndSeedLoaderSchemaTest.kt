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
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.syntheticProfile
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.syntheticRatios
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.telemetry
import me.fru1t.gitgood.core.database.seedloader.CatalogSeedLoader
import me.fru1t.gitgood.core.database.seedloader.SeedCatalogPayload
import me.fru1t.gitgood.core.database.seedloader.SeedExerciseEntry
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateItemType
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

  @Before
  fun setup() {
    db = GitGoodDatabaseTestHelper.createInMemoryDb()
    clock = FakeClockProvider()
    seedLoader = CatalogSeedLoader(
      db = db,
      catalogDao = db.catalogDao(),
      clockProvider = clock,
      dispatcherProvider = FakeDispatcherProvider(),
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun catalogSeedLoaderIsIdempotentAndPreservesUserEdits() = runBlocking {
    val payload = SeedCatalogPayload(
      catalogVersion = 1,
      stationPresets = listOf(
        StationPreset(id = "preset_cable", name = "Dual Cable", pulleyRatio = 0.5, loadMode = LoadMode.TOTAL),
      ),
      families = listOf(
        ExerciseFamily(id = "fam_1", name = "Chest Press", reactiveDimension = ReactiveDimension.REPS),
      ),
      exercises = listOf(
        SeedExerciseEntry(
          uuid = "ex_bench",
          canonicalName = "Barbell Bench Press",
          synonyms = listOf("Flat Bench"),
          familyId = "fam_1",
          movementVerb = MovementVerb.PRESS,
          equipmentType = EquipmentType.BARBELL,
          defaultRestSeconds = 180,
          defaultStationPresetId = "preset_cable",
          systemicCostFactor = 1.2,
          measurementProfile = syntheticProfile(),
          majorSubregionRatios = syntheticRatios(),
        ),
      ),
    )
    val rawJson = Json.encodeToString(payload)

    val firstResult = seedLoader.seedFromJson(rawJson)
    assertTrue(firstResult.loaded)
    assertEquals(1, firstResult.stationPresetsInserted)
    assertEquals(1, firstResult.familiesInserted)
    assertEquals(1, firstResult.exercisesInserted)

    // User edits canonical name & setupNotes; second seed run must NOT overwrite them.
    val catalogDao = db.catalogDao()
    val existing = catalogDao.getExerciseById("ex_bench")!!
    catalogDao.upsertExercise(existing.copy(canonicalName = "My Custom Bench", setupNotes = "Pin 4"))

    val secondResult = seedLoader.seedFromJson(rawJson)
    assertTrue(secondResult.loaded)
    assertEquals(0, secondResult.stationPresetsInserted)
    assertEquals(0, secondResult.familiesInserted)
    assertEquals(0, secondResult.exercisesInserted)

    val afterSecond = catalogDao.getExerciseById("ex_bench")!!
    assertEquals("My Custom Bench", afterSecond.canonicalName)
    assertEquals("Pin 4", afterSecond.setupNotes)
    assertEquals("ex_bench_v1", afterSecond.activeVersionId)
    assertEquals(1, catalogDao.getVersionsForExercise("ex_bench").size)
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
      StationPresetEntity("p_1", "Cable", 0.5, LoadMode.TOTAL, 0.0, 2.5, InputUnit.LB),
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
          id = "ti_1",
          templateId = "tpl_1",
          sortOrder = 0,
          itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = "ex_src",
          slotMajorMuscleId = null,
          slotSubRegionId = null,
          slotMovementVerb = null,
          customSectionTitle = null,
          targetSetCount = 3,
          reactiveGoalMin = 8,
          reactiveGoalMax = 12,
          warmupSetCount = 0,
          warmupFlags = emptyList(),
          restSecondsOverride = null,
          supersetGroupId = null,
        ),
      ),
    )

    draftDao.replaceActiveDraftTree(
      draft = DraftEntity("dr_1", DraftState.ACTIVE, OriginType.BLANK, date, null, null, null, 7, 1L, 1L, null, 0L),
      sections = listOf(DraftSectionEntity("ds_1", "dr_1", 0, false)),
      exercises = listOf(
        DraftExerciseEntity("de_1", "ds_1", "ex_src", "ex_src_v1", 0, null, null, StationSnapshot(), false, null, null),
      ),
      sets = listOf(
        DraftSetEntity("dset_1", "de_1", 0, "ex_src_v1", "", emptyMap(), 80.0, 8, null, null, false, null, false, null, null, StationSnapshot(), SetAttributes(), false, false, 0, null),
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
        ExerciseCalibrationEntity("ex_src", "distance_m=10", 0.05, 1, 1L),
      ),
      scales = listOf(
        ExerciseMuscleScaleEntity("ex_src", "distance_m=10", MajorMuscleGroup.CHEST, 1.1, 1L),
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
    assertEquals(0.05, cacheDao.getExerciseCalibration("ex_dst", "distance_m=10")!!.ke, 1e-9)
    assertNull(cacheDao.getExerciseCalibration("ex_src", ""))
  }
}

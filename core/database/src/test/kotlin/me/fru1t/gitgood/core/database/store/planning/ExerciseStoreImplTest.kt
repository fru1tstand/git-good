package me.fru1t.gitgood.core.database.store.planning

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.StationTemplateRef
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.entity.TemplateItemEntity
import me.fru1t.gitgood.core.database.entity.WorkoutTemplateEntity
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.model.StationPreset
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
class ExerciseStoreImplTest {
  private lateinit var db: GitGoodDatabase
  private lateinit var store: ExerciseStoreImpl

  @Before
  fun setUp() {
    db = GitGoodDatabaseTestHelper.createInMemoryDb()
    val clock = FakeClockProvider(initialUtcMillis = 1_768_478_400_000L)
    store = ExerciseStoreImpl(db.catalogDao(), clock, FakeDispatcherProvider())
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun crudTwoPathFilteringAndBulkHiddenWorkCorrectly() = runBlocking {
    val pressFamily = store.createFamily("Horizontal Press", MajorMuscleGroup.CHEST, ReactiveDimension.REPS)
    val rowFamily = store.createFamily("Horizontal Row", MajorMuscleGroup.BACK, ReactiveDimension.REPS)
    assertEquals(2, store.observeFamilies().first().size)

    val bench = syntheticExercise(
      uuid = "ex_bench",
      name = "Barbell Bench Press",
      synonyms = listOf("Flat Bench"),
      verb = MovementVerb.PRESS,
      equipment = EquipmentType.BARBELL,
    )
    val benchV1 = syntheticVersion(
      id = "ex_bench_v1",
      exerciseId = "ex_bench",
      versionNum = 1,
      familyId = pressFamily.id,
      muscles = mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.5),
    )
    val benchV2 = syntheticVersion(
      id = "ex_bench_v2",
      exerciseId = "ex_bench",
      versionNum = 2,
      familyId = pressFamily.id,
      muscles = mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.25),
    )
    val row = syntheticExercise(
      uuid = "ex_row",
      name = "Cable Seated Row",
      synonyms = listOf("Low Row"),
      verb = MovementVerb.ROW,
      equipment = EquipmentType.CABLE,
      isHidden = true,
    )
    val rowV1 = syntheticVersion(
      id = "ex_row_v1",
      exerciseId = "ex_row",
      versionNum = 1,
      familyId = rowFamily.id,
      muscles = mapOf(MajorMuscleGroup.BACK to 1.0, MajorMuscleGroup.BICEPS to 0.5),
    )

    store.upsertExerciseAndVersion(bench.copy(activeVersionId = benchV1.id), benchV1)
    store.upsertExerciseAndVersion(bench.copy(activeVersionId = benchV2.id), benchV2)
    store.upsertExerciseAndVersion(row, rowV1)

    val visible = store.observeCatalog(CatalogFilter()).first()
    assertEquals(listOf("ex_bench"), visible.map { it.exercise.uuid })
    assertEquals("ex_bench_v2", visible.single().activeVersion.id)

    val allCatalog = store.observeCatalog(CatalogFilter(showHidden = true)).first()
    assertEquals(listOf("ex_bench", "ex_row"), allCatalog.map { it.exercise.uuid })

    assertEquals(
      listOf("ex_row"),
      store.observeCatalog(
        CatalogFilter(
          muscleId = MajorMuscleGroup.BACK,
          movementVerb = MovementVerb.ROW,
          equipmentType = EquipmentType.CABLE,
          familyId = rowFamily.id,
          query = "low row",
          showHidden = true,
        ),
      ).first().map { it.exercise.uuid },
    )
    assertEquals(
      listOf("ex_bench"),
      store.observeCatalog(CatalogFilter(query = "flat")).first().map { it.exercise.uuid },
    )

    store.bulkSetHidden(setOf("ex_row"), hidden = false)
    store.bulkSetHidden(setOf("ex_bench"), hidden = true)
    assertEquals(listOf("ex_row"), store.observeCatalog(CatalogFilter()).first().map { it.exercise.uuid })

    val detail = store.getExerciseWithVersions("ex_bench")!!
    assertEquals(2, detail.versions.size)
    assertEquals("ex_bench_v2", detail.activeVersion.id)
    assertEquals(pressFamily.id, detail.family.id)
    assertEquals(2, store.getAllExercises().size)

    val dupes = store.findLocalDuplicates("Flat Bench", setOf(MajorMuscleGroup.CHEST))
    assertEquals(listOf("ex_bench"), dupes.map { it.exercise.uuid })
    assertTrue(store.findLocalDuplicates("Flat Bench", setOf(MajorMuscleGroup.LEGS)).isEmpty())

    store.dismissConsolidation("ex_bench", "Bench Press")
    assertEquals(setOf("ex_bench"), store.observeConsolidationDismissals().first())

    store.deleteExercise("ex_bench")
    assertNull(store.getExerciseWithVersions("ex_bench"))
    assertTrue(store.observeConsolidationDismissals().first().isEmpty())
  }

  @Test
  fun stationPresetDeleteSetsExerciseDefaultPresetIdNull() = runBlocking {
    val family = store.createFamily("Press", MajorMuscleGroup.CHEST, ReactiveDimension.REPS)
    val preset = StationPreset(
      id = "preset_cable",
      name = "Cable Tower",
      pulleyRatio = 0.5,
      baseWeightSi = 0.0,
      stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(5.0, 20.0)),
      equipmentCategory = StationEquipmentCategory.CABLES,
      supportedEquipmentTypes = setOf(EquipmentType.CABLE),
    )
    store.upsertStationPreset(preset)
    assertEquals(listOf(preset), store.observeStationPresets().first())

    val ex = syntheticExercise(
      uuid = "ex_cable_press",
      name = "Cable Chest Press",
      defaultStationPresetId = preset.id,
    )
    val ver = syntheticVersion(
      id = "ex_cable_press_v1",
      exerciseId = ex.uuid,
      versionNum = 1,
      familyId = family.id,
    )
    store.upsertExerciseAndVersion(ex, ver)

    store.deleteStationPreset(preset.id)

    assertTrue(store.observeStationPresets().first().isEmpty())
    val loaded = store.getExerciseWithVersions(ex.uuid)
    assertNotNull(loaded)
    assertNull(loaded!!.exercise.defaultStationPresetId)
  }

  @Test
  fun stationPresetUsageHideUnhideAndDeleteClearDefaultsAndFlagPrompts() = runBlocking {
    val family = store.createFamily("Press", MajorMuscleGroup.CHEST, ReactiveDimension.REPS)
    val cablePreset = StationPreset(
      id = "preset_cable",
      name = "Cable Tower",
      pulleyRatio = 1.0,
      stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(2.5, 10.0)),
      equipmentCategory = StationEquipmentCategory.CABLES,
      supportedEquipmentTypes = setOf(EquipmentType.CABLE),
    )
    val cable2To1Preset = cablePreset.copy(id = "preset_cable_2to1", name = "Cable 2:1", pulleyRatio = 0.5)
    store.upsertStationPreset(cablePreset)
    store.upsertStationPreset(cable2To1Preset)

    val ex = syntheticExercise(
      uuid = "ex_cable_fly",
      name = "Cable Fly",
      equipment = EquipmentType.CABLE,
      defaultStationPresetId = cablePreset.id,
    )
    store.upsertExerciseAndVersion(ex, syntheticVersion("ex_cable_fly_v1", ex.uuid, 1, family.id))

    db.planningDao().replaceTemplateAndItems(
      WorkoutTemplateEntity("tpl_push", "Push Day", 1L, 1L),
      listOf(
        TemplateItemEntity(
          id = "ti_1", templateId = "tpl_push", sortOrder = 0, itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = ex.uuid, slotMajorMuscleId = null, slotSubRegionId = null, slotMovementVerb = null,
          customSectionTitle = null, targetSetCount = 3, reactiveGoalMin = 8, reactiveGoalMax = 12,
          warmupSetCount = 0, warmupFlags = emptyList(), restSecondsOverride = null, supersetGroupId = null,
          stationPresetOverrideId = cablePreset.id,
        ),
      ),
    )

    // Log 1 set referencing "preset_cable" and 1 referencing "preset_cable_2to1" (prefix collision guard).
    db.commitDao().upsertCommitAggregateTree(
      commit = GitGoodDatabaseTestHelper.commit("c_1", LocalDate.of(2026, 2, 1), 1_000L),
      segments = listOf(GitGoodDatabaseTestHelper.segment("seg_1", "c_1")),
      sections = listOf(GitGoodDatabaseTestHelper.section("sec_1", "seg_1")),
      exercises = listOf(GitGoodDatabaseTestHelper.commitExercise("cex_1", "sec_1", exerciseId = ex.uuid)),
      sets = listOf(
        GitGoodDatabaseTestHelper.commitSet("cs_1", "cex_1", "ex_cable_fly_v1", 1_000L)
          .copy(stationSnapshot = StationSnapshot(presetId = "preset_cable")),
        GitGoodDatabaseTestHelper.commitSet("cs_2", "cex_1", "ex_cable_fly_v1", 1_001L)
          .copy(sequenceIndex = 1, stationSnapshot = StationSnapshot(presetId = "preset_cable_2to1")),
      ),
    )

    val usage = store.getStationPresetUsage("preset_cable")
    assertEquals(1, usage.loggedSetCount)
    assertEquals(listOf("ex_cable_fly"), usage.defaultExerciseIds)
    assertEquals(listOf("Cable Fly"), usage.defaultExerciseNames)
    assertEquals(listOf(StationTemplateRef("tpl_push", "Push Day")), usage.templateOverrideRefs)

    store.hideStationPresetAndClearDefaults("preset_cable")
    assertTrue(store.getAllStationPresets().first { it.id == "preset_cable" }.isHidden)
    assertTrue(store.observeStationPresets().first().first { it.id == "preset_cable" }.isHidden)
    val exAfterHide = store.getExerciseWithVersions("ex_cable_fly")!!.exercise
    assertNull(exAfterHide.defaultStationPresetId)
    assertTrue(exAfterHide.needsStationDefaultPrompt)
    val tiAfterHide = db.planningDao().getItemsForTemplate("tpl_push").single()
    assertNull(tiAfterHide.stationPresetOverrideId)
    assertTrue(tiAfterHide.needsStationDefaultPrompt)

    store.unhideStationPreset("preset_cable")
    assertFalse(store.getAllStationPresets().first { it.id == "preset_cable" }.isHidden)

    store.updateExerciseDefaultStation("ex_cable_fly", "preset_cable_2to1", clearPrompt = true)
    val exAfterAssign = store.getExerciseWithVersions("ex_cable_fly")!!.exercise
    assertEquals("preset_cable_2to1", exAfterAssign.defaultStationPresetId)
    assertFalse(exAfterAssign.needsStationDefaultPrompt)

    // Delete unused preset referencing exercise & template item -> both flagged BEFORE FK SET NULL.
    val unusedPreset = cablePreset.copy(id = "preset_temp", name = "Temp Station")
    store.upsertStationPreset(unusedPreset)
    store.updateExerciseDefaultStation("ex_cable_fly", unusedPreset.id, clearPrompt = true)
    db.planningDao().clearTemplateItemStationPrompt("ti_1", unusedPreset.id)

    store.deleteStationPresetAndClearDefaults(unusedPreset.id)
    assertNull(store.getAllStationPresets().firstOrNull { it.id == unusedPreset.id })
    val exAfterDelete = store.getExerciseWithVersions("ex_cable_fly")!!.exercise
    assertNull(exAfterDelete.defaultStationPresetId)
    assertTrue(exAfterDelete.needsStationDefaultPrompt)
    val tiAfterDelete = db.planningDao().getItemsForTemplate("tpl_push").single()
    assertNull(tiAfterDelete.stationPresetOverrideId)
    assertTrue(tiAfterDelete.needsStationDefaultPrompt)
  }

  private fun syntheticExercise(
    uuid: String,
    name: String,
    synonyms: List<String> = emptyList(),
    verb: MovementVerb = MovementVerb.PRESS,
    equipment: EquipmentType = EquipmentType.BARBELL,
    isHidden: Boolean = false,
    defaultStationPresetId: String? = null,
  ): Exercise = Exercise(
    uuid = uuid,
    canonicalName = name,
    synonyms = synonyms,
    activeVersionId = "${uuid}_v1",
    movementVerb = verb,
    equipmentType = equipment,
    isHidden = isHidden,
    defaultRestSeconds = 120,
    defaultStationPresetId = defaultStationPresetId,
    createdAtUtc = 1_768_478_400_000L,
  )

  private fun syntheticVersion(
    id: String,
    exerciseId: String,
    versionNum: Int,
    familyId: String,
    muscles: Map<MajorMuscleGroup, Double> = mapOf(MajorMuscleGroup.CHEST to 1.0),
  ): ExerciseVersion = ExerciseVersion(
    id = id,
    exerciseId = exerciseId,
    versionNum = versionNum,
    majorSubregionRatios = MajorSubregionRatios(majorWeights = muscles),
    measurementProfile = MeasurementProfile(
      anchorDimension = AnchorDimension.WEIGHT,
      anchorUnitClass = AnchorUnitClass.MASS_KG,
      reactiveDimension = ReactiveDimension.REPS,
    ),
    familyId = familyId,
    systemicCostFactor = 1.0,
    createdAtUtc = 1_768_478_400_000L,
  )
}

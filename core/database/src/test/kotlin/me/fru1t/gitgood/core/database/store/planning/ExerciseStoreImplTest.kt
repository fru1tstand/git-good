package me.fru1t.gitgood.core.database.store.planning

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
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
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.UnitIncrementSteps
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import org.junit.After
import org.junit.Assert.assertEquals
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
      implementCount = 1,
      baseWeightSi = 0.0,
      stepsByUnit = mapOf(InputUnit.LB to UnitIncrementSteps(5.0, 20.0)),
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

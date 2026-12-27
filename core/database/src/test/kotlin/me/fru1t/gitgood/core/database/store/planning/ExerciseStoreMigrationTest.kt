package me.fru1t.gitgood.core.database.store.planning

import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSectionAggregate
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.entity.ExerciseCalibrationEntity
import me.fru1t.gitgood.core.database.entity.ExerciseMuscleScaleEntity
import me.fru1t.gitgood.core.database.entity.MuscleStrengthIndexEntity
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.commit
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.commitExercise
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.commitSet
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.section
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.segment
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.Draft
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.WorkoutTemplate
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
class ExerciseStoreMigrationTest {
  private lateinit var db: GitGoodDatabase
  private lateinit var store: ExerciseStoreImpl
  private lateinit var branchStore: BranchTemplateStoreImpl
  private lateinit var draftStore: DraftStoreImpl

  @Before
  fun setUp() {
    db = GitGoodDatabaseTestHelper.createInMemoryDb()
    val clock = FakeClockProvider(initialUtcMillis = 1_768_478_400_000L)
    val dispatchers = FakeDispatcherProvider()
    store = ExerciseStoreImpl(db.catalogDao(), clock, dispatchers)
    branchStore = BranchTemplateStoreImpl(db.planningDao(), dispatchers)
    draftStore = DraftStoreImpl(db.draftDao(), dispatchers)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun migrateExerciseReferencesUpdatesSetsTemplatesDraftsTelemetryAndCalibration() = runBlocking {
    val family = store.createFamily("Press", MajorMuscleGroup.CHEST, ReactiveDimension.REPS)
    val sourceEx = syntheticExercise(uuid = "ex_src", name = "Old Bench")
    val sourceVer = syntheticVersion(id = "ex_src_v1", exerciseId = "ex_src", familyId = family.id)
    val targetEx = syntheticExercise(uuid = "ex_tgt", name = "Barbell Bench Press")
    val targetVer = syntheticVersion(id = "ex_tgt_v1", exerciseId = "ex_tgt", familyId = family.id)
    store.upsertExerciseAndVersion(sourceEx, sourceVer)
    store.upsertExerciseAndVersion(targetEx, targetVer)

    branchStore.upsertTemplate(
      WorkoutTemplateWithItems(
        template = WorkoutTemplate("tpl_1", "Upper A", 100L, 100L),
        items = listOf(
          TemplateItem(
            id = "ti_1",
            templateId = "tpl_1",
            sortOrder = 0,
            itemType = TemplateItemType.EXACT_EXERCISE,
            exerciseId = "ex_src",
            targetSetCount = 3,
            reactiveGoalMin = 6,
            reactiveGoalMax = 10,
          ),
        ),
      ),
    )

    draftStore.upsertDraft(
      DraftAggregate(
        draft = Draft(
          id = "draft_1",
          state = DraftState.ACTIVE,
          originType = OriginType.BLANK,
          originLocalDate = LocalDate.of(2026, 2, 1),
          startedAtUtc = 100L,
          lastActivityAtUtc = 100L,
        ),
        sections = listOf(
          DraftSectionAggregate(
            section = DraftSection("dsec_1", "draft_1", sortOrder = 0),
            exercises = listOf(
              DraftExerciseAggregate(
                exercise = DraftExercise(
                  id = "dex_1",
                  sectionId = "dsec_1",
                  exerciseId = "ex_src",
                  exerciseVersionId = "ex_src_v1",
                  sortOrder = 0,
                  stationSnapshot = StationSnapshot(),
                ),
                sets = listOf(
                  DraftSet(
                    id = "dset_1",
                    draftExerciseId = "dex_1",
                    sequenceIndex = 0,
                    exerciseVersionId = "ex_src_v1",
                    stationSnapshot = StationSnapshot(),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    )

    val commitDao = db.commitDao()
    commitDao.upsertCommitAggregateTree(
      commit = commit("c_1", LocalDate.of(2026, 1, 15), 1_768_478_400_000L),
      segments = listOf(segment("seg_1", "c_1")),
      sections = listOf(section("csec_1", "seg_1")),
      exercises = listOf(commitExercise("cex_1", "csec_1", exerciseId = "ex_src")),
      sets = listOf(commitSet("cset_1", "cex_1", exerciseVersionId = "ex_src_v1")),
    )
    commitDao.insertPredictionTelemetry(
      GitGoodDatabaseTestHelper.telemetry("tel_1", commitSetId = "cset_1", exerciseId = "ex_src"),
    )
    db.calibrationCacheDao().upsertCalibrationState(
      calibrations = listOf(ExerciseCalibrationEntity("ex_src", "", 1.0, 2, 100L)),
      scales = listOf(ExerciseMuscleScaleEntity("ex_src", "", MajorMuscleGroup.CHEST, 1.0, 100L)),
      indices = listOf(
        MuscleStrengthIndexEntity(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG, "ex_src", 100.0, false, 100L),
      ),
    )

    store.migrateExerciseReferences(
      sourceExerciseId = "ex_src",
      targetExerciseId = "ex_tgt",
      targetActiveVersionId = "ex_tgt_v1",
    )

    assertEquals("ex_tgt", branchStore.getTemplate("tpl_1")!!.items.single().exerciseId)
    val updatedDraftEx = draftStore.getActiveDraft()!!.sections.single().exercises.single()
    assertEquals("ex_tgt", updatedDraftEx.exercise.exerciseId)
    assertEquals("ex_tgt_v1", updatedDraftEx.exercise.exerciseVersionId)
    assertEquals("ex_tgt_v1", updatedDraftEx.sets.single().exerciseVersionId)

    val migratedCommitEx = commitDao.getExercisesForSectionIds(listOf("csec_1")).single()
    assertEquals("ex_tgt", migratedCommitEx.exerciseId)
    assertEquals("ex_tgt_v1", migratedCommitEx.exerciseVersionId)
    assertEquals("ex_tgt_v1", commitDao.getSetsForExerciseIds(listOf("cex_1")).single().exerciseVersionId)
    assertEquals("ex_tgt", commitDao.getTelemetryById("tel_1")!!.exerciseId)
    assertEquals("ex_tgt_v1", commitDao.getTelemetryById("tel_1")!!.exerciseVersionId)

    assertNull(db.calibrationCacheDao().getExerciseCalibration("ex_src", ""))
    assertNotNull(db.calibrationCacheDao().getExerciseCalibration("ex_tgt", ""))
    assertTrue(db.calibrationCacheDao().getMuscleScales("ex_src", "").isEmpty())
    assertEquals(1, db.calibrationCacheDao().getMuscleScales("ex_tgt", "").size)
    assertEquals(
      "ex_tgt",
      db.calibrationCacheDao().getMuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG)!!.referenceExerciseId,
    )
    assertEquals(1, store.getExerciseWithVersions("ex_tgt")!!.totalCommitsCount)
  }

  private fun syntheticExercise(uuid: String, name: String): Exercise = Exercise(
    uuid = uuid,
    canonicalName = name,
    activeVersionId = "${uuid}_v1",
    movementVerb = MovementVerb.PRESS,
    equipmentType = EquipmentType.BARBELL,
    createdAtUtc = 1_768_478_400_000L,
  )

  private fun syntheticVersion(id: String, exerciseId: String, familyId: String): ExerciseVersion =
    ExerciseVersion(
      id = id,
      exerciseId = exerciseId,
      versionNum = 1,
      majorSubregionRatios = MajorSubregionRatios(majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0)),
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

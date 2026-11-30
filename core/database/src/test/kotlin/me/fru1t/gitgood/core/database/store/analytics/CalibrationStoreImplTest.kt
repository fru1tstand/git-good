package me.fru1t.gitgood.core.database.store.analytics

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.db.RoomTransactionRunner
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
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
class CalibrationStoreImplTest {
  private lateinit var db: GitGoodDatabase
  private lateinit var store: CalibrationStoreImpl

  @Before
  fun setup() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, GitGoodDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    store = CalibrationStoreImpl(
      calibrationCacheDao = db.calibrationCacheDao(),
      transactionRunner = RoomTransactionRunner(db),
      dispatchers = FakeDispatcherProvider(),
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun splitCalibrationRoundTripsAndUpdatesWorkAcrossAllThreeTables() = runBlocking {
    val emptySnapshot = store.getAllCalibrationState()
    assertTrue(emptySnapshot.exerciseCalibrations.isEmpty())
    assertTrue(emptySnapshot.muscleScales.isEmpty())
    assertTrue(emptySnapshot.muscleStrengthIndices.isEmpty())

    // Empty upsert is a safe no-op.
    store.upsertCalibrationState(emptySnapshot)
    assertNull(store.getExerciseCalibration("ex_bench", ""))

    val calDefault = ExerciseCalibration(
      exerciseId = "ex_bench",
      pinnedTupleKey = "",
      ke = 0.032,
      sessionCount = 5,
      updatedAtUtc = 1_000L,
    )
    val calPinned = ExerciseCalibration(
      exerciseId = "ex_bench",
      pinnedTupleKey = "distance_m=4.572|duration_s=60",
      ke = 0.041,
      sessionCount = 2,
      updatedAtUtc = 1_100L,
    )
    val scaleChest = ExerciseMuscleScale(
      exerciseId = "ex_bench",
      pinnedTupleKey = "",
      muscleId = MajorMuscleGroup.CHEST,
      sem = 1.05,
      updatedAtUtc = 1_000L,
    )
    val scaleTriceps = ExerciseMuscleScale(
      exerciseId = "ex_bench",
      pinnedTupleKey = "",
      muscleId = MajorMuscleGroup.TRICEPS,
      sem = 0.92,
      updatedAtUtc = 1_000L,
    )
    val msiChestMass = MuscleStrengthIndex(
      muscleId = MajorMuscleGroup.CHEST,
      anchorUnitClass = AnchorUnitClass.MASS_KG,
      referenceExerciseId = "ex_bench",
      msi = 112.5,
      isManualOverride = false,
      updatedAtUtc = 1_000L,
    )
    val msiLegsLevel = MuscleStrengthIndex(
      muscleId = MajorMuscleGroup.LEGS,
      anchorUnitClass = AnchorUnitClass.MACHINE_LEVEL,
      referenceExerciseId = null,
      msi = 8.0,
      isManualOverride = true,
      updatedAtUtc = 1_200L,
    )

    val initialSnapshot = CalibrationSnapshot(
      exerciseCalibrations = listOf(calDefault, calPinned),
      muscleScales = listOf(scaleTriceps, scaleChest),
      muscleStrengthIndices = listOf(msiChestMass, msiLegsLevel),
    )
    store.upsertCalibrationState(initialSnapshot)

    assertEquals(calDefault, store.getExerciseCalibration("ex_bench", ""))
    assertEquals(calPinned, store.getExerciseCalibration("ex_bench", "distance_m=4.572|duration_s=60"))
    assertNull(store.getExerciseCalibration("ex_squat", ""))

    // Scales query returns matching (exerciseId, pinnedTupleKey) sorted by muscleId.
    val scales = store.getMuscleScales("ex_bench", "")
    assertEquals(listOf(scaleChest, scaleTriceps), scales)
    assertTrue(store.getMuscleScales("ex_bench", "distance_m=4.572|duration_s=60").isEmpty())

    assertEquals(msiChestMass, store.getMuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG))
    assertEquals(msiLegsLevel, store.getMuscleStrengthIndex(MajorMuscleGroup.LEGS, AnchorUnitClass.MACHINE_LEVEL))
    assertNull(store.getMuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MACHINE_LEVEL))

    val loadedSnapshot = store.getAllCalibrationState()
    assertEquals(setOf(calDefault, calPinned), loadedSnapshot.exerciseCalibrations.toSet())
    assertEquals(setOf(scaleChest, scaleTriceps), loadedSnapshot.muscleScales.toSet())
    assertEquals(setOf(msiChestMass, msiLegsLevel), loadedSnapshot.muscleStrengthIndices.toSet())

    // Upsert updates existing keys while preserving untouched rows.
    val updatedCal = calDefault.copy(ke = 0.035, sessionCount = 6, updatedAtUtc = 2_000L)
    val updatedMsi = msiChestMass.copy(msi = 115.0, isManualOverride = true, updatedAtUtc = 2_000L)
    store.upsertCalibrationState(
      CalibrationSnapshot(
        exerciseCalibrations = listOf(updatedCal),
        muscleStrengthIndices = listOf(updatedMsi),
      ),
    )

    assertEquals(updatedCal, store.getExerciseCalibration("ex_bench", ""))
    assertEquals(calPinned, store.getExerciseCalibration("ex_bench", "distance_m=4.572|duration_s=60"))
    assertEquals(updatedMsi, store.getMuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG))
    assertEquals(msiLegsLevel, store.getMuscleStrengthIndex(MajorMuscleGroup.LEGS, AnchorUnitClass.MACHINE_LEVEL))
  }
}

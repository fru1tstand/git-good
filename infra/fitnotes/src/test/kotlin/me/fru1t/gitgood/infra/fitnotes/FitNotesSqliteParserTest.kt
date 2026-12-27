package me.fru1t.gitgood.infra.fitnotes

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.FitNotesSource
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FitNotesSqliteParserTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var context: Context
  private lateinit var reader: FitNotesSourceReaderImpl

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    reader = FitNotesSourceReaderImpl(
      context = context,
      dispatchers = FakeDispatcherProvider(),
    )
  }

  @Test
  fun readSource_parsesSyntheticFitNotesSqlite() = runTest {
    val dbFile = tempFolder.newFile("synthetic.fitnotes")
    buildFullSyntheticDatabase(dbFile)

    val result = reader.readSource(FitNotesSource.SqliteBackup(Uri.fromFile(dbFile).toString()))
    assertTrue("Expected Ok but got $result", result is AppResult.Ok)
    val bundle = (result as AppResult.Ok).value

    assertEquals(FitNotesSourceFormat.FITNOTES_SQLITE, bundle.sourceFormat)
    assertEquals(3, bundle.exerciseMetadata.size)
    val benchMeta = bundle.exerciseMetadata.first { it.name == "Synthetic Bench" }
    assertEquals("Chest", benchMeta.category)
    assertEquals("Pause 1s on chest", benchMeta.notes)
    assertEquals(120, benchMeta.defaultRestSeconds)
    assertEquals(2.5, benchMeta.weightIncrement!!, 1e-6)
    assertEquals(WeightUnit.LB, benchMeta.weightUnit)

    assertEquals(4, bundle.workoutRows.size)
    val row1 = bundle.workoutRows[0]
    assertEquals(LocalDate.of(2025, 1, 10), row1.localDate)
    assertEquals("Synthetic Bench", row1.exerciseName)
    assertEquals(80.0, row1.rawWeight!!, 1e-6)
    assertEquals(WeightUnit.KG, row1.weightUnit)
    assertEquals(5, row1.reps)
    assertEquals("Strong opener", row1.comment)
    assertEquals("10", row1.workoutGroupId)
    assertEquals(0, row1.orderInWorkout)

    val row2 = bundle.workoutRows[1]
    assertEquals("Synthetic Row", row2.exerciseName)
    assertEquals(0, row2.reps)
    assertEquals("10", row2.workoutGroupId)
    assertEquals(1, row2.orderInWorkout)

    val cardioRow = bundle.workoutRows[3]
    assertEquals("Synthetic Run", cardioRow.exerciseName)
    assertNull(cardioRow.rawWeight)
    assertNull(cardioRow.reps)
    assertEquals(DistanceUnit.KM, cardioRow.distanceUnit)
    assertEquals(2.0 * SiConversions.METERS_PER_MILE / 1000.0, cardioRow.distance!!, 1e-4)
    assertEquals(900, cardioRow.durationSeconds)

    assertEquals(1, bundle.supersetGroups.size)
    assertEquals(listOf("Synthetic Bench", "Synthetic Row"), bundle.supersetGroups.single().exerciseNamesInOrder)

    assertEquals(1, bundle.workoutTimes.size)
    assertEquals(3_600_000L, bundle.workoutTimes.single().elapsedDurationMs)

    assertEquals(1, bundle.workoutComments.size)
    assertEquals("Good morning session", bundle.workoutComments.single().comment)

    assertEquals(2, bundle.bodyweightRows.size)
    assertEquals(SiConversions.lbToKg(180.0), bundle.bodyweightRows[0].rawValue, 1e-4)
    assertEquals(WeightUnit.KG, bundle.bodyweightRows[0].unit)
    assertNotNull(bundle.bodyweightRows[0].timestampUtc)
    assertEquals(81.5, bundle.bodyweightRows[1].rawValue, 1e-6)
    assertEquals(3, bundle.ignoredNonBodyweightRowCount)

    assertCacheDirClean()
  }

  @Test
  fun readSource_supportsContentUriAndLegacyBodyWeightFallback() = runTest {
    val dbFile = tempFolder.newFile("legacy.fitnotes")
    SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
      db.execSQL("CREATE TABLE exercise (_id INTEGER PRIMARY KEY, name TEXT NOT NULL)")
      db.execSQL("CREATE TABLE training_log (_id INTEGER PRIMARY KEY, exercise_id INTEGER NOT NULL, date TEXT NOT NULL, metric_weight REAL NOT NULL, reps INTEGER NOT NULL)")
      db.execSQL("CREATE TABLE BodyWeight (_id INTEGER PRIMARY KEY, date TEXT NOT NULL, body_weight_metric REAL NOT NULL, body_fat REAL NOT NULL, comments TEXT)")
      db.execSQL("INSERT INTO exercise VALUES (1, 'Synthetic Squat')")
      db.execSQL("INSERT INTO training_log VALUES (1, 1, '2025-02-01', 100.0, 5)")
      db.execSQL("INSERT INTO BodyWeight VALUES (1, '2025-02-01', 79.2, 14.0, 'Morning')")
    }

    val contentUri = Uri.parse("content://me.fru1t.gitgood.test/legacy.fitnotes")
    Shadows.shadowOf(context.contentResolver).registerInputStream(contentUri, dbFile.inputStream())

    val result = reader.readSource(FitNotesSource.SqliteBackup(contentUri.toString()))
    assertTrue(result is AppResult.Ok)
    val bundle = (result as AppResult.Ok).value
    assertEquals(1, bundle.workoutRows.size)
    assertEquals(1, bundle.bodyweightRows.size)
    assertEquals(79.2, bundle.bodyweightRows.single().rawValue, 1e-6)
    assertEquals("Morning", bundle.bodyweightRows.single().comment)
    assertCacheDirClean()
  }

  @Test
  fun readSource_queriesAndAppliesAllExerciseTypeIds() = runTest {
    val dbFile = tempFolder.newFile("typed.fitnotes")
    SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
      db.execSQL("CREATE TABLE Category (_id INTEGER PRIMARY KEY, name TEXT NOT NULL)")
      db.execSQL("INSERT INTO Category VALUES (1, 'Chest'), (2, 'Cardio'), (3, 'Core'), (4, 'Legs')")
      db.execSQL(
        "CREATE TABLE exercise (_id INTEGER PRIMARY KEY, name TEXT NOT NULL, category_id INTEGER NOT NULL, " +
          "exercise_type_id INTEGER, weight_unit_id INTEGER NOT NULL DEFAULT 0)",
      )
      db.execSQL("INSERT INTO exercise VALUES (1, 'Typed Bench', 1, 0, 0)")
      db.execSQL("INSERT INTO exercise VALUES (2, 'Typed Run', 2, 1, 0)")
      db.execSQL("INSERT INTO exercise VALUES (3, 'Typed Plank', 3, 3, 0)")
      db.execSQL("INSERT INTO exercise VALUES (4, 'Typed Toe Raise', 4, 5, 0)")
      db.execSQL("INSERT INTO exercise VALUES (5, 'Typed Ankle Lunge', 4, 7, 0)")
      db.execSQL("INSERT INTO exercise VALUES (6, 'Typed Rock Climber', 3, 9, 0)")

      db.execSQL(
        "CREATE TABLE training_log (_id INTEGER PRIMARY KEY, exercise_id INTEGER NOT NULL, date TEXT NOT NULL, " +
          "metric_weight REAL NOT NULL, reps INTEGER NOT NULL, unit INTEGER NOT NULL DEFAULT 0, " +
          "distance REAL NOT NULL DEFAULT 0, duration_seconds INTEGER NOT NULL DEFAULT 0)",
      )
      db.execSQL("INSERT INTO training_log VALUES (1, 1, '2025-04-01', 80.0, 5, 0, 0, 0)")
      db.execSQL("INSERT INTO training_log VALUES (2, 2, '2025-04-01', 0.0, 0, 2, 5.0, 1500)")
      db.execSQL("INSERT INTO training_log VALUES (3, 3, '2025-04-01', 0.0, 0, 0, 0, 60)")
      db.execSQL("INSERT INTO training_log VALUES (4, 4, '2025-04-01', 0.0, 12, 0, 0, 30)")
      db.execSQL("INSERT INTO training_log VALUES (5, 5, '2025-04-01', 0.0, 15, 0, 0, 0)")
      db.execSQL("INSERT INTO training_log VALUES (6, 6, '2025-04-01', 0.0, 0, 0, 0, 45)")
    }

    val result = reader.readSource(FitNotesSource.SqliteBackup(Uri.fromFile(dbFile).toString()))
    assertTrue("Expected Ok but got $result", result is AppResult.Ok)
    val bundle = (result as AppResult.Ok).value

    assertEquals(listOf(0, 1, 3, 5, 7, 9), bundle.exerciseMetadata.map { it.exerciseTypeId })
    assertEquals(listOf(0, 1, 3, 5, 7, 9), bundle.workoutRows.map { it.exerciseTypeId })

    val type0 = bundle.workoutRows[0]
    assertEquals(80.0, type0.rawWeight!!, 1e-6)
    assertEquals(WeightUnit.KG, type0.weightUnit)
    assertEquals(5, type0.reps)

    val type1 = bundle.workoutRows[1]
    assertNull(type1.rawWeight)
    assertNull(type1.reps)
    assertEquals(5.0, type1.distance!!, 1e-6)
    assertEquals(DistanceUnit.KM, type1.distanceUnit)
    assertEquals(1500, type1.durationSeconds)

    val type3 = bundle.workoutRows[2]
    assertEquals(0.0, type3.rawWeight!!, 1e-6)
    assertEquals(WeightUnit.KG, type3.weightUnit)
    assertNull(type3.reps)
    assertEquals(60, type3.durationSeconds)

    val type5 = bundle.workoutRows[3]
    assertNull(type5.rawWeight)
    assertEquals(12, type5.reps)
    assertEquals(30, type5.durationSeconds)

    val type7 = bundle.workoutRows[4]
    assertNull(type7.rawWeight)
    assertEquals(15, type7.reps)
    assertNull(type7.durationSeconds)

    val type9 = bundle.workoutRows[5]
    assertNull(type9.rawWeight)
    assertNull(type9.reps)
    assertEquals(45, type9.durationSeconds)
  }

  @Test
  fun readSource_rejectsCorruptNonSqliteFileAndCleansTempFile() = runTest {
    val badFile = tempFolder.newFile("corrupt.fitnotes")
    badFile.writeBytes("not a sqlite file".toByteArray())

    val result = reader.readSource(FitNotesSource.SqliteBackup(Uri.fromFile(badFile).toString()))
    assertTrue(result is AppResult.Err)
    assertTrue((result as AppResult.Err).error is AppError.StorageCorrupt)
    assertCacheDirClean()
  }

  @Test
  fun readSource_rejectsSqliteMissingRequiredTablesAndCleansTempFile() = runTest {
    val incompleteDb = tempFolder.newFile("incomplete.fitnotes")
    SQLiteDatabase.openOrCreateDatabase(incompleteDb, null).use { db ->
      db.execSQL("CREATE TABLE unrelated (_id INTEGER PRIMARY KEY, label TEXT)")
    }

    val result = reader.readSource(FitNotesSource.SqliteBackup(Uri.fromFile(incompleteDb).toString()))
    assertTrue(result is AppResult.Err)
    assertTrue((result as AppResult.Err).error is AppError.StorageCorrupt)
    assertCacheDirClean()
  }

  private fun buildFullSyntheticDatabase(dbFile: File) {
    SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
      db.execSQL("CREATE TABLE settings (_id INTEGER PRIMARY KEY, metric INTEGER NOT NULL)")
      db.execSQL("INSERT INTO settings VALUES (1, 0)")

      db.execSQL("CREATE TABLE Category (_id INTEGER PRIMARY KEY, name TEXT NOT NULL)")
      db.execSQL("INSERT INTO Category VALUES (1, 'Chest'), (2, 'Back'), (3, 'Cardio')")

      db.execSQL(
        "CREATE TABLE exercise (_id INTEGER PRIMARY KEY, name TEXT NOT NULL, category_id INTEGER NOT NULL, " +
          "notes TEXT, weight_increment REAL, default_rest_time INTEGER, weight_unit_id INTEGER NOT NULL DEFAULT 0)",
      )
      db.execSQL("INSERT INTO exercise VALUES (1, 'Synthetic Bench', 1, 'Pause 1s on chest', 2.5, 120, 0)")
      db.execSQL("INSERT INTO exercise VALUES (2, 'Synthetic Row', 2, NULL, 5.0, 90, 2)")
      db.execSQL("INSERT INTO exercise VALUES (3, 'Synthetic Run', 3, NULL, NULL, NULL, 0)")

      db.execSQL(
        "CREATE TABLE training_log (_id INTEGER PRIMARY KEY, exercise_id INTEGER NOT NULL, date TEXT NOT NULL, " +
          "metric_weight REAL NOT NULL, reps INTEGER NOT NULL, unit INTEGER NOT NULL DEFAULT 0, " +
          "distance REAL NOT NULL DEFAULT 0, duration_seconds INTEGER NOT NULL DEFAULT 0)",
      )
      db.execSQL("INSERT INTO training_log VALUES (1, 1, '2025-01-10', 80.0, 5, 0, 0, 0)")
      db.execSQL("INSERT INTO training_log VALUES (2, 2, '2025-01-10', 60.0, 0, 0, 0, 0)")
      db.execSQL("INSERT INTO training_log VALUES (3, 1, '2025-01-11', 82.5, 3, 0, 0, 0)")
      db.execSQL("INSERT INTO training_log VALUES (4, 3, '2025-01-11', 0.0, 0, 3, 2.0, 900)")

      db.execSQL("CREATE TABLE Comment (_id INTEGER PRIMARY KEY, date TEXT NOT NULL, owner_type_id INTEGER NOT NULL, owner_id INTEGER NOT NULL, comment TEXT NOT NULL)")
      db.execSQL("INSERT INTO Comment VALUES (1, '2025-01-10', 1, 1, 'Strong opener')")

      db.execSQL("CREATE TABLE WorkoutComment (_id INTEGER PRIMARY KEY, date TEXT NOT NULL, comment TEXT NOT NULL)")
      db.execSQL("INSERT INTO WorkoutComment VALUES (1, '2025-01-10', 'Good morning session')")

      db.execSQL("CREATE TABLE WorkoutTime (_id INTEGER PRIMARY KEY, workout_date TEXT NOT NULL, start_date_time TEXT NOT NULL, end_date_time TEXT NOT NULL)")
      db.execSQL("INSERT INTO WorkoutTime VALUES (1, '2025-01-10', '2025-01-10T08:00:00.000-07:00', '2025-01-10T09:00:00-07:00')")

      db.execSQL("CREATE TABLE WorkoutGroup (_id INTEGER PRIMARY KEY, name TEXT NOT NULL, date TEXT NOT NULL, colour INTEGER NOT NULL)")
      db.execSQL("INSERT INTO WorkoutGroup VALUES (10, 'Superset A', '2025-01-10', 1)")
      db.execSQL("CREATE TABLE WorkoutGroupExercise (_id INTEGER PRIMARY KEY, exercise_id INTEGER NOT NULL, date TEXT NOT NULL, routine_section_id INTEGER NOT NULL, workout_group_id INTEGER NOT NULL)")
      db.execSQL("INSERT INTO WorkoutGroupExercise VALUES (1, 1, '2025-01-10', 1, 10)")
      db.execSQL("INSERT INTO WorkoutGroupExercise VALUES (2, 2, '2025-01-10', 1, 10)")

      db.execSQL("CREATE TABLE MeasurementUnit (_id INTEGER PRIMARY KEY, type INTEGER NOT NULL, long_name TEXT NOT NULL, short_name TEXT NOT NULL)")
      db.execSQL("INSERT INTO MeasurementUnit VALUES (2, 1, 'Kilograms', 'kgs'), (3, 1, 'Pounds', 'lbs'), (5, 2, 'Inches', 'in'), (6, 3, 'Percent', '%')")

      db.execSQL("CREATE TABLE Measurement (_id INTEGER PRIMARY KEY, name TEXT NOT NULL, unit_id INTEGER NOT NULL)")
      db.execSQL("INSERT INTO Measurement VALUES (1, 'Bodyweight', 3), (2, 'Body Weight', 2), (3, 'Waist', 5), (4, 'Bicep', 5), (5, 'Body Fat', 6)")

      db.execSQL("CREATE TABLE MeasurementRecord (_id INTEGER PRIMARY KEY, measurement_id INTEGER NOT NULL, date TEXT NOT NULL, time TEXT NOT NULL, value REAL NOT NULL, comment TEXT)")
      db.execSQL("INSERT INTO MeasurementRecord VALUES (1, 1, '2025-01-10', '07:30', 180.0, 'Fast')")
      db.execSQL("INSERT INTO MeasurementRecord VALUES (2, 2, '2025-01-11', '07:35:00', 81.5, NULL)")
      db.execSQL("INSERT INTO MeasurementRecord VALUES (3, 3, '2025-01-10', '07:30', 32.0, NULL)")
      db.execSQL("INSERT INTO MeasurementRecord VALUES (4, 4, '2025-01-10', '07:30', 15.0, NULL)")
      db.execSQL("INSERT INTO MeasurementRecord VALUES (5, 5, '2025-01-10', '07:30', 14.5, NULL)")
    }
  }

  private fun assertCacheDirClean() {
    val leftover = context.cacheDir.listFiles()?.filter { it.name.startsWith("fn_") }.orEmpty()
    assertTrue("Expected temp SQLite cache files to be deleted, found: $leftover", leftover.isEmpty())
  }
}

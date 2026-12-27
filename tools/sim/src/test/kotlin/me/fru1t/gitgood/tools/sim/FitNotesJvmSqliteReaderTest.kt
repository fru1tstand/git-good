package me.fru1t.gitgood.tools.sim

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FitNotesJvmSqliteReaderTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private val reader = FitNotesJvmSqliteReader()

  @Test
  fun read_parsesAllFitNotesTablesAndHandlesSpacesInPath() {
    val dirWithSpaces = tempFolder.newFolder("synthetic folder with spaces")
    val dbFile = dirWithSpaces.resolve("backup file.fitnotes")
    SyntheticFitNotesDbBuilder.buildFullDatabase(dbFile)

    val result = reader.read(dbFile)
    assertTrue("Expected Ok but got $result", result is AppResult.Ok)
    val bundle = (result as AppResult.Ok).value

    assertEquals(FitNotesSourceFormat.FITNOTES_SQLITE, bundle.sourceFormat)
    assertEquals(4, bundle.exerciseMetadata.size)
    assertEquals(12, bundle.workoutRows.size)

    val benchMeta = bundle.exerciseMetadata.first { it.name == "Barbell Bench Press" }
    assertEquals("Chest", benchMeta.category)
    assertEquals("Pause at chest", benchMeta.notes)
    assertEquals(120, benchMeta.defaultRestSeconds)
    assertEquals(2.5, benchMeta.weightIncrement!!, 1e-6)
    assertEquals(WeightUnit.LB, benchMeta.weightUnit)

    // Set comment (owner_type_id = 1)
    val set2 = bundle.workoutRows.first { it.sourceRowId == 2L }
    assertEquals("Crisp bar speed", set2.comment)
    assertEquals("10", set2.workoutGroupId)

    // Exercise-date comment (owner_type_id = 2) attached only once to first matching row
    val rowSet1 = bundle.workoutRows.first { it.sourceRowId == 4L }
    val rowSet2 = bundle.workoutRows.first { it.sourceRowId == 5L }
    assertEquals("Controlled eccentric", rowSet1.comment)
    assertNull(rowSet2.comment)
    assertEquals("10", rowSet1.workoutGroupId)

    // Cardio row normalized from miles (unit=3) -> km
    val jog = bundle.workoutRows.first { it.sourceRowId == 8L }
    assertNull(jog.rawWeight)
    assertNull(jog.reps)
    assertEquals(DistanceUnit.KM, jog.distanceUnit)
    assertEquals(2.0 * SiConversions.METERS_PER_MILE / 1000.0, jog.distance!!, 1e-4)
    assertEquals(900, jog.durationSeconds)

    // Superset, WorkoutTime, WorkoutComment
    assertEquals(1, bundle.supersetGroups.size)
    assertEquals(listOf("Barbell Bench Press", "Synthetic Cable Row"), bundle.supersetGroups.single().exerciseNamesInOrder)
    assertEquals(2, bundle.workoutTimes.size)
    assertEquals(3_000_000L, bundle.workoutTimes[0].elapsedDurationMs)
    assertEquals(2, bundle.workoutComments.size)
    assertEquals("High energy opener", bundle.workoutComments[0].comment)

    // Embedded bodyweight converted to kg, 3 non-BW tape rows ignored
    assertEquals(3, bundle.bodyweightRows.size)
    assertEquals(SiConversions.lbToKg(176.0), bundle.bodyweightRows[0].rawValue, 1e-4)
    assertEquals(WeightUnit.KG, bundle.bodyweightRows[0].unit)
    assertNotNull(bundle.bodyweightRows[0].timestampUtc)
    assertEquals(80.1, bundle.bodyweightRows[1].rawValue, 1e-6)
    assertEquals(3, bundle.ignoredNonBodyweightRowCount)
  }

  @Test
  fun read_supportsLegacyBodyWeightTable() {
    val dbFile = tempFolder.newFile("legacy.fitnotes")
    SyntheticFitNotesDbBuilder.buildLegacyBodyWeightDatabase(dbFile)

    val result = reader.read(dbFile)
    assertTrue(result is AppResult.Ok)
    val bundle = (result as AppResult.Ok).value
    assertEquals(1, bundle.workoutRows.size)
    assertEquals(1, bundle.bodyweightRows.size)
    assertEquals(LocalDate.of(2026, 2, 1), bundle.bodyweightRows.single().localDate)
    assertEquals(79.5, bundle.bodyweightRows.single().rawValue, 1e-6)
  }

  @Test
  fun read_queriesAndAppliesAllExerciseTypeIds() {
    val dbFile = tempFolder.newFile("typed.fitnotes")
    java.sql.DriverManager.getConnection("jdbc:sqlite:${dbFile.toPath().toAbsolutePath().normalize()}").use { conn ->
      conn.createStatement().use { st ->
        st.executeUpdate("CREATE TABLE Category (_id INTEGER PRIMARY KEY, name TEXT NOT NULL)")
        st.executeUpdate("INSERT INTO Category VALUES (1, 'Chest'), (2, 'Cardio'), (3, 'Core'), (4, 'Legs')")
        st.executeUpdate(
          "CREATE TABLE exercise (_id INTEGER PRIMARY KEY, name TEXT NOT NULL, category_id INTEGER NOT NULL, " +
            "exercise_type_id INTEGER, weight_unit_id INTEGER NOT NULL DEFAULT 0)",
        )
        st.executeUpdate("INSERT INTO exercise VALUES (1, 'Typed Bench', 1, 0, 0)")
        st.executeUpdate("INSERT INTO exercise VALUES (2, 'Typed Run', 2, 1, 0)")
        st.executeUpdate("INSERT INTO exercise VALUES (3, 'Typed Plank', 3, 3, 0)")
        st.executeUpdate("INSERT INTO exercise VALUES (4, 'Typed Toe Raise', 4, 5, 0)")
        st.executeUpdate("INSERT INTO exercise VALUES (5, 'Typed Ankle Lunge', 4, 7, 0)")
        st.executeUpdate("INSERT INTO exercise VALUES (6, 'Typed Rock Climber', 3, 9, 0)")

        st.executeUpdate(
          "CREATE TABLE training_log (_id INTEGER PRIMARY KEY, exercise_id INTEGER NOT NULL, date TEXT NOT NULL, " +
            "metric_weight REAL NOT NULL, reps INTEGER NOT NULL, unit INTEGER NOT NULL DEFAULT 0, " +
            "distance REAL NOT NULL DEFAULT 0, duration_seconds INTEGER NOT NULL DEFAULT 0)",
        )
        st.executeUpdate("INSERT INTO training_log VALUES (1, 1, '2026-03-01', 80.0, 5, 0, 0, 0)")
        st.executeUpdate("INSERT INTO training_log VALUES (2, 2, '2026-03-01', 0.0, 0, 2, 5.0, 1500)")
        st.executeUpdate("INSERT INTO training_log VALUES (3, 3, '2026-03-01', 0.0, 0, 0, 0, 60)")
        st.executeUpdate("INSERT INTO training_log VALUES (4, 4, '2026-03-01', 0.0, 12, 0, 0, 30)")
        st.executeUpdate("INSERT INTO training_log VALUES (5, 5, '2026-03-01', 0.0, 15, 0, 0, 0)")
        st.executeUpdate("INSERT INTO training_log VALUES (6, 6, '2026-03-01', 0.0, 0, 0, 0, 45)")
      }
    }

    val result = reader.read(dbFile)
    assertTrue("Expected Ok but got $result", result is AppResult.Ok)
    val bundle = (result as AppResult.Ok).value

    assertEquals(listOf(0, 1, 3, 5, 7, 9), bundle.exerciseMetadata.map { it.exerciseTypeId })
    assertEquals(listOf(0, 1, 3, 5, 7, 9), bundle.workoutRows.map { it.exerciseTypeId })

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
  fun read_rejectsCorruptAndIncompleteFiles() {
    val badFile = tempFolder.newFile("corrupt.fitnotes")
    badFile.writeText("not a sqlite database")
    val badRes = reader.read(badFile)
    assertTrue(badRes is AppResult.Err)
    assertTrue((badRes as AppResult.Err).error is AppError.StorageCorrupt)

    val missing = tempFolder.root.resolve("does_not_exist.fitnotes")
    val missRes = reader.read(missing)
    assertTrue(missRes is AppResult.Err)
    assertTrue((missRes as AppResult.Err).error is AppError.NotFound)
  }
}

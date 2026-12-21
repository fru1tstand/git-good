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

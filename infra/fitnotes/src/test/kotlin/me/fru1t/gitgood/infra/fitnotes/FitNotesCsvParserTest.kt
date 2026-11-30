package me.fru1t.gitgood.infra.fitnotes

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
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
class FitNotesCsvParserTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var context: Context
  private lateinit var reader: FitNotesSourceReaderImpl

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    reader = FitNotesSourceReaderImpl(
      context = context,
      dispatchers = FakeDispatcherProvider(),
    )
  }

  @Test
  fun readSource_parsesRfc4180WorkoutCsvAndWideBodyTrackerCsvWithUnitConversion() = runTest {
    val workoutFile = tempFolder.newFile("workout.csv")
    workoutFile.writeText(
      "\uFEFFDate,Exercise,Category,Weight (lbs),Reps,Distance,Distance Unit,Time,Comment\r\n" +
        "2025-03-01,\"Synthetic Press, Wide Grip\",Chest,225,5,,,,\"Line 1\nLine 2 with \"\"quotes\"\"\"\r\n" +
        "2025-03-01,Synthetic Run,Cardio,,,2,mi,15:30,Paced well\r\n" +
        "2025-03-02,Synthetic Sled,Conditioning,,,100,ft,01:02:03,\r\n",
    )

    val bodyFile = tempFolder.newFile("body.csv")
    bodyFile.writeText(
      "Date,Time,Body Weight (lbs),Waist (in),Chest (cm),Body Fat (%),Comment\n" +
        "2025-03-01,07:15,180.0,32.0,102.5,,Morning check\n" +
        "2025-03-02,07:20,,31.8,,14.2,\n",
    )

    val result = reader.readSource(
      FitNotesSource.CsvExports(
        workoutCsvUri = Uri.fromFile(workoutFile).toString(),
        bodyTrackerCsvUri = Uri.fromFile(bodyFile).toString(),
      ),
    )

    assertTrue("Expected Ok but got $result", result is AppResult.Ok)
    val bundle = (result as AppResult.Ok).value
    assertEquals(FitNotesSourceFormat.FITNOTES_CSV, bundle.sourceFormat)

    assertEquals(3, bundle.workoutRows.size)
    val press = bundle.workoutRows[0]
    assertEquals(LocalDate.of(2025, 3, 1), press.localDate)
    assertEquals("Synthetic Press, Wide Grip", press.exerciseName)
    assertEquals(SiConversions.lbToKg(225.0), press.rawWeight!!, 1e-4)
    assertEquals(WeightUnit.KG, press.weightUnit)
    assertEquals(5, press.reps)
    assertEquals("Line 1\nLine 2 with \"quotes\"", press.comment)

    val run = bundle.workoutRows[1]
    assertEquals(DistanceUnit.KM, run.distanceUnit)
    assertEquals(SiConversions.milesToMeters(2.0) / 1000.0, run.distance!!, 1e-4)
    assertEquals(930, run.durationSeconds)

    val sled = bundle.workoutRows[2]
    assertEquals(SiConversions.feetToMeters(100.0) / 1000.0, sled.distance!!, 1e-4)
    assertEquals(3723, sled.durationSeconds)

    assertEquals(1, bundle.bodyweightRows.size)
    assertEquals(SiConversions.lbToKg(180.0), bundle.bodyweightRows.single().rawValue, 1e-4)
    assertEquals(WeightUnit.KG, bundle.bodyweightRows.single().unit)
    assertNotNull(bundle.bodyweightRows.single().timestampUtc)
    assertEquals("Morning check", bundle.bodyweightRows.single().comment)
    assertEquals(4, bundle.ignoredNonBodyweightRowCount)
  }

  @Test
  fun readSource_parsesContentUriMetricWorkoutAndLongBodyTrackerCsv() = runTest {
    val workoutCsv = "Date,Exercise,Category,Weight (kgs),Reps,Distance,Distance Unit,Time,Comment\n" +
      "2025-04-10,Synthetic Deadlift,Back,140,3,,,,\n"
    val bodyCsv = "Date,Time,Measurement,Value,Unit,Comment\n" +
      "2025-04-10,08:00,Bodyweight,80.5,kgs,Steady\n" +
      "2025-04-10,08:00,Waist,81.0,cm,Ignored\n"

    val workoutUri = Uri.parse("content://me.fru1t.gitgood.test/workout.csv")
    val bodyUri = Uri.parse("content://me.fru1t.gitgood.test/body.csv")
    val shadowResolver = Shadows.shadowOf(context.contentResolver)
    shadowResolver.registerInputStream(
      workoutUri,
      ByteArrayInputStream(workoutCsv.toByteArray(StandardCharsets.UTF_8)),
    )
    shadowResolver.registerInputStream(
      bodyUri,
      ByteArrayInputStream(bodyCsv.toByteArray(StandardCharsets.UTF_8)),
    )

    val result = reader.readSource(
      FitNotesSource.CsvExports(
        workoutCsvUri = workoutUri.toString(),
        bodyTrackerCsvUri = bodyUri.toString(),
      ),
    )

    assertTrue(result is AppResult.Ok)
    val bundle = (result as AppResult.Ok).value
    assertEquals(1, bundle.workoutRows.size)
    assertEquals(140.0, bundle.workoutRows.single().rawWeight!!, 1e-6)
    assertEquals(1, bundle.bodyweightRows.size)
    assertEquals(80.5, bundle.bodyweightRows.single().rawValue, 1e-6)
    assertEquals(1, bundle.ignoredNonBodyweightRowCount)
  }

  @Test
  fun readSource_rejectsMalformedCsvBinaryOrEmptyInputs() = runTest {
    val emptyResult = reader.readSource(FitNotesSource.CsvExports())
    assertTrue(emptyResult is AppResult.Err)
    assertTrue((emptyResult as AppResult.Err).error is AppError.ValidationError)

    val unclosedQuoteFile = tempFolder.newFile("bad_quote.csv")
    unclosedQuoteFile.writeText("Date,Exercise,Weight (kgs),Reps\n2025-01-01,\"Broken,100,5\n")
    val quoteResult = reader.readSource(
      FitNotesSource.CsvExports(workoutCsvUri = Uri.fromFile(unclosedQuoteFile).toString()),
    )
    assertTrue(quoteResult is AppResult.Err)
    assertTrue((quoteResult as AppResult.Err).error is AppError.StorageCorrupt)

    val binaryFile = tempFolder.newFile("binary.csv")
    binaryFile.writeBytes("SQLite format 3\u0000binary".toByteArray())
    val binaryResult = reader.readSource(
      FitNotesSource.CsvExports(workoutCsvUri = Uri.fromFile(binaryFile).toString()),
    )
    assertTrue(binaryResult is AppResult.Err)
    assertTrue((binaryResult as AppResult.Err).error is AppError.StorageCorrupt)

    val badDateFile = tempFolder.newFile("bad_date.csv")
    badDateFile.writeText("Date,Exercise,Weight (kgs),Reps\nnot-a-date,Synthetic Curl,20,10\n")
    val badDateResult = reader.readSource(
      FitNotesSource.CsvExports(workoutCsvUri = Uri.fromFile(badDateFile).toString()),
    )
    assertTrue(badDateResult is AppResult.Err)
    assertTrue((badDateResult as AppResult.Err).error is AppError.StorageCorrupt)
  }
}

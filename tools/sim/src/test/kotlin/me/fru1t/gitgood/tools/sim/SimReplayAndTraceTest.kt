package me.fru1t.gitgood.tools.sim

import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.AppResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SimReplayAndTraceTest {

  private val json = Json { ignoreUnknownKeys = true }

  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun replay_executesRealUseCasesAndEmitsInvariantsAndReports() = runTest {
    val dbFile = tempFolder.newFile("replay.fitnotes")
    val outDir = tempFolder.newFolder("replay_out")
    SyntheticFitNotesDbBuilder.buildFullDatabase(dbFile)

    val exit = runCli(arrayOf("replay", "--db", dbFile.absolutePath, "--out", outDir.absolutePath))
    assertEquals(0, exit)

    val summaryFile = outDir.resolve("summary.json")
    val htmlFile = outDir.resolve("report.html")
    assertTrue(summaryFile.isFile)
    assertTrue(htmlFile.isFile)

    val summary = json
      .decodeFromString<SimReplaySummary>(summaryFile.readText(Charsets.UTF_8))

    assertEquals(3, summary.totalWorkoutDays)
    assertEquals(12, summary.totalSetsLogged)
    assertEquals(2, summary.totalWarmupSets)
    assertEquals(10, summary.totalWorkingSets)
    assertEquals(3, summary.totalBodyweightEntries)
    assertEquals(3, summary.ignoredNonBodyweightRows)
    assertTrue(summary.totalXp > 0)
    assertEquals(summary.totalXp, summary.bucketAXp + summary.bucketBXp)
    assertEquals(100.0, summary.effortXpSharePct + summary.nominalXpSharePct, 0.01)
    assertTrue(summary.finalLifetimeAthleteLevel >= 1)
    assertTrue(summary.calibrationDrift.isNotEmpty())
    assertTrue(summary.levelCurve.isNotEmpty())
    // Monotonic lifetime XP curve across all days
    summary.levelCurve.zipWithNext().forEach { (a, b) ->
      assertTrue(b.cumulativeLifetimeXp >= a.cumulativeLifetimeXp)
      assertTrue(b.lifetimeAthleteLevel >= a.lifetimeAthleteLevel)
    }

    val html = htmlFile.readText(Charsets.UTF_8)
    assertTrue(html.contains("#0A0E14"))
    assertTrue(!html.contains("https://cdn"))
    assertTrue(!html.contains("http://"))
  }

  @Test
  fun trace_capturesPredictionsPrsStimulusAndDebrief() = runTest {
    val dbFile = tempFolder.newFile("trace.fitnotes")
    SyntheticFitNotesDbBuilder.buildFullDatabase(dbFile)
    val bundle = (FitNotesJvmSqliteReader().read(dbFile) as AppResult.Ok).value

    val exec = SimReplayRunner().run(bundle = bundle, traceDate = LocalDate.of(2026, 1, 9))
    val trace = exec.traceReport
    assertNotNull(trace)
    trace!!
    assertEquals("2026-01-09", trace.date)
    assertEquals("Solid overload week", trace.workoutNote)
    assertEquals(4, trace.sets.size)
    assertTrue(trace.sets.first().isWarmup)
    assertTrue(trace.sets.drop(1).all { it.stimulus > 0.0 })
    assertTrue(trace.xpDeltaTotal > 0)

    val formatted = SimTracePrinter.formatTrace(trace)
    assertTrue(formatted.contains("Workout Trace: 2026-01-09"))
    assertTrue(formatted.contains("Debrief Receipt:"))
    assertTrue(formatted.contains("Solid overload week"))
  }
}

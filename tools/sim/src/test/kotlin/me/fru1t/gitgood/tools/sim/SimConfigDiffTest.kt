package me.fru1t.gitgood.tools.sim

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SimConfigDiffTest {

  private val json = Json { ignoreUnknownKeys = true }

  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun configLoader_appliesPartialOverrideAndRejectsUnknownKey() {
    val overrideFile = tempFolder.newFile("override.json")
    overrideFile.writeText(
      """
      {
        "baseStimulusXpPerUnit": 36.0,
        "bodyweightCheckinXp": 5
      }
      """.trimIndent(),
    )
    val loaded = XpEconomyConfigJsonLoader.loadOverride(overrideFile)
    assertEquals(36.0, loaded.config.baseStimulusXpPerUnit, 1e-9)
    assertEquals(5, loaded.config.bodyweightCheckinXp)
    assertEquals(listOf("baseStimulusXpPerUnit", "bodyweightCheckinXp"), loaded.overriddenKeys)

    val badFile = tempFolder.newFile("bad.json")
    badFile.writeText("""{ "notARealParam": 123 }""")
    val threw = runCatching { XpEconomyConfigJsonLoader.loadOverride(badFile) }.isFailure
    assertTrue("Expected unknown key to fail fast", threw)
  }

  @Test
  fun diffCli_computesBaselineVsModifiedDeltaAndWritesArtifacts() = runTest {
    val dbFile = tempFolder.newFile("diff.fitnotes")
    val overrideFile = tempFolder.newFile("xp_override.json")
    val outDir = tempFolder.newFolder("diff_out")
    SyntheticFitNotesDbBuilder.buildFullDatabase(dbFile)
    overrideFile.writeText(
      """
      {
        "baseStimulusXpPerUnit": 40.0,
        "prCritXp": 90
      }
      """.trimIndent(),
    )

    val exit = runCli(
      arrayOf(
        "diff",
        "--db",
        dbFile.absolutePath,
        "--config",
        overrideFile.absolutePath,
        "--out",
        outDir.absolutePath,
      ),
    )
    assertEquals(0, exit)

    val diffJson = outDir.resolve("diff.json")
    val diffHtml = outDir.resolve("diff.html")
    assertTrue(diffJson.isFile)
    assertTrue(diffHtml.isFile)

    val report = json
      .decodeFromString<SimDiffReport>(diffJson.readText(Charsets.UTF_8))

    assertTrue("Expected Bucket A XP to increase with higher stimulus XP & PR crit", report.deltaBucketAXp > 0)
    assertTrue("Expected Effort share to rise", report.deltaEffortSharePct > 0.0)
    assertEquals(report.modified.totalXp - report.baseline.totalXp, report.deltaTotalXp)
    assertTrue(diffHtml.readText(Charsets.UTF_8).contains("XpEconomyConfig A/B Diff"))
  }
}

package me.fru1t.gitgood.tools.sim

import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SimSnapshotExporterTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun exportSnapshot_writesValidFullDataSnapshotAndPairedDayWorkoutQueue() = runTest {
    val dbFile = tempFolder.newFile("export.fitnotes")
    val outDir = tempFolder.newFolder("export_out")
    SyntheticFitNotesDbBuilder.buildFullDatabase(dbFile)

    val exit = runCli(
      arrayOf(
        "export-snapshot",
        "--db",
        dbFile.absolutePath,
        "--date",
        "2026-01-09",
        "--out",
        outDir.absolutePath,
      ),
    )
    assertEquals(0, exit)

    val snapshotFile = outDir.resolve("snapshot.json")
    val queueFile = outDir.resolve("day_workout.json")
    assertTrue(snapshotFile.isFile)
    assertTrue(queueFile.isFile)

    val rawSnapshot = snapshotFile.readText(Charsets.UTF_8)
    assertFalse("Snapshot must never contain secrets", rawSnapshot.lowercase().contains("apikey"))
    val snapshot = SimSnapshotExporter.portabilityJson.decodeFromString(FullDataSnapshot.serializer(), rawSnapshot)

    // Schema & Day T-1 cutoff checks
    assertEquals(DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION, snapshot.schemaVersion)
    assertTrue("No active draft should remain", snapshot.drafts.isEmpty())
    assertTrue(snapshot.commits.isNotEmpty())
    assertTrue(
      "Every commit must be strictly before Day T (2026-01-09)",
      snapshot.commits.all { it.localDate.isBefore(LocalDate.of(2026, 1, 9)) },
    )
    assertTrue(snapshot.commits.any { it.localDate == LocalDate.of(2026, 1, 5) })
    assertTrue(snapshot.commits.any { it.localDate == LocalDate.of(2026, 1, 7) })

    // Referential integrity checks mirroring SnapshotIntegrityValidator & SnapshotHistoryIntegrityValidator
    val familyIds = snapshot.exerciseFamilies.mapTo(HashSet()) { it.id }
    val exerciseIds = snapshot.exercises.mapTo(HashSet()) { it.uuid }
    val versionById = snapshot.exerciseVersions.associateBy { it.id }
    assertEquals(snapshot.exerciseVersions.size, versionById.size)
    snapshot.exerciseVersions.forEach { v ->
      assertTrue(v.exerciseId in exerciseIds)
      assertTrue(v.familyId in familyIds)
    }
    snapshot.exercises.forEach { ex ->
      val active = versionById[ex.activeVersionId]
      assertTrue("Missing activeVersionId for ${ex.uuid}", active != null && active.exerciseId == ex.uuid)
    }
    val commitIds = snapshot.commits.mapTo(HashSet()) { it.id }
    val segIds = snapshot.commitSegments.mapTo(HashSet()) { it.id }
    val secIds = snapshot.commitSections.mapTo(HashSet()) { it.id }
    val cExIds = snapshot.commitExercises.mapTo(HashSet()) { it.id }
    val cSetIds = snapshot.commitSets.mapTo(HashSet()) { it.id }
    assertTrue(snapshot.commitSegments.all { it.commitId in commitIds })
    assertTrue(snapshot.commitSections.all { it.segmentId in segIds })
    assertTrue(snapshot.commitExercises.all { it.sectionId in secIds && it.exerciseId in exerciseIds })
    assertTrue(snapshot.commitSets.all { it.commitExerciseId in cExIds && it.exerciseVersionId in versionById })
    assertTrue(snapshot.predictionTelemetry.all { it.commitSetId == null || it.commitSetId in cSetIds })

    // Paired Day-T queue round-trip and ID alignment
    val queue = SimSnapshotExporter.portabilityJson.decodeFromString(
      DayWorkoutQueue.serializer(),
      queueFile.readText(Charsets.UTF_8),
    )
    assertEquals(1, queue.schemaVersion)
    assertEquals("2026-01-09", queue.date)
    assertEquals("Solid overload week", queue.workoutNote)
    assertEquals(4, queue.sets.size)
    assertEquals(2, queue.exercises.size)
    assertTrue(queue.sets.first().isWarmup)
    assertTrue(queue.sets.all { it.exerciseId in exerciseIds })
    assertEquals(listOf(0, 1, 2, 3), queue.sets.map { it.setIndex })
    assertTrue(queue.bodyweightKg != null && queue.bodyweightKg!! > 70.0)
  }

  @Test
  fun exportDay_extractsStrengthAndCardioMetricsWithoutFullReplay() = runTest {
    val dbFile = tempFolder.newFile("export_day.fitnotes")
    val outDir = tempFolder.newFolder("export_day_out")
    SyntheticFitNotesDbBuilder.buildFullDatabase(dbFile)

    val exit = runCli(
      arrayOf(
        "export-day",
        "--db",
        dbFile.absolutePath,
        "--date",
        "2026-01-07",
        "--out",
        outDir.absolutePath,
      ),
    )
    assertEquals(0, exit)

    assertFalse(outDir.resolve("snapshot.json").exists())
    val queueFile = outDir.resolve("day_workout.json")
    assertTrue(queueFile.isFile)

    val queue = SimSnapshotExporter.portabilityJson.decodeFromString(
      DayWorkoutQueue.serializer(),
      queueFile.readText(Charsets.UTF_8),
    )
    assertEquals(1, queue.schemaVersion)
    assertEquals("2026-01-07", queue.date)
    assertEquals(2, queue.exercises.size)
    assertEquals(3, queue.sets.size)

    val squatSets = queue.sets.filter { it.exerciseName == "Squat" }
    assertEquals(2, squatSets.size)
    assertEquals(100.0, squatSets[0].weightKg!!, 0.01)
    assertEquals(5, squatSets[0].reps)

    val cardioSet = queue.sets.first { it.exerciseName == "Synthetic Jog" }
    assertEquals(3218.688, cardioSet.distanceMeters!!, 1.0)
    assertEquals(900, cardioSet.durationSeconds)
  }

  @Test
  fun loadSeedRecords_loadsRealDefaultCatalogJson() {
    val loaded = SimCatalogLoader.loadSeedRecords()
    assertEquals(12, loaded.stationPresets.size)
    assertEquals(58, loaded.families.size)
    assertEquals(260, loaded.exercises.size)
    assertEquals(260, loaded.versions.size)
    assertTrue(loaded.exercises.any { it.canonicalName == "Squat" })
    assertTrue(loaded.exercises.any { it.canonicalName == "Cable Chest Press" })
    assertTrue(loaded.exercises.all { it.activeVersionId.isNotBlank() })
  }
}

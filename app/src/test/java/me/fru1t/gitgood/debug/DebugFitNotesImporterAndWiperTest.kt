package me.fru1t.gitgood.debug

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.history.DeleteCommitUseCase
import me.fru1t.gitgood.core.contracts.history.ImportFitNotesUseCase
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.seedloader.CatalogSeedLoader
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [35])
class DebugFitNotesImporterAndWiperTest {

  @get:Rule val hiltRule = HiltAndroidRule(this)
  @get:Rule val tempFolder = TemporaryFolder()

  @Inject lateinit var database: GitGoodDatabase
  @Inject lateinit var seedLoader: CatalogSeedLoader
  @Inject lateinit var exerciseStore: ExerciseStore
  @Inject lateinit var commitStore: CommitStore
  @Inject lateinit var importFitNotes: ImportFitNotesUseCase
  @Inject lateinit var deleteCommit: DeleteCommitUseCase
  @Inject lateinit var preferencesStore: PreferencesStore
  @Inject lateinit var draftStore: DraftStore
  @Inject lateinit var startDraft: StartDraftUseCase
  @Inject lateinit var mutateDraft: MutateDraftUseCase
  @Inject lateinit var completeSet: CompleteSetUseCase
  @Inject lateinit var finishWorkout: FinishWorkoutUseCase
  @Inject lateinit var finalizeSegment: FinalizeSegmentUseCase
  @Inject lateinit var timerController: TimerServiceController
  @Inject lateinit var clockProvider: ClockProvider
  @Inject lateinit var fakeClock: FakeClockProvider

  private lateinit var context: Context
  private lateinit var importer: DebugFitNotesImporter
  private lateinit var knownExerciseName: String

  @Before
  fun setUp() {
    hiltRule.inject()
    context = ApplicationProvider.getApplicationContext()
    fakeClock.setDateTime(LocalDate.of(2026, 4, 20), hour = 10, minute = 0, newZoneId = "UTC")
    val catalogAsset = File("../core/database/src/main/assets/catalog/default_catalog.json")
      .takeIf { it.isFile }
      ?: File("core/database/src/main/assets/catalog/default_catalog.json")
    runBlocking {
      seedLoader.seedFromJson(catalogAsset.readText(Charsets.UTF_8))
      knownExerciseName = exerciseStore.getAllExercises().first { !it.exercise.isHidden }.exercise.canonicalName
    }
    importer = DebugFitNotesImporter(context, importFitNotes, commitStore, deleteCommit, clockProvider)
  }

  @After
  fun tearDown() {
    timerController.stopAll()
    database.close()
  }

  @Test
  fun importRecent_selectsLatestXWorkoutsAnchoredToMaxDate_dropsUnmatchedAndPopulatesDroppedItems() = runBlocking {
    val dbFile = tempFolder.newFile("four_days.fitnotes")
    buildSyntheticFitNotesDb(
      dbFile,
      exercises = listOf(Triple(1L, knownExerciseName, "Chest"), Triple(2L, "Unmatched Machine Fly", "Chest")),
      logs = listOf(
        LogRow(1L, "2026-04-01", 60.0, 8),
        LogRow(1L, "2026-04-05", 65.0, 8),
        LogRow(1L, "2026-04-10", 70.0, 6),
        LogRow(2L, "2026-04-10", 30.0, 12),
        LogRow(1L, "2026-04-14", 75.0, 5),
        LogRow(2L, "2026-04-14", 35.0, 10),
        LogRow(2L, "2026-04-14", 35.0, 10),
      ),
    )
    val catalogCountBefore = exerciseStore.getAllExercises().size

    val receipt = importer.importRecent(dbFile.absolutePath, workoutCount = 2, overwriteDates = true, requestId = "r1", route = "TodayHub")
    assertEquals("ok", receipt.status)
    assertEquals("import_fitnotes", receipt.action)
    assertEquals(2, receipt.importedWorkoutCount)
    assertEquals(2, receipt.importedSetCount)
    assertEquals("2026-04-10", receipt.windowStartDate)
    assertEquals("2026-04-14", receipt.windowEndDate)
    assertEquals(listOf("Unmatched Machine Fly"), receipt.droppedExercises)
    assertEquals(3, receipt.droppedSetCount)
    assertEquals(1, receipt.droppedItems.size)
    val item = receipt.droppedItems.single()
    assertEquals("Unmatched Machine Fly", item.name)
    assertEquals("Chest", item.category)
    assertEquals(3, item.setCount)
    assertEquals(2, item.workoutCount)
    assertEquals(listOf("2026-04-10", "2026-04-14"), item.dates)
    assertEquals(catalogCountBefore, exerciseStore.getAllExercises().size)
    assertTrue(commitStore.getCommitsByDate(LocalDate.of(2026, 4, 1)).isEmpty())
    assertTrue(commitStore.getCommitsByDate(LocalDate.of(2026, 4, 5)).isEmpty())
    assertEquals(1, commitStore.getCommitsByDate(LocalDate.of(2026, 4, 10)).size)
    assertEquals(1, commitStore.getCommitsByDate(LocalDate.of(2026, 4, 14)).size)
  }

  @Test
  fun importRecent_overwritesExistingCommitOnImportedDate_withoutTouchingOtherDates() = runBlocking {
    val d0 = LocalDate.of(2026, 4, 2)
    val d2 = LocalDate.of(2026, 4, 12)
    logSingleSetWorkoutOn(d0, weightKg = 50.0, reps = 10)
    logSingleSetWorkoutOn(d2, weightKg = 55.0, reps = 8)
    val d0CommitId = commitStore.getCommitsByDate(d0).single().commit.id

    val dbFile = tempFolder.newFile("overwrite.fitnotes")
    buildSyntheticFitNotesDb(
      dbFile,
      exercises = listOf(Triple(1L, knownExerciseName, "Chest")),
      logs = listOf(LogRow(1L, "2026-04-12", 90.0, 5), LogRow(1L, "2026-04-12", 92.5, 5)),
    )

    val receipt = importer.importRecent(dbFile.absolutePath, workoutCount = 1, overwriteDates = true, requestId = "r2", route = "TodayHub")
    assertEquals("ok", receipt.status)
    assertEquals(listOf("2026-04-12"), receipt.overwrittenDates)
    assertEquals(1, receipt.importedWorkoutCount)
    assertEquals(2, receipt.importedSetCount)

    val d2Commits = commitStore.getCommitsByDate(d2)
    assertEquals(1, d2Commits.size)
    val sets = d2Commits.single().segments.flatMap { it.sections }.flatMap { it.exercises }.flatMap { it.sets }
    assertEquals(2, sets.size)
    assertEquals(d0CommitId, commitStore.getCommitsByDate(d0).single().commit.id)
  }

  @Test
  fun importRecent_allUnmatched_returnsErrorReceiptAndPreservesExistingCommitOnDate() = runBlocking {
    val d2 = LocalDate.of(2026, 4, 12)
    logSingleSetWorkoutOn(d2, weightKg = 55.0, reps = 8)
    val existingId = commitStore.getCommitsByDate(d2).single().commit.id

    val dbFile = tempFolder.newFile("all_unmatched.fitnotes")
    buildSyntheticFitNotesDb(
      dbFile,
      exercises = listOf(Triple(1L, "Completely Unknown Lift", "Arms")),
      logs = listOf(LogRow(1L, "2026-04-12", 25.0, 12)),
    )

    val receipt = importer.importRecent(dbFile.absolutePath, workoutCount = 1, overwriteDates = true, requestId = "r3", route = "TodayHub")
    assertEquals("error", receipt.status)
    assertEquals(listOf("Completely Unknown Lift"), receipt.droppedExercises)
    assertEquals(1, receipt.droppedSetCount)
    assertEquals(1, receipt.droppedItems.size)
    assertEquals(existingId, commitStore.getCommitsByDate(d2).single().commit.id)
  }

  @Test
  fun wipeDb_resetsRoomReseedsCatalogAndStarterPlans_resetsStreakPreservesUnitPrefs() = runBlocking {
    logSingleSetWorkoutOn(LocalDate.of(2026, 4, 18), weightKg = 60.0, reps = 8)
    preferencesStore.updatePreferences {
      it.copy(
        unitSystem = UnitSystem.METRIC,
        activeBranchId = "branch_custom",
        effectiveStreakRaw = 5.0,
        consecutiveMissedDays = 2,
        lastCatchupLocalDate = LocalDate.of(2026, 4, 18),
        unviewedRewindSeasonId = SeasonId.parse("2026-Q1"),
        pendingInjuryCheckinIds = setOf("inj_1"),
        layoffReentryStartLocalDate = LocalDate.of(2026, 4, 10),
      )
    }

    val entryPoint = EntryPointAccessors.fromApplication(context, DebugEntryPoint::class.java)
    val receipt = DebugDbWiper.wipe(context, entryPoint, requestId = "w1", route = "TodayHub")

    assertEquals("ok", receipt.status)
    assertEquals("wipe_db", receipt.action)
    assertTrue(commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1)).isEmpty())
    assertTrue(exerciseStore.getAllExercises().isNotEmpty())
    assertTrue(database.planningDao().countTemplates() > 0)

    val prefs = preferencesStore.getPreferences()
    assertEquals(UnitSystem.METRIC, prefs.unitSystem)
    assertNull(prefs.activeBranchId)
    assertEquals(0.0, prefs.effectiveStreakRaw, 1e-6)
    assertEquals(0, prefs.consecutiveMissedDays)
    assertNull(prefs.lastCatchupLocalDate)
    assertNull(prefs.unviewedRewindSeasonId)
    assertFalse(prefs.pendingInjuryCheckinIds.isNotEmpty())
    assertNull(prefs.layoffReentryStartLocalDate)
  }

  @Test
  fun statusReceiptWriter_writesRunningAndFinalJsonReadableAtTargetPath() {
    val outFile = File(tempFolder.root, "sim/gg_last_action_status.json")
    val req = DebugLaunchRequest(statusOutPath = outFile.absolutePath, statusRequestId = "req_99")
    DebugStatusReceiptWriter.writeRunning(context, req, "import_fitnotes", "Starting...", 1000L, LocalDate.of(2026, 4, 20))
    val running = Json.decodeFromString(DebugActionStatusReceipt.serializer(), outFile.readText(Charsets.UTF_8))
    assertEquals("running", running.status)
    assertEquals("req_99", running.requestId)

    val finalReceipt = DebugActionStatusReceipt(
      requestId = "req_99",
      action = "import_fitnotes",
      status = "ok",
      message = "Done",
      importedWorkoutCount = 2,
      overwrittenDates = listOf("2026-04-12"),
      droppedItems = listOf(DebugDroppedExerciseItem(name = "Cable Fly", category = "Chest", setCount = 3, workoutCount = 1, dates = listOf("2026-04-12"))),
      writtenAtUtcMs = 2000L,
    )
    DebugStatusReceiptWriter.write(context, outFile.absolutePath, finalReceipt)
    val parsed = Json.decodeFromString(DebugActionStatusReceipt.serializer(), outFile.readText(Charsets.UTF_8))
    assertEquals("ok", parsed.status)
    assertEquals(2, parsed.importedWorkoutCount)
    assertEquals(listOf("2026-04-12"), parsed.overwrittenDates)
    assertEquals("Cable Fly", parsed.droppedItems.single().name)
  }

  private suspend fun logSingleSetWorkoutOn(date: LocalDate, weightKg: Double, reps: Int) {
    fakeClock.setDateTime(date, hour = 10, minute = 0, newZoneId = "UTC")
    val known = exerciseStore.getAllExercises().first { !it.exercise.isHidden }
    startDraft.start(LaunchSource.BlankSlate, effortSlider = 5)
    val secId = (mutateDraft.addExerciseSection(known.exercise.uuid) as AppResult.Ok).value
    val draftExId = draftStore.getActiveDraft()!!.sections.first { it.section.id == secId }.exercises.first().exercise.id
    val req = AddSetsRequest.Manual(anchor = weightKg, reactive = reps, count = 1)
    val setId = (mutateDraft.addPlannedSets(draftExId, req) as AppResult.Ok).value.single()
    completeSet.completeAsPlanned(setId)
    val ref = (finishWorkout.finish() as AppResult.Ok).value
    finalizeSegment.finalize(ref.segmentId)
  }

  private data class LogRow(val exId: Long, val date: String, val weight: Double, val reps: Int)

  private fun buildSyntheticFitNotesDb(
    file: File,
    exercises: List<Triple<Long, String, String>>,
    logs: List<LogRow>,
  ) {
    SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
      db.execSQL("CREATE TABLE Category (_id INTEGER PRIMARY KEY, name TEXT NOT NULL)")
      val cats = exercises.map { it.third }.distinct().withIndex().associate { (i, c) -> c to (i + 1L) }
      cats.forEach { (name, id) -> db.execSQL("INSERT INTO Category VALUES ($id, ?)", arrayOf<Any>(name)) }
      db.execSQL("CREATE TABLE exercise (_id INTEGER PRIMARY KEY, name TEXT NOT NULL, category_id INTEGER NOT NULL, exercise_type_id INTEGER, weight_unit_id INTEGER NOT NULL DEFAULT 0)")
      exercises.forEach { (id, name, cat) -> db.execSQL("INSERT INTO exercise VALUES ($id, ?, ${cats.getValue(cat)}, 0, 0)", arrayOf<Any>(name)) }
      db.execSQL("CREATE TABLE training_log (_id INTEGER PRIMARY KEY, exercise_id INTEGER NOT NULL, date TEXT NOT NULL, metric_weight REAL NOT NULL, reps INTEGER NOT NULL)")
      logs.forEachIndexed { idx, r -> db.execSQL("INSERT INTO training_log VALUES (${idx + 1}, ${r.exId}, '${r.date}', ${r.weight}, ${r.reps})") }
    }
  }
}

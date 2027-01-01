package me.fru1t.gitgood.debug

import android.content.Context
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef

/** Serialized, app-scoped async executor for Time-Machine `adb` launch requests and two-phase status receipts. */
internal object DebugLaunchDispatcher {
  private val appScope = CoroutineScope(SupervisorJob())
  private val actionMutex = Mutex()

  fun dispatch(
    appContext: Context,
    entryPoint: DebugEntryPoint,
    request: DebugLaunchRequest,
    player: DebugWorkoutQueuePlayer?,
    onClearQueue: () -> Unit,
    onNavRoute: (NavRoute) -> Unit,
  ) {
    val clock = entryPoint.clockProvider()
    val wantsReceipt = request.statusOutPath != null || request.statusRequestId != null
    val primaryAction = when {
      request.wipeDb -> "wipe_db"
      request.fitnotesImportPath != null -> "import_fitnotes"
      else -> request.workoutAction.key
    }
    if (wantsReceipt) {
      DebugStatusReceiptWriter.writeRunning(
        context = appContext,
        request = request,
        action = primaryAction,
        message = "Starting $primaryAction on device...",
        nowUtcMs = clock.nowUtcMillis(),
        clockDate = clock.currentLocalDate(),
      )
    }

    appScope.launch(entryPoint.dispatchers().io) {
      actionMutex.withLock {
        try {
          val scenarioResult = applyScenarioOrClock(appContext, entryPoint, request)
          if (request.wipeDb) {
            onClearQueue()
            val receipt = DebugDbWiper.wipe(appContext, entryPoint, request.statusRequestId, request.rawRoute ?: "TodayHub")
            DebugOverlayController.postEvent(receipt.message, isWarning = false)
            if (wantsReceipt) DebugStatusReceiptWriter.write(appContext, request.statusOutPath, receipt)
          }
          if (request.fitnotesImportPath != null) {
            runFitNotesImport(appContext, entryPoint, request, wantsReceipt)
          }
          if (request.workoutQueuePath != null) {
            if (request.snapshotPath == null && request.scenario == null && request.fitnotesImportPath == null) {
              entryPoint.catalogSeedLoader().seedFromAssetsIfPresent(appContext)
            }
            handleDebugQueueLaunch(appContext, request, player!!, clock) { msg, warn ->
              DebugOverlayController.postEvent(msg, isWarning = warn)
            }
          }
          val targetRoute = request.rawRoute ?: if (request.wipeDb || request.fitnotesImportPath != null) "TodayHub" else null
          if (targetRoute != null) {
            val resolved = DebugLaunchExtras.parseRoute(targetRoute, buildRouteContext(entryPoint, scenarioResult))
            if (resolved != null) onNavRoute(resolved) else DebugOverlayController.postEvent("Unknown debug_route '$targetRoute'.", isWarning = true)
          }
        } catch (t: Throwable) {
          val msg = "${t::class.simpleName}: ${t.message ?: "Unexpected failure"}"
          DebugOverlayController.postEvent("Debug action failed: $msg", isWarning = true)
          if (wantsReceipt) {
            val err = DebugActionStatusReceipt(
              requestId = request.statusRequestId,
              action = primaryAction,
              status = "error",
              message = msg,
              route = request.rawRoute,
              clockDate = clock.currentLocalDate().toString(),
              writtenAtUtcMs = clock.nowUtcMillis(),
            )
            DebugStatusReceiptWriter.write(appContext, request.statusOutPath, err)
          }
        }
      }
    }
  }

  private suspend fun applyScenarioOrClock(
    appContext: Context,
    entryPoint: DebugEntryPoint,
    request: DebugLaunchRequest,
  ): DebugScenarioResult? {
    val clock = entryPoint.clockProvider()
    when {
      request.snapshotPath != null -> {
        val res = entryPoint.importDataFile().restoreOverwrite(request.snapshotPath)
        if (res is AppResult.Err) {
          DebugOverlayController.postEvent("Snapshot failed: ${formatDebugAppError(res.error)}", isWarning = true)
        } else {
          DebugOverlayController.postEvent("Restored ${(res as AppResult.Ok).value.restoredCommitCount} commits.")
          request.clockDate?.let { PlatformClockOverride.pinDate(it, context = appContext) }
          if (request.scenario != DebugScenario.PENDING_DEBRIEF) entryPoint.runLazyCatchUp().runIfNeeded()
        }
      }
      request.scenario != null -> {
        val seeder = DebugScenarioSeeder(
          appContext, entryPoint.database(), entryPoint.catalogSeedLoader(),
          entryPoint.exerciseStore(), entryPoint.draftStore(), entryPoint.commitStore(),
          entryPoint.manageBranchCycle(), entryPoint.startDraft(), entryPoint.observeActiveDraft(),
          entryPoint.completeSet(), entryPoint.finishWorkout(), entryPoint.finalizeSegment(), clock,
        )
        val result = seeder.seed(request.scenario)
        DebugOverlayController.postEvent("Seeded scenario: ${request.scenario.key}")
        if (request.scenario != DebugScenario.PENDING_DEBRIEF && request.clockDate != null) {
          entryPoint.runLazyCatchUp().runIfNeeded()
        }
        return result
      }
      request.clockDate != null -> {
        entryPoint.runLazyCatchUp().runIfNeeded()
        DebugOverlayController.postEvent("Clock pinned: ${request.clockDate}")
      }
      request.clearClock -> {
        entryPoint.runLazyCatchUp().runIfNeeded()
        DebugOverlayController.postEvent("Clock reset to real time")
      }
    }
    return null
  }

  private suspend fun runFitNotesImport(
    appContext: Context,
    entryPoint: DebugEntryPoint,
    request: DebugLaunchRequest,
    wantsReceipt: Boolean,
  ) {
    val clock = entryPoint.clockProvider()
    val countWarning = request.warnings.firstOrNull { it.contains(DebugLaunchExtras.EXTRA_FITNOTES_WORKOUT_COUNT) }
    val receipt = if (request.fitnotesWorkoutCount == null && countWarning != null) {
      DebugActionStatusReceipt(
        requestId = request.statusRequestId,
        action = "import_fitnotes",
        status = "error",
        message = countWarning,
        route = request.rawRoute ?: "TodayHub",
        clockDate = clock.currentLocalDate().toString(),
        writtenAtUtcMs = clock.nowUtcMillis(),
      )
    } else {
      if (request.snapshotPath == null && request.scenario == null) {
        entryPoint.catalogSeedLoader().seedFromAssetsIfPresent(appContext)
      }
      DebugFitNotesImporter(
        appContext, entryPoint.importFitNotes(), entryPoint.commitStore(), entryPoint.deleteCommit(), clock,
      ).importRecent(
        filePath = request.fitnotesImportPath!!,
        workoutCount = request.fitnotesWorkoutCount ?: 14,
        overwriteDates = request.fitnotesOverwriteDates,
        requestId = request.statusRequestId,
        route = request.rawRoute ?: "TodayHub",
      )
    }
    DebugOverlayController.postEvent(receipt.message, isWarning = receipt.status == "error" || receipt.droppedItems.isNotEmpty())
    if (wantsReceipt) DebugStatusReceiptWriter.write(appContext, request.statusOutPath, receipt)
  }

  private suspend fun buildRouteContext(
    entryPoint: DebugEntryPoint,
    scenarioResult: DebugScenarioResult?,
  ): DebugRouteContext {
    val activeDraft = entryPoint.observeActiveDraft().observe().first()
    val firstSetId = activeDraft?.sections?.flatMap { it.exercises }?.flatMap { it.sets }?.firstOrNull()?.setId
    val pendingSeg = scenarioResult?.pendingDebrief
      ?: entryPoint.commitStore().getPendingDebriefSegments().firstOrNull()?.let { ref ->
        PendingDebriefRef(ref.commitId, ref.segmentId, ref.localDate, ref.originType)
      }
    val latestCommitId = pendingSeg?.commitId
      ?: entryPoint.commitStore().getCommitsFromDate(LocalDate.of(1970, 1, 1))
        .maxByOrNull { it.commit.localDate }?.commit?.id

    return DebugRouteContext(
      activeDraftId = scenarioResult?.activeDraftId ?: activeDraft?.draftId,
      firstDraftSetId = firstSetId,
      pendingDebrief = pendingSeg,
      latestCommitId = latestCommitId,
    )
  }
}

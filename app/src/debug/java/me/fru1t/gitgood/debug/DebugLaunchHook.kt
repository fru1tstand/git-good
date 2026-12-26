package me.fru1t.gitgood.debug

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import dagger.hilt.android.EntryPointAccessors
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.NavRoute

/**
 * Debug-only coordinator invoked from minimal hooks in `MainActivity` and `AppNavHost`.
 * Handles `adb` launch extras, Time-Machine clock pinning, scenario seeding, snapshot restore,
 * and the lightweight collapsible queue overlay pill.
 */
internal object DebugLaunchHook {
  private val pendingNavRoute = MutableStateFlow<NavRoute?>(null)
  private val statusBanner = MutableStateFlow<String?>(null)
  private val queueState = MutableStateFlow(DebugQueueUiState())

  @Volatile
  private var suppressNextAutoCatchUp: Boolean = false

  @Volatile
  private var activeQueuePlayer: DebugWorkoutQueuePlayer? = null

  @Volatile
  private var ioDispatcher: CoroutineDispatcher? = null

  private var queueCollectorJob: Job? = null

  fun shouldRunAutoCatchUp(): Boolean {
    if (!suppressNextAutoCatchUp) return true
    suppressNextAutoCatchUp = false
    return false
  }

  fun handleIntent(activity: ComponentActivity, intent: Intent?) {
    // Hydrate persisted Time-Machine clock BEFORE early-return so cold relaunches keep mock date.
    PlatformClockOverride.hydrateIfNeeded(activity.applicationContext)
    val request = DebugLaunchExtras.parse(intent)
    if (!request.hasAnyAction) {
      suppressNextAutoCatchUp = false
      return
    }

    val entryPoint = EntryPointAccessors.fromApplication(
      activity.applicationContext,
      DebugEntryPoint::class.java,
    )
    ioDispatcher = entryPoint.dispatchers().io

    if (request.clearClock) {
      PlatformClockOverride.clear(context = activity.applicationContext)
    }
    request.clockDate?.let {
      PlatformClockOverride.pinDate(it, context = activity.applicationContext)
    }
    suppressNextAutoCatchUp = request.scenario == DebugScenario.PENDING_DEBRIEF

    if (request.warnings.isNotEmpty()) {
      statusBanner.value = request.warnings.joinToString(" ")
    }

    val player = DebugWorkoutQueuePlayer(
      exerciseStore = entryPoint.exerciseStore(),
      startDraft = entryPoint.startDraft(),
      observeActiveDraft = entryPoint.observeActiveDraft(),
      mutateDraft = entryPoint.mutateDraft(),
      completeSet = entryPoint.completeSet(),
      finishWorkout = entryPoint.finishWorkout(),
      draftStore = entryPoint.draftStore(),
      finalizeSegment = entryPoint.finalizeSegment(),
      markLootboxOpened = entryPoint.markLootboxOpened(),
    )
    activeQueuePlayer = player

    queueCollectorJob?.cancel()
    queueCollectorJob = activity.lifecycleScope.launch {
      player.state.collect { queueState.value = it }
    }

    activity.lifecycleScope.launch {
      withContext(entryPoint.dispatchers().io) {
        val seeder = DebugScenarioSeeder(
          context = activity.applicationContext,
          database = entryPoint.database(),
          catalogSeedLoader = entryPoint.catalogSeedLoader(),
          exerciseStore = entryPoint.exerciseStore(),
          draftStore = entryPoint.draftStore(),
          commitStore = entryPoint.commitStore(),
          manageBranchCycle = entryPoint.manageBranchCycle(),
          startDraft = entryPoint.startDraft(),
          observeActiveDraft = entryPoint.observeActiveDraft(),
          completeSet = entryPoint.completeSet(),
          finishWorkout = entryPoint.finishWorkout(),
          finalizeSegment = entryPoint.finalizeSegment(),
          clockProvider = entryPoint.clockProvider(),
        )

        var scenarioResult: DebugScenarioResult? = null
        when {
          request.snapshotPath != null -> {
            val res = entryPoint.importDataFile().restoreOverwrite(request.snapshotPath)
            if (res is AppResult.Err) {
              statusBanner.value = "Snapshot failed: ${res.error}"
            } else {
              val receipt = (res as AppResult.Ok).value
              statusBanner.value = "Restored ${receipt.restoredCommitCount} commits."
              request.clockDate?.let {
                PlatformClockOverride.pinDate(it, context = activity.applicationContext)
              }
              if (request.scenario != DebugScenario.PENDING_DEBRIEF) {
                entryPoint.runLazyCatchUp().runIfNeeded()
              }
            }
          }
          request.scenario != null -> {
            scenarioResult = seeder.seed(request.scenario)
            statusBanner.value = "Seeded scenario: ${request.scenario.key}"
            if (request.scenario != DebugScenario.PENDING_DEBRIEF && request.clockDate != null) {
              entryPoint.runLazyCatchUp().runIfNeeded()
            }
          }
          request.clockDate != null -> {
            entryPoint.runLazyCatchUp().runIfNeeded()
            statusBanner.value = "Clock pinned: ${request.clockDate}"
          }
          request.clearClock -> {
            entryPoint.runLazyCatchUp().runIfNeeded()
            statusBanner.value = "Clock reset to real time"
          }
        }

        if (request.workoutQueuePath != null) {
          val queueRes = player.loadFromPath(activity.applicationContext, request.workoutQueuePath)
          if (queueRes is AppResult.Err) {
            statusBanner.value = "Queue failed: ${queueRes.error}"
          } else {
            executeWorkoutAction(request.workoutAction, player, entryPoint.clockProvider().currentLocalDate())
          }
        }

        if (request.rawRoute != null) {
          val routeContext = buildRouteContext(entryPoint, scenarioResult)
          val resolved = DebugLaunchExtras.parseRoute(request.rawRoute, routeContext)
          if (resolved != null) {
            pendingNavRoute.value = resolved
          } else {
            statusBanner.value = "Unknown debug_route '${request.rawRoute}'."
          }
        }
      }
    }
  }

  private suspend fun buildRouteContext(
    entryPoint: DebugEntryPoint,
    scenarioResult: DebugScenarioResult?,
  ): DebugRouteContext {
    val activeDraft = entryPoint.observeActiveDraft().observe().first()
    val firstSetId = activeDraft?.sections?.flatMap { it.exercises }?.flatMap { it.sets }?.firstOrNull()?.setId
    val pendingSeg = scenarioResult?.pendingDebrief
      ?: entryPoint.commitStore().getPendingDebriefSegments().firstOrNull()?.let { ref ->
        me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef(ref.commitId, ref.segmentId, ref.localDate, ref.originType)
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

  @Composable
  fun ObserveNavigation(navController: NavHostController) {
    val route by pendingNavRoute.collectAsState()
    LaunchedEffect(route) {
      val target = route ?: return@LaunchedEffect
      navController.popBackStack<NavRoute.TodayHub>(inclusive = false)
      if (target != NavRoute.TodayHub) {
        navController.navigate(target) {
          launchSingleTop = true
        }
      }
      pendingNavRoute.value = null
    }
  }

  @Composable
  fun Overlay(
    navController: NavHostController,
    modifier: Modifier = Modifier,
  ) {
    val pinnedDate by PlatformClockOverride.pinnedDate.collectAsState()
    val queue by queueState.collectAsState()
    val banner by statusBanner.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    if (pinnedDate == null && !queue.isLoaded && banner.isNullOrBlank()) return

    DebugOverlay(
      pinnedDate = pinnedDate,
      queueState = queue,
      statusBanner = banner,
      onSimulateNextSet = {
        val player = activeQueuePlayer ?: return@DebugOverlay
        val io = ioDispatcher ?: return@DebugOverlay
        scope.launch {
          if (withContext(io) { player.simulateNextSet() } is AppResult.Ok) {
            navController.navigate(NavRoute.ActiveWorkout) { launchSingleTop = true }
          }
        }
      },
      onSimulateNextWorkout = {
        val player = activeQueuePlayer ?: return@DebugOverlay
        val io = ioDispatcher ?: return@DebugOverlay
        scope.launch {
          val res = withContext(io) { player.simulateNextWorkout() }
          if (res is AppResult.Ok) {
            val ref = res.value
            navController.navigate(NavRoute.Debrief(ref.commitId, ref.segmentId, DebriefLaunchMode.LIVE)) {
              launchSingleTop = true
            }
          }
        }
      },
      onClearClock = {
        PlatformClockOverride.clear(context = context)
        statusBanner.value = null
      },
      onDismissAndClear = {
        scope.launch { activeQueuePlayer?.clear() }
        statusBanner.value = null
      },
      modifier = modifier,
    )
  }

  private suspend fun executeWorkoutAction(
    action: DebugWorkoutAction,
    player: DebugWorkoutQueuePlayer,
    today: LocalDate,
  ) {
    when (action) {
      DebugWorkoutAction.QUEUE -> Unit
      DebugWorkoutAction.STAGE -> when (val res = player.stageAll()) {
        is AppResult.Ok -> statusBanner.value = "Staged ${res.value.setCount} sets on $today"
        is AppResult.Err -> statusBanner.value = "Stage failed: ${res.error}"
      }
      DebugWorkoutAction.FINISH_FINALIZED -> when (val res = player.finishAll(finalize = true)) {
        is AppResult.Ok -> statusBanner.value = "Saved finished workout (${res.value.setCount} sets) on $today"
        is AppResult.Err -> statusBanner.value = "Finish failed: ${res.error}"
      }
    }
  }
}

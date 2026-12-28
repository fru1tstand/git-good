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
import kotlinx.coroutines.delay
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
    // Hydrate persisted Time-Machine clock & overlay visibility BEFORE early-return.
    PlatformClockOverride.hydrateIfNeeded(activity.applicationContext)
    DebugOverlayController.hydrateIfNeeded(activity.applicationContext)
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
    DebugOverlayController.configureClock(entryPoint.clockProvider())

    if (request.clearClock) {
      PlatformClockOverride.clear(context = activity.applicationContext)
    }
    request.clockDate?.let {
      PlatformClockOverride.pinDate(it, context = activity.applicationContext)
    }
    request.overlayVisible?.let {
      DebugOverlayController.setEnabled(it, context = activity.applicationContext)
    }
    suppressNextAutoCatchUp = request.scenario == DebugScenario.PENDING_DEBRIEF

    if (request.warnings.isNotEmpty()) {
      DebugOverlayController.postEvent(request.warnings.joinToString(" "), isWarning = true)
    }

    val hasAsyncWork = request.snapshotPath != null ||
      request.scenario != null ||
      request.clockDate != null ||
      request.clearClock ||
      request.workoutQueuePath != null ||
      request.rawRoute != null
    if (!hasAsyncWork) return

    val player = when {
      request.workoutQueuePath != null -> createQueuePlayer(entryPoint).also { created ->
        activeQueuePlayer = created
        queueCollectorJob?.cancel()
        queueCollectorJob = activity.lifecycleScope.launch {
          created.state.collect { queueState.value = it }
        }
      }
      request.snapshotPath != null || request.scenario != null -> {
        queueCollectorJob?.cancel()
        activeQueuePlayer = null
        queueState.value = DebugQueueUiState()
        null
      }
      else -> null
    }

    activity.lifecycleScope.launch {
      withContext(entryPoint.dispatchers().io) {
        var scenarioResult: DebugScenarioResult? = null
        when {
          request.snapshotPath != null -> {
            val res = entryPoint.importDataFile().restoreOverwrite(request.snapshotPath)
            if (res is AppResult.Err) {
              DebugOverlayController.postEvent("Snapshot failed: ${formatDebugAppError(res.error)}", isWarning = true)
            } else {
              val receipt = (res as AppResult.Ok).value
              DebugOverlayController.postEvent("Restored ${receipt.restoredCommitCount} commits.")
              request.clockDate?.let { PlatformClockOverride.pinDate(it, context = activity.applicationContext) }
              if (request.scenario != DebugScenario.PENDING_DEBRIEF) entryPoint.runLazyCatchUp().runIfNeeded()
            }
          }
          request.scenario != null -> {
            val seeder = DebugScenarioSeeder(
              activity.applicationContext, entryPoint.database(), entryPoint.catalogSeedLoader(),
              entryPoint.exerciseStore(), entryPoint.draftStore(), entryPoint.commitStore(),
              entryPoint.manageBranchCycle(), entryPoint.startDraft(), entryPoint.observeActiveDraft(),
              entryPoint.completeSet(), entryPoint.finishWorkout(), entryPoint.finalizeSegment(),
              entryPoint.clockProvider(),
            )
            scenarioResult = seeder.seed(request.scenario)
            DebugOverlayController.postEvent("Seeded scenario: ${request.scenario.key}")
            if (request.scenario != DebugScenario.PENDING_DEBRIEF && request.clockDate != null) {
              entryPoint.runLazyCatchUp().runIfNeeded()
            }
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

        if (request.workoutQueuePath != null) {
          if (request.snapshotPath == null && request.scenario == null) {
            entryPoint.catalogSeedLoader().seedFromAssetsIfPresent(activity.applicationContext)
          }
          handleDebugQueueLaunch(
            context = activity.applicationContext,
            request = request,
            player = player!!,
            clock = entryPoint.clockProvider(),
            onEvent = { msg, warn -> DebugOverlayController.postEvent(msg, isWarning = warn) },
          )
        }

        if (request.rawRoute != null) {
          val resolved = DebugLaunchExtras.parseRoute(request.rawRoute, buildRouteContext(entryPoint, scenarioResult))
          if (resolved != null) {
            pendingNavRoute.value = resolved
          } else {
            DebugOverlayController.postEvent("Unknown debug_route '${request.rawRoute}'.", isWarning = true)
          }
        }
      }
    }
  }

  private fun createQueuePlayer(entryPoint: DebugEntryPoint): DebugWorkoutQueuePlayer =
    DebugWorkoutQueuePlayer(
      entryPoint.exerciseStore(), entryPoint.startDraft(), entryPoint.observeActiveDraft(),
      entryPoint.mutateDraft(), entryPoint.completeSet(), entryPoint.finishWorkout(),
      entryPoint.draftStore(), entryPoint.finalizeSegment(), entryPoint.markLootboxOpened(),
    )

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
      val isSingletonTarget = target == NavRoute.ActiveWorkout || target == NavRoute.TodayHub
      val currentRouteClass = navController.currentBackStackEntry?.destination?.route
        ?.substringBefore('/')
        ?.substringBefore('?')
      val alreadyAtSingleton = isSingletonTarget && currentRouteClass == target::class.qualifiedName
      if (!alreadyAtSingleton) {
        navController.popBackStack<NavRoute.TodayHub>(inclusive = false)
        if (target != NavRoute.TodayHub) {
          navController.navigate(target) {
            launchSingleTop = true
          }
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
    val overlayEnabled by DebugOverlayController.enabled.collectAsState()
    val pinnedDate by PlatformClockOverride.pinnedDate.collectAsState()
    val queue by queueState.collectAsState()
    val events by DebugOverlayController.events.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(events) {
      while (true) {
        val waitMs = DebugOverlayController.nextEvictionDelayMs() ?: break
        if (waitMs > 0L) delay(waitMs)
        DebugOverlayController.evictExpired()
      }
    }

    if (!overlayEnabled || (pinnedDate == null && !queue.isLoaded && events.isEmpty())) return

    DebugOverlay(
      pinnedDate = pinnedDate,
      queueState = queue,
      events = events,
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
        DebugOverlayController.clearEvents()
      },
      onDismissAndClear = {
        scope.launch { activeQueuePlayer?.clear() }
        DebugOverlayController.clearEvents()
      },
      modifier = modifier,
    )
  }
}

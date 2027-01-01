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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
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
    val appContext = activity.applicationContext
    // Hydrate persisted Time-Machine clock & overlay visibility BEFORE early-return.
    PlatformClockOverride.hydrateIfNeeded(appContext)
    DebugOverlayController.hydrateIfNeeded(appContext)
    val request = DebugLaunchExtras.parse(intent)
    if (!request.hasAnyAction) {
      suppressNextAutoCatchUp = false
      return
    }

    val entryPoint = EntryPointAccessors.fromApplication(appContext, DebugEntryPoint::class.java)
    ioDispatcher = entryPoint.dispatchers().io
    DebugOverlayController.configureClock(entryPoint.clockProvider())

    if (request.clearClock) {
      PlatformClockOverride.clear(context = appContext)
    }
    request.clockDate?.let {
      PlatformClockOverride.pinDate(it, context = appContext)
    }
    request.overlayVisible?.let {
      DebugOverlayController.setEnabled(it, context = appContext)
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
      request.fitnotesImportPath != null ||
      request.wipeDb ||
      request.rawRoute != null
    if (!hasAsyncWork) return

    val clearQueueState = {
      queueCollectorJob?.cancel()
      activeQueuePlayer = null
      queueState.value = DebugQueueUiState()
    }
    val player = when {
      request.workoutQueuePath != null -> createQueuePlayer(entryPoint).also { created ->
        activeQueuePlayer = created
        queueCollectorJob?.cancel()
        queueCollectorJob = activity.lifecycleScope.launch {
          created.state.collect { queueState.value = it }
        }
      }
      request.snapshotPath != null || request.scenario != null || request.wipeDb -> {
        clearQueueState()
        null
      }
      else -> null
    }

    DebugLaunchDispatcher.dispatch(
      appContext = appContext,
      entryPoint = entryPoint,
      request = request,
      player = player,
      onClearQueue = clearQueueState,
      onNavRoute = { resolved -> pendingNavRoute.value = resolved },
    )
  }

  private fun createQueuePlayer(entryPoint: DebugEntryPoint): DebugWorkoutQueuePlayer =
    DebugWorkoutQueuePlayer(
      entryPoint.exerciseStore(), entryPoint.startDraft(), entryPoint.observeActiveDraft(),
      entryPoint.mutateDraft(), entryPoint.completeSet(), entryPoint.finishWorkout(),
      entryPoint.draftStore(), entryPoint.finalizeSegment(), entryPoint.markLootboxOpened(),
    )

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

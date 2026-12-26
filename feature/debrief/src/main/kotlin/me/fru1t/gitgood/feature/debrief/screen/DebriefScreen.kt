package me.fru1t.gitgood.feature.debrief.screen

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.components.CalibrationDiffDrawer
import me.fru1t.gitgood.feature.debrief.components.DebriefBodySection
import me.fru1t.gitgood.feature.debrief.components.DebriefInputPhase
import me.fru1t.gitgood.feature.debrief.components.DebriefLootChestCard
import me.fru1t.gitgood.feature.debrief.components.DebriefLootRoomOverlay
import me.fru1t.gitgood.feature.debrief.components.DebriefMuscleStaminaCard
import me.fru1t.gitgood.feature.debrief.components.DebriefPredictionEngineCard
import me.fru1t.gitgood.feature.debrief.components.DebriefSummarySection
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEffect
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiState
import me.fru1t.gitgood.feature.debrief.viewmodel.DebriefViewModel

/** Stateful Hilt-backed route for Post-Workout Debrief & Loot Chest (`View 12`). */
@Composable
fun DebriefRoute(
  onNavigateToTodayHub: () -> Unit,
  onNavigateToCommitDetail: (NavRoute.CommitDetail) -> Unit,
  onNavigateToMuscleDeepDive: (NavRoute.MuscleDeepDive) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: DebriefViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        DebriefUiEffect.NavigateToTodayHub -> onNavigateToTodayHub()
        is DebriefUiEffect.NavigateToCommitDetail -> {
          onNavigateToCommitDetail(
            NavRoute.CommitDetail(
              commitId = effect.commitId,
              startInAmendMode = effect.startInAmendMode,
            ),
          )
        }
        is DebriefUiEffect.NavigateToMuscleDeepDive -> {
          onNavigateToMuscleDeepDive(
            NavRoute.MuscleDeepDive(
              muscleId = effect.muscleId,
              initialExerciseId = effect.initialExerciseId,
            ),
          )
        }
      }
    }
  }

  DebriefScreen(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

/** Stateless Obsidian Forge UI for Post-Workout Debrief & Loot Chest (`View 12`). */
@Composable
fun DebriefScreen(
  state: DebriefUiState,
  onEvent: (DebriefUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors

  Scaffold(
    containerColor = colors.canvas,
    contentColor = colors.inkPrimary,
    modifier = modifier
      .fillMaxSize()
      .testTag("debrief_screen"),
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(colors.canvas)
        .padding(innerPadding),
    ) {
      StateHost(
        state = state.loadState,
        modifier = Modifier.fillMaxSize(),
        onRetry = { onEvent(DebriefUiEvent.RetryLoad) },
        onEmptyAction = { onEvent(DebriefUiEvent.DoneClicked) },
      ) { content ->
        DebriefSuccessHost(
          content = content,
          onEvent = onEvent,
        )
      }
    }
  }
}

@Composable
private fun DebriefSuccessHost(
  content: DebriefContent,
  onEvent: (DebriefUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val density = LocalDensity.current
  val scrollState = rememberScrollState()

  val isFinalized = content.finalizationStatus != FinalizationStatus.PENDING_DEBRIEF
  var replayKey by remember(content.segmentId) { mutableIntStateOf(0) }
  var replayUnopenedChest by remember(content.segmentId) { mutableStateOf(false) }
  var lootRoomOpen by remember(content.segmentId) { mutableStateOf(false) }
  var lootRoomClosing by remember(content.segmentId) { mutableStateOf(false) }
  var hostOriginInRoot by remember(content.segmentId) { mutableStateOf(Offset.Zero) }
  var portalBoundsInRoot by remember(content.segmentId) { mutableStateOf<Rect?>(null) }
  var summaryCardsBoundsInRoot by remember(content.segmentId) { mutableStateOf<Rect?>(null) }
  var prevRevealExpanded by remember(content.segmentId) { mutableStateOf(content.lootRevealExpanded) }

  // Open Grand Loot Room whenever ViewModel flips lootRevealExpanded false -> true
  LaunchedEffect(content.lootRevealExpanded) {
    if (content.lootRevealExpanded && !prevRevealExpanded && content.lootChest != null) {
      lootRoomClosing = false
      lootRoomOpen = true
    }
    prevRevealExpanded = content.lootRevealExpanded
  }

  val intro = rememberDebriefIntroState(
    content = content,
    isFinalized = isFinalized,
    replayKey = replayKey,
    replayUnopenedChest = replayUnopenedChest,
    scrollState = scrollState,
  )

  val belowAlpha by animateFloatAsState(
    targetValue = if (intro.belowCardsVisible) 1f else 0f,
    animationSpec = tween(440, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
    label = "debrief_below_alpha",
  )
  val belowTy by animateFloatAsState(
    targetValue = if (intro.belowCardsVisible) 0f else with(density) { 14.dp.toPx() },
    animationSpec = tween(440, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
    label = "debrief_below_ty",
  )

  Box(
    modifier = Modifier
      .fillMaxSize()
      .onGloballyPositioned { coords ->
        hostOriginInRoot = coords.positionInRoot()
      },
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(scrollState)
        .padding(horizontal = 16.dp, vertical = 14.dp)
        .testTag("debrief_success_body"),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      DebriefHeaderRow(
        content = content,
        isFinalized = isFinalized,
        showIntroSkip = !intro.belowCardsVisible && !intro.introSkipped,
        onSkipIntro = { intro.introSkipped = true },
        onReplay = {
          replayUnopenedChest = true
          lootRoomOpen = false
          lootRoomClosing = false
          intro.introSkipped = false
          replayKey++
        },
      )

      HorizontalDivider(color = colors.border)

      if (!isFinalized) {
        if (!content.isReadOnlyHistory) {
          DebriefInputPhase(content = content, onEvent = onEvent)
        } else {
          PendingReadOnlyDebriefNotice(
            onDoneClicked = { onEvent(DebriefUiEvent.DoneClicked) },
          )
        }
      } else {
        DebriefSummarySection(content = content, onEvent = onEvent)

        DebriefBodySection(
          content = content,
          onEvent = onEvent,
          bodyVisible = intro.bodyVisible,
          nonagonMorphProgress = intro.nonagonMorph.value,
          skillStages = intro.skillStages,
        )

        DebriefLootChestCard(
          content = content,
          onEvent = onEvent,
          portalHatchOpen = intro.portalHatchOpen,
          forceUnopenedForReplay = replayUnopenedChest,
          hideReceiptCardsForNestle = lootRoomClosing,
          onPortalBoundsChanged = { bounds -> portalBoundsInRoot = bounds },
          onSummaryCardsBoundsChanged = { bounds -> summaryCardsBoundsInRoot = bounds },
          onLaunchLootRoom = {
            replayUnopenedChest = false
            lootRoomClosing = false
            lootRoomOpen = true
          },
        )

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
              alpha = belowAlpha
              translationY = belowTy
            },
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          DebriefPredictionEngineCard(content = content, onEvent = onEvent)
          DebriefMuscleStaminaCard(content = content, onEvent = onEvent)
          HorizontalDivider(color = colors.border)
          FinalizedActionsFooter(content = content, onEvent = onEvent)
        }
      }
    }

    if (content.calibrationDiffDrawerOpen) {
      CalibrationDiffDrawer(
        content = content,
        onDismiss = { onEvent(DebriefUiEvent.CloseCalibrationDiffDrawer) },
      )
    }

    val activeLoot = content.lootChest
    if (lootRoomOpen && activeLoot != null) {
      val localPortalBounds = portalBoundsInRoot?.translate(-hostOriginInRoot.x, -hostOriginInRoot.y)
      val localSummaryBounds = summaryCardsBoundsInRoot?.translate(-hostOriginInRoot.x, -hostOriginInRoot.y)
      val lifetimeBefore = content.lifetimeTrackProgress?.beforeFraction
        ?: (content.lifetimeXpProgressAfter - 0.06f).coerceIn(0.05f, 0.95f)
      DebriefLootRoomOverlay(
        loot = activeLoot,
        seasonLabel = content.seasonLabel,
        seasonProgressBefore = content.seasonXpProgressBefore,
        seasonProgressAfter = content.seasonXpProgressAfter,
        lifetimeProgressBefore = lifetimeBefore,
        lifetimeProgressAfter = content.lifetimeXpProgressAfter,
        portalBounds = localPortalBounds,
        summaryCardsBounds = localSummaryBounds,
        onClosingStarted = { lootRoomClosing = true },
        onClose = {
          lootRoomOpen = false
          lootRoomClosing = false
        },
      )
    }
  }
}

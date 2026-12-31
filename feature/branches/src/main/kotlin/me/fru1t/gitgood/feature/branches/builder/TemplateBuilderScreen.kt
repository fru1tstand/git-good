package me.fru1t.gitgood.feature.branches.builder

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.AddExerciseMuscleCard
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private val ItemListEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
fun TemplateBuilderRoute(
  onNavigate: (NavRoute) -> Unit,
  onTemplateSaved: (templateId: String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  selectedExerciseIdFlow: Flow<String?> = emptyFlow(),
  onConsumeSelectedExerciseId: () -> Unit = {},
  selectedMuscleSlotFlow: Flow<String?> = emptyFlow(),
  onConsumeSelectedMuscleSlot: () -> Unit = {},
  selectedFamilySlotFlow: Flow<String?> = emptyFlow(),
  onConsumeSelectedFamilySlot: () -> Unit = {},
  viewModel: TemplateBuilderViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is TemplateBuilderUiEffect.Navigate -> onNavigate(effect.route)
        is TemplateBuilderUiEffect.TemplateSaved -> onTemplateSaved(effect.templateId)
        TemplateBuilderUiEffect.NavigateBack -> onBack()
      }
    }
  }

  TemplateBuilderNavResultEffects(
    selectedExerciseIdFlow = selectedExerciseIdFlow,
    onConsumeSelectedExerciseId = onConsumeSelectedExerciseId,
    selectedMuscleSlotFlow = selectedMuscleSlotFlow,
    onConsumeSelectedMuscleSlot = onConsumeSelectedMuscleSlot,
    selectedFamilySlotFlow = selectedFamilySlotFlow,
    onConsumeSelectedFamilySlot = onConsumeSelectedFamilySlot,
    onEvent = viewModel::onEvent,
  )

  TemplateBuilderScreenContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun TemplateBuilderScreenContent(
  state: TemplateBuilderUiState,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val successContent = (state.loadState as? UiLoadState.Success)?.data

  BackHandler { onEvent(TemplateBuilderUiEvent.BackClicked) }
  BackHandler(enabled = state.isSettingsDrawerOpen) {
    onEvent(TemplateBuilderUiEvent.CloseSettingsDrawer)
  }
  BackHandler(enabled = state.editingItemLocalId != null) {
    onEvent(TemplateBuilderUiEvent.CloseItemConfigSheet)
  }
  BackHandler(enabled = state.showDiscardConfirmation) {
    onEvent(TemplateBuilderUiEvent.DismissDiscard)
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .pointerInput(Unit) {
        detectTapGestures(
          onTap = {
            focusManager.clearFocus()
            keyboardController?.hide()
          },
        )
      }
      .testTag("template_builder_root"),
  ) {
    Scaffold(
      containerColor = colors.canvas,
      contentColor = colors.inkPrimary,
      contentWindowInsets = WindowInsets.statusBars,
      topBar = {
        TemplateBuilderTopBar(
          isEditMode = state.isEditMode,
          successContent = successContent,
          isSubmitting = state.isSubmitting,
          onClearFocus = {
            focusManager.clearFocus()
            keyboardController?.hide()
          },
          onEvent = onEvent,
        )
      },
    ) { innerPadding ->
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        state.actionError?.let { actionError ->
          TemplateBuilderActionErrorBanner(
            error = actionError,
            onDismiss = { onEvent(TemplateBuilderUiEvent.DismissActionError) },
          )
        }

        StateHost(
          state = state.loadState,
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
          onRetry = { onEvent(TemplateBuilderUiEvent.RetryLoad) },
        ) { content ->
          val supersetSlotByGroupId = remember(content.items) {
            val map = LinkedHashMap<String, Int>()
            var seq = 0
            content.items.forEach { item ->
              val gid = item.supersetGroupId
              if (gid != null && !map.containsKey(gid)) {
                map[gid] = seq++
              }
            }
            map
          }

          val dragController = rememberTemplateBuilderDragController()

          Box(
            modifier = Modifier
              .fillMaxSize()
              .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                  dragController.containerRootTopY = coords.localToRoot(Offset.Zero).y
                }
              },
          ) {
            val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val footerClearancePx = with(LocalDensity.current) { (96.dp + navBarBottom).toPx() }
            val bringIntoViewSpec = remember(footerClearancePx) { FloatingFooterBringIntoViewSpec(footerClearancePx) }
            @OptIn(ExperimentalFoundationApi::class)
            CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoViewSpec) {
              LazyColumn(
                modifier = Modifier
                  .fillMaxSize()
                  .testTag("template_builder_list"),
                userScrollEnabled = dragController.dragState == null,
                contentPadding = PaddingValues(
                  start = GitGoodSpacing.screenHorizontal,
                  end = GitGoodSpacing.screenHorizontal,
                  top = 8.dp,
                  bottom = 96.dp + navBarBottom,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                itemsIndexed(content.items, key = { _, item -> item.localId }) { index, item ->
                  TemplateBuilderDraggableItem(
                    item = item,
                    itemIndex = index,
                    items = content.items,
                    supersetSlotIndex = item.supersetGroupId?.let { supersetSlotByGroupId[it] } ?: 0,
                    controller = dragController,
                    onEvent = onEvent,
                    modifier = templateBuilderAnimateItem(),
                  )
                }

                item(key = "add_exercise_card") {
                  AddExerciseMuscleCard(
                    onMuscleClick = { onEvent(TemplateBuilderUiEvent.QuickAddMuscleSlot(it)) },
                    onSearchAllClick = { onEvent(TemplateBuilderUiEvent.AddExerciseOrSlotClicked) },
                    tagPrefix = "template_builder_add_exercise_card",
                    modifier = templateBuilderAnimateItem(),
                  )
                }
              }
            }

            TemplateBuilderDragOverlayLayer(
              items = content.items,
              supersetSlotByGroupId = supersetSlotByGroupId,
              controller = dragController,
            )
          }
        }
      }
    }

    if (successContent != null) {
      TemplateBuilderFooterBar(
        content = successContent,
        isDrawerOpen = state.isSettingsDrawerOpen,
        onOpenDrawer = {
          focusManager.clearFocus()
          keyboardController?.hide()
          onEvent(TemplateBuilderUiEvent.OpenSettingsDrawer)
        },
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .navigationBarsPadding(),
      )
    }

    if (state.isSettingsDrawerOpen && successContent != null) {
      TemplateBuilderFooterDrawer(
        content = successContent,
        activeTab = state.activeBalanceTab,
        focusAndSelectName = state.focusNameOnDrawerOpen,
        onEvent = onEvent,
      )
    }

    val editingId = state.editingItemLocalId
    val editingItem = if (editingId != null && successContent != null) {
      successContent.items.firstOrNull { it.localId == editingId }
    } else {
      null
    }
    if (editingItem != null && editingItem.itemType == TemplateItemType.MUSCLE_SLOT) {
      TemplateBuilderExerciseSheet(
        item = editingItem,
        onEvent = onEvent,
      )
    }

    if (state.showDiscardConfirmation) {
      ConfirmationDialog(
        title = "Discard Unsaved Changes?",
        body = "You have unsaved workout edits. Discard them and go back?",
        confirmLabel = "Discard",
        isDestructive = true,
        tagPrefix = "template_builder_discard_dialog",
        onConfirm = { onEvent(TemplateBuilderUiEvent.ConfirmDiscard) },
        onDismiss = { onEvent(TemplateBuilderUiEvent.DismissDiscard) },
      )
    }
  }
}

private fun LazyItemScope.templateBuilderAnimateItem(): Modifier = Modifier.animateItem(
  fadeInSpec = tween(180, easing = ItemListEase),
  placementSpec = tween(220, easing = ItemListEase),
  fadeOutSpec = tween(180, easing = ItemListEase),
)

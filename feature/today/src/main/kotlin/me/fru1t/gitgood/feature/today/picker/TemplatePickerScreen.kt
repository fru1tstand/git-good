package me.fru1t.gitgood.feature.today.picker

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.RotationLaunchChoiceSheet
import me.fru1t.gitgood.core.ui.components.holoTabPopInTransition
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
fun TemplatePickerRoute(
  onNavigateToActiveWorkout: () -> Unit,
  onNavigate: (NavRoute) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: TemplatePickerViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        TemplatePickerUiEffect.NavigateToActiveWorkout -> onNavigateToActiveWorkout()
        is TemplatePickerUiEffect.Navigate -> onNavigate(effect.route)
        TemplatePickerUiEffect.NavigateBack -> onNavigateBack()
      }
    }
  }

  TemplatePickerScreenContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun TemplatePickerScreenContent(
  state: TemplatePickerUiState,
  onEvent: (TemplatePickerUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val headerContent = when (val load = state.loadState) {
    is UiLoadState.Success -> load.data
    is UiLoadState.Empty -> state.emptyContent
    else -> null
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(colors.canvas)
      .testTag("template_picker_root"),
  ) {
    PickerTopHeader(
      activeDeload = headerContent?.activeDeload == true,
      hasInjuries = headerContent?.injuredMuscleLabels?.isNotEmpty() == true,
      hasAnyCommitsForCopy = headerContent?.hasAnyCommitsForCopy == true,
      isLaunching = headerContent?.isLaunching == true,
      onClose = { onEvent(TemplatePickerUiEvent.CloseClicked) },
      onCopyPast = { onEvent(TemplatePickerUiEvent.CopyCommitClicked) },
    )
    HorizontalDivider(color = colors.border)

    StateHost(
      state = state.loadState,
      modifier = Modifier.fillMaxSize(),
      onRetry = { onEvent(TemplatePickerUiEvent.RetryLoad) },
      emptyContent = { emptyState ->
        val content = state.emptyContent
        if (content != null) {
          TemplatePickerBody(
            content = content,
            onEvent = onEvent,
          )
        } else {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(text = emptyState.message, color = colors.inkSecondary)
            Button(
              onClick = { onEvent(TemplatePickerUiEvent.BlankSlateClicked) },
              modifier = Modifier.testTag("picker_blank_slate_button"),
            ) {
              Text(text = "Start Blank Slate")
            }
          }
        }
      },
    ) { content ->
      TemplatePickerBody(
        content = content,
        onEvent = onEvent,
      )
    }
  }
}

@Composable
internal fun TemplatePickerBody(
  content: TemplatePickerContent,
  onEvent: (TemplatePickerUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var rotationPromptCard by remember { mutableStateOf<TemplateCardUi?>(null) }
  var isActiveRotationExpanded by rememberSaveable(content.activeBranchId) { mutableStateOf(true) }
  val expandedBranchIds = remember { mutableStateMapOf<String, Boolean>() }
  val density = LocalDensity.current

  Box(modifier = modifier.fillMaxSize()) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .testTag("picker_list"),
      contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (content.activeDeload || content.injuredMuscleLabels.isNotEmpty()) {
        item(key = "recovery_flags") {
          PickerRecoveryBanner(
            activeDeload = content.activeDeload,
            injuredMuscleLabels = content.injuredMuscleLabels,
          )
        }
      }

      content.launchError?.let { error ->
        item(key = "launch_error") {
          ObsidianCard(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("picker_launch_error"),
            containerColor = colors.destructiveSoftFill,
            borderColor = colors.destructiveSoftBorder,
            cornerRadius = GitGoodRadii.md,
            contentPadding = PaddingValues(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = error,
                style = typography.labelSm,
                color = colors.inkPrimary,
                modifier = Modifier.weight(1f),
              )
              TextButton(onClick = { onEvent(TemplatePickerUiEvent.DismissLaunchError) }) {
                Text(text = "Dismiss", style = typography.labelSm, color = colors.xp)
              }
            }
          }
        }
      }

      if (content.isLaunching) {
        item(key = "launching_indicator") {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("picker_launching_indicator"),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = colors.commit,
            )
            Text(
              text = "Staging Draft…",
              style = typography.monoLabelSm,
              color = colors.inkSecondary,
            )
          }
        }
      }

      item(key = "mode_deck") {
        val rotationsCount = (if (content.activeBranchId != null) 1 else 0) + content.inactiveBranches.size
        val vibesCount = 2 + (if (content.bestFitTemplate != null) 1 else 0)
        PickerModeDeck(
          selectedMode = content.selectedMode,
          rotationsCount = rotationsCount,
          workoutsCount = content.totalWorkoutsCount,
          vibesCount = vibesCount,
          onSelectMode = { onEvent(TemplatePickerUiEvent.DeckModeSelected(it)) },
        )
      }

      item(key = "picker_tab_content") {
        AnimatedContent(
          targetState = content.selectedMode,
          transitionSpec = { holoTabPopInTransition(density) },
          label = "picker_tab_loot_pop_in",
        ) { mode ->
          when (mode) {
            PickerDeckMode.ROTATIONS -> {
              PickerRotationsTab(
                content = content,
                activeExpanded = isActiveRotationExpanded,
                onToggleActive = { isActiveRotationExpanded = !isActiveRotationExpanded },
                expandedBranchIds = expandedBranchIds,
                onToggleBranch = { id -> expandedBranchIds[id] = expandedBranchIds[id] != true },
                onEvent = onEvent,
              )
            }

            PickerDeckMode.WORKOUTS -> {
              PickerWorkoutsTab(
                content = content,
                onEvent = onEvent,
                onPromptRotationChoice = { rotationPromptCard = it },
              )
            }

            PickerDeckMode.VIBES -> {
              PickerVibesTab(
                content = content,
                onEvent = onEvent,
              )
            }
          }
        }
      }
    }

    rotationPromptCard?.let { card ->
      RotationLaunchChoiceSheet(
        workoutName = card.name,
        rotationName = card.branchName,
        onLaunchInRotation = {
          rotationPromptCard = null
          onEvent(
            TemplatePickerUiEvent.TemplateSelected(
              templateId = card.templateId,
              isBranchTemplate = true,
              explicitBranchId = card.branchId,
            ),
          )
        },
        onLaunchStandalone = {
          rotationPromptCard = null
          onEvent(
            TemplatePickerUiEvent.TemplateSelected(
              templateId = card.templateId,
              isBranchTemplate = false,
              explicitBranchId = null,
            ),
          )
        },
        onDismiss = { rotationPromptCard = null },
        tagPrefix = "picker",
      )
    }
  }
}

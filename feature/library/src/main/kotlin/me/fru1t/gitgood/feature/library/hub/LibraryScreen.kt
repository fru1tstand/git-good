package me.fru1t.gitgood.feature.library.hub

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.LibraryTab
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.components.HoloDeckTabBar
import me.fru1t.gitgood.core.ui.components.HoloDeckTabItem
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.RotationLaunchChoiceSheet
import me.fru1t.gitgood.core.ui.components.holoTabPopInTransition
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.library.list.DeleteExerciseModal
import me.fru1t.gitgood.feature.library.list.ExerciseLibraryUiEffect
import me.fru1t.gitgood.feature.library.list.ExerciseLibraryUiEvent
import me.fru1t.gitgood.feature.library.list.ExerciseLibraryUiState
import me.fru1t.gitgood.feature.library.list.ExerciseLibraryViewModel
import me.fru1t.gitgood.feature.library.list.LibraryExercisesTab
import me.fru1t.gitgood.feature.library.list.MeasurementProfilesSheet
import me.fru1t.gitgood.feature.library.list.MergeExerciseModal

@Composable
fun LibraryRoute(
  onNavigateToActiveWorkout: () -> Unit,
  onNavigate: (NavRoute) -> Unit,
  onNavigateBack: () -> Unit,
  onShowMessage: (String) -> Unit = {},
  modifier: Modifier = Modifier,
  hubViewModel: LibraryHubViewModel = hiltViewModel(),
  exerciseViewModel: ExerciseLibraryViewModel = hiltViewModel(),
) {
  val hubState by hubViewModel.uiState.collectAsStateWithLifecycle()
  val exerciseState by exerciseViewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(hubViewModel) {
    hubViewModel.effects.collect { effect ->
      when (effect) {
        is LibraryHubUiEffect.Navigate -> onNavigate(effect.route)
        LibraryHubUiEffect.NavigateToActiveWorkout -> onNavigateToActiveWorkout()
        LibraryHubUiEffect.NavigateBack -> onNavigateBack()
        is LibraryHubUiEffect.ShowMessage -> onShowMessage(effect.message)
      }
    }
  }

  LaunchedEffect(exerciseViewModel) {
    exerciseViewModel.effects.collect { effect ->
      when (effect) {
        is ExerciseLibraryUiEffect.Navigate -> onNavigate(effect.route)
        ExerciseLibraryUiEffect.NavigateBack -> onNavigateBack()
        is ExerciseLibraryUiEffect.ShowMessage -> onShowMessage(effect.message)
      }
    }
  }

  LibraryScreenContent(
    hubState = hubState,
    exerciseState = exerciseState,
    onHubEvent = hubViewModel::onEvent,
    onExerciseEvent = exerciseViewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun LibraryScreenContent(
  hubState: LibraryHubUiState,
  exerciseState: ExerciseLibraryUiState,
  onHubEvent: (LibraryHubUiEvent) -> Unit,
  onExerciseEvent: (ExerciseLibraryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  var collapsedBranchIds by rememberSaveable { mutableStateOf(emptySet<String>()) }
  val loadedHub = (hubState.loadState as? UiLoadState.Success)?.data

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(colors.canvas)
      .testTag("library_root"),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      GitGoodTopHeader(
        title = "Library",
        onBackClick = { onHubEvent(LibraryHubUiEvent.BackClicked) },
        backIcon = GitGoodIconType.ARROW_BACK,
        backButtonTestTag = "library_back_button",
        titleTestTag = "library_title",
        showDivider = false,
      )

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 8.dp),
      ) {
        HoloDeckTabBar(
          tabs = listOf(
            HoloDeckTabItem(
              id = LibraryTab.ROTATIONS.name,
              label = "Rotations",
              accent = colors.commit,
              testTag = "library_tab_rotations",
              icon = GitGoodIconType.TAB_ROTATIONS,
              count = loadedHub?.rotationsCount,
            ),
            HoloDeckTabItem(
              id = LibraryTab.WORKOUTS.name,
              label = "Workouts",
              accent = colors.xp,
              testTag = "library_tab_workouts",
              icon = GitGoodIconType.TAB_WORKOUTS,
              count = loadedHub?.totalWorkoutsCount,
            ),
            HoloDeckTabItem(
              id = LibraryTab.EXERCISES.name,
              label = "Exercises",
              accent = colors.legendary,
              testTag = "library_tab_exercises",
              icon = GitGoodIconType.TAB_EXERCISES,
              count = exerciseState.totalVisibleCount,
            ),
          ),
          selectedTabId = hubState.selectedTab.name,
          onSelectTab = { tabId -> onHubEvent(LibraryHubUiEvent.TabSelected(LibraryTab.valueOf(tabId))) },
          modifier = Modifier.testTag("library_mode_deck"),
        )
      }

      HorizontalDivider(color = colors.border)

      hubState.actionError?.let { error ->
        ObsidianCard(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 6.dp)
            .testTag("library_action_error"),
          containerColor = colors.destructiveSoftFill,
          borderColor = colors.destructiveSoftBorder,
          cornerRadius = GitGoodRadii.md,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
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
            TextButton(onClick = { onHubEvent(LibraryHubUiEvent.DismissActionError) }) {
              Text(text = "Dismiss", style = typography.labelSm, color = colors.xpHi)
            }
          }
        }
      }

      AnimatedContent(
        targetState = hubState.selectedTab,
        transitionSpec = { holoTabPopInTransition(density) },
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth(),
        label = "library_tab_content",
      ) { tab ->
        when (tab) {
          LibraryTab.ROTATIONS -> {
            StateHost(
              state = hubState.loadState,
              modifier = Modifier.fillMaxSize(),
              onRetry = { onHubEvent(LibraryHubUiEvent.RetryLoad) },
            ) { content ->
              LibraryRotationsTab(
                content = content,
                isSubmitting = hubState.isSubmitting,
                collapsedBranchIds = collapsedBranchIds,
                onToggleCollapse = { id ->
                  collapsedBranchIds = if (id in collapsedBranchIds) {
                    collapsedBranchIds - id
                  } else {
                    collapsedBranchIds + id
                  }
                },
                onEvent = onHubEvent,
              )
            }
          }

          LibraryTab.WORKOUTS -> {
            StateHost(
              state = hubState.loadState,
              modifier = Modifier.fillMaxSize(),
              onRetry = { onHubEvent(LibraryHubUiEvent.RetryLoad) },
            ) { content ->
              LibraryWorkoutsTab(
                content = content,
                isSubmitting = hubState.isSubmitting,
                onEvent = onHubEvent,
              )
            }
          }

          LibraryTab.EXERCISES -> {
            LibraryExercisesTab(
              state = exerciseState,
              onEvent = onExerciseEvent,
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
      }
    }

    LibraryConfirmationDialogs(
      confirmation = hubState.pendingConfirmation,
      onEvent = onHubEvent,
    )

    hubState.pendingRotationLaunch?.let { card ->
      RotationLaunchChoiceSheet(
        workoutName = card.name,
        rotationName = card.branchName,
        onLaunchInRotation = { onHubEvent(LibraryHubUiEvent.LaunchPendingInRotation) },
        onLaunchStandalone = { onHubEvent(LibraryHubUiEvent.LaunchPendingStandalone) },
        onDismiss = { onHubEvent(LibraryHubUiEvent.DismissRotationLaunchChoice) },
        tagPrefix = "library",
      )
    }

    if (exerciseState.isProfilesSheetOpen) {
      MeasurementProfilesSheet(
        onProfileClick = { onExerciseEvent(ExerciseLibraryUiEvent.ProfileItemClicked(it)) },
        onDismiss = { onExerciseEvent(ExerciseLibraryUiEvent.DismissProfilesSheet) },
      )
    }

    exerciseState.mergeModal?.let { modal ->
      MergeExerciseModal(modal = modal, onEvent = onExerciseEvent)
    }

    exerciseState.deleteModal?.let { modal ->
      DeleteExerciseModal(modal = modal, onEvent = onExerciseEvent)
    }
  }
}

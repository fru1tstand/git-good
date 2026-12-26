package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
fun ExerciseSelectorRoute(
  onAddedToActiveWorkout: (exerciseId: String, draftExerciseId: String) -> Unit,
  onSelectExerciseId: (exerciseId: String) -> Unit,
  onSelectMuscleSlotJson: (serializedJson: String) -> Unit,
  onNavigateToExerciseEditor: (NavRoute.ExerciseEditor) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: ExerciseSelectorViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is ExerciseSelectorUiEffect.AddedToActiveWorkout -> {
          onAddedToActiveWorkout(effect.exerciseId, effect.draftExerciseId)
        }
        is ExerciseSelectorUiEffect.ReturnSelectedExerciseId -> {
          onSelectExerciseId(effect.exerciseId)
        }
        is ExerciseSelectorUiEffect.ReturnMuscleSlot -> {
          onSelectMuscleSlotJson(effect.serializedJson)
        }
        is ExerciseSelectorUiEffect.Navigate -> {
          if (effect.route is NavRoute.ExerciseEditor) {
            onNavigateToExerciseEditor(effect.route)
          }
        }
        ExerciseSelectorUiEffect.NavigateBack -> onDismiss()
      }
    }
  }

  ExerciseSelectorScreenContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun ExerciseSelectorScreenContent(
  state: ExerciseSelectorUiState,
  onEvent: (ExerciseSelectorUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(colors.canvas)
      .testTag("exercise_selector_root"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = state.lockedMuscle?.let { "Select ${it.displayName} Exercise" } ?: "Select Exercise",
        style = typography.titleLg,
        color = colors.inkPrimary,
        modifier = Modifier.testTag("selector_title"),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.showMuscleSlotOption && state.isMuscleSlotPanelExpanded) {
          TextButton(
            onClick = { onEvent(ExerciseSelectorUiEvent.ToggleMuscleSlotPanel) },
            modifier = Modifier.testTag("selector_add_muscle_slot_button"),
          ) {
            Text(text = "Hide Muscle Slot", style = typography.labelSm, color = colors.xpHi)
          }
        }
        TextButton(
          onClick = { onEvent(ExerciseSelectorUiEvent.CloseClicked) },
          modifier = Modifier.testTag("selector_close_button"),
        ) {
          Text(text = "Close", style = typography.labelSm, color = colors.inkSecondary)
        }
      }
    }
    HorizontalDivider(color = colors.border)

    val actionError = state.actionError
    if (actionError != null) {
      ObsidianCard(
        containerColor = colors.destructiveSoftFill,
        borderColor = colors.destructiveSoftBorder,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp)
          .testTag("selector_action_error"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = actionError,
            style = typography.labelSm,
            color = colors.destructive,
            modifier = Modifier.weight(1f),
          )
          TextButton(onClick = { onEvent(ExerciseSelectorUiEvent.DismissActionError) }) {
            Text(text = "Dismiss", style = typography.labelSm, color = colors.inkPrimary)
          }
        }
      }
    }

    if (state.showMuscleSlotOption && state.isMuscleSlotPanelExpanded) {
      Column(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
      ) {
        ExerciseSelectorMuscleSlotPanel(
          selectedMuscle = state.slotMajorMuscle,
          selectedSubRegion = state.slotSubRegion,
          selectedVerb = state.slotMovementVerb,
          onEvent = onEvent,
        )
      }
    } else {
      ExerciseSelectorPinnedHeader(state = state, onEvent = onEvent)
      HorizontalDivider(color = colors.border)

      StateHost(
        state = state.loadState,
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth(),
        onRetry = { onEvent(ExerciseSelectorUiEvent.RetryLoad) },
        emptyContent = { emptyState ->
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = emptyState.message,
              style = typography.bodyMd,
              color = colors.inkSecondary,
              modifier = Modifier.testTag("selector_empty_message"),
            )
            if (state.hiddenMatchCount > 0) {
              Button(
                onClick = { onEvent(ExerciseSelectorUiEvent.ShowHiddenToggled) },
                shape = RoundedCornerShape(GitGoodRadii.sm),
                colors = ButtonDefaults.buttonColors(containerColor = colors.xp, contentColor = colors.inkInverse),
                modifier = Modifier.testTag("selector_empty_show_hidden_button"),
              ) {
                Text(text = "Show Hidden (${state.hiddenMatchCount})", style = typography.labelSm)
              }
            }
            OutlinedButton(
              onClick = { onEvent(ExerciseSelectorUiEvent.AddNewExerciseClicked) },
              shape = RoundedCornerShape(GitGoodRadii.sm),
              border = BorderStroke(1.dp, colors.borderStrong),
              colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colors.interactive,
                contentColor = colors.inkPrimary,
              ),
              modifier = Modifier.testTag("selector_empty_add_new_button"),
            ) {
              Text(text = "+ Add New Exercise (with Gemini AI Assist)", style = typography.labelSm)
            }
          }
        },
      ) { catalog ->
        val families = remember(catalog.families, catalog.items, state.selectedMuscle) {
          catalog.families.ifEmpty {
            ExerciseSelectorUiMapper.groupRowsIntoFamilies(catalog.items, state.selectedMuscle)
          }
        }
        val autoExpandSearch = state.searchQuery.isNotBlank()
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .testTag("selector_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(families, key = { it.familyId }) { family ->
            val isExpanded = autoExpandSearch || family.familyId in state.expandedFamilyIds
            ExerciseFamilyCard(
              family = family,
              isExpanded = isExpanded,
              enabled = !state.isSubmitting,
              onToggleExpand = { onEvent(ExerciseSelectorUiEvent.FamilyToggled(family.familyId)) },
              onSelectVariant = { exerciseId ->
                onEvent(ExerciseSelectorUiEvent.ExerciseClicked(exerciseId))
              },
              onToggleHidden = { row ->
                onEvent(
                  ExerciseSelectorUiEvent.ToggleHiddenClicked(
                    exerciseId = row.exerciseId,
                    currentlyHidden = row.isHidden,
                  ),
                )
              },
              onEdit = { exerciseId ->
                onEvent(ExerciseSelectorUiEvent.EditExerciseClicked(exerciseId))
              },
            )
          }
        }
      }
    }
  }
}

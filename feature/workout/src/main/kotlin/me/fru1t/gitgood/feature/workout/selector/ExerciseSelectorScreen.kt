package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.MuscleCreditTier
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
fun ExerciseSelectorRoute(
  onAddedToActiveWorkout: (exerciseId: String, draftExerciseId: String) -> Unit,
  onSelectExerciseId: (exerciseId: String) -> Unit,
  onSelectMuscleSlotJson: (serializedJson: String) -> Unit,
  onNavigateToExerciseEditor: (NavRoute.ExerciseEditor) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  onSelectFamilySlotId: (familyId: String) -> Unit = {},
  createdExerciseIdFlow: Flow<String?> = emptyFlow(),
  onConsumeCreatedExerciseId: () -> Unit = {},
  viewModel: ExerciseSelectorViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(createdExerciseIdFlow) {
    createdExerciseIdFlow.collect { createdId ->
      if (!createdId.isNullOrBlank()) {
        viewModel.onEvent(ExerciseSelectorUiEvent.CreatedExerciseReturned(createdId))
        onConsumeCreatedExerciseId()
      }
    }
  }

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is ExerciseSelectorUiEffect.AddedToActiveWorkout ->
          onAddedToActiveWorkout(effect.exerciseId, effect.draftExerciseId)
        is ExerciseSelectorUiEffect.ReturnSelectedExerciseId ->
          onSelectExerciseId(effect.exerciseId)
        is ExerciseSelectorUiEffect.ReturnMuscleSlot ->
          onSelectMuscleSlotJson(effect.serializedJson)
        is ExerciseSelectorUiEffect.ReturnFamilySlot ->
          onSelectFamilySlotId(effect.familyId)
        is ExerciseSelectorUiEffect.Navigate ->
          if (effect.route is NavRoute.ExerciseEditor) onNavigateToExerciseEditor(effect.route)
        ExerciseSelectorUiEffect.NavigateBack -> onDismiss()
      }
    }
  }

  ExerciseSelectorScreenContent(state = state, onEvent = viewModel::onEvent, modifier = modifier)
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
    GitGoodTopHeader(
      title = state.lockedMuscle?.let { "Select ${it.displayName} Exercise" } ?: "Select Exercise",
      onBackClick = { onEvent(ExerciseSelectorUiEvent.CloseClicked) },
      backContentDescription = "Close",
      backButtonTestTag = "selector_close_button",
      titleTestTag = "selector_title",
      actions = {
        if (state.showMuscleSlotOption && state.isMuscleSlotPanelExpanded) {
          TextButton(
            onClick = { onEvent(ExerciseSelectorUiEvent.ToggleMuscleSlotPanel) },
            modifier = Modifier.testTag("selector_add_muscle_slot_button"),
          ) { Text(text = "Hide Slot Builder", style = typography.labelSm, color = colors.xpHi) }
        }
      },
    )

    state.actionError?.let { actionError ->
      ObsidianCard(
        containerColor = colors.destructiveSoftFill,
        borderColor = colors.destructiveSoftBorder,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 6.dp)
          .testTag("selector_action_error"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = actionError, style = typography.labelSm, color = colors.destructive, modifier = Modifier.weight(1f))
          TextButton(onClick = { onEvent(ExerciseSelectorUiEvent.DismissActionError) }) {
            Text(text = "Dismiss", style = typography.labelSm, color = colors.inkPrimary)
          }
        }
      }
    }

    if (state.showMuscleSlotOption && state.isMuscleSlotPanelExpanded) {
      Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
        ExerciseSelectorMuscleSlotPanel(
          activeTab = state.activeSlotTab,
          selectedMuscle = state.slotMajorMuscle,
          selectedSubRegion = state.slotSubRegion,
          selectedVerb = state.slotMovementVerb,
          familiesForMuscle = state.availableFamiliesForSlot,
          onEvent = onEvent,
        )
      }
    } else {
      ExerciseSelectorPinnedHeader(state = state, onEvent = onEvent)
      HorizontalDivider(color = colors.border)

      StateHost(
        state = state.loadState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        onRetry = { onEvent(ExerciseSelectorUiEvent.RetryLoad) },
        emptyContent = { emptyState ->
          ExerciseSelectorEmptyView(emptyState = emptyState, hiddenMatchCount = state.hiddenMatchCount, onEvent = onEvent)
        },
      ) { catalog ->
        val families = remember(catalog.families, catalog.items, state.selectedMuscle) {
          catalog.families.ifEmpty {
            ExerciseSelectorUiMapper.groupRowsIntoFamilies(catalog.items, state.selectedMuscle)
          }
        }
        val sections = remember(catalog.muscleSections, families) {
          catalog.muscleSections.ifEmpty {
            ExerciseSelectorUiMapper.groupFamiliesByMuscle(families)
          }
        }
        val focusSections = remember(catalog.focusSections, families, state.selectedMuscle) {
          if (state.selectedMuscle != null) {
            catalog.focusSections.ifEmpty { ExerciseSelectorUiMapper.groupFamiliesByFocusTier(families) }
          } else {
            emptyList()
          }
        }
        val autoExpandSearch = state.searchQuery.isNotBlank()
        val showMuscleHeaders = state.selectedMuscle == null && sections.size > 1
        val isTemplateBuilder = state.mode == ExerciseSelectorMode.TEMPLATE_BUILDER

        LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("selector_list"),
          contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (state.selectedMuscle != null) {
            focusSections.forEach { section ->
              item(key = "focus_hdr_${section.tier.name}") {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 2.dp)
                    .testTag("selector_focus_header_${section.tier.name}"),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = section.label.uppercase(),
                    style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
                    color = when (section.tier) {
                      MuscleCreditTier.PRIMARY -> colors.commitHi
                      MuscleCreditTier.SYNERGIST -> colors.xpHi
                      MuscleCreditTier.STABILIZER -> colors.inkSecondary
                    },
                  )
                  HorizontalDivider(
                    color = colors.borderStrong.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f),
                  )
                }
              }
              familyCardItems(
                families = section.families,
                state = state,
                autoExpandSearch = autoExpandSearch,
                isTemplateBuilder = isTemplateBuilder,
                onEvent = onEvent,
              )
            }
          } else {
            sections.forEach { muscleSection ->
              val m = muscleSection.muscle
              val isMuscleCollapsed = showMuscleHeaders && m != null && m in state.collapsedMuscleGroups
              if (showMuscleHeaders && m != null) {
                item(key = "muscle_hdr_${m.name}") {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clickable { onEvent(ExerciseSelectorUiEvent.MuscleSectionToggled(m)) }
                      .padding(top = 6.dp, bottom = 2.dp)
                      .testTag("selector_muscle_header_${m.name}"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "${muscleSection.label.uppercase()} (${muscleSection.families.size})",
                      style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
                      color = colors.xpHi,
                    )
                    Text(text = if (isMuscleCollapsed) "Show" else "Hide", style = typography.monoMicro, color = colors.inkMuted)
                  }
                }
              }
              if (!isMuscleCollapsed) {
                familyCardItems(
                  families = muscleSection.families,
                  state = state,
                  autoExpandSearch = autoExpandSearch,
                  isTemplateBuilder = isTemplateBuilder,
                  onEvent = onEvent,
                )
              }
            }
          }
        }
      }
    }
  }
}

private fun LazyListScope.familyCardItems(
  families: List<ExerciseFamilyGroupUi>,
  state: ExerciseSelectorUiState,
  autoExpandSearch: Boolean,
  isTemplateBuilder: Boolean,
  onEvent: (ExerciseSelectorUiEvent) -> Unit,
) {
  items(families, key = { it.familyId }) { family ->
    val isExpanded = autoExpandSearch || family.familyId in state.expandedFamilyIds
    val isHiddenRevealed = state.showHidden || family.familyId in state.revealedHiddenFamilyIds
    ExerciseFamilyCard(
      family = family,
      isExpanded = isExpanded,
      isHiddenRevealed = isHiddenRevealed,
      showFamilySlotAction = isTemplateBuilder,
      enabled = !state.isSubmitting,
      onToggleExpand = { onEvent(ExerciseSelectorUiEvent.FamilyToggled(family.familyId)) },
      onToggleRevealHidden = { onEvent(ExerciseSelectorUiEvent.FamilyHiddenRevealedToggled(family.familyId)) },
      onSelectFamilySlot = { onEvent(ExerciseSelectorUiEvent.ConfirmFamilySlotClicked(family.familyId)) },
      onSelectVariant = { onEvent(ExerciseSelectorUiEvent.ExerciseClicked(it)) },
      onToggleHidden = { onEvent(ExerciseSelectorUiEvent.ToggleHiddenClicked(it.exerciseId, it.isHidden)) },
      onEdit = { onEvent(ExerciseSelectorUiEvent.EditExerciseClicked(it)) },
    )
  }
}

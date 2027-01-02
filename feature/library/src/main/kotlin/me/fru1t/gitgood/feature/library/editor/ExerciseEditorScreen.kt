package me.fru1t.gitgood.feature.library.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.library.ExerciseSaveReceipt
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.ui.DurationPickerDialog
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.displayLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.feature.library.list.displayLabel

@Composable
fun ExerciseEditorRoute(
  onExerciseCreated: (exerciseId: String) -> Unit,
  onExerciseSaved: (ExerciseSaveReceipt) -> Unit,
  onNavigate: (NavRoute) -> Unit,
  onNavigateBack: () -> Unit,
  onShowMessage: (String) -> Unit = {},
  modifier: Modifier = Modifier,
  viewModel: ExerciseEditorViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is ExerciseEditorUiEffect.ExerciseCreated -> onExerciseCreated(effect.exerciseId)
        is ExerciseEditorUiEffect.ExerciseSaved -> onExerciseSaved(effect.receipt)
        is ExerciseEditorUiEffect.Navigate -> onNavigate(effect.route)
        ExerciseEditorUiEffect.NavigateBack -> onNavigateBack()
        is ExerciseEditorUiEffect.ShowMessage -> onShowMessage(effect.message)
      }
    }
  }

  ExerciseEditorScreenContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun ExerciseEditorScreenContent(
  state: ExerciseEditorUiState,
  onEvent: (ExerciseEditorUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  StateHost(
    state = state.loadState,
    modifier = modifier.fillMaxSize().testTag("editor_root"),
    onRetry = { onEvent(ExerciseEditorUiEvent.RetryLoad) },
  ) { content ->
    Column(modifier = Modifier.fillMaxSize()) {
      val trimmedTitle = content.canonicalName.trim()
      val headerPrefix = if (content.isEditing) "Edit Exercise" else "Create Exercise"
      val headerTitle = if (trimmedTitle.isNotEmpty()) "$headerPrefix: $trimmedTitle" else headerPrefix
      GitGoodTopHeader(
        title = headerTitle,
        titleTestTag = "editor_title",
        enableTitleMarquee = true,
        onBackClick = { onEvent(ExerciseEditorUiEvent.CancelClicked) },
        backContentDescription = "Cancel",
        backButtonTestTag = "editor_cancel_button",
        actions = {
          Button(
            onClick = { onEvent(ExerciseEditorUiEvent.SaveClicked) },
            enabled = !content.isSaving,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier
              .defaultMinSize(minWidth = 1.dp, minHeight = 36.dp)
              .testTag("editor_save_button"),
          ) {
            Text(text = if (content.isSaving) "Saving..." else "Save", maxLines = 1)
          }
        },
      )

      Column(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (content.isMidWorkout) {
          OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("editor_mid_workout_banner")) {
            Text(
              text = "Mid-workout edit: versioned changes apply only to remaining unlogged sets; logged sets remain untouched.",
              modifier = Modifier.padding(10.dp),
            )
          }
        }

        content.versionImpact?.let { impact ->
          OutlinedCard(
            modifier = Modifier
              .fillMaxWidth()
              .semantics(mergeDescendants = true) {}
              .testTag("editor_version_impact_banner"),
          ) {
            Text(text = impact.summaryText, modifier = Modifier.padding(10.dp))
          }
        }

        if (content.saveError != null) {
          OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("editor_save_error_banner")) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(text = content.saveError, modifier = Modifier.weight(1f))
              TextButton(onClick = { onEvent(ExerciseEditorUiEvent.DismissSaveError) }) {
                Text(text = "Dismiss")
              }
            }
          }
        }

        GeminiAssistSection(content = content, onEvent = onEvent)

        OutlinedTextField(
          value = content.canonicalName,
          onValueChange = { onEvent(ExerciseEditorUiEvent.CanonicalNameChanged(it)) },
          label = { Text(text = "Canonical Name") },
          singleLine = true,
          isError = content.validationErrors.nameError != null,
          modifier = Modifier.fillMaxWidth().testTag("editor_name_input"),
        )
        content.validationErrors.nameError?.let { err ->
          Text(text = err, modifier = Modifier.testTag("editor_name_error"))
        }

        OutlinedTextField(
          value = content.synonymsInput,
          onValueChange = { onEvent(ExerciseEditorUiEvent.SynonymsChanged(it)) },
          label = { Text(text = "Synonyms (comma-separated)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("editor_synonyms_input"),
        )

        Text(text = "Movement Verb")
        EditorChipScrollRow {
          MovementVerb.entries.forEach { verb ->
            FilterChip(
              selected = content.movementVerb == verb,
              onClick = { onEvent(ExerciseEditorUiEvent.MovementVerbSelected(verb)) },
              label = { Text(text = verb.displayLabel()) },
              modifier = Modifier.testTag("editor_verb_chip_${verb.name}"),
            )
          }
        }

        Text(text = "Equipment Type")
        EditorChipScrollRow {
          EquipmentType.entries.forEach { equip ->
            FilterChip(
              selected = content.equipmentType == equip,
              onClick = { onEvent(ExerciseEditorUiEvent.EquipmentTypeSelected(equip)) },
              label = { Text(text = equip.displayLabel()) },
              modifier = Modifier.testTag("editor_equipment_chip_${equip.name}"),
            )
          }
        }

        FamilySelectorSection(content = content, onEvent = onEvent)
        MuscleRatiosSection(content = content, onEvent = onEvent)
        MeasurementProfileSection(content = content, onEvent = onEvent)

        OutlinedTextField(
          value = content.systemicCostInput,
          onValueChange = { onEvent(ExerciseEditorUiEvent.SystemicCostChanged(it)) },
          label = { Text(text = "Systemic Cost Factor (0.5–2.0)") },
          singleLine = true,
          isError = content.validationErrors.systemicCostError != null,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth().testTag("editor_systemic_cost_input"),
        )
        content.validationErrors.systemicCostError?.let { err ->
          Text(text = err, modifier = Modifier.testTag("editor_systemic_cost_error"))
        }

        ExerciseEditorMetaSection(content = content, onEvent = onEvent)
      }
    }

    if (content.isRestDialogVisible) {
      DurationPickerDialog(
        initialSeconds = content.defaultRestSeconds ?: content.globalDefaultRestSeconds,
        onConfirm = { onEvent(ExerciseEditorUiEvent.RestSecondsConfirmed(it)) },
        onDismiss = { onEvent(ExerciseEditorUiEvent.DismissRestPicker) },
        tagPrefix = "editor_rest_dialog",
      )
    }

    if (content.isCreateFamilyDialogVisible) {
      CreateFamilyDialog(content = content, onEvent = onEvent)
    }
  }
}

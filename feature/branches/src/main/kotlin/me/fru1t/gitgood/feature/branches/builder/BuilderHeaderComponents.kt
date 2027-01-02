package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Dismissible destructive error banner shared at the top of [TemplateBuilderScreenContent]. */
@Composable
internal fun TemplateBuilderActionErrorBanner(
  error: String,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    containerColor = colors.destructiveSoftFill,
    borderColor = colors.destructiveSoftBorder,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 6.dp)
      .testTag("template_builder_action_error"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = error, style = typography.bodyMd, color = colors.inkPrimary, modifier = Modifier.weight(1f))
      TextButton(onClick = onDismiss) {
        Text(text = "Dismiss", style = typography.labelSm, color = colors.inkPrimary)
      }
    }
  }
}

/** Shared compact Obsidian Forge top-right Save CTA used by workout and rotation builders. */
@Composable
internal fun BuilderHeaderSaveButton(
  enabled: Boolean,
  isSubmitting: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  disabledWarningMessage: String? = null,
  warningPopupTestTag: String = "${testTag}_warning_popup",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  var showWarningPopup by remember { mutableStateOf(false) }

  LaunchedEffect(enabled) {
    if (enabled) showWarningPopup = false
  }
  LaunchedEffect(showWarningPopup) {
    if (showWarningPopup) {
      delay(3_500L)
      showWarningPopup = false
    }
  }

  Box(modifier = modifier) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
      Surface(
        onClick = {
          if (enabled && !isSubmitting) {
            onClick()
          } else if (!isSubmitting && !disabledWarningMessage.isNullOrBlank()) {
            showWarningPopup = true
          }
        },
        enabled = !isSubmitting,
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = if (enabled) colors.commit else colors.interactive,
        contentColor = if (enabled) colors.inkInverse else colors.inkMuted,
        modifier = Modifier
          .height(40.dp)
          .semantics {
            stateDescription = if (enabled) "Ready to save" else "Unavailable"
          }
          .testTag(testTag),
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
          Text(
            text = if (isSubmitting) "Saving…" else "Save",
            style = typography.bodyMd.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
          )
        }
      }
    }

    if (showWarningPopup && !disabledWarningMessage.isNullOrBlank()) {
      Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, with(density) { 46.dp.roundToPx() }),
        onDismissRequest = { showWarningPopup = false },
        properties = PopupProperties(
          focusable = false,
          dismissOnBackPress = true,
          dismissOnClickOutside = true,
        ),
      ) {
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.md),
          color = colors.elevated,
          border = BorderStroke(1.dp, colors.destructiveSoftBorder),
          shadowElevation = 10.dp,
          modifier = Modifier
            .widthIn(max = 260.dp)
            .semantics(mergeDescendants = true) {}
            .testTag(warningPopupTestTag),
        ) {
          Text(
            text = disabledWarningMessage,
            style = typography.bodyMd,
            color = colors.inkPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }
    }
  }
}

/** Collects navigation return values from [ExerciseSelector] into [TemplateBuilderViewModel]. */
@Composable
internal fun TemplateBuilderNavResultEffects(
  selectedExerciseIdFlow: Flow<String?>,
  onConsumeSelectedExerciseId: () -> Unit,
  selectedMuscleSlotFlow: Flow<String?>,
  onConsumeSelectedMuscleSlot: () -> Unit,
  selectedFamilySlotFlow: Flow<String?>,
  onConsumeSelectedFamilySlot: () -> Unit,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
) {
  LaunchedEffect(selectedExerciseIdFlow) {
    selectedExerciseIdFlow.collect { id ->
      if (!id.isNullOrBlank()) {
        onEvent(TemplateBuilderUiEvent.ExercisePicked(id))
        onConsumeSelectedExerciseId()
      }
    }
  }
  LaunchedEffect(selectedMuscleSlotFlow) {
    selectedMuscleSlotFlow.collect { raw ->
      if (!raw.isNullOrBlank()) {
        TemplateBuilderItemMutator.decodeMuscleSlot(raw)?.let {
          onEvent(TemplateBuilderUiEvent.MuscleSlotPicked(it))
        }
        onConsumeSelectedMuscleSlot()
      }
    }
  }
  LaunchedEffect(selectedFamilySlotFlow) {
    selectedFamilySlotFlow.collect { familyId ->
      if (!familyId.isNullOrBlank()) {
        onEvent(TemplateBuilderUiEvent.FamilySlotPicked(familyId))
        onConsumeSelectedFamilySlot()
      }
    }
  }
}

@Composable
internal fun TemplateBuilderTopBar(
  isEditMode: Boolean,
  successContent: TemplateBuilderContent?,
  isSubmitting: Boolean,
  onClearFocus: () -> Unit,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
) {
  val trimmedTitle = successContent?.name?.trim().orEmpty()
  val headerTitle = if (isEditMode) {
    if (trimmedTitle.isNotEmpty()) "Edit Workout: $trimmedTitle" else "Edit Workout"
  } else {
    if (trimmedTitle.isNotEmpty()) "New Workout: $trimmedTitle" else "New Workout"
  }
  GitGoodTopHeader(
    title = headerTitle,
    enableTitleMarquee = true,
    onBackClick = { onEvent(TemplateBuilderUiEvent.BackClicked) },
    backButtonTestTag = "template_builder_back_button",
    titleTestTag = "template_builder_header_title",
    onTitleClick = {
      onClearFocus()
      onEvent(TemplateBuilderUiEvent.OpenSettingsDrawerFocusName)
    },
    actions = {
      BuilderHeaderSaveButton(
        enabled = successContent?.isSaveEnabled == true,
        isSubmitting = isSubmitting,
        testTag = "template_builder_save_button",
        disabledWarningMessage = successContent?.validationErrorSummary,
        onClick = {
          onClearFocus()
          onEvent(TemplateBuilderUiEvent.SaveClicked)
        },
      )
    },
  )
}

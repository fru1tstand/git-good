package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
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
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Button(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      colors = ButtonDefaults.buttonColors(
        containerColor = colors.commit,
        contentColor = colors.inkInverse,
        disabledContainerColor = colors.interactive,
        disabledContentColor = colors.inkMuted,
      ),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
      modifier = modifier
        .height(38.dp)
        .testTag(testTag),
    ) {
      Text(
        text = if (isSubmitting) "Saving…" else "Save",
        style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
        maxLines = 1,
      )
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

package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun AttachTemplateDialog(
  options: List<AttachableTemplateOptionUi>,
  onSelect: (String) -> Unit,
  onCreateNew: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  AlertDialog(
    onDismissRequest = onDismiss,
    shape = RoundedCornerShape(GitGoodRadii.lg),
    containerColor = colors.elevated,
    titleContentColor = colors.inkPrimary,
    textContentColor = colors.inkSecondary,
    modifier = Modifier.testTag("branch_builder_attach_dialog"),
    title = {
      Text(
        text = "Add Workout",
        style = typography.titleLg,
        color = colors.inkPrimary,
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (options.isEmpty()) {
          Text(
            text = "All existing workouts are already added, or none exist yet.",
            style = typography.bodyMd,
            color = colors.inkSecondary,
          )
        } else {
          options.forEach { option ->
            ObsidianCard(
              onClick = { onSelect(option.templateId) },
              containerColor = colors.card,
              borderColor = colors.borderStrong,
              cornerRadius = GitGoodRadii.md,
              contentPadding = PaddingValues(10.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("branch_builder_attach_option_${option.templateId}"),
            ) {
              Text(
                text = option.name,
                style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
                color = colors.inkPrimary,
              )
              Text(
                text = "${option.targetedMusclesLabel} · ${option.exerciseCountLabel}",
                style = typography.labelSm,
                color = colors.inkSecondary,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onCreateNew,
        shape = RoundedCornerShape(GitGoodRadii.sm),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.xp,
          contentColor = colors.inkInverse,
        ),
        modifier = Modifier.testTag("branch_builder_attach_dialog_create_new"),
      ) {
        Text(text = "+ Create New", style = typography.labelSm)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        colors = ButtonDefaults.textButtonColors(contentColor = colors.inkSecondary),
      ) {
        Text(text = "Close", style = typography.labelSm)
      }
    },
  )
}

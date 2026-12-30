package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun TemplateBuilderExerciseSheet(
  item: TemplateBuilderItemUi,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ModalScrimScaffold(
    onDismiss = { onEvent(TemplateBuilderUiEvent.CloseItemConfigSheet) },
    modifier = modifier.testTag("template_builder_exercise_sheet"),
    dismissBehavior = ScrimDismissBehavior.CLOSE,
    header = {
      Text(
        text = item.title,
        style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
        color = colors.inkPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
  ) {
    Text(text = "Target Muscle", style = typography.labelSm, color = colors.inkSecondary)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      MajorMuscleGroup.entries.chunked(3).forEach { rowMuscles ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          rowMuscles.forEach { muscle ->
            val selected = item.slotMajorMuscle == muscle
            Surface(
              onClick = { onEvent(TemplateBuilderUiEvent.MuscleSlotMuscleChanged(item.localId, muscle)) },
              shape = RoundedCornerShape(GitGoodRadii.md),
              color = if (selected) colors.xpSoftFill else colors.card,
              border = BorderStroke(1.dp, if (selected) colors.xpSoftBorder else colors.borderStrong),
              modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 72.dp)
                .testTag("template_builder_slot_muscle_${item.localId}_${muscle.name}"),
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
              ) {
                MuscleIcon(
                  muscle = muscle,
                  tint = if (selected) colors.xpHi else colors.xp,
                  size = 24.dp,
                )
                Text(
                  text = muscle.displayName,
                  style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
                  color = if (selected) colors.xpHi else colors.inkPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun BuilderChoiceChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  val colors = GitGoodTheme.colors
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(GitGoodRadii.sm),
    color = if (selected) colors.xpSoftFill else colors.card,
    border = BorderStroke(1.dp, if (selected) colors.xpSoftBorder else colors.border),
    modifier = Modifier.testTag(testTag),
  ) {
    Text(
      text = label,
      style = GitGoodTheme.typography.labelSm,
      color = if (selected) colors.xpHi else colors.inkSecondary,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
    )
  }
}

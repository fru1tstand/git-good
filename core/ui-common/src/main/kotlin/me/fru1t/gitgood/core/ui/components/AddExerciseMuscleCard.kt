package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Dimmed `"Add Exercise"` utility card containing an inline `"All"` player-silhouette pill and
 * tappable muscle chips for all 9 canonical [MajorMuscleGroup]s.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddExerciseMuscleCard(
  onMuscleClick: (MajorMuscleGroup) -> Unit,
  onSearchAllClick: () -> Unit,
  modifier: Modifier = Modifier,
  title: String = "Add Exercise",
  subtitle: String? = "Tap a muscle to stage a slot or browse exercises",
  searchLabel: String = "All",
  muscles: List<MajorMuscleGroup> = MajorMuscleGroup.entries,
  highlightedMuscles: Set<MajorMuscleGroup> = emptySet(),
  tagPrefix: String = "add_exercise_card",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = modifier.fillMaxWidth().testTag(tagPrefix),
    containerColor = colors.completed,
    borderColor = colors.border.copy(alpha = 0.70f),
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
          color = colors.inkSecondary,
        )
        if (subtitle != null) {
          Text(
            text = subtitle,
            style = typography.labelSm,
            color = colors.inkMuted,
          )
        }
      }

      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            onClick = onSearchAllClick,
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = colors.xpSoftFill.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, colors.xpSoftBorder.copy(alpha = 0.65f)),
            modifier = Modifier.testTag("${tagPrefix}_search"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              GitGoodIcon(
                icon = GitGoodIconType.PLAYER,
                contentDescription = null,
                tint = colors.xpHi.copy(alpha = 0.85f),
                size = 15.dp,
              )
              Text(
                text = searchLabel,
                style = typography.bodyMd.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                color = colors.xpHi.copy(alpha = 0.85f),
              )
            }
          }

          muscles.forEach { muscle ->
            val highlighted = muscle in highlightedMuscles
            Surface(
              onClick = { onMuscleClick(muscle) },
              shape = RoundedCornerShape(GitGoodRadii.sm),
              color = if (highlighted) {
                colors.xpSoftFill.copy(alpha = 0.70f)
              } else {
                colors.card.copy(alpha = 0.85f)
              },
              border = BorderStroke(
                width = 1.dp,
                color = if (highlighted) {
                  colors.xpSoftBorder.copy(alpha = 0.75f)
                } else {
                  colors.border.copy(alpha = 0.75f)
                },
              ),
              modifier = Modifier.testTag("${tagPrefix}_muscle_${muscle.name.lowercase()}"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                MuscleIcon(
                  muscle = muscle,
                  tint = if (highlighted) {
                    colors.xpHi.copy(alpha = 0.90f)
                  } else {
                    colors.xp.copy(alpha = 0.72f)
                  },
                  size = 15.dp,
                )
                Text(
                  text = muscle.displayName,
                  style = typography.bodyMd.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                  color = if (highlighted) {
                    colors.xpHi.copy(alpha = 0.90f)
                  } else {
                    colors.inkSecondary
                  },
                )
              }
            }
          }
        }
      }
    }
  }
}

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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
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
 * Unified `"Add Exercise"` card containing tappable muscle chips for all 9 canonical
 * [MajorMuscleGroup]s plus a full search / all-exercises action.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddExerciseMuscleCard(
  onMuscleClick: (MajorMuscleGroup) -> Unit,
  onSearchAllClick: () -> Unit,
  modifier: Modifier = Modifier,
  title: String = "Add Exercise",
  subtitle: String? = "Tap a muscle to stage a slot or browse exercises",
  searchLabel: String = "Search All",
  muscles: List<MajorMuscleGroup> = MajorMuscleGroup.entries,
  highlightedMuscles: Set<MajorMuscleGroup> = emptySet(),
  tagPrefix: String = "add_exercise_card",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = modifier.fillMaxWidth().testTag(tagPrefix),
    containerColor = colors.card,
    borderColor = colors.borderStrong,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
            color = colors.inkPrimary,
          )
          if (subtitle != null) {
            Text(
              text = subtitle,
              style = typography.labelSm,
              color = colors.inkSecondary,
            )
          }
        }
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
          OutlinedButton(
            onClick = onSearchAllClick,
            shape = RoundedCornerShape(GitGoodRadii.sm),
            border = BorderStroke(1.dp, colors.xpSoftBorder),
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = colors.xpSoftFill,
              contentColor = colors.xpHi,
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.testTag("${tagPrefix}_search"),
          ) {
            Text(text = searchLabel, style = typography.bodyMd.copy(fontWeight = FontWeight.Bold))
          }
        }
      }

      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          muscles.forEach { muscle ->
            val highlighted = muscle in highlightedMuscles
            Surface(
              onClick = { onMuscleClick(muscle) },
              shape = RoundedCornerShape(GitGoodRadii.sm),
              color = if (highlighted) colors.xpSoftFill else colors.interactive,
              border = BorderStroke(
                width = 1.dp,
                color = if (highlighted) colors.xpSoftBorder else colors.border,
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
                  tint = if (highlighted) colors.xpHi else colors.xp,
                  size = 15.dp,
                )
                Text(
                  text = muscle.displayName,
                  style = typography.bodyMd.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                  color = if (highlighted) colors.xpHi else colors.inkPrimary,
                )
              }
            }
          }
        }
      }
    }
  }
}

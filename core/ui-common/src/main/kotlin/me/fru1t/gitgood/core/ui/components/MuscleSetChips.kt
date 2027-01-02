package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Pairing of a [MajorMuscleGroup] with its planned or completed working set count. */
@Immutable
data class MuscleSetCount(
  val muscle: MajorMuscleGroup,
  val setCount: Int,
)

/**
 * Single-line horizontally scrollable row of compact muscle badges paired with tabular `×N`
 * set counts and edge fade masks, used across Rotation, Workout, Commit, and Vibes cards.
 */
@Composable
fun MuscleSetChips(
  counts: List<MuscleSetCount>,
  modifier: Modifier = Modifier,
  selectedMuscles: Set<MajorMuscleGroup> = emptySet(),
  prMuscles: Set<MajorMuscleGroup> = emptySet(),
  peakMuscles: Set<MajorMuscleGroup> = emptySet(),
  useTintedDefaultChips: Boolean = false,
  onChipClick: ((MajorMuscleGroup) -> Unit)? = null,
  maxVisible: Int = Int.MAX_VALUE,
  tagPrefix: String = "muscle_set_chip",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val visible = counts.take(maxVisible.coerceAtLeast(0))
  val overflowCount = (counts.size - visible.size).coerceAtLeast(0)
  val hasAnyPr = prMuscles.isNotEmpty()

  FadingHorizontalChipRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    items(visible, key = { it.muscle.name }) { entry ->
      val isSelected = entry.muscle in selectedMuscles
      val isPeak = entry.muscle in peakMuscles
      val hasPr = entry.muscle in prMuscles
      val chipColor = when {
        isSelected -> colors.xpSoftFill
        isPeak -> colors.legendarySoftFill
        useTintedDefaultChips -> colors.xpSoftFill
        else -> colors.interactive
      }
      val borderColor = when {
        isSelected -> colors.xpSoftBorder
        isPeak -> colors.legendarySoftBorder
        useTintedDefaultChips -> colors.xpSoftBorder
        else -> colors.border
      }
      val iconTint = when {
        isSelected -> colors.xpHi
        isPeak -> colors.legendaryHi
        useTintedDefaultChips -> colors.xpHi
        else -> colors.xp
      }
      val labelColor = when {
        isSelected -> colors.xpHi
        isPeak -> colors.legendaryHi
        useTintedDefaultChips -> colors.xpHi
        else -> colors.inkPrimary
      }
      val countColor = when {
        isSelected -> colors.xpHi
        isPeak -> colors.legendaryHi
        useTintedDefaultChips -> colors.xpHi
        else -> colors.inkSecondary
      }
      val muscleKey = entry.muscle.name.lowercase()
      val chipTag = "${tagPrefix}_$muscleKey"

      val chipContent: @Composable () -> Unit = {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          MuscleIcon(muscle = entry.muscle, tint = iconTint, size = 15.dp)
          Text(
            text = entry.muscle.shortLabel,
            style = typography.labelSm,
            color = labelColor,
            maxLines = 1,
            softWrap = false,
          )
          Text(
            text = "×${entry.setCount}",
            style = typography.monoLabelSm,
            color = countColor,
            maxLines = 1,
            softWrap = false,
          )
          if (isPeak) {
            Text(
              text = "· Peak",
              style = typography.monoMicro,
              color = colors.legendaryHi,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
      }

      val chipSurface: @Composable () -> Unit = {
        if (onChipClick != null) {
          Surface(
            onClick = { onChipClick(entry.muscle) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = chipColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.testTag(chipTag),
            content = chipContent,
          )
        } else {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = chipColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
              .semantics(mergeDescendants = true) {}
              .testTag(chipTag),
            content = chipContent,
          )
        }
      }

      if (hasAnyPr) {
        // Reserve 8.dp top/end headroom so 14-degree rotated PR pills stay unclipped inside LazyRow items.
        Box(modifier = Modifier.padding(top = 8.dp, end = if (hasPr) 8.dp else 0.dp)) {
          chipSurface()
          if (hasPr) {
            DiagonalPrCornerPill(
              modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 5.dp, y = (-5).dp)
                .zIndex(10f)
                .testTag("${tagPrefix}_${muscleKey}_pr_pill"),
            )
          }
        }
      } else {
        chipSurface()
      }
    }

    if (overflowCount > 0) {
      item(key = "overflow") {
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.elevated,
          border = BorderStroke(1.dp, colors.border),
          modifier = Modifier
            .then(if (hasAnyPr) Modifier.padding(top = 8.dp) else Modifier)
            .semantics(mergeDescendants = true) {}
            .testTag("${tagPrefix}_overflow"),
        ) {
          Text(
            text = "+$overflowCount",
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
          )
        }
      }
    }
  }
}

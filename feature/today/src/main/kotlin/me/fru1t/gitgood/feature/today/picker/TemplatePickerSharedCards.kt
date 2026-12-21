package me.fru1t.gitgood.feature.today.picker

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.MuscleSetChips
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun PickerRecoveryBanner(
  activeDeload: Boolean,
  injuredMuscleLabels: List<String>,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("picker_recovery_flags"),
    containerColor = colors.roughDaySurface,
    borderColor = if (activeDeload) colors.softBorder(colors.deload, 0.45f) else colors.softBorder(colors.injury, 0.45f),
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      if (activeDeload) {
        Text(
          text = "DELOAD ACTIVE · Sets scaled −40%, targets −10% in Draft.",
          style = typography.monoLabelSm,
          color = colors.xpHi,
        )
      }
      if (injuredMuscleLabels.isNotEmpty()) {
        Text(
          text = "INJURY GUARD · Protected exclusions: ${injuredMuscleLabels.joinToString(", ")}",
          style = typography.monoLabelSm,
          color = colors.legendaryHi,
        )
      }
    }
  }
}

@Composable
internal fun PickerModeDeck(
  selectedMode: PickerDeckMode,
  rotationsCount: Int,
  workoutsCount: Int,
  vibesCount: Int,
  onSelectMode: (PickerDeckMode) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  data class DeckTabSpec(
    val mode: PickerDeckMode,
    val label: String,
    val count: Int,
    val accent: Color,
    val tag: String,
  )

  val tabs = listOf(
    DeckTabSpec(PickerDeckMode.ROTATIONS, "Rotations", rotationsCount, colors.commit, "picker_tab_rotations"),
    DeckTabSpec(PickerDeckMode.WORKOUTS, "Workouts", workoutsCount, colors.xp, "picker_tab_workouts"),
    DeckTabSpec(PickerDeckMode.VIBES, "Vibes", vibesCount, colors.failure, "picker_tab_vibes"),
  )

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(GitGoodRadii.md))
      .background(Color(0xFF070A12))
      .border(1.dp, colors.borderStrong, RoundedCornerShape(GitGoodRadii.md))
      .padding(4.dp)
      .testTag("picker_mode_deck"),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    tabs.forEach { tab ->
      val isActive = selectedMode == tab.mode
      val bg by animateColorAsState(
        targetValue = if (isActive) tab.accent.copy(alpha = 0.16f) else Color.Transparent,
        label = "deck_bg_${tab.mode.name}",
      )
      val borderColor by animateColorAsState(
        targetValue = if (isActive) tab.accent.copy(alpha = 0.60f) else Color.Transparent,
        label = "deck_border_${tab.mode.name}",
      )

      Surface(
        onClick = { onSelectMode(tab.mode) },
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = bg,
        border = if (isActive) BorderStroke(1.dp, borderColor) else null,
        modifier = Modifier
          .weight(1f)
          .testTag(tab.tag),
      ) {
        Column(
          modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.xs),
            color = if (isActive) tab.accent.copy(alpha = 0.22f) else colors.interactive.copy(alpha = 0.5f),
          ) {
            Text(
              text = "${tab.count}",
              style = typography.monoMicro,
              color = if (isActive) tab.accent else colors.inkMuted,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            )
          }
          Text(
            text = tab.label,
            style = typography.labelSm,
            color = if (isActive) colors.inkPrimary else colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
internal fun UnifiedWorkoutLaunchCard(
  item: TemplateCardUi,
  enabled: Boolean,
  tagPrefix: String,
  onClick: () -> Unit,
  rightPill: (@Composable () -> Unit)? = null,
  isHighlighted: Boolean = false,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val container = if (isHighlighted) colors.commitSoftFill else colors.card
  val border = when {
    item.isPreselected -> colors.xp
    isHighlighted -> colors.commitSoftBorder
    else -> colors.border
  }

  ObsidianCard(
    onClick = if (enabled) onClick else null,
    modifier = Modifier
      .fillMaxWidth()
      .testTag(tagPrefix),
    containerColor = container,
    borderColor = border,
    borderWidth = if (isHighlighted || item.isPreselected) 1.5.dp else 1.dp,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (item.isPreselected) "${item.name} (Selected)" else item.name,
              style = typography.titleMd,
              color = colors.inkPrimary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.testTag("${tagPrefix}_name"),
            )
            if (item.hasMuscleSlots) {
              Surface(
                shape = RoundedCornerShape(GitGoodRadii.xs),
                color = colors.xpSoftFill,
                border = BorderStroke(1.dp, colors.xpSoftBorder),
              ) {
                Text(
                  text = "✦ Slot",
                  style = typography.monoMicro,
                  color = colors.xpHi,
                  modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
              }
            }
          }
          Text(
            text = "${item.exerciseCount} exercises · ~${item.estimatedDurationMinutes} min",
            style = typography.monoMicro,
            color = colors.inkSecondary,
          )
        }
        rightPill?.invoke()
      }

      if (item.muscleSetCounts.isNotEmpty()) {
        MuscleSetChips(
          counts = item.muscleSetCounts,
          maxVisible = 5,
          tagPrefix = "${tagPrefix}_chip",
        )
      }
    }
  }
}

@Composable
internal fun StatusPillBadge(
  label: String,
  containerColor: Color,
  borderColor: Color,
  textColor: Color,
  leadingPrefix: String? = null,
  maxWidth: Dp? = null,
  enableMarquee: Boolean = false,
) {
  val typography = GitGoodTheme.typography
  val sizeMod = if (maxWidth != null) Modifier.widthIn(max = maxWidth) else Modifier
  val textMod = if (enableMarquee) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier

  Surface(
    shape = RoundedCornerShape(GitGoodRadii.xs),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
    modifier = sizeMod,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
      horizontalArrangement = Arrangement.spacedBy(3.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (leadingPrefix != null) {
        Text(
          text = leadingPrefix,
          style = typography.monoMicro,
          color = textColor,
          maxLines = 1,
          softWrap = false,
        )
      }
      Text(
        text = label,
        style = typography.monoMicro,
        color = textColor,
        maxLines = 1,
        softWrap = false,
        modifier = textMod,
      )
    }
  }
}

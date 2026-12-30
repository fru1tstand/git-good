package me.fru1t.gitgood.feature.today.picker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.MuscleSetChips
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun PulsingActiveRotationLabel() {
  val colors = GitGoodTheme.colors
  val transition = rememberInfiniteTransition(label = "active_rotation_pulse")
  val dotAlpha by transition.animateFloat(
    initialValue = 1f,
    targetValue = 0.35f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "active_rotation_dot_alpha",
  )

  Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .size(6.dp)
        .graphicsLayer { alpha = dotAlpha }
        .background(color = colors.commit, shape = CircleShape)
        .testTag("picker_active_rotation_dot"),
    )
    Text(
      text = "ACTIVE ROTATION",
      style = GitGoodTheme.typography.monoLabelSm,
      color = colors.commitHi,
    )
  }
}

@Composable
internal fun NoActiveRotationCard(hasAnyRotations: Boolean) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val shape = RoundedCornerShape(GitGoodRadii.lg)
  val title = if (hasAnyRotations) "No Active Rotation" else "No Rotations Yet"
  val body = if (hasAnyRotations) {
    "Activate a rotation below or create a new one."
  } else {
    "Rotations let you plan a series of workouts. Bonus XP is rewarded for completing balanced rotations!"
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(shape)
      .background(colors.card)
      .drawBehind {
        val strokePx = 1.4.dp.toPx()
        val inset = strokePx / 2f
        val radius = GitGoodRadii.lg.toPx()
        drawRoundRect(
          color = colors.borderStrong,
          topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
          size = androidx.compose.ui.geometry.Size(size.width - strokePx, size.height - strokePx),
          cornerRadius = CornerRadius(radius, radius),
          style = Stroke(
            width = strokePx,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
          ),
        )
      }
      .padding(horizontal = 12.dp, vertical = 14.dp)
      .testTag("picker_no_rotations_card"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(text = title, style = typography.titleMd, color = colors.inkPrimary)
    Text(
      text = body,
      style = typography.bodyMd,
      color = colors.inkSecondary,
      modifier = Modifier.testTag("picker_empty_notice"),
    )
  }
}

@Composable
internal fun InactiveRotationCard(
  branch: InactiveBranchUi,
  expanded: Boolean,
  isLaunching: Boolean,
  onToggle: () -> Unit,
  onEvent: (TemplatePickerUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val chevronRotation by animateFloatAsState(
    targetValue = if (expanded) 180f else 0f,
    animationSpec = tween(durationMillis = 220),
    label = "inactive_rotation_chevron_${branch.branchId}",
  )

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("picker_inactive_rotation_${branch.branchId}"),
    containerColor = colors.card,
    borderColor = if (expanded) colors.xpSoftBorder else colors.border,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(0.dp),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Surface(
        onClick = onToggle,
        color = colors.card,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("picker_inactive_rotation_toggle_${branch.branchId}"),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(text = branch.branchName, style = typography.titleMd, color = colors.inkPrimary)
              Text(
                text = "${branch.templates.size} workouts · Inactive",
                style = typography.monoLabelSm,
                color = colors.inkSecondary,
              )
            }
            Row(
              horizontalArrangement = Arrangement.spacedBy(2.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              PickerEditIconButton(
                onClick = { onEvent(TemplatePickerUiEvent.EditRotationClicked(branch.branchId)) },
                contentDescription = "Edit ${branch.branchName}",
                tag = "picker_inactive_rotation_edit_${branch.branchId}",
                enabled = !isLaunching,
              )
              Box(
                modifier = Modifier.size(36.dp),
                contentAlignment = Alignment.Center,
              ) {
                GitGoodIcon(
                  icon = GitGoodIconType.CHEVRON_DOWN,
                  contentDescription = if (expanded) "Collapse" else "Expand",
                  tint = if (expanded) colors.xp else colors.inkSecondary,
                  size = 18.dp,
                  modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
                )
              }
            }
          }
          if (branch.aggregatedMuscleCounts.isNotEmpty()) {
            MuscleSetChips(
              counts = branch.aggregatedMuscleCounts,
              tagPrefix = "picker_inactive_rot_muscle_${branch.branchId}",
            )
          }
        }
      }

      AnimatedVisibility(visible = expanded) {
        Column(
          modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          HorizontalDivider(color = colors.border)
          branch.templates.forEach { item ->
            UnifiedWorkoutLaunchCard(
              item = item,
              enabled = !isLaunching,
              tagPrefix = "picker_inactive_tpl_${item.templateId}",
              onEditClick = { onEvent(TemplatePickerUiEvent.EditTemplateClicked(item.templateId)) },
              onClick = {
                onEvent(
                  TemplatePickerUiEvent.TemplateSelected(
                    templateId = item.templateId,
                    isBranchTemplate = true,
                    explicitBranchId = branch.branchId,
                  ),
                )
              },
            )
          }
        }
      }
    }
  }
}

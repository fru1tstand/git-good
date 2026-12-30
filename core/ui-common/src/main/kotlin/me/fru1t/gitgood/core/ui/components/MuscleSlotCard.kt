package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Dashed sky-border placeholder card representing an unresolved muscle slot inside a workout
 * draft or active session (`✦ <Muscle> Slot`), offering `Pick Exercise`, `✦ Auto-Fill`, and `✕`.
 */
@Composable
fun MuscleSlotCard(
  muscle: MajorMuscleGroup,
  targetWorkingSets: Int,
  onPickExercise: () -> Unit,
  onAutoFill: () -> Unit,
  onRemove: () -> Unit,
  modifier: Modifier = Modifier,
  suggestedExerciseName: String? = null,
  tagPrefix: String = "muscle_slot_${muscle.name.lowercase()}",
  showAutoFill: Boolean = true,
  showSetCountBadge: Boolean = true,
  onCardClick: (() -> Unit)? = null,
  interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
  bottomContent: (@Composable ColumnScope.() -> Unit)? = null,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val shape = RoundedCornerShape(GitGoodRadii.md)
  val borderColor = colors.xp.copy(alpha = 0.52f)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .clip(shape)
      .background(colors.xp.copy(alpha = 0.08f))
      .drawBehind {
        val strokeWidth = 1.4.dp.toPx()
        val radiusPx = GitGoodRadii.md.toPx()
        drawRoundRect(
          color = borderColor,
          cornerRadius = CornerRadius(radiusPx, radiusPx),
          style = Stroke(
            width = strokeWidth,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
          ),
        )
      }
      .then(
        if (onCardClick != null) {
          Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            onClick = onCardClick,
          )
        } else {
          Modifier.indication(interactionSource = interactionSource, indication = ripple())
        },
      )
      .padding(10.dp)
      .testTag(tagPrefix),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .weight(1f)
            .then(
              if (onCardClick != null) {
                Modifier.testTag("${tagPrefix}_header")
              } else {
                Modifier
              },
            ),
        ) {
          MuscleIcon(muscle = muscle, tint = colors.xpHi, size = 22.dp)
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "✦ ${muscle.displayName} Slot",
                style = typography.titleMd.copy(
                  fontSize = 18.sp,
                  lineHeight = 22.sp,
                  fontWeight = FontWeight.Bold,
                ),
                color = colors.xpHi,
              )
              if (showSetCountBadge) {
                Surface(
                  shape = RoundedCornerShape(GitGoodRadii.xs),
                  color = colors.xpSoftFill,
                  border = BorderStroke(1.dp, colors.xpSoftBorder),
                ) {
                  Text(
                    text = "${targetWorkingSets.coerceAtLeast(1)} sets",
                    style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
                    color = colors.xpHi,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                  )
                }
              }
            }
            if (suggestedExerciseName != null) {
              Text(
                text = "Suggested: $suggestedExerciseName",
                style = typography.labelSm,
                color = colors.inkSecondary,
                modifier = Modifier.testTag("${tagPrefix}_suggestion"),
              )
            }
          }
        }

        IconButton(
          onClick = onRemove,
          modifier = Modifier
            .size(40.dp)
            .testTag("${tagPrefix}_remove")
            .semantics { contentDescription = "Remove ${muscle.displayName} slot" },
        ) {
          GitGoodIcon(
            icon = GitGoodIconType.CLOSE,
            contentDescription = null,
            tint = colors.inkMuted,
            size = 18.dp,
          )
        }
      }

      if (bottomContent != null) {
        bottomContent()
      }

      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onPickExercise,
            shape = RoundedCornerShape(GitGoodRadii.sm),
            border = BorderStroke(1.dp, colors.borderStrong),
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = colors.interactive,
              contentColor = colors.inkPrimary,
            ),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.weight(1f).height(40.dp).testTag("${tagPrefix}_pick"),
          ) {
            Text(
              text = "Pick Exercise",
              style = typography.titleMd.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
              maxLines = 1,
              softWrap = false,
            )
          }

          if (showAutoFill) {
            Button(
              onClick = onAutoFill,
              shape = RoundedCornerShape(GitGoodRadii.sm),
              colors = ButtonDefaults.buttonColors(
                containerColor = colors.xp,
                contentColor = colors.inkInverse,
              ),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.weight(1f).height(40.dp).testTag("${tagPrefix}_autofill"),
            ) {
              Text(
                text = "✦ Auto-Fill",
                style = typography.titleMd.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                softWrap = false,
              )
            }
          }
        }
      }
    }
  }
}

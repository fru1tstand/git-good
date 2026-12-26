package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.contracts.workout.SynergistPreFatigueWarning
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Subtle top eyebrow distinguishing `Draft · <Title>` (before Set 1) from `Active Workout · <Title>`. */
@Composable
fun CanvasSessionEyebrow(
  title: String,
  isDraftStaging: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("workout_session_eyebrow"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        val dotAlpha = rememberLiveDotAlpha(isLive = !isDraftStaging)
        Box(
          modifier = Modifier
            .size(8.dp)
            .graphicsLayer { alpha = dotAlpha.value }
            .clip(CircleShape)
            .background(if (isDraftStaging) colors.xp else colors.commit)
            .testTag("workout_eyebrow_status_dot"),
        )
        Text(
          text = if (isDraftStaging) "Draft · $title" else "Active Workout · $title",
          style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
          color = colors.inkSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("workout_eyebrow_title"),
        )
      }
      Text(
        text = if (isDraftStaging) "Timer starts on Set 1" else "Hold header to reorder",
        style = typography.monoLabelSm.copy(fontSize = 11.sp),
        color = colors.inkMuted,
        modifier = Modifier.testTag("workout_eyebrow_hint"),
      )
    }
    HorizontalDivider(color = colors.border.copy(alpha = 0.65f))
  }
}

/** Compact per-exercise missing-bodyweight banner rendered under bodyweight-relative exercises. */
@Composable
fun MissingBodyweightBanner(
  onLogBodyweight: () -> Unit,
  modifier: Modifier = Modifier,
  tag: String = "workout_missing_bw_banner",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    onClick = onLogBodyweight,
    containerColor = colors.legendarySoftFill,
    borderColor = colors.legendarySoftBorder,
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    modifier = modifier.fillMaxWidth().testTag(tag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Bodyweight missing — showing added load",
        style = typography.labelSm,
        color = colors.legendaryHi,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      )
      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Surface(
          onClick = onLogBodyweight,
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.interactive,
          border = BorderStroke(1.dp, colors.legendarySoftBorder),
          modifier = Modifier.testTag("workout_log_bw_button"),
        ) {
          Text(
            text = "Log BW",
            style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
            color = colors.legendaryHi,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }
    }
  }
}

/** Session-level synergist pre-fatigue warnings banner. */
@Composable
fun WorkoutSessionWarningsBanner(
  warnings: List<SynergistPreFatigueWarning>,
  modifier: Modifier = Modifier,
) {
  if (warnings.isEmpty()) return
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    containerColor = colors.roughDaySurface,
    borderColor = colors.roughDayBorder.copy(alpha = 0.40f),
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    modifier = modifier.fillMaxWidth().testTag("workout_synergist_warnings"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = "SYNERGIST PRE-FATIGUE",
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
        color = colors.roughDayBorder,
      )
      warnings.forEach { warning ->
        Text(
          text = "• ${warning.message}",
          style = typography.labelSm,
          color = colors.roughDayInk,
          modifier = Modifier.testTag("workout_synergist_warning_${warning.muscleId.name.lowercase()}"),
        )
      }
    }
  }
}

/** Per-exercise Quick RIR selector (`Easy 4+` / `Med ~2` / `Hard 0–1`), collapsing cleanly after choice. */
@Composable
fun QuickRirSelectorRow(
  draftExerciseId: String,
  exerciseName: String,
  selectedRir: RirFeedback?,
  onHeaderClick: () -> Unit,
  onSelect: (RirFeedback?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isAnswered = selectedRir != null
  ObsidianCard(
    containerColor = if (isAnswered) colors.card.copy(alpha = 0.55f) else colors.card,
    borderColor = if (isAnswered) colors.border.copy(alpha = 0.6f) else colors.commitSoftBorder,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = if (isAnswered) 6.dp else 10.dp),
    modifier = modifier.fillMaxWidth().testTag("workout_rir_$draftExerciseId"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(if (isAnswered) 4.dp else 8.dp)) {
      Text(
        text = exerciseName,
        style = if (isAnswered) {
          typography.labelSm
        } else {
          typography.bodyMd.copy(fontWeight = FontWeight.Bold)
        },
        color = if (isAnswered) colors.inkMuted else colors.inkPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clickable(onClick = onHeaderClick),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        listOf(
          Triple(RirFeedback.EASY, "Easy 4+", colors.commit),
          Triple(RirFeedback.MODERATE, "Med ~2", colors.xp),
          Triple(RirFeedback.HARD, "Hard 0–1", colors.failure),
        ).forEach { (rir, label, accent) ->
          val selected = selectedRir == rir
          val nextValue = if (selected) null else rir
          val btnContainer = when {
            selected && isAnswered -> colors.softFill(accent, 0.14f)
            selected -> colors.softFill(accent, 0.24f)
            isAnswered -> colors.canvas.copy(alpha = 0.45f)
            else -> colors.interactive
          }
          val btnBorder = when {
            selected && isAnswered -> colors.softBorder(accent, 0.35f)
            selected -> accent
            isAnswered -> colors.border.copy(alpha = 0.45f)
            else -> colors.borderStrong
          }
          val btnInk = when {
            selected && isAnswered -> accent.copy(alpha = 0.78f)
            selected -> accent
            isAnswered -> colors.inkMuted
            else -> colors.inkSecondary
          }
          Surface(
            onClick = { onSelect(nextValue) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = btnContainer,
            border = BorderStroke(1.dp, btnBorder),
            modifier = Modifier
              .weight(1f)
              .testTag("workout_rir_${draftExerciseId}_${rir.name.lowercase()}"),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.padding(vertical = if (isAnswered) 5.dp else 8.dp),
            ) {
              Text(
                text = label,
                style = typography.monoLabelSm.copy(
                  fontSize = if (isAnswered) 10.sp else 12.sp,
                  fontWeight = if (selected || !isAnswered) FontWeight.Bold else FontWeight.Medium,
                ),
                color = btnInk,
              )
            }
          }
        }
      }
    }
  }
}

/** Renders a subtle uppercase block header divider (`COMPLETED · N`). */
@Composable
fun SectionBlockLabel(
  text: String,
  tag: String,
  modifier: Modifier = Modifier,
  accentColor: Color = GitGoodTheme.colors.inkSecondary,
) {
  Row(
    modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = text,
      style = GitGoodTheme.typography.monoMicro,
      color = accentColor,
      modifier = Modifier.testTag(tag),
    )
    HorizontalDivider(
      modifier = Modifier.weight(1f),
      color = GitGoodTheme.colors.border,
    )
  }
}

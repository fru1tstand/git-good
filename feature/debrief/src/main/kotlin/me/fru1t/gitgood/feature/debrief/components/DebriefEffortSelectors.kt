package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.debrief.UnansweredRirItem
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.RirDisplayFormatters
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/** Full-width 3-column 2-line RIR pill selector row (`Easy` / `(4+ RIR)`, `Moderate` / `(~2 RIR)`, `Hard` / `(0–1 RIR)`). */
@Composable
internal fun ExerciseRirSelectorRow(
  item: UnansweredRirItem,
  onSelectRir: (RirFeedback) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_rir_row_${item.commitExerciseId}"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    val title = item.customSectionTitle?.takeIf { it.isNotBlank() }
      ?.let { "${item.canonicalName} ($it)" }
      ?: item.canonicalName
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = title,
        style = typography.bodyMd,
        color = colors.inkPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = "${item.workingSetsCount} sets",
        style = typography.monoMicro,
        color = colors.inkMuted,
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      RirFeedback.entries.forEach { rir ->
        val isSelected = item.selectedRir == rir
        val bg by animateColorAsState(
          targetValue = if (isSelected) colors.xp else colors.interactive,
          animationSpec = tween(160),
          label = "rir_bg_${rir.name}",
        )
        val border by animateColorAsState(
          targetValue = if (isSelected) colors.xp else colors.border,
          animationSpec = tween(160),
          label = "rir_border_${rir.name}",
        )
        val fg by animateColorAsState(
          targetValue = if (isSelected) colors.inkInverse else colors.inkSecondary,
          animationSpec = tween(160),
          label = "rir_fg_${rir.name}",
        )

        Surface(
          onClick = { onSelectRir(rir) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = bg,
          border = BorderStroke(1.dp, border),
          modifier = Modifier
            .weight(1f)
            .testTag("debrief_rir_${item.commitExerciseId}_${rir.name}")
            .semantics {
              role = Role.Button
              selected = isSelected
            },
        ) {
          val (rirTitle, rirRange) = RirDisplayFormatters.splitLabel(rir)
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp),
          ) {
            Text(
              text = rirTitle,
              style = typography.monoLabelSm,
              color = fg,
              textAlign = TextAlign.Center,
              maxLines = 1,
              softWrap = false,
            )
            Text(
              text = rirRange,
              style = typography.monoMicro,
              color = fg.copy(alpha = if (isSelected) 0.92f else 0.80f),
              textAlign = TextAlign.Center,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
      }
    }
  }
}

/** 5-tier `Rough → Dialed` overall sentiment selector using non-punitive rough-day accents. */
@Composable
internal fun SentimentFiveTierSelector(
  selectedSentiment: WorkoutSentiment?,
  onSelectSentiment: (WorkoutSentiment) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_sentiment_section"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "How did your body feel overall?",
        style = typography.monoLabelSm,
        color = colors.inkSecondary,
      )
      Text(
        text = "Rough → Dialed",
        style = typography.monoMicro,
        color = colors.inkMuted,
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      WorkoutSentiment.entries.forEach { sentiment ->
        val isSelected = selectedSentiment == sentiment
        val (selectedFill, selectedBorder, selectedInk) = resolveSentimentColors(sentiment)
        val bg by animateColorAsState(
          targetValue = if (isSelected) selectedFill else colors.canvas,
          animationSpec = tween(160),
          label = "sentiment_bg_${sentiment.name}",
        )
        val border by animateColorAsState(
          targetValue = if (isSelected) selectedBorder else colors.border,
          animationSpec = tween(160),
          label = "sentiment_border_${sentiment.name}",
        )
        val fg by animateColorAsState(
          targetValue = if (isSelected) selectedInk else colors.inkSecondary,
          animationSpec = tween(160),
          label = "sentiment_fg_${sentiment.name}",
        )

        Surface(
          onClick = { onSelectSentiment(sentiment) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = bg,
          border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, border),
          modifier = Modifier
            .weight(1f)
            .testTag("debrief_sentiment_${sentiment.name}")
            .semantics {
              role = Role.Button
              selected = isSelected
            },
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 8.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            GitGoodIcon(
              icon = DebriefUiMapper.sentimentIcon(sentiment),
              contentDescription = null,
              tint = fg,
              size = 20.dp,
            )
            Text(
              text = DebriefUiMapper.sentimentLabel(sentiment),
              style = typography.monoMicro,
              color = fg,
              maxLines = 1,
              overflow = TextOverflow.Clip,
              textAlign = TextAlign.Center,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun resolveSentimentColors(sentiment: WorkoutSentiment): Triple<Color, Color, Color> {
  val colors = GitGoodTheme.colors
  return when (sentiment) {
    WorkoutSentiment.DRAINED,
    WorkoutSentiment.ROUGH,
    -> Triple(colors.roughDaySurface, colors.roughDayBorder, colors.roughDayInk)
    WorkoutSentiment.NEUTRAL -> Triple(colors.xpSoftFill, colors.xp, colors.inkPrimary)
    WorkoutSentiment.GOOD -> Triple(colors.commitSoftFill, colors.commit, colors.commitHi)
    WorkoutSentiment.GREAT -> Triple(colors.xpSoftFill, colors.xpHi, colors.xpHi)
  }
}

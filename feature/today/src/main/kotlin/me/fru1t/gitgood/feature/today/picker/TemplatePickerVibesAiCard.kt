package me.fru1t.gitgood.feature.today.picker

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.StatusPillBadge
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiLocalPlannerCard(
  enabled: Boolean,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  var promptIdx by remember { mutableIntStateOf(0) }

  LaunchedEffect(Unit) {
    while (true) {
      delay(2800L)
      promptIdx = (promptIdx + 1) % VIBES_ROTATING_PROMPTS.size
    }
  }

  ObsidianCard(
    onClick = if (enabled) onClick else null,
    modifier = Modifier
      .fillMaxWidth()
      .cardSlamEntrance(delayMillis = 60)
      .testTag("picker_plan_ai_local_button"),
    containerColor = colors.roughDaySurface,
    borderColor = colors.softBorder(colors.failure, 0.50f),
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      StatusPillBadge(
        label = "◈ AI / LOCAL PLAN",
        containerColor = colors.softFill(colors.failure, 0.20f),
        borderColor = colors.softBorder(colors.failure, 0.50f),
        textColor = colors.failure,
      )
      Text(
        text = "Plan with AI / Local Engine",
        style = typography.titleMd,
        color = colors.inkPrimary,
      )
      val promptShape = RoundedCornerShape(GitGoodRadii.sm)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(promptShape)
          .background(colors.canvas.copy(alpha = 0.92f))
          .border(1.dp, colors.softBorder(colors.failure, 0.42f), promptShape)
          .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        AnimatedContent(
          targetState = promptIdx,
          transitionSpec = { vibesPromptSlideTransition(density) },
          modifier = Modifier
            .weight(1f)
            .testTag("picker_vibes_rotating_prompt"),
          label = "vibes_rotating_prompt",
        ) { idx ->
          Text(
            text = "“${VIBES_ROTATING_PROMPTS[idx]}”",
            style = typography.labelSm,
            color = colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = "✦ Go",
          style = typography.monoLabelSm,
          color = colors.xpHi,
          modifier = Modifier.padding(start = 8.dp),
        )
      }
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        listOf("Quick 30m", "Fix imbalance", "Fresh muscles").forEach { hint ->
          StatusPillBadge(
            label = hint,
            containerColor = colors.canvas,
            borderColor = colors.borderStrong,
            textColor = colors.inkSecondary,
          )
        }
      }
    }
  }
}

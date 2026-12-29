package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.branches.BalanceSuggestion
import me.fru1t.gitgood.core.contracts.branches.BalanceSuggestionSeverity
import me.fru1t.gitgood.core.ui.components.FloatingGeometricBackdrop
import me.fru1t.gitgood.core.ui.components.HolographicBackdrop
import me.fru1t.gitgood.core.ui.components.HudCornerReticles
import me.fru1t.gitgood.core.ui.components.NonagonRadar
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun BranchBalancePreviewSection(
  preview: BalancePreviewUi,
  onSuggestionClick: (BalanceSuggestion) -> Unit,
  modifier: Modifier = Modifier,
  initialShowSubRegions: Boolean = false,
  scrollOffsetPx: () -> Float = { 0f },
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var showSubRegions by rememberSaveable(initialShowSubRegions) { mutableStateOf(initialShowSubRegions) }
  val subRegionGroupsByMuscle = remember(preview.subRegionGroups) {
    preview.subRegionGroups.associateBy { it.muscle }
  }

  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.borderStrong,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(0.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("branch_builder_balance_preview"),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      HolographicBackdrop(
        cornerRadius = GitGoodRadii.lg,
        testTag = "branch_builder_holo_backdrop",
        modifier = Modifier.matchParentSize(),
      )

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Muscle Balance",
            style = typography.titleMd,
            color = colors.inkPrimary,
            modifier = Modifier.testTag("branch_builder_balance_title"),
          )
          if (preview.isComputing) {
            Text(
              text = "Updating…",
              style = typography.monoMicro,
              color = colors.xpHi,
            )
          }
        }

        val hudShape = RoundedCornerShape(GitGoodRadii.lg)
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(hudShape)
            .background(
              Brush.linearGradient(
                colors = listOf(
                  colors.elevated.copy(alpha = 0.94f),
                  colors.canvas.copy(alpha = 0.97f),
                ),
              ),
            )
            .border(
              width = 1.dp,
              color = colors.xp.copy(alpha = 0.45f),
              shape = hudShape,
            ),
        ) {
          FloatingGeometricBackdrop(
            cornerRadius = GitGoodRadii.lg,
            shapeCount = 7,
            scrollOffsetPx = scrollOffsetPx,
            modifier = Modifier.matchParentSize(),
          )
          HudCornerReticles(
            color = colors.xp.copy(alpha = 0.55f),
            modifier = Modifier.matchParentSize(),
          )
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            NonagonRadar(
              shares = preview.nonagonRows.associate { it.muscle to it.projectedShare },
              targetShares = preview.nonagonRows.associate { it.muscle to it.targetShare },
              mini = false,
              size = 228.dp,
              actualLegendLabel = "Projected",
              tagPrefix = "branch_builder_nonagon_canvas",
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          Surface(
            onClick = { showSubRegions = !showSubRegions },
            shape = RoundedCornerShape(GitGoodRadii.full),
            color = colors.interactive,
            border = BorderStroke(
              width = 1.dp,
              color = if (showSubRegions) colors.xpSoftBorder else colors.borderStrong,
            ),
            modifier = Modifier
              .defaultMinSize(minHeight = 36.dp)
              .testTag("branch_builder_toggle_subregions"),
          ) {
            Box(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = if (showSubRegions) "Hide sub-regions" else "Show sub-regions",
                style = typography.labelSm,
                color = if (showSubRegions) colors.xpHi else colors.inkPrimary,
              )
            }
          }
        }

        if (preview.nonagonRows.isNotEmpty()) {
          MuscleBalanceBarList(
            nonagonRows = preview.nonagonRows,
            subRegionGroupsByMuscle = subRegionGroupsByMuscle,
            showSubRegions = showSubRegions,
          )
        }

        HorizontalDivider(color = colors.border)

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("branch_builder_suggestions"),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "Coverage Gap Suggestions (${preview.suggestions.size})",
            style = typography.labelSm,
            color = colors.inkSecondary,
          )
          if (preview.suggestions.isEmpty()) {
            Text(
              text = "No coverage gaps flagged.",
              style = typography.bodyMd,
              color = colors.inkMuted,
            )
          } else {
            preview.suggestions.forEach { suggestion ->
              val isWarning = suggestion.severity == BalanceSuggestionSeverity.WARNING
              ObsidianCard(
                onClick = { onSuggestionClick(suggestion) },
                containerColor = colors.elevated,
                borderColor = if (isWarning) colors.legendarySoftBorder else colors.xpSoftBorder,
                cornerRadius = GitGoodRadii.md,
                contentPadding = PaddingValues(10.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("branch_builder_suggestion_${suggestion.code}"),
              ) {
                Text(
                  text = "[${suggestion.severity.name}] ${suggestion.message}",
                  style = typography.bodyMd,
                  color = colors.inkPrimary,
                )
              }
            }
          }
        }
      }
    }
  }
}

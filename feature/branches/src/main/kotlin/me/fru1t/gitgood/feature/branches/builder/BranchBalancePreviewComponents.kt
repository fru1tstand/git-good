package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import me.fru1t.gitgood.core.contracts.branches.BalanceSuggestion
import me.fru1t.gitgood.core.ui.components.displayName

@Composable
internal fun BranchBalancePreviewSection(
  preview: BalancePreviewUi,
  onSuggestionClick: (BalanceSuggestion) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("branch_builder_balance_preview"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(text = "Balance Preview (Nonagon & Sub-Regions)")
        if (preview.isComputing) {
          Text(text = "Updating...")
        }
      }

      if (preview.nonagonRows.isNotEmpty()) {
        StructuralNonagonPreviewCanvas(
          rows = preview.nonagonRows,
          modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .testTag("branch_builder_nonagon_canvas"),
        )
        preview.nonagonRows.forEach { row ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("branch_builder_nonagon_${row.muscle.name}"),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(text = row.muscle.displayName)
            Text(
              text = "Proj ${row.projectedPercentLabel} / Target ${row.targetPercentLabel} (${row.scoreLabel})",
            )
          }
        }
      }

      if (preview.subRegionGroups.isNotEmpty()) {
        HorizontalDivider()
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("branch_builder_subregions"),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(text = "Sub-Region Balance Preview")
          preview.subRegionGroups.forEach { group ->
            Text(text = "${group.muscle.displayName}:")
            val summary = group.rows.joinToString(" · ") { row ->
              if (row.isBonusOnly) {
                "${row.subRegion.name} ${row.projectedPercentLabel} (Bonus 0%)"
              } else {
                "${row.subRegion.name} ${row.projectedPercentLabel}/${row.targetPercentLabel}"
              }
            }
            Text(text = summary)
          }
        }
      }

      HorizontalDivider()
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("branch_builder_suggestions"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(text = "Coverage Gap Suggestions (${preview.suggestions.size})")
        if (preview.suggestions.isEmpty()) {
          Text(text = "No coverage gaps flagged.")
        } else {
          preview.suggestions.forEach { suggestion ->
            OutlinedCard(
              onClick = { onSuggestionClick(suggestion) },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("branch_builder_suggestion_${suggestion.code}"),
            ) {
              Text(
                text = "[${suggestion.severity.name}] ${suggestion.message}",
                modifier = Modifier.padding(8.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StructuralNonagonPreviewCanvas(
  rows: List<NonagonMusclePreviewRowUi>,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val count = rows.size
    if (count < 3) return@Canvas
    val center = Offset(size.width / 2f, size.height / 2f)
    val maxRadius = minOf(size.width, size.height) * 0.42f
    val targetPath = Path()
    val projectedPath = Path()

    rows.forEachIndexed { idx, row ->
      val angle = -PI / 2.0 + (2.0 * PI * idx / count)
      val cosA = cos(angle).toFloat()
      val sinA = sin(angle).toFloat()

      val targetRadius = maxRadius * 0.5f
      val tx = center.x + targetRadius * cosA
      val ty = center.y + targetRadius * sinA
      if (idx == 0) targetPath.moveTo(tx, ty) else targetPath.lineTo(tx, ty)

      val normalizedRadius = maxRadius * (row.scoreNormalized.coerceIn(0f, 2f) / 2f)
      val px = center.x + normalizedRadius * cosA
      val py = center.y + normalizedRadius * sinA
      if (idx == 0) projectedPath.moveTo(px, py) else projectedPath.lineTo(px, py)

      drawLine(
        color = Color.LightGray,
        start = center,
        end = Offset(center.x + maxRadius * cosA, center.y + maxRadius * sinA),
        strokeWidth = 1f,
      )
    }
    targetPath.close()
    projectedPath.close()

    drawPath(path = targetPath, color = Color.Gray, style = Stroke(width = 2f))
    drawPath(path = projectedPath, color = Color.DarkGray, style = Stroke(width = 3f))
  }
}

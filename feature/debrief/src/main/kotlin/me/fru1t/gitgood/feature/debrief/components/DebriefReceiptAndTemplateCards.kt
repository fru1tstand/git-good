package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.TemplateDiffKind
import me.fru1t.gitgood.feature.debrief.contract.TemplateDiffLineUi
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/** Phase A Saved Raw Receipt Header (`ObsidianCard`) with cheeky Data Lab fact banner. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProvisionalRawReceiptCard(
  content: DebriefContent,
  onSelectSegment: (String) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isRough = content.isRoughOrLightSession
  val facts = content.dataLabFacts.ifEmpty {
    listOf(content.dataLabFact.ifBlank { "Data Lab: Raw sets safely stored and ready for calibration." })
  }
  var factIdx by remember(content.segmentId, facts) { mutableIntStateOf(0) }
  val activeFact = facts[factIdx % facts.size]
  val titleLabel = content.workoutTemplateName ?: DebriefUiMapper.originLabel(content.originType)

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_provisional_summary"),
    containerColor = if (isRough) colors.roughDaySurface else colors.card,
    borderColor = if (isRough) colors.roughDayBorder.copy(alpha = 0.55f) else colors.commitSoftBorder,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "$titleLabel · Raw sets stored",
            style = typography.titleMd,
            color = colors.inkPrimary,
          )
          Text(
            text = "${content.localDateLabel} · ${DebriefUiMapper.originLabel(content.originType)}",
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
          )
        }
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = if (isRough) colors.roughDayBorder.copy(alpha = 0.18f) else colors.commitSoftFill,
          border = BorderStroke(
            width = 1.dp,
            color = if (isRough) colors.roughDayBorder.copy(alpha = 0.45f) else colors.commitSoftBorder,
          ),
        ) {
          Text(
            text = "SAVED",
            style = typography.monoMicro,
            color = if (isRough) colors.roughDayInk else colors.commitHi,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      if (content.totalSegmentsInCommit > 1 && content.availableSegmentIds.size > 1) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
          FlowRow(
            modifier = Modifier.testTag("debrief_input_segment_pills"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            content.availableSegmentIds.forEachIndexed { idx, segId ->
              val isCurrent = segId == content.segmentId
              Surface(
                onClick = { if (!isCurrent) onSelectSegment(segId) },
                shape = RoundedCornerShape(GitGoodRadii.full),
                color = if (isCurrent) colors.xpSoftFill else colors.canvas,
                border = BorderStroke(1.dp, if (isCurrent) colors.xp else colors.border),
                modifier = Modifier.testTag("debrief_segment_tab_$segId"),
              ) {
                Text(
                  text = "Seg ${idx + 1}",
                  style = typography.monoMicro,
                  color = if (isCurrent) colors.xpHi else colors.inkSecondary,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(GitGoodRadii.sm))
          .background(colors.canvas.copy(alpha = 0.8f))
          .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        ReceiptMetricCell(label = "ELAPSED", value = content.elapsedDurationLabel)
        ReceiptMetricCell(label = "WORKING SETS", value = "${content.workingSetsCount}")
        ReceiptMetricCell(label = "TOTAL REPS", value = "${content.totalCompletedReps}")
      }

      Surface(
        onClick = { if (facts.size > 1) factIdx = (factIdx + 1) % facts.size },
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = if (isRough) colors.canvas.copy(alpha = 0.7f) else colors.canvas,
        border = BorderStroke(
          width = 1.dp,
          color = if (isRough) colors.roughDayBorder.copy(alpha = 0.4f) else colors.border,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("debrief_data_lab_fact_banner"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = activeFact,
            style = typography.labelSm,
            color = if (isRough) colors.roughDayInk else colors.xpHi,
            modifier = Modifier.weight(1f),
          )
          if (facts.size > 1) {
            Text(
              text = "↻",
              style = typography.monoLabelSm,
              color = colors.inkMuted,
              modifier = Modifier.padding(start = 8.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ReceiptMetricCell(label: String, value: String) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(text = label, style = typography.monoMicro, color = colors.inkMuted)
    Text(text = value, style = typography.monoTitleMd, color = colors.inkPrimary)
  }
}

/** Phase A `Update template` card with checkbox toggle and git-style diff preview lines. */
@Composable
internal fun UpdateTemplateCard(
  templateName: String?,
  checked: Boolean,
  diffLines: List<TemplateDiffLineUi>,
  onToggle: (Boolean) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val diffAlpha by animateFloatAsState(
    targetValue = if (checked) 1f else 0.52f,
    animationSpec = tween(180),
    label = "template_diff_alpha",
  )

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_update_template_row"),
    borderColor = if (checked) colors.commitSoftBorder else colors.border,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Update template",
            style = typography.titleMd,
            color = colors.inkPrimary,
          )
          templateName?.let {
            Text(
              text = it,
              style = typography.monoLabelSm,
              color = colors.inkSecondary,
            )
          }
        }
        Checkbox(
          checked = checked,
          onCheckedChange = onToggle,
          colors = CheckboxDefaults.colors(
            checkedColor = colors.commit,
            uncheckedColor = colors.borderStrong,
            checkmarkColor = colors.inkInverse,
          ),
          modifier = Modifier.testTag("debrief_update_template_checkbox"),
        )
      }

      if (diffLines.isNotEmpty()) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .alpha(diffAlpha)
            .clip(RoundedCornerShape(GitGoodRadii.sm))
            .background(colors.canvas)
            .padding(10.dp)
            .testTag("debrief_template_diff_preview"),
          verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          diffLines.forEach { line ->
            val (prefix, tint) = when (line.kind) {
              TemplateDiffKind.ADDED -> "+" to colors.commitHi
              TemplateDiffKind.MODIFIED -> "~" to colors.xpHi
              TemplateDiffKind.REMOVED -> "−" to colors.legendary
            }
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Text(text = prefix, style = typography.monoLabelSm, color = tint)
              Text(text = line.text, style = typography.monoLabelSm, color = tint)
            }
          }
        }
      }
    }
  }
}

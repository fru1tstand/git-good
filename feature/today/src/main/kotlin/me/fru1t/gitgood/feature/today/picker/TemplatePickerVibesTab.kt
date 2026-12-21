package me.fru1t.gitgood.feature.today.picker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.MuscleSetChips
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.shortLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun PickerVibesTab(
  content: TemplatePickerContent,
  onEvent: (TemplatePickerUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val pickedCount = content.selectedVibeMuscles.size

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("picker_vibes_tab"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    PickMusclesCard(
      content = content,
      pickedCount = pickedCount,
      onEvent = onEvent,
    )

    content.bestFitTemplate?.let { bestFit ->
      ObsidianCard(
        onClick = if (!content.isLaunching) {
          {
            val isBranch = content.branchTemplates.any { it.templateId == bestFit.templateId }
            onEvent(
              TemplatePickerUiEvent.TemplateSelected(
                templateId = bestFit.templateId,
                isBranchTemplate = isBranch,
                explicitBranchId = bestFit.branchId,
              ),
            )
          }
        } else {
          null
        },
        modifier = Modifier
          .fillMaxWidth()
          .cardSlamEntrance(delayMillis = 0)
          .testTag("picker_best_fit"),
        containerColor = colors.card,
        borderColor = colors.xpSoftBorder,
        cornerRadius = GitGoodRadii.lg,
        contentPadding = PaddingValues(14.dp),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          StatusPillBadge(
            label = "✦ DATA LABS · BEST FIT TODAY",
            containerColor = colors.xpSoftFill,
            borderColor = colors.xpSoftBorder,
            textColor = colors.xpHi,
          )
          Text(
            text = if (bestFit.isPreselected) "${bestFit.name} (Selected)" else bestFit.name,
            style = typography.titleLg,
            color = colors.inkPrimary,
            modifier = Modifier.testTag("picker_best_fit_name"),
          )
          Text(
            text = "${bestFit.exerciseCount} exercises · ~${bestFit.estimatedDurationMinutes} min · Freshness & neglect match",
            style = typography.monoMicro,
            color = colors.commitHi,
          )
          if (bestFit.muscleSetCounts.isNotEmpty()) {
            MuscleSetChips(
              counts = bestFit.muscleSetCounts,
              maxVisible = 5,
              tagPrefix = "picker_best_fit_chip",
            )
          }
        }
      }
    }

    AiLocalPlannerCard(
      enabled = !content.isLaunching,
      onClick = { onEvent(TemplatePickerUiEvent.PlanWithAiLocalClicked) },
    )
  }
}

@Composable
private fun PickMusclesCard(
  content: TemplatePickerContent,
  pickedCount: Int,
  onEvent: (TemplatePickerUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("picker_vibes_pick_muscles"),
    containerColor = colors.card,
    borderColor = colors.commitSoftBorder,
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
          Text(text = "Pick Muscles", style = typography.titleMd, color = colors.inkPrimary)
          Text(
            text = "Drops Muscle Slots into Draft · Pick or Auto-Fill live",
            style = typography.monoMicro,
            color = colors.inkSecondary,
          )
        }
        if (pickedCount > 0) {
          TextButton(
            onClick = { onEvent(TemplatePickerUiEvent.ClearVibeMuscles) },
            modifier = Modifier.testTag("picker_vibes_clear_muscles"),
          ) {
            Text(text = "Clear", style = typography.monoMicro, color = colors.inkSecondary)
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        MajorMuscleGroup.entries.chunked(3).forEach { rowMuscles ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            rowMuscles.forEach { muscle ->
              val isPicked = muscle in content.selectedVibeMuscles
              Surface(
                onClick = { onEvent(TemplatePickerUiEvent.VibeMuscleToggled(muscle)) },
                enabled = !content.isLaunching,
                shape = RoundedCornerShape(GitGoodRadii.sm),
                color = if (isPicked) colors.commitSoftFill else colors.canvas,
                border = BorderStroke(1.dp, if (isPicked) colors.commit else colors.border),
                modifier = Modifier
                  .weight(1f)
                  .height(42.dp)
                  .testTag("picker_vibe_muscle_${muscle.name}"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  MuscleIcon(
                    muscle = muscle,
                    tint = if (isPicked) colors.commitHi else colors.xp,
                    size = 14.dp,
                  )
                  Text(
                    text = muscle.shortLabel,
                    style = typography.labelSm,
                    color = if (isPicked) colors.inkPrimary else colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }

      if (pickedCount > 0) {
        Button(
          onClick = { onEvent(TemplatePickerUiEvent.StageMuscleSlotsClicked) },
          enabled = !content.isLaunching,
          shape = RoundedCornerShape(GitGoodRadii.md),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.commit,
            contentColor = colors.inkInverse,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .testTag("picker_stage_muscles_button"),
        ) {
          val slotWord = if (pickedCount == 1) "Slot" else "Slots"
          Text(text = "Stage $pickedCount Muscle $slotWord", style = typography.titleMd)
        }
        OutlinedButton(
          onClick = { onEvent(TemplatePickerUiEvent.BlankSlateClicked) },
          enabled = !content.isLaunching,
          border = BorderStroke(1.dp, colors.borderStrong),
          shape = RoundedCornerShape(GitGoodRadii.md),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("picker_blank_slate_button"),
        ) {
          Text(text = "Start Blank Slate", style = typography.labelSm, color = colors.inkSecondary)
        }
      } else {
        Button(
          onClick = { onEvent(TemplatePickerUiEvent.BlankSlateClicked) },
          enabled = !content.isLaunching,
          shape = RoundedCornerShape(GitGoodRadii.md),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.interactive,
            contentColor = colors.inkPrimary,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .testTag("picker_blank_slate_button"),
        ) {
          Text(text = "Start Blank Slate", style = typography.titleMd)
        }
      }
    }
  }
}

package me.fru1t.gitgood.feature.today.picker

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.MuscleSetChips
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.StatusPillBadge
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.today.common.SelectableBodyMuscleStage
import me.fru1t.gitgood.feature.today.common.SharedMuscleNodeMapper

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
        contentPadding = PaddingValues(12.dp),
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
            style = typography.monoLabelSm,
            color = colors.commitHi,
          )
          if (bestFit.muscleSetCounts.isNotEmpty()) {
            MuscleSetChips(
              counts = bestFit.muscleSetCounts,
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
  val muscleNodes = content.vibeMuscleNodes.ifEmpty {
    SharedMuscleNodeMapper.fromReadinessFallback(emptyMap())
  }
  val armsNode = content.vibeArmsNode ?: SharedMuscleNodeMapper.aggregateArmsNode(muscleNodes)

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("picker_vibes_pick_muscles"),
    containerColor = colors.card,
    borderColor = colors.commitSoftBorder,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 44.dp)
          .testTag("picker_vibes_header_row"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(text = "Pick Muscles", style = typography.titleMd, color = colors.inkPrimary)
          Text(
            text = "Drops Muscle Slots into Draft · Pick or Auto-Fill live",
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
          )
        }
        if (pickedCount > 0) {
          CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            TextButton(
              onClick = { onEvent(TemplatePickerUiEvent.ClearVibeMuscles) },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier
                .height(34.dp)
                .testTag("picker_vibes_clear_muscles"),
            ) {
              Text(text = "Clear", style = typography.monoLabelSm, color = colors.inkSecondary)
            }
          }
        }
      }

      SelectableBodyMuscleStage(
        musclesById = muscleNodes,
        armsNode = armsNode,
        playerVisualMode = content.playerVisualMode,
        selectedLiftingMuscles = content.selectedVibeMuscles.toSet(),
        enabled = !content.isLaunching,
        tagPrefix = "picker_vibe_muscle",
        silhouetteTag = "picker_vibe_body_silhouette",
        onMuscleToggle = { muscle -> onEvent(TemplatePickerUiEvent.VibeMuscleToggled(muscle)) },
      )

      AnimatedContent(
        targetState = pickedCount > 0,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "vibes_primary_cta",
      ) { hasSelection ->
        if (hasSelection) {
          val slotCount = content.selectedVibeMuscles.sumOf { it.stageSlots.size }
          val slotWord = if (slotCount == 1) "Slot" else "Slots"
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
              .height(48.dp)
              .testTag("picker_stage_muscles_button"),
          ) {
            GitGoodIcon(
              icon = GitGoodIconType.PLAY,
              contentDescription = null,
              tint = colors.inkInverse,
              size = 14.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = "Stage $slotCount Muscle $slotWord", style = typography.titleMd)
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
              .height(48.dp)
              .testTag("picker_blank_slate_button"),
          ) {
            GitGoodIcon(
              icon = GitGoodIconType.PLAY,
              contentDescription = null,
              tint = colors.inkPrimary,
              size = 14.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = "Start Blank Slate", style = typography.titleMd)
          }
        }
      }
    }
  }
}

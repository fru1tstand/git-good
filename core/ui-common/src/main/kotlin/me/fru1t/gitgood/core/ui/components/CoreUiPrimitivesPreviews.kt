package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14

@Preview(name = "UI Common Primitives (344dp)", widthDp = 344, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun CoreUiPrimitivesFoldedPreview() = CoreUiPrimitivesPreviewBody()

@Preview(name = "UI Common Primitives (390dp)", widthDp = 390, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun CoreUiPrimitivesPhonePreview() = CoreUiPrimitivesPreviewBody()

@Preview(name = "UI Common Primitives (674dp)", widthDp = 674, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun CoreUiPrimitivesUnfoldedPreview() = CoreUiPrimitivesPreviewBody()

@Preview(name = "Scrim Scaffold Hint (390dp)", widthDp = 390, heightDp = 420, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun ScrimScaffoldHintPreview() {
  GitGoodTheme {
    ModalScrimScaffold(
      onDismiss = {},
      dismissBehavior = ScrimDismissBehavior.SAVE,
      showDismissButton = false,
      header = {
        Text(
          text = "Barbell Bench Press",
          style = GitGoodTheme.typography.titleMd,
          color = GitGoodTheme.colors.inkPrimary,
        )
      },
    ) {
      WorkoutSetMetricPair(
        anchorValue = "185",
        anchorUnit = "lb",
        reactiveValue = "6",
        reactiveUnit = "reps",
        isAnchorPr = true,
      )
    }
  }
}

@Composable
private fun CoreUiPrimitivesPreviewBody() {
  GitGoodTheme {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CompactEffortStrip(
        effortValue = 3f,
        onEffortChange = {},
        isFixedThreeSets = false,
        onToggleSetCountMode = {},
        hasManualPins = true,
        onResetManualPins = {},
        onLockAndApply = {},
        onDismissEffort = {},
      )
      CompactEffortStrip(
        effortValue = 4f,
        onEffortChange = {},
        isFixedThreeSets = true,
        onToggleSetCountMode = {},
        hasManualPins = false,
        onResetManualPins = {},
        isLocked = true,
        onUnlockEffort = {},
        tagPrefix = "effort_strip_locked_preview",
      )
      ObsidianCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          ObsidianActionButton(
            label = "Primary Hero Action",
            onClick = {},
            size = ObsidianButtonSize.FULL,
            colors = ObsidianActionButtonDefaults.primary(),
            modifier = Modifier.fillMaxWidth(),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ObsidianActionButton(
              label = "+ Add Existing",
              onClick = {},
              size = ObsidianButtonSize.CARD,
              modifier = Modifier.weight(1f),
            )
            ObsidianActionButton(
              label = "+ Create New",
              onClick = {},
              enabled = false,
              size = ObsidianButtonSize.CARD,
              modifier = Modifier.weight(1f),
            )
          }
          ObsidianActionButton(
            label = "Compact Pill Action",
            onClick = {},
            size = ObsidianButtonSize.COMPACT,
            colors = ObsidianActionButtonDefaults.softAccent(),
          )
        }
      }
      MuscleSlotCard(
        muscle = MajorMuscleGroup.CHEST,
        targetWorkingSets = 3,
        suggestedExerciseName = "Incline Dumbbell Press",
        onPickExercise = {},
        onAutoFill = {},
        onRemove = {},
      )
      AddExerciseMuscleCard(
        onMuscleClick = {},
        onSearchAllClick = {},
        highlightedMuscles = setOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.TRICEPS),
      )
      ObsidianCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          WorkoutSectionHeaderRow(
            title = "Incline Dumbbell Press",
            subtitle = "30° Bench",
            restSeconds = 90,
            isSupersetGroup = true,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            WorkoutSetMetricPair(
              anchorValue = "75",
              anchorUnit = "lb",
              reactiveValue = "8",
              reactiveUnit = "reps",
              isAnchorPinned = true,
              isReactivePr = true,
            )
            SetAttributePills(
              attributes = SetAttributes(failure = true),
              showInactiveWdf = false,
            )
            SetAchievedBadge(label = "✓ 8", isPr = true)
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            WorkoutSetMetricPair(
              anchorValue = "BW + 25",
              anchorUnit = "lb",
              reactiveValue = "10",
              reactiveUnit = "reps",
              isAnchorPr = true,
              isReactivePinned = true,
            )
            MuscleSetChips(
              counts = listOf(
                MuscleSetCount(MajorMuscleGroup.CHEST, 6),
                MuscleSetCount(MajorMuscleGroup.TRICEPS, 4),
                MuscleSetCount(MajorMuscleGroup.SHOULDERS, 3),
                MuscleSetCount(MajorMuscleGroup.BACK, 5),
                MuscleSetCount(MajorMuscleGroup.BICEPS, 3),
              ),
              modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
          }
        }
      }
      CardioHpBar(seasonalLevel = 9, hpPercent = 108, zoneLabel = "Overdrive")
      NonagonRadar(shares = defaultNonagonTargetShares())
    }
  }
}

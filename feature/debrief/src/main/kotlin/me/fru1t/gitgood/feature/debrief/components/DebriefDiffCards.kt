package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.debrief.SubRegionShiftSummary
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.feature.debrief.contract.ExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.MuscleLoadPercentUi
import me.fru1t.gitgood.feature.debrief.contract.WorkoutDiffUi
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MuscleCapacityCard(
  systemicRatioLabel: String?,
  capacityHighLabels: List<Pair<MajorMuscleGroup, String>>,
  muscleLoads: List<MuscleLoadPercentUi>,
  onTapMuscle: (MajorMuscleGroup) -> Unit,
) {
  Surface(
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_muscle_loads_section"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(text = "Session Capacity & Muscle Loads")
      systemicRatioLabel?.let { ratio ->
        Text(
          text = "Systemic Capacity Ratio (r): $ratio",
          modifier = Modifier.testTag("debrief_systemic_ratio"),
        )
      }
      if (capacityHighLabels.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          capacityHighLabels.forEach { (muscle, label) ->
            Text(
              text = "[Capacity High: $label]",
              modifier = Modifier.testTag("debrief_capacity_high_badge_${muscle.name}"),
            )
          }
        }
      }
      muscleLoads.forEach { item ->
        val expectedPart = item.expectedLoadLabel?.let { " / $it" }.orEmpty()
        val pctPart = item.percentLabel?.let { " ($it)" }.orEmpty()
        val highPart = if (item.isCapacityHigh) " [Capacity High]" else ""
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onTapMuscle(item.muscleId) }
            .padding(vertical = 4.dp)
            .testTag("debrief_muscle_load_row_${item.muscleId.name}"),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(text = "${DebriefUiMapper.muscleLabel(item.muscleId)}$highPart")
          Text(text = "${item.sessionLoadLabel}$expectedPart$pctPart")
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorkoutDiffCard(
  diff: WorkoutDiffUi,
  onTapExercise: (ExerciseDiffUi) -> Unit,
  onTapMuscle: (MajorMuscleGroup) -> Unit,
) {
  Surface(
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_workout_diff_section"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(text = "Workout Diff")
      Text(
        text = "Working sets: ${diff.totalWorkingSets} • Effective tonnage: ${diff.totalEffectiveTonnageLabel}" +
          (diff.totalCardioDistanceLabel?.let { " • Distance: $it" }.orEmpty()),
        modifier = Modifier.testTag("debrief_workout_diff_totals"),
      )
      diff.exerciseDiffs.forEach { ex ->
        HorizontalDivider()
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = ex.primaryMuscle != null) { onTapExercise(ex) }
            .padding(vertical = 4.dp)
            .testTag("debrief_exercise_diff_row_${ex.exerciseId}"),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          val deltaSuffix = ex.volumeDeltaLabel?.let { " ($it)" }.orEmpty()
          val baselinePart = ex.baselineVolumeLabel?.let { " vs $it" }.orEmpty()
          Text(text = "${ex.canonicalName}: ${ex.currentVolumeLabel}$baselinePart$deltaSuffix")
          ex.bestSetSummary?.let { Text(text = "Best set: $it") }
          if (ex.prTypes.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              ex.prTypes.forEach { pr ->
                Text(
                  text = "[${DebriefUiMapper.prLabel(pr)}]",
                  modifier = Modifier.testTag("debrief_pr_badge_${ex.exerciseId}_${pr.name}"),
                )
              }
            }
          }
        }
      }
      if (diff.muscleDiffs.isNotEmpty()) {
        HorizontalDivider()
        diff.muscleDiffs.forEach { m ->
          val deltaSuffix = m.deltaLabel?.let { " ($it)" }.orEmpty()
          val basePart = m.baselineLoadLabel?.let { " vs $it" }.orEmpty()
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onTapMuscle(m.muscleId) }
              .padding(vertical = 2.dp)
              .testTag("debrief_muscle_diff_row_${m.muscleId.name}"),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(text = DebriefUiMapper.muscleLabel(m.muscleId))
            Text(text = "${m.currentLoadLabel}$basePart$deltaSuffix")
          }
        }
      }
    }
  }
}

@Composable
internal fun SubRegionShiftCard(shift: SubRegionShiftSummary) {
  val windowLabel = when (shift.window) {
    SubRegionWindow.DAYS_7 -> "7d"
    SubRegionWindow.DAYS_42 -> "42d"
    SubRegionWindow.SEASON -> "Season"
  }
  Surface(
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_subregion_shift_section"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(text = "Sub-Region Balance Shift ($windowLabel)")
      Text(
        text = "L1 Error: ${DebriefUiMapper.formatDecimal3(shift.beforeL1Error)} -> " +
          DebriefUiMapper.formatDecimal3(shift.afterL1Error),
      )
      shift.items.forEach { item ->
        val beforePct = DebriefUiMapper.formatDecimal1(item.beforeShare * 100.0)
        val afterPct = DebriefUiMapper.formatDecimal1(item.afterShare * 100.0)
        val targetPct = DebriefUiMapper.formatDecimal1(item.targetShare * 100.0)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(text = DebriefUiMapper.subRegionLabel(item.subRegion))
          Text(text = "$beforePct% -> $afterPct% (target $targetPct%)")
        }
      }
    }
  }
}

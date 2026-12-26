package me.fru1t.gitgood.feature.datalab.deepdive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.FadingHorizontalChipRow

@Composable
internal fun MuscleDeepDiveTopBar(
  selectedMuscle: MajorMuscleGroup?,
  onEvent: (MuscleDeepDiveUiEvent) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TextButton(
        onClick = { onEvent(MuscleDeepDiveUiEvent.BackClicked) },
        modifier = Modifier.testTag("datalab_deepdive_back"),
      ) {
        Text(text = "Back")
      }
      val title = selectedMuscle?.let { MuscleDeepDiveUiMapper.formatMuscleName(it) } ?: "Muscle"
      Text(text = "Deep-Dive: $title")
    }
    OutlinedButton(
      onClick = { onEvent(MuscleDeepDiveUiEvent.OpenCalibrationInspector(true)) },
      modifier = Modifier.testTag("datalab_deepdive_calibration_trigger"),
    ) {
      Text(text = "Calibration")
    }
  }
}

@Composable
internal fun MuscleSwitcherRow(
  selectedMuscle: MajorMuscleGroup,
  onSelectMuscle: (MajorMuscleGroup) -> Unit,
) {
  FadingHorizontalChipRow(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 4.dp)
      .testTag("datalab_deepdive_muscle_switcher"),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    items(MajorMuscleGroup.entries, key = { it.name }) { muscle ->
      val isSelected = muscle == selectedMuscle
      val label = MuscleDeepDiveUiMapper.formatMuscleName(muscle)
      val tag = "datalab_deepdive_muscle_${muscle.name}"
      if (isSelected) {
        Button(onClick = { onSelectMuscle(muscle) }, modifier = Modifier.testTag(tag)) {
          Text(text = label)
        }
      } else {
        OutlinedButton(onClick = { onSelectMuscle(muscle) }, modifier = Modifier.testTag(tag)) {
          Text(text = label)
        }
      }
    }
  }
}

@Composable
internal fun DeepDiveTabRow(
  activeTab: DeepDiveTab,
  onSelectTab: (DeepDiveTab) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    val tabs = listOf(
      DeepDiveTab.MUSCLE_OVERVIEW to ("Muscle Overview" to "datalab_deepdive_tab_overview"),
      DeepDiveTab.PER_EXERCISE to ("Per-Exercise Detail" to "datalab_deepdive_tab_exercise"),
    )
    tabs.forEach { (tab, meta) ->
      val (label, tag) = meta
      if (activeTab == tab) {
        Button(
          onClick = { onSelectTab(tab) },
          modifier = Modifier.weight(1f).testTag(tag),
        ) { Text(text = label) }
      } else {
        OutlinedButton(
          onClick = { onSelectTab(tab) },
          modifier = Modifier.weight(1f).testTag(tag),
        ) { Text(text = label) }
      }
    }
  }
}

@Composable
internal fun MuscleOverviewList(
  content: MuscleDeepDiveContentUi,
  onEvent: (MuscleDeepDiveUiEvent) -> Unit,
) {
  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp)
      .testTag("datalab_deepdive_overview_list"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(key = "summary") { MuscleSummaryStatusCard(content = content) }
    item(key = "hero") { HeroCombinationChartCard(hero = content.heroSeries, onEvent = onEvent) }
    item(key = "decay") { DecayCurveCard(decay = content.decayCurve) }
    item(key = "subregion") {
      SubRegionBalanceCard(
        subRegion = content.subRegion,
        isSubmitting = content.isSubmitting,
        onEvent = onEvent,
      )
    }
    item(key = "contenders") {
      ReferenceContendersCard(
        contenders = content.top3Contenders,
        isManualOverride = content.calibrationInspector.isManualOverride,
        isSubmitting = content.isSubmitting,
        onEvent = onEvent,
      )
    }
    item(key = "rotation") { RotationMixCard(slices = content.rotationMix) }
    item(key = "asymmetry") { LrAsymmetryCard(asymmetry = content.lrAsymmetry) }
    item(key = "density") { DensityTrendCard(points = content.densityPoints) }
    item(key = "top_exercises") {
      TopExercisesCard(
        exercises = content.topExercises,
        onEvent = onEvent,
      )
    }
  }
}

@Composable
internal fun PerExerciseSubTabList(
  content: MuscleDeepDiveContentUi,
  onEvent: (MuscleDeepDiveUiEvent) -> Unit,
) {
  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp)
      .testTag("datalab_deepdive_exercise_list"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(key = "search") {
      ExerciseSearchAndPickerCard(
        searchQuery = content.searchQuery,
        options = content.filteredExercises,
        selectedExerciseId = content.selectedExerciseId,
        onEvent = onEvent,
      )
    }
    item(key = "detail") {
      PerExerciseDetailSection(
        detail = content.perExerciseDetail,
        onEvent = onEvent,
      )
    }
  }
}

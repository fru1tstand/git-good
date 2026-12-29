package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Tracks newly-completed PR set IDs on [content] for transient PR burst animation. */
@Composable
internal fun rememberBurstingPrSetIds(content: ActiveWorkoutSuccessContent): MutableState<Set<String>> {
  var seenCompletedIds by remember(content.draftId) {
    mutableStateOf(content.unifiedCompletedSets.map { it.set.setId }.toSet())
  }
  val burstingPrSetIdsState = remember(content.draftId) { mutableStateOf<Set<String>>(emptySet()) }
  val completedSnapshotKey = remember(content.unifiedCompletedSets) {
    content.unifiedCompletedSets.map { it.set.setId to it.set.isPrFlagged }
  }

  LaunchedEffect(content.draftId, completedSnapshotKey) {
    val currentIds = content.unifiedCompletedSets.map { it.set.setId }.toSet()
    val newlyCompletedPr = content.unifiedCompletedSets
      .filter { it.set.isPrFlagged && it.set.setId !in seenCompletedIds }
      .map { it.set.setId }
    seenCompletedIds = currentIds
    if (newlyCompletedPr.isNotEmpty()) {
      burstingPrSetIdsState.value = burstingPrSetIdsState.value + newlyCompletedPr
    }
  }
  return burstingPrSetIdsState
}

/** Emits the Unified Completed Block header, completed rows, and Quick RIR prompts into [LazyColumn]. */
internal fun LazyListScope.unifiedCompletedBlockItems(
  content: ActiveWorkoutSuccessContent,
  unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  burstingPrSetIdsState: MutableState<Set<String>>,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  itemAnimModifier: LazyItemScope.() -> Modifier,
) {
  if (content.unifiedCompletedSets.isEmpty()) return

  item(key = "unified_completed_header") {
    SectionBlockLabel(
      text = "COMPLETED · ${content.unifiedCompletedSets.size}",
      tag = "workout_completed_block_header",
      accentColor = GitGoodTheme.colors.commit,
      modifier = itemAnimModifier(),
    )
  }
  items(items = content.unifiedCompletedSets, key = { "set_${it.set.setId}" }) { row ->
    val isBursting = row.set.setId in burstingPrSetIdsState.value
    CompletedWorkoutSetRow(
      row = row,
      callbacks = remember(onEvent) { activeWorkoutSetRowCallbacks(onEvent) },
      unitSystem = unitSystem,
      isPrBursting = isBursting,
      onPrBurstFinished = {
        burstingPrSetIdsState.value = burstingPrSetIdsState.value - row.set.setId
      },
      modifier = itemAnimModifier().zIndex(if (isBursting) 30f else 0f),
    )
  }
  if (content.finishedExercisesForRir.isNotEmpty()) {
    item(key = "unified_completed_rir") {
      Column(modifier = itemAnimModifier(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        content.finishedExercisesForRir.forEach { ex ->
          QuickRirSelectorRow(
            draftExerciseId = ex.draftExerciseId,
            exerciseName = ex.customSectionTitle ?: ex.canonicalName,
            selectedRir = ex.rirFeedback,
            onHeaderClick = { onEvent(ActiveWorkoutUiEvent.ExerciseHeaderClicked(ex.draftExerciseId)) },
            onSelect = { rir -> onEvent(ActiveWorkoutUiEvent.SetExerciseRir(ex.draftExerciseId, rir)) },
          )
        }
      }
    }
  }
}

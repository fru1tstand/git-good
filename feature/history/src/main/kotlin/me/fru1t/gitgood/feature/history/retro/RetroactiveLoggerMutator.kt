package me.fru1t.gitgood.feature.history.retro

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import java.util.UUID
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem

internal fun extractRetroInitialLocalDate(savedStateHandle: SavedStateHandle): String? {
  val route = runCatching { savedStateHandle.toRoute<NavRoute.RetroactiveLogger>() }.getOrNull()
  return savedStateHandle.get<String>("initialLocalDate") ?: route?.initialLocalDate
}

internal fun applyRetroBuilderEvent(
  event: RetroactiveLoggerUiEvent,
  content: RetroactiveLoggerContent,
): RetroactiveLoggerContent? = when (event) {
  is RetroactiveLoggerUiEvent.DurationMinutesChanged -> content.copy(
    durationMinutesText = event.text, saveError = null,
  )
  is RetroactiveLoggerUiEvent.EffortSliderChanged -> content.copy(
    effortSlider = event.value.coerceIn(0, 10),
  )
  is RetroactiveLoggerUiEvent.SentimentSelected -> content.copy(overallSentiment = event.sentiment)
  is RetroactiveLoggerUiEvent.NoteChanged -> content.copy(note = event.note)
  RetroactiveLoggerUiEvent.OpenTemplatePicker -> content.copy(showTemplatePicker = true)
  RetroactiveLoggerUiEvent.DismissTemplatePicker -> content.copy(showTemplatePicker = false)
  is RetroactiveLoggerUiEvent.RemoveExercise -> content.copy(
    exercises = content.exercises.filterNot { it.localKey == event.exerciseKey },
    saveError = null,
  )
  is RetroactiveLoggerUiEvent.MoveExercise -> moveExercise(content, event.exerciseKey, event.delta)
  is RetroactiveLoggerUiEvent.ExerciseRirSelected -> updateExercise(content, event.exerciseKey) {
    it.copy(rirFeedback = event.rir)
  }
  is RetroactiveLoggerUiEvent.AddSet -> addSetToExercise(content, event.exerciseKey)
  is RetroactiveLoggerUiEvent.DeleteSet -> updateExercise(content, event.exerciseKey) { ex ->
    ex.copy(sets = ex.sets.filterNot { it.localKey == event.setKey })
  }
  is RetroactiveLoggerUiEvent.DuplicateSet -> duplicateSet(content, event.exerciseKey, event.setKey)
  is RetroactiveLoggerUiEvent.SetAnchorChanged -> updateSet(content, event.exerciseKey, event.setKey) {
    it.copy(rawAnchorText = event.value)
  }
  is RetroactiveLoggerUiEvent.SetReactiveChanged -> updateSet(content, event.exerciseKey, event.setKey) {
    it.copy(rawReactiveText = event.value)
  }
  is RetroactiveLoggerUiEvent.SetUnilateralSplitToggled -> updateSet(content, event.exerciseKey, event.setKey) { s ->
    val next = !s.isUnilateralSplit
    s.copy(
      isUnilateralSplit = next,
      leftText = if (next && s.leftText.isBlank()) s.rawReactiveText else s.leftText,
      rightText = if (next && s.rightText.isBlank()) s.rawReactiveText else s.rightText,
    )
  }
  is RetroactiveLoggerUiEvent.SetLeftChanged -> updateSet(content, event.exerciseKey, event.setKey) {
    it.copy(leftText = event.value)
  }
  is RetroactiveLoggerUiEvent.SetRightChanged -> updateSet(content, event.exerciseKey, event.setKey) {
    it.copy(rightText = event.value)
  }
  is RetroactiveLoggerUiEvent.SetAttributeToggled -> updateSet(content, event.exerciseKey, event.setKey) { s ->
    RetroactiveLoggerUiMapper.toggleAttribute(s, event.attribute)
  }
  is RetroactiveLoggerUiEvent.SetNoteChanged -> updateSet(content, event.exerciseKey, event.setKey) {
    it.copy(note = event.note)
  }
  RetroactiveLoggerUiEvent.DismissDiscardDialog -> content.copy(showDiscardDialog = false)
  RetroactiveLoggerUiEvent.DismissError -> content.copy(saveError = null)
  else -> null
}

private fun addSetToExercise(
  content: RetroactiveLoggerContent,
  exerciseKey: String,
): RetroactiveLoggerContent = updateExercise(content, exerciseKey) { ex ->
  val last = ex.sets.lastOrNull()
  val defaultUnit = if (content.unitSystem == UnitSystem.METRIC) InputUnit.KG else InputUnit.LB
  val station = last?.stationSnapshot ?: StationSnapshot(
    loadMode = ex.defaultLoadMode,
    inputUnit = defaultUnit,
  )
  val defaultSplit = last?.isUnilateralSplit ?: (ex.defaultLoadMode == LoadMode.INDEPENDENT_PER_SIDE)
  val next = RetroSetUi(
    localKey = "retro_set_${UUID.randomUUID().toString().take(8)}",
    rawAnchorText = last?.rawAnchorText ?: "0",
    rawReactiveText = last?.rawReactiveText ?: "8",
    isUnilateralSplit = defaultSplit,
    leftText = last?.leftText ?: if (defaultSplit) "8" else "",
    rightText = last?.rightText ?: if (defaultSplit) "8" else "",
    stationSnapshot = station,
  )
  ex.copy(sets = ex.sets + next)
}

private fun duplicateSet(
  content: RetroactiveLoggerContent,
  exerciseKey: String,
  setKey: String,
): RetroactiveLoggerContent = updateExercise(content, exerciseKey) { ex ->
  val source = ex.sets.firstOrNull { it.localKey == setKey } ?: return@updateExercise ex
  val copy = source.copy(localKey = "retro_set_${UUID.randomUUID().toString().take(8)}")
  ex.copy(sets = ex.sets + copy)
}

private fun moveExercise(
  content: RetroactiveLoggerContent,
  exerciseKey: String,
  delta: Int,
): RetroactiveLoggerContent {
  val idx = content.exercises.indexOfFirst { it.localKey == exerciseKey }
  val target = idx + delta
  if (idx < 0 || target !in content.exercises.indices) return content
  val mutable = content.exercises.toMutableList()
  val item = mutable.removeAt(idx)
  mutable.add(target, item)
  return content.copy(exercises = mutable)
}

private fun updateExercise(
  content: RetroactiveLoggerContent,
  exerciseKey: String,
  transform: (RetroExerciseUi) -> RetroExerciseUi,
): RetroactiveLoggerContent = content.copy(
  exercises = content.exercises.map { if (it.localKey == exerciseKey) transform(it) else it },
  saveError = null,
)

private fun updateSet(
  content: RetroactiveLoggerContent,
  exerciseKey: String,
  setKey: String,
  transform: (RetroSetUi) -> RetroSetUi,
): RetroactiveLoggerContent = updateExercise(content, exerciseKey) { ex ->
  ex.copy(sets = ex.sets.map { if (it.localKey == setKey) transform(it) else it })
}

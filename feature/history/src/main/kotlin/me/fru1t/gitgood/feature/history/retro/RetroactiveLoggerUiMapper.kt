package me.fru1t.gitgood.feature.history.retro

import java.time.LocalDate
import java.util.UUID
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.history.RetroDraft
import me.fru1t.gitgood.core.contracts.history.RetroExerciseDraft
import me.fru1t.gitgood.core.contracts.history.RetroSetDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.feature.history.common.HistoryStationSnapshotHelper

/** Pure validation, template-expansion, and `RetroDraft` building helpers for `View 23`. */
internal object RetroactiveLoggerUiMapper {

  fun validateDateInput(
    text: String,
    today: LocalDate,
  ): Pair<LocalDate?, String?> {
    val parsed = runCatching { LocalDate.parse(text.trim()) }.getOrNull()
      ?: return null to "Enter a valid date (YYYY-MM-DD)."
    if (parsed.isAfter(today)) {
      return parsed to "Future dates are not allowed for retroactive workouts."
    }
    return parsed to null
  }

  fun buildStationSnapshot(
    ex: ExerciseWithActiveVersion,
    preset: StationPreset?,
    unitSystem: UnitSystem,
  ): StationSnapshot = HistoryStationSnapshotHelper.build(
    exercise = ex.exercise,
    activeVersion = ex.activeVersion,
    defaultPreset = preset,
    unitSystem = unitSystem,
  )

  fun buildExerciseFromCatalog(
    ex: ExerciseWithActiveVersion,
    defaultPreset: StationPreset?,
    unitSystem: UnitSystem,
    defaultRestSeconds: Int,
  ): RetroExerciseUi {
    val station = buildStationSnapshot(ex, defaultPreset, unitSystem)
    val isUnilateral = ex.exercise.defaultLoadMode == LoadMode.INDEPENDENT_PER_SIDE
    val profile = ex.activeVersion.measurementProfile
    return RetroExerciseUi(
      localKey = "retro_ex_${UUID.randomUUID().toString().take(8)}",
      exerciseId = ex.exercise.uuid,
      canonicalName = ex.exercise.canonicalName,
      isBodyweightRelative = ex.exercise.isBodyweightRelative,
      defaultLoadMode = ex.exercise.defaultLoadMode,
      anchorDimension = profile.anchorDimension,
      reactiveDimension = profile.reactiveDimension,
      equipmentType = ex.exercise.equipmentType,
      preferredSpeedUnit = ex.exercise.preferredSpeedUnit,
      restSecondsUsed = ex.exercise.defaultRestSeconds ?: defaultRestSeconds,
      sets = listOf(
        RetroSetUi(
          localKey = "retro_set_${UUID.randomUUID().toString().take(8)}",
          rawAnchorText = "0",
          rawReactiveText = "8",
          isUnilateralSplit = isUnilateral,
          leftText = if (isUnilateral) "8" else "",
          rightText = if (isUnilateral) "8" else "",
          stationSnapshot = station,
        ),
      ),
    )
  }

  fun buildExercisesFromTemplate(
    template: WorkoutTemplateWithItems,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    presetsById: Map<String, StationPreset>,
    unitSystem: UnitSystem,
    defaultRestSeconds: Int,
  ): List<RetroExerciseUi> {
    return template.items.mapNotNull { item ->
      when (item.itemType) {
        TemplateItemType.EXACT_EXERCISE -> Unit
        TemplateItemType.MUSCLE_SLOT,
        TemplateItemType.FAMILY_SLOT,
        -> return@mapNotNull null
      }
      val exId = item.exerciseId ?: return@mapNotNull null
      val catalog = exercisesById[exId] ?: return@mapNotNull null
      val preset = catalog.exercise.defaultStationPresetId?.let { presetsById[it] }
      val station = buildStationSnapshot(catalog, preset, unitSystem)
      val isUnilateral = catalog.exercise.defaultLoadMode == LoadMode.INDEPENDENT_PER_SIDE
      val profile = catalog.activeVersion.measurementProfile
      val count = item.targetSetCount.coerceAtLeast(1)
      val reactiveDefault = ((item.reactiveGoalMin + item.reactiveGoalMax) / 2).coerceAtLeast(1)
      val sets = (0 until count).map { idx ->
        val isWarmup = idx < item.warmupSetCount || (item.warmupFlags.getOrNull(idx) == true)
        RetroSetUi(
          localKey = "retro_set_${UUID.randomUUID().toString().take(8)}",
          rawAnchorText = "0",
          rawReactiveText = reactiveDefault.toString(),
          isUnilateralSplit = isUnilateral,
          leftText = if (isUnilateral) reactiveDefault.toString() else "",
          rightText = if (isUnilateral) reactiveDefault.toString() else "",
          stationSnapshot = station,
          attributes = SetAttributes(warmup = isWarmup),
        )
      }
      RetroExerciseUi(
        localKey = "retro_ex_${UUID.randomUUID().toString().take(8)}",
        exerciseId = catalog.exercise.uuid,
        canonicalName = catalog.exercise.canonicalName,
        isBodyweightRelative = catalog.exercise.isBodyweightRelative,
        defaultLoadMode = catalog.exercise.defaultLoadMode,
        anchorDimension = profile.anchorDimension,
        reactiveDimension = profile.reactiveDimension,
        equipmentType = catalog.exercise.equipmentType,
        preferredSpeedUnit = catalog.exercise.preferredSpeedUnit,
        restSecondsUsed = item.restSecondsOverride ?: catalog.exercise.defaultRestSeconds ?: defaultRestSeconds,
        sets = sets,
      )
    }
  }

  fun toggleAttribute(
    set: RetroSetUi,
    attribute: RetroSetAttribute,
  ): RetroSetUi {
    val attr = set.attributes
    val updated = when (attribute) {
      RetroSetAttribute.WARMUP -> attr.copy(warmup = !attr.warmup)
      RetroSetAttribute.DROP_SET -> attr.copy(dropSet = !attr.dropSet)
      RetroSetAttribute.FAILURE -> attr.copy(failure = !attr.failure)
      RetroSetAttribute.FINISHER -> attr.copy(finisher = !attr.finisher)
      RetroSetAttribute.REST_PAUSE -> attr.copy(restPause = !attr.restPause)
    }
    return set.copy(attributes = updated)
  }

  sealed interface BuildDraftResult {
    data class Valid(val draft: RetroDraft) : BuildDraftResult
    data class Invalid(val message: String) : BuildDraftResult
  }

  fun buildRetroDraft(content: RetroactiveLoggerContent): BuildDraftResult {
    val date = content.selectedDate
      ?: return BuildDraftResult.Invalid("Enter a valid past or today date.")
    if (date.isAfter(content.todayLocalDate)) {
      return BuildDraftResult.Invalid("Future dates are not allowed for retroactive workouts.")
    }
    if (content.exercises.isEmpty() || content.totalSetCount < 1) {
      return BuildDraftResult.Invalid("Add at least 1 set before saving.")
    }
    val durationMin = if (content.durationMinutesText.isBlank()) {
      null
    } else {
      val parsed = content.durationMinutesText.trim().toIntOrNull()
      if (parsed == null || parsed <= 0) {
        return BuildDraftResult.Invalid("Duration minutes must be a positive whole number.")
      }
      parsed
    }
    val exercises = content.exercises.map { ex ->
      if (ex.sets.isEmpty()) {
        return BuildDraftResult.Invalid("${ex.canonicalName} must have at least 1 set.")
      }
      val sets = ex.sets.map { set ->
        val anchor = set.rawAnchorText.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
          ?: return BuildDraftResult.Invalid("Invalid load/anchor for ${ex.canonicalName}.")
        if (anchor < 0.0 && !ex.isBodyweightRelative) {
          return BuildDraftResult.Invalid("Load/anchor cannot be negative for ${ex.canonicalName}.")
        }
        val (reactive, left, right) = if (set.isUnilateralSplit) {
          val l = set.leftText.trim().toIntOrNull()
          val r = set.rightText.trim().toIntOrNull()
          if (l == null || r == null || l < 0 || r < 0) {
            return BuildDraftResult.Invalid("Unilateral L/R reps must be >= 0 for ${ex.canonicalName}.")
          }
          Triple(minOf(l, r), l, r)
        } else {
          val rep = set.rawReactiveText.trim().toIntOrNull()
          if (rep == null || rep < 0) {
            return BuildDraftResult.Invalid("Reps/reactive must be >= 0 for ${ex.canonicalName}.")
          }
          Triple(rep, null, null)
        }
        RetroSetDraft(
          rawAnchor = anchor,
          rawReactive = reactive,
          isUnilateralSplit = set.isUnilateralSplit,
          actualReactiveLeft = left,
          actualReactiveRight = right,
          stationSnapshot = set.stationSnapshot,
          attributes = set.attributes,
        )
      }
      RetroExerciseDraft(
        exerciseId = ex.exerciseId,
        restSecondsUsed = ex.restSecondsUsed,
        rirFeedback = ex.rirFeedback,
        sets = sets,
      )
    }
    return BuildDraftResult.Valid(
      RetroDraft(
        localDate = date,
        elapsedDurationMinutes = durationMin,
        workoutTemplateId = content.workoutTemplateId,
        branchId = content.branchId,
        effortSlider = EffortLevelSpec.clamp(content.effortSlider),
        overallSentiment = content.overallSentiment,
        note = content.note.trim().ifBlank { null },
        exercises = exercises,
      ),
    )
  }
}

package me.fru1t.gitgood.feature.branches.builder

import kotlin.math.max
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItemType

/** Shared session-duration estimator accounting for timed cardio, cycles, and matched supersets. */
internal object TemplateDurationEstimator {

  private const val SECONDS_PER_REP_OR_DISTANCE_SET = 45.0
  private const val SECONDS_PER_WARMUP_SET = 45.0
  private const val SECONDS_PER_CYCLE_DEFAULT = 15.0
  private const val TRANSITION_SECONDS_PER_STATION = 120.0

  data class ItemSpec(
    val reactiveDimension: ReactiveDimension,
    val targetSetCount: Int,
    val warmupSetCount: Int,
    val reactiveGoalMin: Int,
    val reactiveGoalMax: Int,
    val restSeconds: Int,
    val supersetGroupId: String?,
  )

  fun estimateFromEditable(
    items: List<EditableTemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
    defaultRestSeconds: Int,
  ): Int {
    val specs = items.map { item ->
      val ex = item.exerciseId?.let { exercisesById[it] }
      val fam = item.slotFamilyId?.let { familiesById[it] } ?: ex?.family
      val reactive = when (item.itemType) {
        TemplateItemType.EXACT_EXERCISE ->
          ex?.activeVersion?.measurementProfile?.reactiveDimension ?: ReactiveDimension.REPS
        TemplateItemType.FAMILY_SLOT -> fam?.reactiveDimension ?: ReactiveDimension.REPS
        TemplateItemType.MUSCLE_SLOT -> ReactiveDimension.REPS
      }
      val minGoal = parseReactiveGoal(item.reactiveGoalMinText, reactive) ?: 8
      val maxGoal = parseReactiveGoal(item.reactiveGoalMaxText, reactive) ?: minGoal
      val restSec = item.restSecondsOverride ?: ex?.exercise?.defaultRestSeconds ?: defaultRestSeconds
      ItemSpec(
        reactiveDimension = reactive,
        targetSetCount = item.targetSetCount,
        warmupSetCount = item.warmupSetCount,
        reactiveGoalMin = minGoal,
        reactiveGoalMax = maxGoal,
        restSeconds = max(0, restSec),
        supersetGroupId = item.supersetGroupId,
      )
    }
    return estimateFromSpecs(specs)
  }

  fun estimateFromStored(
    items: List<me.fru1t.gitgood.core.model.TemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
    defaultRestSeconds: Int,
  ): Int {
    val specs = items.map { item ->
      val ex = item.exerciseId?.let { exercisesById[it] }
      val fam = item.slotFamilyId?.let { familiesById[it] } ?: ex?.family
      val reactive = when (item.itemType) {
        TemplateItemType.EXACT_EXERCISE ->
          ex?.activeVersion?.measurementProfile?.reactiveDimension ?: ReactiveDimension.REPS
        TemplateItemType.FAMILY_SLOT -> fam?.reactiveDimension ?: ReactiveDimension.REPS
        TemplateItemType.MUSCLE_SLOT -> ReactiveDimension.REPS
      }
      val restSec = item.restSecondsOverride ?: ex?.exercise?.defaultRestSeconds ?: defaultRestSeconds
      ItemSpec(
        reactiveDimension = reactive,
        targetSetCount = item.targetSetCount,
        warmupSetCount = item.warmupSetCount,
        reactiveGoalMin = item.reactiveGoalMin,
        reactiveGoalMax = item.reactiveGoalMax,
        restSeconds = max(0, restSec),
        supersetGroupId = item.supersetGroupId,
      )
    }
    return estimateFromSpecs(specs)
  }

  fun parseReactiveGoal(rawText: String, reactive: ReactiveDimension): Int? {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty()) return null
    return if (reactive == ReactiveDimension.DURATION) {
      me.fru1t.gitgood.core.ui.NumpadValidator.parseDurationSeconds(trimmed)?.toInt()
    } else {
      trimmed.toIntOrNull()
    }
  }

  private fun estimateFromSpecs(specs: List<ItemSpec>): Int {
    if (specs.isEmpty()) return 0
    var totalSeconds = 0.0
    val supersetBuckets = LinkedHashMap<String, MutableList<ItemSpec>>()

    for (spec in specs) {
      val groupId = spec.supersetGroupId
      if (groupId == null) {
        val workSeconds = workingSecondsFor(spec)
        val warmupSeconds = max(0, spec.warmupSetCount) * SECONDS_PER_WARMUP_SET
        val restIntervals = max(0, spec.targetSetCount - 1)
        totalSeconds += workSeconds + warmupSeconds + restIntervals * spec.restSeconds + TRANSITION_SECONDS_PER_STATION
      } else {
        supersetBuckets.getOrPut(groupId) { mutableListOf() }.add(spec)
      }
    }

    for (group in supersetBuckets.values) {
      val workAndWarmup = group.sumOf { spec ->
        workingSecondsFor(spec) + max(0, spec.warmupSetCount) * SECONDS_PER_WARMUP_SET
      }
      val maxSets = group.maxOfOrNull { max(0, it.targetSetCount) } ?: 0
      val maxRest = group.maxOfOrNull { it.restSeconds } ?: 0
      val roundRest = max(0, maxSets - 1) * maxRest.toDouble()
      totalSeconds += workAndWarmup + roundRest + TRANSITION_SECONDS_PER_STATION
    }

    return max(1, (totalSeconds / 60.0).roundToInt())
  }

  private fun workingSecondsFor(spec: ItemSpec): Double {
    val sets = max(0, spec.targetSetCount)
    val avgGoal = ((spec.reactiveGoalMin + spec.reactiveGoalMax) / 2.0).coerceAtLeast(1.0)
    val perSetSeconds = when (spec.reactiveDimension) {
      ReactiveDimension.DURATION -> avgGoal
      ReactiveDimension.CYCLES -> (avgGoal * SECONDS_PER_CYCLE_DEFAULT).coerceIn(30.0, 120.0)
      ReactiveDimension.REPS, ReactiveDimension.DISTANCE -> SECONDS_PER_REP_OR_DISTANCE_SET
    }
    return sets * perSetSeconds
  }
}

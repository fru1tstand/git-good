package me.fru1t.gitgood.feature.branches.builder

import kotlin.math.max
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ReactiveDimension

internal data class TemplateTimeEstimate(
  val totalMinutes: Int,
  val totalSeconds: Int,
  val totalRestSeconds: Int,
)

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
  ): Int = estimateDetailsFromEditable(items, exercisesById, familiesById, defaultRestSeconds).totalMinutes

  fun estimateDetailsFromEditable(
    items: List<EditableTemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
    defaultRestSeconds: Int,
  ): TemplateTimeEstimate {
    val specs = items.map { item ->
      val ex = item.exerciseId?.let { exercisesById[it] }
      val reactive = TemplateBuilderItemMapper.resolveReactiveDimension(
        itemType = item.itemType,
        exerciseId = item.exerciseId,
        slotFamilyId = item.slotFamilyId,
        slotMajorMuscle = item.slotMajorMuscle,
        exercisesById = exercisesById,
        familiesById = familiesById,
      )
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
    return estimateDetailsFromSpecs(specs)
  }

  fun estimateFromStored(
    items: List<me.fru1t.gitgood.core.model.TemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
    defaultRestSeconds: Int,
  ): Int {
    val specs = items.map { item ->
      val ex = item.exerciseId?.let { exercisesById[it] }
      val reactive = TemplateBuilderItemMapper.resolveReactiveDimension(
        itemType = item.itemType,
        exerciseId = item.exerciseId,
        slotFamilyId = item.slotFamilyId,
        slotMajorMuscle = item.slotMajorMuscleId,
        exercisesById = exercisesById,
        familiesById = familiesById,
      )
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
    return estimateDetailsFromSpecs(specs).totalMinutes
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

  private fun estimateDetailsFromSpecs(specs: List<ItemSpec>): TemplateTimeEstimate {
    if (specs.isEmpty()) return TemplateTimeEstimate(totalMinutes = 0, totalSeconds = 0, totalRestSeconds = 0)
    var totalSeconds = 0.0
    var totalRestSeconds = 0
    val supersetBuckets = LinkedHashMap<String, MutableList<ItemSpec>>()

    for (spec in specs) {
      val groupId = spec.supersetGroupId
      if (groupId == null) {
        val workSeconds = workingSecondsFor(spec)
        val warmupSeconds = max(0, spec.warmupSetCount) * SECONDS_PER_WARMUP_SET
        val restSec = max(0, spec.targetSetCount - 1) * spec.restSeconds
        totalRestSeconds += restSec
        totalSeconds += workSeconds + warmupSeconds + restSec + TRANSITION_SECONDS_PER_STATION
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
      val roundRest = max(0, maxSets - 1) * maxRest
      totalRestSeconds += roundRest
      totalSeconds += workAndWarmup + roundRest + TRANSITION_SECONDS_PER_STATION
    }

    val roundedTotal = totalSeconds.roundToInt()
    return TemplateTimeEstimate(
      totalMinutes = max(1, (totalSeconds / 60.0).roundToInt()),
      totalSeconds = roundedTotal,
      totalRestSeconds = totalRestSeconds,
    )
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

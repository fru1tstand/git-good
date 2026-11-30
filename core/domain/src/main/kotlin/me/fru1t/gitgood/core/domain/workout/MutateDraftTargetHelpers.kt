package me.fru1t.gitgood.core.domain.workout

import java.util.UUID
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PinnedTupleKey
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.engine.prediction.PredictionMath

/**
 * Helper encapsulating prediction-backed set generation (`addPlannedSets`), effort-slider
 * recomputation on uncompleted planned rows, and station snapshot re-targeting.
 */
class MutateDraftTargetHelpers @Inject constructor(
  private val exerciseStore: ExerciseStore,
  private val commitStore: CommitStore,
  private val calibrationStore: CalibrationStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val recoveryStore: RecoveryStore,
  private val bodyweightStore: BodyweightStore,
  private val capacityEngine: CapacityEngine,
  private val predictionEngine: PredictionEngine,
) {

  suspend fun buildPlannedSetsFromRequest(
    draftAgg: DraftAggregate,
    exAgg: DraftExerciseAggregate,
    request: AddSetsRequest,
  ): List<DraftSet> {
    val draftEx = exAgg.exercise
    val catalog = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
    val exInfo = catalog[draftEx.exerciseId]

    return when (request) {
      is AddSetsRequest.Manual -> {
        val tupleKey = PinnedTupleKey.format(request.pinnedValues)
        (0 until request.count.coerceAtLeast(1)).map { offset ->
          DraftSet(
            id = "dset_${UUID.randomUUID()}",
            draftExerciseId = draftEx.id,
            sequenceIndex = exAgg.sets.size + offset,
            exerciseVersionId = draftEx.exerciseVersionId,
            pinnedTupleKey = tupleKey,
            pinnedValues = request.pinnedValues,
            plannedAnchor = request.anchor,
            plannedReactive = request.reactive,
            stationSnapshot = draftEx.stationSnapshot,
            attributes = request.attributes,
          )
        }
      }

      is AddSetsRequest.CopyFromHistory -> {
        request.commitSets.mapIndexed { offset, cSet ->
          val adaptedAnchor = adaptAnchorUnit(
            rawAnchor = cSet.rawAnchor,
            sourceUnit = cSet.stationSnapshot.inputUnit,
            targetStation = draftEx.stationSnapshot,
          )
          DraftSet(
            id = "dset_${UUID.randomUUID()}",
            draftExerciseId = draftEx.id,
            sequenceIndex = exAgg.sets.size + offset,
            exerciseVersionId = draftEx.exerciseVersionId,
            pinnedTupleKey = cSet.pinnedTupleKey,
            pinnedValues = cSet.pinnedValues,
            plannedAnchor = adaptedAnchor,
            plannedReactive = cSet.rawReactive,
            isUnilateralSplit = cSet.isUnilateralSplit,
            stationSnapshot = draftEx.stationSnapshot,
            attributes = cSet.attributes.copy(failure = false),
            note = cSet.note,
          )
        }
      }

      is AddSetsRequest.QuickAdd -> {
        if (exInfo == null) return emptyList()
        val today = draftAgg.draft.originLocalDate
        val calib = calibrationStore.getAllCalibrationState()
        val commits = commitStore.getCommitsFromDate(today.minusDays(180))
        val snapshots = derivedCacheStore.getLatestSnapshots()
        val windows = recoveryStore.getWindowsOverlapping(today, today)
        val deloadActive = WorkoutAnalyticsHelpers.isDeloadActive(windows, today)
        val freshness = WorkoutAnalyticsHelpers.freshnessMapFromSnapshots(snapshots)
        val bwEffKg = WorkoutAnalyticsHelpers.computeBodyweightEffKg(bodyweightStore, today)
        val history = WorkoutAnalyticsHelpers.extractHistorySets(commits, draftEx.exerciseId, "")
        val exCalib = calib.exerciseCalibrations.firstOrNull {
          it.exerciseId == draftEx.exerciseId && it.pinnedTupleKey == ""
        }
        val scales = calib.muscleScales.filter {
          it.exerciseId == draftEx.exerciseId && it.pinnedTupleKey == ""
        }
        val intraFatigue = WorkoutAnalyticsHelpers.computeIntraSessionFatigueForExercise(
          draft = draftAgg,
          targetExerciseId = draftEx.exerciseId,
          catalogByExerciseId = catalog,
          preFinalizationCalib = calib,
          capacityEngine = capacityEngine,
        )
        val isFirstFresh = isFirstExerciseOfFreshPrimaryMuscle(
          draftAgg = draftAgg,
          targetExerciseId = draftEx.exerciseId,
          primaryMuscles = exInfo.activeVersion.majorSubregionRatios.primaryMuscles(),
          freshness = freshness,
          catalog = catalog,
        )
        val pill = predictionEngine.computeQuickAddSets(
          pillType = request.pillType,
          exercise = exInfo.exercise,
          activeVersion = exInfo.activeVersion,
          pinnedTupleKey = "",
          history = history,
          todaySets = exAgg.sets,
          exerciseCalibration = exCalib,
          muscleScales = scales,
          muscleStrengthIndices = calib.muscleStrengthIndices,
          muscleFreshness = freshness,
          intraSessionFatigue = intraFatigue,
          effortSlider = draftAgg.draft.effortSlider,
          isFirstExerciseOfFreshMajorMuscle = isFirstFresh,
          deloadActive = deloadActive,
          stationSnapshot = draftEx.stationSnapshot,
          bwEffKg = bwEffKg,
        )
        val isWarmup = request.pillType == QuickAddPillType.WARMUP_SINGLE ||
          request.pillType == QuickAddPillType.WARMUP_RAMP
        pill.previewSets.mapIndexed { offset, target ->
          DraftSet(
            id = "dset_${UUID.randomUUID()}",
            draftExerciseId = draftEx.id,
            sequenceIndex = exAgg.sets.size + offset,
            exerciseVersionId = draftEx.exerciseVersionId,
            plannedAnchor = target.predictedAnchor,
            plannedReactive = target.predictedReactive,
            stationSnapshot = draftEx.stationSnapshot,
            attributes = SetAttributes(warmup = isWarmup),
            predictionTier = target.predictionTier,
          )
        }
      }
    }
  }

  suspend fun recomputeUncompletedPlannedSets(
    draftAgg: DraftAggregate,
    newEffort: Int,
  ): DraftAggregate {
    val today = draftAgg.draft.originLocalDate
    val catalog = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
    val calib = calibrationStore.getAllCalibrationState()
    val commits = commitStore.getCommitsFromDate(today.minusDays(180))
    val snapshots = derivedCacheStore.getLatestSnapshots()
    val windows = recoveryStore.getWindowsOverlapping(today, today)
    val deloadActive = WorkoutAnalyticsHelpers.isDeloadActive(windows, today)
    val freshness = WorkoutAnalyticsHelpers.freshnessMapFromSnapshots(snapshots)
    val bwEffKg = WorkoutAnalyticsHelpers.computeBodyweightEffKg(bodyweightStore, today)

    return draftAgg.copy(
      draft = draftAgg.draft.copy(effortSlider = newEffort),
      sections = draftAgg.sections.map { secAgg ->
        secAgg.copy(
          exercises = secAgg.exercises.map { exAgg ->
            val info = catalog[exAgg.exercise.exerciseId] ?: return@map exAgg
            val intraFatigue = WorkoutAnalyticsHelpers.computeIntraSessionFatigueForExercise(
              draft = draftAgg,
              targetExerciseId = exAgg.exercise.exerciseId,
              catalogByExerciseId = catalog,
              preFinalizationCalib = calib,
              capacityEngine = capacityEngine,
            )
            exAgg.copy(
              sets = exAgg.sets.map { set ->
                if (set.isCompleted || set.attributes.warmup) {
                  set
                } else {
                  val history = WorkoutAnalyticsHelpers.extractHistorySets(
                    commits = commits,
                    exerciseId = exAgg.exercise.exerciseId,
                    pinnedTupleKey = set.pinnedTupleKey,
                  )
                  val exCalib = calib.exerciseCalibrations.firstOrNull {
                    it.exerciseId == exAgg.exercise.exerciseId && it.pinnedTupleKey == set.pinnedTupleKey
                  }
                  val scales = calib.muscleScales.filter {
                    it.exerciseId == exAgg.exercise.exerciseId && it.pinnedTupleKey == set.pinnedTupleKey
                  }
                  val targetR = set.plannedReactive ?: 10
                  val pred = predictionEngine.predictSetTargets(
                    exercise = info.exercise,
                    activeVersion = info.activeVersion,
                    pinnedTupleKey = set.pinnedTupleKey,
                    history = history,
                    exerciseCalibration = exCalib,
                    muscleScales = scales,
                    muscleStrengthIndices = calib.muscleStrengthIndices,
                    muscleFreshness = freshness,
                    intraSessionFatigue = intraFatigue,
                    effortSlider = newEffort,
                    deloadActive = deloadActive,
                    targetReactiveMin = targetR,
                    targetReactiveMax = targetR,
                    stationSnapshot = set.stationSnapshot,
                    bwEffKg = bwEffKg,
                  )
                  set.copy(
                    plannedAnchor = pred.predictedAnchor ?: set.plannedAnchor,
                    plannedReactive = pred.predictedReactive ?: set.plannedReactive,
                    predictionTier = pred.predictionTier,
                  )
                }
              },
            )
          },
        )
      },
    )
  }

  fun adaptAnchorUnit(
    rawAnchor: Double,
    sourceUnit: me.fru1t.gitgood.core.model.InputUnit,
    targetStation: StationSnapshot,
  ): Double {
    if (sourceUnit == targetStation.inputUnit) return rawAnchor
    val si = SiConversions.inputToSi(rawAnchor, sourceUnit)
    val converted = SiConversions.siToInput(si, targetStation.inputUnit)
    return PredictionMath.roundToIncrement(converted, targetStation.incrementStep)
  }

  private fun isFirstExerciseOfFreshPrimaryMuscle(
    draftAgg: DraftAggregate,
    targetExerciseId: String,
    primaryMuscles: Set<MajorMuscleGroup>,
    freshness: Map<MajorMuscleGroup, Double>,
    catalog: Map<String, ExerciseWithActiveVersion>,
  ): Boolean {
    if (primaryMuscles.isEmpty()) return false
    val isFresh = primaryMuscles.all { (freshness[it] ?: 0.0) >= 0.0 }
    if (!isFresh) return false
    for (sec in draftAgg.sections) {
      for (ex in sec.exercises) {
        if (ex.exercise.exerciseId == targetExerciseId) return true
        val exMuscles = catalog[ex.exercise.exerciseId]?.activeVersion?.majorSubregionRatios?.primaryMuscles().orEmpty()
        if (ex.sets.any { it.isCompleted } && (exMuscles intersect primaryMuscles).isNotEmpty()) {
          return false
        }
      }
    }
    return true
  }
}

package me.fru1t.gitgood.core.domain.workout

import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.PredictedSetTarget
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PinnedTupleKey
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.engine.prediction.PredictionMath

/** Prediction-backed set generation, effort recomputation with pinning, and station re-targeting. */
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
    val isUnilateral = draftEx.stationSnapshot.loadMode == LoadMode.INDEPENDENT_PER_SIDE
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
            isUnilateralSplit = isUnilateral,
            plannedReactiveLeft = if (isUnilateral) request.reactive else null,
            plannedReactiveRight = if (isUnilateral) request.reactive else null,
            stationSnapshot = draftEx.stationSnapshot,
            targetZone = draftEx.targetZone,
            attributes = request.attributes,
          )
        }
      }

      is AddSetsRequest.CopyFromHistory -> request.commitSets.mapIndexed { offset, cSet ->
        DraftSet(
          id = "dset_${UUID.randomUUID()}",
          draftExerciseId = draftEx.id,
          sequenceIndex = exAgg.sets.size + offset,
          exerciseVersionId = draftEx.exerciseVersionId,
          pinnedTupleKey = cSet.pinnedTupleKey,
          pinnedValues = cSet.pinnedValues,
          plannedAnchor = adaptAnchorUnit(cSet.rawAnchor, cSet.stationSnapshot.inputUnit, draftEx.stationSnapshot),
          plannedReactive = cSet.rawReactive,
          isUnilateralSplit = cSet.isUnilateralSplit || isUnilateral,
          stationSnapshot = draftEx.stationSnapshot,
          attributes = cSet.attributes.copy(failure = false),
          note = cSet.note,
        )
      }

      is AddSetsRequest.QuickAdd -> {
        val ctx = loadTargetContext(draftAgg.draft.originLocalDate)
        val exInfo = ctx.catalog[draftEx.exerciseId] ?: return emptyList()
        val intraFatigue = computeIntraFatigue(draftAgg, draftEx.exerciseId, ctx)
        val pill = predictionEngine.computeQuickAddSets(
          pillType = request.pillType,
          exercise = exInfo.exercise,
          activeVersion = exInfo.activeVersion,
          pinnedTupleKey = "",
          history = WorkoutAnalyticsHelpers.extractHistorySets(ctx.commits, draftEx.exerciseId, ""),
          todaySets = exAgg.sets,
          exerciseCalibration = ctx.calibFor(draftEx.exerciseId, ""),
          muscleScales = ctx.scalesFor(draftEx.exerciseId, ""),
          muscleStrengthIndices = ctx.calib.muscleStrengthIndices,
          muscleFreshness = ctx.freshness,
          intraSessionFatigue = intraFatigue,
          effortSlider = draftAgg.draft.effortSlider,
          isFirstExerciseOfFreshMajorMuscle = isFirstExerciseOfFreshPrimaryMuscle(
            draftAgg, draftEx.exerciseId, exInfo.activeVersion.majorSubregionRatios.primaryMuscles(), ctx.freshness, ctx.catalog,
          ),
          deloadActive = ctx.deloadActive,
          stationSnapshot = draftEx.stationSnapshot,
          bwEffKg = ctx.bwEffKg,
        )
        val isWarmup = request.pillType == QuickAddPillType.WARMUP_SINGLE || request.pillType == QuickAddPillType.WARMUP_RAMP
        pill.previewSets.mapIndexed { offset, target ->
          DraftSet(
            id = "dset_${UUID.randomUUID()}", draftExerciseId = draftEx.id,
            sequenceIndex = exAgg.sets.size + offset, exerciseVersionId = draftEx.exerciseVersionId,
            plannedAnchor = target.predictedAnchor, plannedReactive = target.predictedReactive,
            isUnilateralSplit = isUnilateral, stationSnapshot = draftEx.stationSnapshot,
            attributes = SetAttributes(warmup = isWarmup), predictionTier = target.predictionTier,
          )
        }
      }
    }
  }

  suspend fun buildSeededWorkingSetsForExercise(
    draftAgg: DraftAggregate,
    draftExerciseId: String,
    exerciseInfo: ExerciseWithActiveVersion,
    station: StationSnapshot,
    baseWorkingSets: Int,
    respectMode: Boolean = true,
  ): List<DraftSet> {
    val ctx = loadTargetContext(draftAgg.draft.originLocalDate)
    val workingCount = if (respectMode) {
      DraftEffortMathHelper.resolveTargetWorkingSetCount(
        mode = draftAgg.draft.setCountMode,
        effortSlider = draftAgg.draft.effortSlider,
        defaultWorkingSets = baseWorkingSets,
        deloadActive = ctx.deloadActive,
      )
    } else {
      DraftEffortMathHelper.applyDeloadToSetCount(baseWorkingSets, ctx.deloadActive)
    }
    val intraFatigue = computeIntraFatigue(draftAgg, exerciseInfo.exercise.uuid, ctx)
    val (minR, maxR) = PredictionMath.defaultReactiveRange(exerciseInfo.activeVersion.measurementProfile)
    val target = predictBaselineTarget(
      info = exerciseInfo,
      ctx = ctx,
      intraFatigue = intraFatigue,
      effortSlider = draftAgg.draft.effortSlider,
      minR = minR,
      maxR = maxR,
      station = station,
    )
    return DraftSectionBuilderSupport.buildPlannedSets(
      draftExerciseId = draftExerciseId,
      exerciseVersionId = exerciseInfo.activeVersion.id,
      station = station,
      workingCount = workingCount,
      warmupCount = 0,
      target = target,
    )
  }

  suspend fun recomputeUncompletedPlannedSets(
    draftAgg: DraftAggregate,
    newEffort: Int,
    adjustSetCounts: Boolean = false,
    defaultWorkingSets: Int = 3,
  ): DraftAggregate {
    val ctx = loadTargetContext(draftAgg.draft.originLocalDate)
    val desiredWorkingSets = DraftEffortMathHelper.resolveTargetWorkingSetCount(
      mode = draftAgg.draft.setCountMode,
      effortSlider = newEffort,
      defaultWorkingSets = defaultWorkingSets,
      deloadActive = ctx.deloadActive,
    )

    return draftAgg.copy(
      draft = draftAgg.draft.copy(effortSlider = newEffort),
      sections = draftAgg.sections.map { secAgg ->
        val updatedExercises = secAgg.exercises.map { exAgg ->
          val info = ctx.catalog[exAgg.exercise.exerciseId] ?: return@map exAgg
          val intraFatigue = computeIntraFatigue(draftAgg, exAgg.exercise.exerciseId, ctx)
          val recomputedSets = exAgg.sets.map { set ->
            DraftEffortMathHelper.recomputeSetForEffort(
              set = set,
              info = info,
              history = WorkoutAnalyticsHelpers.extractHistorySets(ctx.commits, exAgg.exercise.exerciseId, set.pinnedTupleKey),
              exCalib = ctx.calibFor(exAgg.exercise.exerciseId, set.pinnedTupleKey),
              scales = ctx.scalesFor(exAgg.exercise.exerciseId, set.pinnedTupleKey),
              muscleStrengthIndices = ctx.calib.muscleStrengthIndices,
              freshness = ctx.freshness,
              intraFatigue = intraFatigue,
              newEffort = newEffort,
              deloadActive = ctx.deloadActive,
              bwEffKg = ctx.bwEffKg,
              predictionEngine = predictionEngine,
            )
          }
          val withRecomputed = exAgg.copy(sets = recomputedSets)
          if (!adjustSetCounts) {
            withRecomputed
          } else {
            val fallbackR = withRecomputed.sets.lastOrNull { it.attributes.isWorkingSet }?.plannedReactive ?: 10
            val fallbackTarget = predictBaselineTarget(
              info, ctx, intraFatigue, newEffort, fallbackR, fallbackR, exAgg.exercise.stationSnapshot,
            )
            DraftEffortMathHelper.adjustWorkingSetCountForExercise(withRecomputed, desiredWorkingSets, fallbackTarget)
          }
        }
        val updatedSection = secAgg.copy(exercises = updatedExercises)
        if (adjustSetCounts) DraftTransformHelpers.resequenceSectionSets(updatedSection) else updatedSection
      },
    )
  }

  suspend fun getExerciseLoadConfig(exerciseId: String): Pair<LoadMode, Double>? =
    exerciseStore.getExerciseWithVersions(exerciseId)?.exercise?.let {
      it.defaultLoadMode to it.bodyweightFraction
    }

  fun adaptAnchorUnit(rawAnchor: Double, sourceUnit: InputUnit, targetStation: StationSnapshot): Double {
    if (sourceUnit == targetStation.inputUnit) return rawAnchor
    val si = SiConversions.inputToSi(rawAnchor, sourceUnit)
    val converted = SiConversions.siToInput(si, targetStation.inputUnit)
    return PredictionMath.roundToIncrement(converted, targetStation.incrementStep)
  }

  private suspend fun loadTargetContext(today: LocalDate): TargetContext {
    val windows = recoveryStore.getWindowsOverlapping(today, today)
    return TargetContext(
      catalog = exerciseStore.getAllExercises().associateBy { it.exercise.uuid },
      calib = calibrationStore.getAllCalibrationState(),
      commits = commitStore.getCommitsFromDate(today.minusDays(180)),
      deloadActive = WorkoutAnalyticsHelpers.isDeloadActive(windows, today),
      freshness = WorkoutAnalyticsHelpers.freshnessMapFromSnapshots(derivedCacheStore.getLatestSnapshots()),
      bwEffKg = WorkoutAnalyticsHelpers.computeBodyweightEffKg(bodyweightStore, today),
    )
  }

  private fun computeIntraFatigue(draftAgg: DraftAggregate, exerciseId: String, ctx: TargetContext): Double =
    WorkoutAnalyticsHelpers.computeIntraSessionFatigueForExercise(
      draftAgg, exerciseId, ctx.catalog, ctx.calib, capacityEngine,
    )

  private fun predictBaselineTarget(
    info: ExerciseWithActiveVersion,
    ctx: TargetContext,
    intraFatigue: Double,
    effortSlider: Int,
    minR: Int,
    maxR: Int,
    station: StationSnapshot,
  ): PredictedSetTarget = predictionEngine.predictSetTargets(
    info.exercise, info.activeVersion, "",
    WorkoutAnalyticsHelpers.extractHistorySets(ctx.commits, info.exercise.uuid, ""),
    ctx.calibFor(info.exercise.uuid, ""), ctx.scalesFor(info.exercise.uuid, ""),
    ctx.calib.muscleStrengthIndices, ctx.freshness, intraFatigue, effortSlider,
    ctx.deloadActive, minR, maxR, station, ctx.bwEffKg,
  )

  private fun isFirstExerciseOfFreshPrimaryMuscle(
    draftAgg: DraftAggregate,
    targetExerciseId: String,
    primaryMuscles: Set<MajorMuscleGroup>,
    freshness: Map<MajorMuscleGroup, Double>,
    catalog: Map<String, ExerciseWithActiveVersion>,
  ): Boolean {
    if (primaryMuscles.isEmpty() || primaryMuscles.any { (freshness[it] ?: 0.0) < 0.0 }) return false
    for (sec in draftAgg.sections) {
      for (ex in sec.exercises) {
        if (ex.exercise.exerciseId == targetExerciseId) return true
        val exMuscles = catalog[ex.exercise.exerciseId]?.activeVersion?.majorSubregionRatios?.primaryMuscles().orEmpty()
        if (ex.sets.any { it.isCompleted } && (exMuscles intersect primaryMuscles).isNotEmpty()) return false
      }
    }
    return true
  }

  private data class TargetContext(
    val catalog: Map<String, ExerciseWithActiveVersion>,
    val calib: CalibrationSnapshot,
    val commits: List<CommitAggregate>,
    val deloadActive: Boolean,
    val freshness: Map<MajorMuscleGroup, Double>,
    val bwEffKg: Double?,
  ) {
    fun calibFor(exerciseId: String, tupleKey: String) =
      calib.exerciseCalibrations.firstOrNull { it.exerciseId == exerciseId && it.pinnedTupleKey == tupleKey }

    fun scalesFor(exerciseId: String, tupleKey: String) =
      calib.muscleScales.filter { it.exerciseId == exerciseId && it.pinnedTupleKey == tupleKey }
  }
}

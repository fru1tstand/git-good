package me.fru1t.gitgood.core.domain.workout

import javax.inject.Inject
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftMuscleSlotItem
import me.fru1t.gitgood.core.contracts.workout.CatalogExerciseInput
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.SynergistPreFatigueWarning
import me.fru1t.gitgood.core.domain.analytics.ReadinessCalculator
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.prediction.LocalWorkoutPlanner
import me.fru1t.gitgood.engine.prediction.PredictionMath

/** Helper computing synergist pre-fatigue alerts for [ObserveActiveDraftUseCaseImpl]. */
class ActiveDraftMapperHelper @Inject constructor(
  private val capacityEngine: CapacityEngine,
) {

  fun computePreFatigueWarnings(
    draftAgg: DraftAggregate,
    byExerciseId: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
    snapshots: List<DerivedDailySnapshot>,
    bwEffKg: Double? = null,
  ): List<SynergistPreFatigueWarning> =
    computePreFatigueWarningsByExercise(draftAgg, byExerciseId, calib, snapshots, bwEffKg = bwEffKg)
      .values
      .asSequence()
      .flatten()
      .groupBy { it.muscleId }
      .values
      .mapNotNull { warnings -> warnings.minByOrNull { it.readinessPct } }
      .sortedBy { it.readinessPct }

  fun computePreFatigueWarningsByExercise(
    draftAgg: DraftAggregate,
    byExerciseId: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
    snapshots: List<DerivedDailySnapshot>,
    bwEffKg: Double? = null,
  ): Map<String, List<SynergistPreFatigueWarning>> {
    val hasUpcomingWork = draftAgg.sections.any { sec ->
      sec.exercises.any { ex -> ex.sets.any { !it.isCompleted } }
    }
    if (!hasUpcomingWork) return emptyMap()

    val snapByMuscle = snapshots.associateBy { it.muscleId }
    val stimulusByExercise = LinkedHashMap<String, MutableMap<MajorMuscleGroup, Double>>()
    val totalStimulusByMuscle = LinkedHashMap<MajorMuscleGroup, Double>()

    for (sec in draftAgg.sections) {
      for (ex in sec.exercises) {
        val info = byExerciseId[ex.exercise.exerciseId] ?: continue
        val rir = ex.exercise.rirFeedback?.rirValue ?: XpEconomyConfig.Default.fallbackRir
        for (set in ex.sets) {
          if (!set.isCompleted || set.attributes.warmup) continue
          val r = set.actualReactive ?: 0
          if (r <= 0) continue
          val anchor = set.actualAnchor ?: set.plannedAnchor ?: 0.0
          val dual = WorkoutAnalyticsHelpers.resolveDualEffectiveLoadSi(
            rawAnchor = anchor,
            station = set.stationSnapshot,
            anchorUnitClass = info.activeVersion.measurementProfile.anchorUnitClass,
            bodyweightFraction = info.exercise.bodyweightFraction,
            bwEffKg = bwEffKg,
          )
          val stim = capacityEngine.computeSetStimulus(
            set = CommitSet(
              id = set.id,
              commitExerciseId = ex.exercise.id,
              sequenceIndex = set.sequenceIndex,
              exerciseVersionId = set.exerciseVersionId,
              rawAnchor = anchor,
              rawReactive = r,
              stationSnapshot = set.stationSnapshot,
              effectiveLoadSi = dual.totalEffectiveLoadSi,
              perSideEffectiveLoadSi = dual.perSideEffectiveLoadSi,
              targetZone = set.targetZone ?: ex.exercise.targetZone,
              attributes = set.attributes,
              completedAtUtc = set.completedAtUtc ?: 0L,
            ),
            version = info.activeVersion,
            preFinalizationCalib = calib,
            effectiveRir = rir,
          ) * set.attributes.fatigueMultiplier
          val exStim = stimulusByExercise.getOrPut(ex.exercise.id) { LinkedHashMap() }
          for ((m, w) in info.activeVersion.majorSubregionRatios.majorWeights) {
            val weighted = stim * w
            exStim[m] = (exStim[m] ?: 0.0) + weighted
            totalStimulusByMuscle[m] = (totalStimulusByMuscle[m] ?: 0.0) + weighted
          }
        }
      }
    }

    val alphaCap = XpEconomyConfig.Default.ewmaAlpha(XpEconomyConfig.Default.capacityTauDays)
    val alphaAcute = XpEconomyConfig.Default.ewmaAlpha(XpEconomyConfig.Default.acuteTauDays)
    val result = LinkedHashMap<String, List<SynergistPreFatigueWarning>>()

    for (sec in draftAgg.sections) {
      for (ex in sec.exercises) {
        if (ex.sets.none { !it.isCompleted }) continue
        val muscles = byExerciseId[ex.exercise.exerciseId]
          ?.activeVersion
          ?.majorSubregionRatios
          ?.majorWeights
          ?.keys
          .orEmpty()
        val exWarnings = ArrayList<SynergistPreFatigueWarning>()
        for (muscle in muscles) {
          val selfStim = stimulusByExercise[ex.exercise.id]?.get(muscle) ?: 0.0
          val otherStim = ((totalStimulusByMuscle[muscle] ?: 0.0) - selfStim).coerceAtLeast(0.0)
          val crossIntraFatigue = PredictionMath.computeIntraSessionFatigue(otherStim)
          val snap = snapByMuscle[muscle]
          val baseCap = (snap?.capacity42d ?: 0.0).coerceAtLeast(0.0)
          val baseAcute = (snap?.acute7d ?: 0.0).coerceAtLeast(0.0)
          val preReadinessPct = ReadinessCalculator.computeReadinessPercent(baseCap, baseAcute)
          val liveReadinessPct = if (otherStim > 0.0) {
            minOf(
              ReadinessCalculator.computeReadinessPercent(
                capacity42d = baseCap + alphaCap * DAYS_PER_WEEK * otherStim,
                acute7d = baseAcute + alphaAcute * DAYS_PER_WEEK * otherStim,
              ),
              preReadinessPct,
            )
          } else {
            preReadinessPct
          }
          val effectiveReadinessPct = minOf(liveReadinessPct, (crossIntraFatigue * 100.0).toFloat())
          if (liveReadinessPct < READINESS_WARNING_THRESHOLD ||
            (otherStim > 0.0 && crossIntraFatigue <= INTRA_FATIGUE_WARNING_THRESHOLD)
          ) {
            exWarnings += SynergistPreFatigueWarning(
              muscleId = muscle,
              freshness = snap?.freshness ?: 0.0,
              intraSessionFatigue = crossIntraFatigue,
              message = "${muscle.name} readiness ${effectiveReadinessPct.roundToInt()}% (session phi ${"%.2f".format(crossIntraFatigue)})",
              readinessPct = effectiveReadinessPct,
            )
          }
        }
        if (exWarnings.isNotEmpty()) {
          result[ex.exercise.id] = exWarnings.sortedBy { it.readinessPct }
        }
      }
    }
    return result
  }

  private companion object {
    const val READINESS_WARNING_THRESHOLD: Float = 45f
    const val INTRA_FATIGUE_WARNING_THRESHOLD: Double = 0.85
    const val DAYS_PER_WEEK: Double = 7.0
  }

  internal fun mapMuscleSlots(
    draftAgg: DraftAggregate,
    catalog: List<ExerciseWithActiveVersion>,
    injuries: ActiveInjuryContext,
  ): List<ActiveDraftMuscleSlotItem> {
    if (draftAgg.muscleSlots.isEmpty()) return emptyList()
    val catalogInputs = catalog.map { CatalogExerciseInput(it.exercise, it.activeVersion) }
    val usedIds = draftAgg.sections
      .flatMap { sec -> sec.exercises.map { it.exercise.exerciseId } }
      .toMutableSet()

    return draftAgg.muscleSlots
      .sortedBy { it.sortOrder }
      .map { slot ->
        val suggested = LocalWorkoutPlanner.resolveMuscleSlot(
          slotMajorMuscleId = slot.majorMuscleId,
          catalog = catalogInputs,
          injuredMuscles = injuries.injuredMuscles,
          injuredExercises = injuries.injuredExercises,
          alreadySelectedExerciseIds = usedIds,
        )
        if (suggested != null) usedIds.add(suggested.exercise.uuid)
        ActiveDraftMuscleSlotItem(
          slotId = slot.id,
          majorMuscleId = slot.majorMuscleId,
          targetWorkingSets = slot.targetWorkingSets,
          suggestedExerciseId = suggested?.exercise?.uuid,
          suggestedExerciseName = suggested?.exercise?.canonicalName,
          sortOrder = slot.sortOrder,
        )
      }
  }

  fun defaultProfile(): MeasurementProfile = MeasurementProfile.P01
}

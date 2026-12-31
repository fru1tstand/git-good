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
  ): List<SynergistPreFatigueWarning> =
    computeMuscleWarningMap(draftAgg, byExerciseId, calib, snapshots).values
      .sortedBy { it.readinessPct }

  fun computePreFatigueWarningsByExercise(
    draftAgg: DraftAggregate,
    byExerciseId: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
    snapshots: List<DerivedDailySnapshot>,
  ): Map<String, List<SynergistPreFatigueWarning>> {
    val warningByMuscle = computeMuscleWarningMap(draftAgg, byExerciseId, calib, snapshots)
    if (warningByMuscle.isEmpty()) return emptyMap()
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
        val warnings = muscles.mapNotNull { warningByMuscle[it] }.sortedBy { it.readinessPct }
        if (warnings.isNotEmpty()) {
          result[ex.exercise.id] = warnings
        }
      }
    }
    return result
  }

  private fun computeMuscleWarningMap(
    draftAgg: DraftAggregate,
    byExerciseId: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
    snapshots: List<DerivedDailySnapshot>,
  ): Map<MajorMuscleGroup, SynergistPreFatigueWarning> {
    val snapByMuscle = snapshots.associateBy { it.muscleId }
    val upcomingMuscles = LinkedHashSet<MajorMuscleGroup>()
    for (sec in draftAgg.sections) {
      for (ex in sec.exercises) {
        if (ex.sets.any { !it.isCompleted }) {
          byExerciseId[ex.exercise.exerciseId]?.activeVersion?.majorSubregionRatios?.majorWeights?.keys
            ?.let { upcomingMuscles.addAll(it) }
        }
      }
    }
    if (upcomingMuscles.isEmpty()) return emptyMap()

    val stimulusByMuscle = LinkedHashMap<MajorMuscleGroup, Double>()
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
            bwEffKg = null,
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
          for ((m, w) in info.activeVersion.majorSubregionRatios.majorWeights) {
            stimulusByMuscle[m] = (stimulusByMuscle[m] ?: 0.0) + stim * w
          }
        }
      }
    }

    val warningByMuscle = LinkedHashMap<MajorMuscleGroup, SynergistPreFatigueWarning>()
    for (muscle in upcomingMuscles) {
      val snap = snapByMuscle[muscle]
      val freshness = snap?.freshness ?: 0.0
      val readinessPct = ReadinessCalculator.computeReadinessPercent(
        capacity42d = snap?.capacity42d ?: 0.0,
        acute7d = snap?.acute7d ?: 0.0,
      )
      val intraFatigue = PredictionMath.computeIntraSessionFatigue(stimulusByMuscle[muscle] ?: 0.0)
      if (readinessPct < READINESS_WARNING_THRESHOLD || intraFatigue <= INTRA_FATIGUE_WARNING_THRESHOLD) {
        warningByMuscle[muscle] = SynergistPreFatigueWarning(
          muscleId = muscle,
          freshness = freshness,
          intraSessionFatigue = intraFatigue,
          message = "${muscle.name} readiness ${readinessPct.roundToInt()}% (session phi ${"%.2f".format(intraFatigue)})",
          readinessPct = readinessPct,
        )
      }
    }
    return warningByMuscle
  }

  private companion object {
    const val READINESS_WARNING_THRESHOLD: Float = 45f
    const val INTRA_FATIGUE_WARNING_THRESHOLD: Double = 0.90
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

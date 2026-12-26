package me.fru1t.gitgood.core.domain.workout

import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftMuscleSlotItem
import me.fru1t.gitgood.core.contracts.workout.CatalogExerciseInput
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.SynergistPreFatigueWarning
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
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
  ): List<SynergistPreFatigueWarning> {
    val freshnessByMuscle = WorkoutAnalyticsHelpers.freshnessMapFromSnapshots(snapshots)
    val upcomingMuscles = LinkedHashSet<MajorMuscleGroup>()
    for (sec in draftAgg.sections) {
      for (ex in sec.exercises) {
        if (ex.sets.any { !it.isCompleted }) {
          byExerciseId[ex.exercise.exerciseId]?.activeVersion?.majorSubregionRatios?.majorWeights?.keys
            ?.let { upcomingMuscles.addAll(it) }
        }
      }
    }
    if (upcomingMuscles.isEmpty()) return emptyList()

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
          val si = WorkoutAnalyticsHelpers.resolveEffectiveLoadSi(
            rawAnchor = anchor,
            station = set.stationSnapshot,
            anchorUnitClass = info.activeVersion.measurementProfile.anchorUnitClass,
            isBodyweightRelative = info.exercise.isBodyweightRelative,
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
              effectiveLoadSi = si,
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

    return upcomingMuscles.mapNotNull { muscle ->
      val freshness = freshnessByMuscle[muscle] ?: 0.0
      val intraFatigue = PredictionMath.computeIntraSessionFatigue(stimulusByMuscle[muscle] ?: 0.0)
      if (freshness < -0.5 || intraFatigue < 0.95) {
        SynergistPreFatigueWarning(
          muscleId = muscle,
          freshness = freshness,
          intraSessionFatigue = intraFatigue,
          message = "${muscle.name} pre-fatigued (freshness ${"%.1f".format(freshness)}, session phi ${"%.2f".format(intraFatigue)})",
        )
      } else {
        null
      }
    }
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

  fun defaultProfile(): MeasurementProfile = MeasurementProfile(
    anchorDimension = AnchorDimension.LOAD,
    anchorUnitClass = AnchorUnitClass.MASS_KG,
    reactiveDimension = ReactiveDimension.REPS,
  )
}

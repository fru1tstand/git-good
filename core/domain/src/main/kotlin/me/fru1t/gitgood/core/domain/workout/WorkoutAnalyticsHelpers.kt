package me.fru1t.gitgood.core.domain.workout

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.BodyweightEff
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.EffectiveLoad
import me.fru1t.gitgood.core.model.EffectiveLoadResult
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.prediction.PredictionMath

internal data class ActiveInjuryContext(
  val injuredMuscles: Set<MajorMuscleGroup>,
  val injuredExercises: Set<String>,
)

/** Pure domain calculation helpers for active workout use cases (no Android imports). */
internal object WorkoutAnalyticsHelpers {

  suspend fun computeBodyweightEffKg(
    bodyweightStore: BodyweightStore,
    targetDate: LocalDate,
  ): Double? {
    val windowRecords = bodyweightStore.getRecordsInWindow(targetDate.minusDays(6), targetDate)
    if (windowRecords.size >= 2) {
      return BodyweightEff.compute(targetDate, windowRecords)?.bwEffKg
    }
    val page = bodyweightStore.getBodyweightPage(cursor = null, limit = 50)
    val allEligible = (windowRecords + page.items).distinctBy { it.id }
    return BodyweightEff.compute(targetDate, allEligible)?.bwEffKg
  }

  fun isDeloadActive(windows: List<RecoveryWindow>, date: LocalDate): Boolean {
    val active = windows.filter { it.isActiveOn(date) }
    if (active.any { it.type == RecoveryWindowType.VACATION }) return false
    return active.any { it.type == RecoveryWindowType.DELOAD }
  }

  fun resolveInjuries(windows: List<RecoveryWindow>, date: LocalDate): ActiveInjuryContext {
    val activeInjuries = windows.filter {
      it.type == RecoveryWindowType.INJURY && it.isActiveOn(date)
    }
    return ActiveInjuryContext(
      injuredMuscles = activeInjuries.flatMapTo(LinkedHashSet()) { it.targetMuscleIds },
      injuredExercises = activeInjuries.flatMapTo(LinkedHashSet()) { it.targetExerciseIds },
    )
  }

  fun freshnessMapFromSnapshots(
    snapshots: List<DerivedDailySnapshot>,
  ): Map<MajorMuscleGroup, Double> = snapshots.associate { it.muscleId to it.freshness }

  fun resolveStationSnapshot(
    exercise: Exercise,
    activeVersion: ExerciseVersion,
    presetsById: Map<String, StationPreset>,
    unitSystem: UnitSystem,
    stationPresetOverrideId: String? = null,
  ): StationSnapshot {
    val preferredUnit = when (activeVersion.measurementProfile.anchorUnitClass) {
      AnchorUnitClass.MASS_KG -> if (unitSystem == UnitSystem.METRIC) InputUnit.KG else InputUnit.LB
      AnchorUnitClass.PRESSURE_PSI -> InputUnit.PSI
      AnchorUnitClass.INTENSITY_DIAL -> InputUnit.INTENSITY
      else -> if (unitSystem == UnitSystem.METRIC) InputUnit.KG else InputUnit.LB
    }
    val effectivePresetId = stationPresetOverrideId ?: exercise.defaultStationPresetId
    val preset = effectivePresetId?.let { presetsById[it] }
    if (preset != null) {
      val resolvedUnit = if (preferredUnit in preset.stepsByUnit) {
        preferredUnit
      } else {
        preset.stepsByUnit.keys.firstOrNull() ?: preferredUnit
      }
      val steps = preset.stepsFor(resolvedUnit)
      return StationSnapshot(
        presetId = preset.id,
        presetName = preset.name,
        pulleyRatio = preset.pulleyRatio,
        implementCount = exercise.defaultImplementCount,
        loadMode = exercise.defaultLoadMode,
        bodyweightFraction = exercise.bodyweightFraction,
        baseWeightSi = preset.baseWeightSi,
        incrementStep = steps.fine,
        largeIncrementStep = steps.large,
        inputUnit = resolvedUnit,
      )
    }
    val defaultStep = when (preferredUnit) {
      InputUnit.LB -> 5.0
      InputUnit.KG -> 2.5
      InputUnit.PSI -> 5.0
      InputUnit.INTENSITY -> 1.0
    }
    return StationSnapshot(
      pulleyRatio = 1.0,
      implementCount = exercise.defaultImplementCount,
      loadMode = exercise.defaultLoadMode,
      bodyweightFraction = exercise.bodyweightFraction,
      baseWeightSi = 0.0,
      incrementStep = defaultStep,
      largeIncrementStep = null,
      inputUnit = preferredUnit,
    )
  }

  fun resolveDualEffectiveLoadSi(
    rawAnchor: Double,
    station: StationSnapshot,
    anchorUnitClass: AnchorUnitClass,
    bodyweightFraction: Double = station.bodyweightFraction,
    bwEffKg: Double?,
  ): EffectiveLoadResult {
    val rawSi = SiConversions.inputToSi(rawAnchor, station.inputUnit)
    return if (anchorUnitClass == AnchorUnitClass.MASS_KG) {
      EffectiveLoad.computeDual(
        rawInputSi = rawSi,
        pulleyRatio = station.pulleyRatio,
        implementCount = station.implementCount,
        baseWeightSi = station.baseWeightSi,
        loadMode = station.loadMode,
        bodyweightFraction = bodyweightFraction,
        bwEffKg = bwEffKg,
      )
    } else {
      val nonNeg = rawSi.coerceAtLeast(0.0)
      EffectiveLoadResult(
        totalEffectiveLoadSi = nonNeg,
        perSideEffectiveLoadSi = nonNeg,
      )
    }
  }

  fun resolveEffectiveLoadSi(
    rawAnchor: Double,
    station: StationSnapshot,
    anchorUnitClass: AnchorUnitClass,
    bodyweightFraction: Double = station.bodyweightFraction,
    bwEffKg: Double?,
  ): Double = resolveDualEffectiveLoadSi(
    rawAnchor = rawAnchor,
    station = station,
    anchorUnitClass = anchorUnitClass,
    bodyweightFraction = bodyweightFraction,
    bwEffKg = bwEffKg,
  ).totalEffectiveLoadSi

  fun extractHistorySets(
    commits: List<CommitAggregate>,
    exerciseId: String,
    pinnedTupleKey: String? = null,
  ): List<CommitSet> = commits
    .asSequence()
    .flatMap { it.segments.asSequence() }
    .flatMap { it.sections.asSequence() }
    .flatMap { it.exercises.asSequence() }
    .filter { it.exercise.exerciseId == exerciseId }
    .flatMap { it.sets.asSequence() }
    .filter { pinnedTupleKey == null || it.pinnedTupleKey == pinnedTupleKey }
    .sortedBy { it.completedAtUtc }
    .toList()

  fun computeIntraSessionFatigueForExercise(
    draft: DraftAggregate,
    targetExerciseId: String,
    catalogByExerciseId: Map<String, ExerciseWithActiveVersion>,
    preFinalizationCalib: CalibrationSnapshot,
    capacityEngine: CapacityEngine,
    excludeSetId: String? = null,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double {
    val targetVersion = catalogByExerciseId[targetExerciseId]?.activeVersion ?: return 1.0
    val targetMuscles = targetVersion.majorSubregionRatios.primaryMuscles()
      .ifEmpty { targetVersion.majorSubregionRatios.majorWeights.keys }
    if (targetMuscles.isEmpty()) return 1.0

    val stimulusByMuscle = LinkedHashMap<MajorMuscleGroup, Double>()
    for (secAgg in draft.sections) {
      for (exAgg in secAgg.exercises) {
        val exInfo = catalogByExerciseId[exAgg.exercise.exerciseId] ?: continue
        val fallbackRir = exAgg.exercise.rirFeedback?.rirValue ?: config.fallbackRir
        for (set in exAgg.sets) {
          if (!set.isCompleted || set.id == excludeSetId || set.attributes.warmup) continue
          val rawAnchor = set.actualAnchor ?: set.plannedAnchor ?: 0.0
          val rawReactive = set.actualReactive ?: set.plannedReactive ?: 0
          if (rawReactive <= 0) continue

          val unitClass = exInfo.activeVersion.measurementProfile.anchorUnitClass
          val dual = resolveDualEffectiveLoadSi(
            rawAnchor = rawAnchor,
            station = set.stationSnapshot,
            anchorUnitClass = unitClass,
            bodyweightFraction = exInfo.exercise.bodyweightFraction,
            bwEffKg = null,
          )
          val asCommitSet = CommitSet(
            id = set.id,
            commitExerciseId = exAgg.exercise.id,
            sequenceIndex = set.sequenceIndex,
            exerciseVersionId = set.exerciseVersionId,
            pinnedTupleKey = set.pinnedTupleKey,
            pinnedValues = set.pinnedValues,
            rawAnchor = rawAnchor,
            rawReactive = rawReactive,
            isUnilateralSplit = set.isUnilateralSplit,
            actualReactiveLeft = set.actualReactiveLeft,
            actualReactiveRight = set.actualReactiveRight,
            stationSnapshot = set.stationSnapshot,
            effectiveLoadSi = dual.totalEffectiveLoadSi,
            perSideEffectiveLoadSi = dual.perSideEffectiveLoadSi,
            targetZone = set.targetZone ?: exAgg.exercise.targetZone,
            attributes = set.attributes,
            completedAtUtc = set.completedAtUtc ?: 0L,
          )
          val stim = capacityEngine.computeSetStimulus(
            set = asCommitSet,
            version = exInfo.activeVersion,
            preFinalizationCalib = preFinalizationCalib,
            effectiveRir = fallbackRir,
            config = config,
          ) * set.attributes.fatigueMultiplier
          for ((muscle, weight) in exInfo.activeVersion.majorSubregionRatios.majorWeights) {
            stimulusByMuscle[muscle] = (stimulusByMuscle[muscle] ?: 0.0) + stim * weight
          }
        }
      }
    }
    val relevantF = targetMuscles.maxOfOrNull { stimulusByMuscle[it] ?: 0.0 } ?: 0.0
    return PredictionMath.computeIntraSessionFatigue(relevantF, config)
  }

  suspend fun loadPresetsById(exerciseStore: ExerciseStore): Map<String, StationPreset> =
    exerciseStore.observeStationPresets().first().associateBy { it.id }
}

package me.fru1t.gitgood.engine.calibration

import me.fru1t.gitgood.core.contracts.datalab.CalibrationSetInput
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Updates `(exerciseId, pinnedTupleKey)` `k_e` and per-primary-muscle `s_{e,m}` / `MSI_m`. */
internal object CalibrationUpdater {

  fun updateExerciseTupleGroup(
    tupleKey: ExerciseTupleKey,
    groupInputs: List<CalibrationSetInput>,
    sentiment: WorkoutSentiment?,
    nowUtcMillis: Long,
    config: XpEconomyConfig,
    state: MutableCalibrationState,
    touchedExerciseTuples: MutableSet<ExerciseTupleKey>,
    touchedMuscleScales: MutableMap<ExerciseTupleKey, MutableSet<MajorMuscleGroup>>,
  ) {
    val resolvedRirs = resolveGroupSetRirs(groupInputs, config)
    val eligibleSets = groupInputs.filter { input ->
      !input.isCutShort &&
        input.set.attributes.isEligibleForTopSetCalibration &&
        input.set.effectiveLoadSi > 0.0 &&
        effectiveReactiveForCalibration(input.set) in 0..config.maxEffectiveReps
    }
    if (eligibleSets.isEmpty()) return

    val positiveSets = ArrayList<ResolvedCalibrationSet>(eligibleSets.size)
    val zeroRepLoadsSi = ArrayList<Double>()

    for (input in eligibleSets) {
      val reps = effectiveReactiveForCalibration(input.set)
      if (reps == 0) {
        zeroRepLoadsSi.add(input.set.effectiveLoadSi)
      } else {
        positiveSets.add(
          ResolvedCalibrationSet(
            input = input,
            effectiveReps = reps,
            effectiveRir = resolvedRirs[input.set.id] ?: config.fallbackRir,
            fatigueMultiplier = input.intraSessionFatigue
              .coerceIn(CalibrationConstants.MIN_FATIGUE_MULTIPLIER, 1.0),
          ),
        )
      }
    }

    val priorCalib = state.calibrations[tupleKey]
    val nextSessionCount = (priorCalib?.sessionCount ?: 0) + 1
    val clampFraction = if (nextSessionCount <= config.calibrationInitialClampSessionCount) {
      config.calibrationInitialClamp
    } else {
      config.calibrationSteadyClamp
    }

    val priorKe = priorCalib?.ke ?: CalibrationConstants.DEFAULT_KE
    val observedKe = estimateObservedKe(positiveSets, config)
    val newKe = if (observedKe != null) {
      val emaKe = (1.0 - config.calibrationAlpha) * priorKe + config.calibrationAlpha * observedKe
      clampRelativeChange(emaKe, priorKe, clampFraction)
        .coerceIn(CalibrationConstants.MIN_KE, CalibrationConstants.MAX_KE)
    } else {
      priorKe
    }

    val representative = eligibleSets.last()
    val unitClass = representative.version.measurementProfile.anchorUnitClass
    val primaryMuscles = resolvePrimaryMuscles(representative)
    if (primaryMuscles.isEmpty()) return

    val priorA1 = estimatePriorA1(tupleKey, unitClass, primaryMuscles, state)
    val sessionA1 = computeSessionImpliedA1(
      positiveSets = positiveSets,
      zeroRepCapLoadsSi = zeroRepLoadsSi,
      ke = newKe,
      priorA1 = priorA1,
      sentiment = sentiment,
      config = config,
    ) ?: return

    state.calibrations[tupleKey] = ExerciseCalibration(
      exerciseId = tupleKey.exerciseId,
      pinnedTupleKey = tupleKey.pinnedTupleKey,
      ke = newKe,
      sessionCount = nextSessionCount,
      updatedAtUtc = nowUtcMillis,
    )
    touchedExerciseTuples.add(tupleKey)
    val touchedMusclesForTuple = touchedMuscleScales.getOrPut(tupleKey) { LinkedHashSet() }

    for (muscleId in primaryMuscles) {
      updateMuscleCalibration(
        tupleKey = tupleKey,
        muscleId = muscleId,
        unitClass = unitClass,
        sessionA1 = sessionA1,
        clampFraction = clampFraction,
        nowUtcMillis = nowUtcMillis,
        config = config,
        state = state,
      )
      touchedMusclesForTuple.add(muscleId)
    }
  }

  private fun estimatePriorA1(
    tupleKey: ExerciseTupleKey,
    unitClass: AnchorUnitClass,
    primaryMuscles: Set<MajorMuscleGroup>,
    state: MutableCalibrationState,
  ): Double? = primaryMuscles.mapNotNull { muscleId ->
    val msi = state.msis[muscleId to unitClass] ?: return@mapNotNull null
    val scale = state.scales[ScaleKey(tupleKey.exerciseId, tupleKey.pinnedTupleKey, muscleId)]
      ?: return@mapNotNull null
    msi.msi * scale.sem
  }.minOrNull()

  private fun updateMuscleCalibration(
    tupleKey: ExerciseTupleKey,
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
    sessionA1: Double,
    clampFraction: Double,
    nowUtcMillis: Long,
    config: XpEconomyConfig,
    state: MutableCalibrationState,
  ) {
    val msiKey = muscleId to unitClass
    val scaleKey = ScaleKey(tupleKey.exerciseId, tupleKey.pinnedTupleKey, muscleId)
    val existingMsi = state.msis[msiKey]
    val existingScale = state.scales[scaleKey]

    if (existingMsi == null) {
      state.msis[msiKey] = MuscleStrengthIndex(
        muscleId = muscleId,
        anchorUnitClass = unitClass,
        referenceExerciseId = tupleKey.exerciseId,
        msi = sessionA1,
        isManualOverride = false,
        updatedAtUtc = nowUtcMillis,
      )
      state.scales[scaleKey] = ExerciseMuscleScale(
        exerciseId = tupleKey.exerciseId,
        pinnedTupleKey = tupleKey.pinnedTupleKey,
        muscleId = muscleId,
        sem = 1.0,
        updatedAtUtc = nowUtcMillis,
      )
      return
    }

    if (existingMsi.referenceExerciseId == tupleKey.exerciseId) {
      val refScale = existingScale?.sem?.takeIf { it > 0.0 } ?: 1.0
      val targetMsi = sessionA1 / refScale
      val emaMsi = (1.0 - config.calibrationAlpha) * existingMsi.msi +
        config.calibrationAlpha * targetMsi
      val newMsi = clampRelativeChange(emaMsi, existingMsi.msi, clampFraction)
        .coerceAtLeast(CalibrationConstants.MIN_SEM)
      state.msis[msiKey] = existingMsi.copy(msi = newMsi, updatedAtUtc = nowUtcMillis)
      if (existingScale == null) {
        state.scales[scaleKey] = ExerciseMuscleScale(
          exerciseId = tupleKey.exerciseId,
          pinnedTupleKey = tupleKey.pinnedTupleKey,
          muscleId = muscleId,
          sem = 1.0,
          updatedAtUtc = nowUtcMillis,
        )
      }
      return
    }

    val observedSem = (sessionA1 / existingMsi.msi).coerceAtLeast(CalibrationConstants.MIN_SEM)
    val newSem = if (existingScale == null) {
      observedSem
    } else {
      val emaSem = (1.0 - config.calibrationAlpha) * existingScale.sem +
        config.calibrationAlpha * observedSem
      clampRelativeChange(emaSem, existingScale.sem, clampFraction)
        .coerceAtLeast(CalibrationConstants.MIN_SEM)
    }

    state.scales[scaleKey] = ExerciseMuscleScale(
      exerciseId = tupleKey.exerciseId,
      pinnedTupleKey = tupleKey.pinnedTupleKey,
      muscleId = muscleId,
      sem = newSem,
      updatedAtUtc = nowUtcMillis,
    )
  }
}

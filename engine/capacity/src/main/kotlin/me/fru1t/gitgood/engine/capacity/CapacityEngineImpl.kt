package me.fru1t.gitgood.engine.capacity

import java.time.LocalDate
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DailyEwmaRollResult
import me.fru1t.gitgood.core.contracts.datalab.DailyEwmaState
import me.fru1t.gitgood.core.contracts.datalab.DailyLoadInput
import me.fru1t.gitgood.core.contracts.datalab.NonagonResult
import me.fru1t.gitgood.core.contracts.datalab.SessionExerciseLoadInput
import me.fru1t.gitgood.core.contracts.datalab.SessionLoadsResult
import me.fru1t.gitgood.core.contracts.datalab.SubRegionBalanceView
import me.fru1t.gitgood.core.contracts.datalab.SubRegionSetInput
import me.fru1t.gitgood.core.model.BiologicalSex
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Pure JVM, stateless implementation of [CapacityEngine] covering Set Stimulus, session load
 * attribution, continuous-decay 42d/7d EWMAs with recovery precedence, Nonagon normalization,
 * Sub-Region balance, workout density, and population reference floors.
 */
class CapacityEngineImpl @Inject constructor() : CapacityEngine {

  override fun computeSetStimulus(
    set: CommitSet,
    version: ExerciseVersion,
    preFinalizationCalib: CalibrationSnapshot,
    effectiveRir: Double,
    config: XpEconomyConfig,
  ): Double = StimulusAndLoadCalculator.computeSetStimulus(
    set = set,
    version = version,
    preFinalizationCalib = preFinalizationCalib,
    effectiveRir = effectiveRir,
    config = config,
  )

  override fun computeSessionLoads(
    segment: CommitSegment,
    exercises: List<SessionExerciseLoadInput>,
    preFinalizationCalib: CalibrationSnapshot,
    effectiveRirBySetId: Map<String, Double>,
    config: XpEconomyConfig,
  ): SessionLoadsResult = StimulusAndLoadCalculator.computeSessionLoads(
    exercises = exercises,
    preFinalizationCalib = preFinalizationCalib,
    effectiveRirBySetId = effectiveRirBySetId,
    config = config,
  )

  override fun rollDailyEwmas(
    fromDate: LocalDate,
    toDate: LocalDate,
    dailyLoads: Map<LocalDate, DailyLoadInput>,
    recoveryWindows: List<RecoveryWindow>,
    priorState: DailyEwmaState,
    config: XpEconomyConfig,
  ): DailyEwmaRollResult = DailyEwmaRoller.rollDailyEwmas(
    fromDate = fromDate,
    toDate = toDate,
    dailyLoads = dailyLoads,
    recoveryWindows = recoveryWindows,
    priorState = priorState,
    config = config,
  )

  override fun computeNonagon(
    capacities: Map<MajorMuscleGroup, Double>,
    targetShares: Map<MajorMuscleGroup, Double>,
    populationFloors: Map<MajorMuscleGroup, Double>,
    coldStartFlags: Map<MajorMuscleGroup, Boolean>,
    config: XpEconomyConfig,
  ): NonagonResult = BalanceAndFloorCalculator.computeNonagon(
    capacities = capacities,
    targetShares = targetShares,
    populationFloors = populationFloors,
    config = config,
  )

  override fun computeSubRegionBalance(
    muscleId: MajorMuscleGroup,
    sets: List<SubRegionSetInput>,
    window: SubRegionWindow,
    asOfDate: LocalDate,
    targets: Map<MuscleSubRegion, Double>,
    recentBalanceBonusEarned: Boolean,
    config: XpEconomyConfig,
  ): SubRegionBalanceView = BalanceAndFloorCalculator.computeSubRegionBalance(
    muscleId = muscleId,
    sets = sets,
    window = window,
    asOfDate = asOfDate,
    targets = targets,
    recentBalanceBonusEarned = recentBalanceBonusEarned,
    config = config,
  )

  override fun computeWorkoutDensity(
    tonnageSi: Double,
    elapsedMs: Long,
  ): Double = BalanceAndFloorCalculator.computeWorkoutDensity(
    tonnageSi = tonnageSi,
    elapsedMs = elapsedMs,
  )

  override fun computePopulationFloor(
    muscleId: MajorMuscleGroup,
    age: Int?,
    sex: BiologicalSex?,
    config: XpEconomyConfig,
  ): Double = BalanceAndFloorCalculator.computePopulationFloor(
    muscleId = muscleId,
    age = age,
    sex = sex,
    config = config,
  )

  /** Intra-session fatigue attenuation `phi(F) = max(0.75, 1.0 - 0.025 * F)`. */
  fun computeIntraSessionFatiguePhi(
    priorMuscleStimulus: Double,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double = CapacityEvaluators.computeIntraSessionFatiguePhi(
    priorMuscleStimulus = priorMuscleStimulus,
    config = config,
  )

  /** Evaluates Capacity High eligibility and Cold-Start/Layoff dampeners for one muscle. */
  fun evaluateCapacityHigh(
    sessionLoad: Double,
    prior90dMaxLoad: Double?,
    qualifyingSessionCountBeforeCommit: Int,
    layoffReentryStartDate: LocalDate?,
    commitLocalDate: LocalDate,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): CapacityHighEvaluation = CapacityEvaluators.evaluateCapacityHigh(
    sessionLoad = sessionLoad,
    prior90dMaxLoad = prior90dMaxLoad,
    qualifyingSessionCountBeforeCommit = qualifyingSessionCountBeforeCommit,
    layoffReentryStartDate = layoffReentryStartDate,
    commitLocalDate = commitLocalDate,
    config = config,
  )

  /** Evaluates Template completion against `80%` normal / `50%` Deload thresholds. */
  fun evaluateTemplateCompletion(
    hasTemplate: Boolean,
    targetedMuscles: Set<MajorMuscleGroup>,
    sessionMuscleLoads: Map<MajorMuscleGroup, Double>,
    expectedMuscleLoads: Map<MajorMuscleGroup, Double>,
    isDeloadActive: Boolean,
    injuredMuscles: Set<MajorMuscleGroup> = emptySet(),
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): TemplateCompletionStatus = CapacityEvaluators.evaluateTemplateCompletion(
    hasTemplate = hasTemplate,
    targetedMuscles = targetedMuscles,
    sessionMuscleLoads = sessionMuscleLoads,
    expectedMuscleLoads = expectedMuscleLoads,
    isDeloadActive = isDeloadActive,
    injuredMuscles = injuredMuscles,
    config = config,
  )

  /** Classifies Acute:Chronic neglect state (`< 0.50` warning, `< 0.25` neglected) if eligible. */
  fun evaluateNeglectState(
    capacity42d: Double,
    acute7d: Double,
    coldStartSessions: Int,
    isInjuryFlagged: Boolean,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): NeglectState = RecoveryAndWatermarkHelpers.evaluateNeglectState(
    capacity42d = capacity42d,
    acute7d = acute7d,
    coldStartSessions = coldStartSessions,
    isInjuryFlagged = isInjuryFlagged,
    config = config,
  )
}

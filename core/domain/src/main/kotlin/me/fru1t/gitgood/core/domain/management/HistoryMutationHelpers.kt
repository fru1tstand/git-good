package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.character.XpTotalsSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.SessionExerciseLoadInput
import me.fru1t.gitgood.core.contracts.datalab.SessionLoadsResult
import me.fru1t.gitgood.core.contracts.debrief.LevelUpEvent
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.domain.finalization.ActiveRecoveryContext
import me.fru1t.gitgood.core.domain.finalization.BranchBalanceCalculator
import me.fru1t.gitgood.core.domain.finalization.BranchCycleStateMachine
import me.fru1t.gitgood.core.domain.finalization.FinalizationEvaluators
import me.fru1t.gitgood.core.domain.finalization.FinalizeSegmentHelpers
import me.fru1t.gitgood.core.domain.finalization.FinalizeSegmentStimulusHelper
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EffectiveLoad
import me.fru1t.gitgood.core.model.EffectiveLoadResult
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.FrozenLoads
import me.fru1t.gitgood.core.model.FrozenMuscleLoad
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpEconomyConfig

internal data class SegmentRecomputeOutcome(
  val updatedSegment: CommitSegmentAggregate,
  val sessionLoads: SessionLoadsResult,
  val capacityHighMuscles: Set<MajorMuscleGroup>,
  val expectedMuscleLoads: Map<MajorMuscleGroup, Double>,
  val expectedSystemicLoad: Double?,
  val isSoleZeroRep: Boolean,
)

/** Shared pure-JVM helpers for Amend, Hard-Delete, and Retroactive workout mutations. */
internal object HistoryMutationHelpers {

  fun computeDualEffectiveLoadSi(
    rawAnchor: Double,
    stationSnapshot: StationSnapshot,
    version: ExerciseVersion?,
    bodyweightFraction: Double,
    bwEffKg: Double?,
  ): EffectiveLoadResult {
    val unitClass = version?.measurementProfile?.anchorUnitClass ?: AnchorUnitClass.MASS_KG
    return if (unitClass == AnchorUnitClass.MASS_KG) {
      val rawInputSi = SiConversions.inputToSi(rawAnchor, stationSnapshot.inputUnit)
      EffectiveLoad.computeDual(
        rawInputSi = rawInputSi,
        pulleyRatio = stationSnapshot.pulleyRatio,
        implementCount = stationSnapshot.implementCount,
        baseWeightSi = stationSnapshot.baseWeightSi,
        loadMode = stationSnapshot.loadMode,
        bodyweightFraction = bodyweightFraction,
        bwEffKg = bwEffKg,
      )
    } else {
      val nonNeg = rawAnchor.coerceAtLeast(0.0)
      EffectiveLoadResult(
        totalEffectiveLoadSi = nonNeg,
        perSideEffectiveLoadSi = nonNeg,
      )
    }
  }

  fun computeEffectiveLoadSi(
    rawAnchor: Double,
    stationSnapshot: StationSnapshot,
    version: ExerciseVersion?,
    bodyweightFraction: Double,
    bwEffKg: Double?,
  ): Double = computeDualEffectiveLoadSi(
    rawAnchor = rawAnchor,
    stationSnapshot = stationSnapshot,
    version = version,
    bodyweightFraction = bodyweightFraction,
    bwEffKg = bwEffKg,
  ).totalEffectiveLoadSi

  suspend fun recomputeSegmentStimulusAndLoads(
    segAgg: CommitSegmentAggregate,
    localDate: LocalDate,
    allCommits: List<CommitAggregate>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    versionsById: Map<String, ExerciseVersion>,
    preFinalizationCalib: CalibrationSnapshot,
    recovery: ActiveRecoveryContext,
    branchTemplateStore: BranchTemplateStore,
    capacityEngine: CapacityEngine,
    calibrationEngine: CalibrationEngine,
    config: XpEconomyConfig,
  ): SegmentRecomputeOutcome {
    val seg = segAgg.segment
    val effectiveRirBySetId = FinalizeSegmentStimulusHelper.resolveEffectiveRirs(
      segAgg = segAgg,
      calibrationEngine = calibrationEngine,
      config = config,
    )
    val workingSets = segAgg.sections
      .flatMap { it.exercises }
      .flatMap { it.sets }
      .filter { it.attributes.isWorkingSet }
    val isSoleZeroRep = workingSets.isNotEmpty() &&
      workingSets.all { FinalizationEvaluators.effectiveReactiveForPr(it) <= 0 }

    val updatedSections = FinalizeSegmentStimulusHelper.computeStimulusAndPrs(
      segAgg = segAgg,
      isSoleZeroRep = isSoleZeroRep,
      versionsById = versionsById,
      exercisesById = exercisesById,
      allCommits = allCommits,
      localDate = localDate,
      preFinalizationCalib = preFinalizationCalib,
      effectiveRirBySetId = effectiveRirBySetId,
      capacityEngine = capacityEngine,
      config = config,
    )
    val sessionInputs = updatedSections.flatMap { it.exercises }.mapNotNull { exAgg ->
      val v = versionsById[exAgg.exercise.exerciseVersionId]
        ?: exercisesById[exAgg.exercise.exerciseId]?.activeVersion
        ?: return@mapNotNull null
      SessionExerciseLoadInput(exAgg.exercise, v, exAgg.sets)
    }
    val sessionLoads = capacityEngine.computeSessionLoads(
      segment = seg,
      exercises = sessionInputs,
      preFinalizationCalib = preFinalizationCalib,
      effectiveRirBySetId = effectiveRirBySetId,
      config = config,
    )
    val capacityHighMuscles = if (!isSoleZeroRep) {
      FinalizationEvaluators.evaluateCapacityHighMuscles(
        sessionMuscleLoads = sessionLoads.muscleLoads,
        allCommits = allCommits,
        targetSegmentId = seg.id,
        localDate = localDate,
        config = config,
      )
    } else {
      emptySet()
    }

    val templateWithItems = seg.workoutTemplateId?.let { branchTemplateStore.getTemplate(it) }
    val priorBaselines = seg.workoutTemplateId?.let {
      branchTemplateStore.getTemplateMuscleBaselines(it)
    }.orEmpty()
    val expectedMuscleLoads = priorBaselines.associate { it.muscleId to it.expectedLoad }
    val expectedSystemicLoad = expectedMuscleLoads.values.sum().takeIf { it > 0.0 }
    val targetedMuscles = templateWithItems?.let {
      BranchBalanceCalculator.deriveTargetedMuscles(it.items, exercisesById).toSet()
    }.orEmpty()

    val hasTemplateCompletion = (seg.originType == OriginType.TEMPLATE || seg.originType == OriginType.RETRO) &&
      templateWithItems != null
    val templateStatus = BranchCycleStateMachine.evaluateTemplateCompletion(
      hasTemplate = hasTemplateCompletion,
      isSoleZeroRep = isSoleZeroRep,
      isTier0FirstRun = priorBaselines.isEmpty(),
      targetedMuscles = targetedMuscles,
      sessionMuscleLoads = sessionLoads.muscleLoads,
      expectedMuscleLoads = expectedMuscleLoads,
      isDeloadActive = recovery.isDeloadActive,
      injuredMuscles = recovery.injuredMuscles,
      config = config,
    )

    val frozenLoads = FrozenLoads(
      muscleLoads = sessionLoads.muscleLoads.entries.map { (muscle, load) ->
        FrozenMuscleLoad(
          muscleId = muscle,
          sessionLoad = load,
          expectedLoad = expectedMuscleLoads[muscle],
          isCapacityHigh = muscle in capacityHighMuscles,
        )
      },
      systemicLoad = sessionLoads.systemicLoad,
      expectedSystemicLoad = expectedSystemicLoad,
    )

    val updatedSeg = segAgg.copy(
      segment = seg.copy(
        templateCompletionStatus = templateStatus,
        finalizationStatus = FinalizationStatus.FINALIZED,
        frozenLoads = frozenLoads,
      ),
      sections = updatedSections,
    )
    return SegmentRecomputeOutcome(
      updatedSegment = updatedSeg,
      sessionLoads = sessionLoads,
      capacityHighMuscles = capacityHighMuscles,
      expectedMuscleLoads = expectedMuscleLoads,
      expectedSystemicLoad = expectedSystemicLoad,
      isSoleZeroRep = isSoleZeroRep,
    )
  }

  fun computeLevelUps(
    before: XpTotalsSnapshot,
    after: XpTotalsSnapshot,
    isClosedSeason: Boolean,
    xpLedgerEngine: XpLedgerEngine,
  ): List<LevelUpEvent> {
    val events = mutableListOf<LevelUpEvent>()
    checkTrack(LevelTrack.LIFETIME_ATHLETE, null, before.athleteLifetimeXp, after.athleteLifetimeXp, xpLedgerEngine, events)
    if (!isClosedSeason) {
      checkTrack(LevelTrack.SEASONAL_ATHLETE, null, before.athleteSeasonalXp, after.athleteSeasonalXp, xpLedgerEngine, events)
    }
    for (muscle in MajorMuscleGroup.entries) {
      checkTrack(
        LevelTrack.LIFETIME_MUSCLE,
        muscle,
        before.muscleLifetimeXp[muscle] ?: 0,
        after.muscleLifetimeXp[muscle] ?: 0,
        xpLedgerEngine,
        events,
      )
      if (!isClosedSeason) {
        checkTrack(
          LevelTrack.SEASONAL_MUSCLE,
          muscle,
          before.muscleSeasonalXp[muscle] ?: 0,
          after.muscleSeasonalXp[muscle] ?: 0,
          xpLedgerEngine,
          events,
        )
      }
    }
    return events
  }

  private fun checkTrack(
    track: LevelTrack,
    muscleId: MajorMuscleGroup?,
    xpBefore: Int,
    xpAfter: Int,
    xpLedgerEngine: XpLedgerEngine,
    out: MutableList<LevelUpEvent>,
  ) {
    val lvlBefore = xpLedgerEngine.computeLevelFromXp(xpBefore.coerceAtLeast(0), track).level
    val lvlAfter = xpLedgerEngine.computeLevelFromXp(xpAfter.coerceAtLeast(0), track).level
    if (lvlAfter > lvlBefore) {
      out += LevelUpEvent(track = track, muscleId = muscleId, previousLevel = lvlBefore, newLevel = lvlAfter)
    }
  }

  suspend fun buildDaySegmentInputs(
    localDate: LocalDate,
    commits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    branchTemplateStore: BranchTemplateStore,
    bonusFlagsBySegmentId: Map<String, SegmentCycleBonusFlags>,
    prefs: UserPreferences,
  ) = buildList {
    val allCommits = commits.filter { it.commit.localDate == localDate }
    for (commitAgg in allCommits) {
      for (seg in commitAgg.segments) {
        if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        val tplExpected = seg.segment.workoutTemplateId?.let { tplId ->
          branchTemplateStore.getTemplateMuscleBaselines(tplId).associate { it.muscleId to it.expectedLoad }
        }.orEmpty()
        val flags = bonusFlagsBySegmentId[seg.segment.id] ?: SegmentCycleBonusFlags()
        val hasWork = seg.sections.flatMap { it.exercises }.flatMap { it.sets }
          .any { it.attributes.isWorkingSet && it.rawReactive > 0 }
        val isFirstOfWeek = FinalizeSegmentHelpers.isFirstCommitOfWeek(
          commitDate = localDate,
          weekStartDay = prefs.weekStartDay,
          allCommits = commits,
          targetSegmentId = seg.segment.id,
          hasQualifyingWorkingSet = hasWork,
        )
        add(
          FinalizeSegmentHelpers.toDaySegmentXpInput(
            segAgg = seg,
            versionsById = versionsById,
            expectedMuscleLoads = tplExpected,
            expectedSystemicLoad = tplExpected.values.sum().takeIf { it > 0.0 },
            sequentialTemplateEarned = flags.sequentialTemplateEarned,
            branchCompletionBalanceScore = flags.branchCompletionBalanceScore,
            sequentialBranchEarned = flags.sequentialBranchEarned,
            isFirstCommitOfWeek = isFirstOfWeek,
          ),
        )
      }
    }
  }
}

package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import me.fru1t.gitgood.core.contracts.character.AthleteHeroSummary
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.CharacterSheetState
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.MuscleSkillCard
import me.fru1t.gitgood.core.contracts.character.ObserveCharacterUseCase
import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindSummary
import me.fru1t.gitgood.core.contracts.character.StreakStatus
import me.fru1t.gitgood.core.contracts.character.SubRegionComparison
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.xp.bucketa.MultiplierCalculator
import me.fru1t.gitgood.engine.xp.bucketb.StreakCalculator

/** Observes Character Sheet, shared Canonical Sub-Region Overlay, and Quarterly Rewinds (`Views 26–27`). */
class ObserveCharacterUseCaseImpl @Inject constructor(
  private val commitStore: CommitStore,
  private val exerciseStore: ExerciseStore,
  private val ledgerStore: LedgerStore,
  private val bodyweightStore: BodyweightStore,
  private val recoveryStore: RecoveryStore,
  private val calibrationStore: CalibrationStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val preferencesStore: PreferencesStore,
  private val capacityEngine: CapacityEngine,
  private val xpLedgerEngine: XpLedgerEngine,
  private val clockProvider: ClockProvider,
  private val dispatchers: DispatcherProvider,
) : ObserveCharacterUseCase {

  private val config: XpEconomyConfig = XpEconomyConfig.Default

  override fun observeSheet(): Flow<CharacterSheetState> {
    val today = clockProvider.currentLocalDate()
    val part1 = combine(
      preferencesStore.observePreferences(),
      derivedCacheStore.observeDailySnapshots(today.minusDays(42), today),
      recoveryStore.observeAllWindows(),
    ) { prefs, snapshots, windows -> Triple(prefs, snapshots, windows) }
    val part2 = combine(
      ledgerStore.observeAchievements(),
      ledgerStore.observeArchivedRewinds(),
      bodyweightStore.observeLatest(),
    ) { achievements, rewinds, _ -> achievements to rewinds }

    return combine(part1, part2) { (prefs, _, windows), (achievements, rewinds) ->
      val currentSeason = SeasonId.fromLocalDate(today)
      val totals = ledgerStore.getTotalsByMuscleAndSeason(currentSeason)
      val seasonalAthlete = xpLedgerEngine.computeLevelFromXp(
        totals.athleteSeasonalXp.coerceAtLeast(0), LevelTrack.SEASONAL_ATHLETE, config,
      )
      val lifetimeAthlete = xpLedgerEngine.computeLevelFromXp(
        totals.athleteLifetimeXp.coerceAtLeast(0), LevelTrack.LIFETIME_ATHLETE, config,
      )

      val snapByMuscle = derivedCacheStore.getLatestSnapshots().associateBy { it.muscleId }
      val finalized = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1)).filter { agg ->
        agg.segments.any { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
      }
      val allExercises = exerciseStore.getAllExercises()
      val exercisesById = allExercises.associateBy { it.exercise.uuid }
      val versionsById = AnalyticsSharedHelpers.resolveVersionsById(exerciseStore, allExercises, finalized)
      val coldStartByMuscle = AnalyticsSharedHelpers.buildColdStartSessionsByMuscle(
        finalized, versionsById, exercisesById, today,
      )
      val activeWindows = AnalyticsSharedHelpers.activeWindowsOn(windows, today)
      val injuredMuscles = activeWindows
        .filter { it.type == RecoveryWindowType.INJURY }
        .flatMapTo(LinkedHashSet()) { it.targetMuscleIds }

      val capacities = MajorMuscleGroup.entries.associateWith { snapByMuscle[it]?.capacity42d ?: 0.0 }
      val acutes = MajorMuscleGroup.entries.associateWith { snapByMuscle[it]?.acute7d ?: 0.0 }
      val consecutiveOverload = AnalyticsSharedHelpers.computeConsecutiveOverloadCommits(finalized, today)
      val multipliers = MultiplierCalculator.computeFromCapacities(
        capacities, injuredMuscles, consecutiveOverload, config,
      )

      val qualifyingDates = AnalyticsSharedHelpers.qualifyingCommitDates(finalized)
      val recent42dCount = qualifyingDates.count { !it.isBefore(today.minusDays(42)) && !it.isAfter(today) }
      val freeRestAllowed = StreakCalculator.deriveFreeRestAllowed(recent42dCount, config)
      val freeRestRemaining = (freeRestAllowed - prefs.consecutiveMissedDays).coerceIn(0, freeRestAllowed)
      val isFrozen = activeWindows.any {
        it.type == RecoveryWindowType.VACATION || it.type == RecoveryWindowType.DELOAD
      }
      val streakStatus = when {
        isFrozen -> StreakStatus.FROZEN_RECOVERY
        prefs.effectiveStreakRaw <= 0.0 -> StreakStatus.RESET
        prefs.consecutiveMissedDays > freeRestAllowed -> StreakStatus.DECAYING
        else -> StreakStatus.ACTIVE
      }

      val hero = AthleteHeroSummary(
        seasonalLevel = seasonalAthlete.level,
        seasonalXp = seasonalAthlete.xpIntoCurrentLevel,
        seasonalXpToNext = seasonalAthlete.xpToNextLevel,
        lifetimeLevel = lifetimeAthlete.level,
        lifetimeXp = lifetimeAthlete.xpIntoCurrentLevel,
        lifetimeXpToNext = lifetimeAthlete.xpToNextLevel,
        currentSeasonId = currentSeason,
        effectiveStreakDisplay = StreakCalculator.displayStreakDays(prefs.effectiveStreakRaw).toDouble(),
        freeRestAllowed = freeRestAllowed,
        freeRestRemaining = freeRestRemaining,
        streakStatus = streakStatus,
        wellRoundedBonus = multipliers.wellRoundedBonus,
        overloadMomentumBonus = multipliers.overloadMomentumBonus,
        combinedMultiplier = multipliers.combinedMultiplier,
        cardioStaminaFill = AnalyticsSharedHelpers.computeCardioStaminaRatio(
          capacities, acutes, prefs.age, prefs.sex, capacityEngine, config,
        ),
      )

      val skillGrid = MajorMuscleGroup.entries.map { m ->
        val sComp = xpLedgerEngine.computeLevelFromXp(
          (totals.muscleSeasonalXp[m] ?: 0).coerceAtLeast(0), LevelTrack.SEASONAL_MUSCLE, config,
        )
        val lComp = xpLedgerEngine.computeLevelFromXp(
          (totals.muscleLifetimeXp[m] ?: 0).coerceAtLeast(0), LevelTrack.LIFETIME_MUSCLE, config,
        )
        val snap = snapByMuscle[m]
        val cap = snap?.capacity42d ?: 0.0
        val acute = snap?.acute7d ?: 0.0
        val csCount = coldStartByMuscle[m] ?: 0
        val injured = m in injuredMuscles
        MuscleSkillCard(
          m, sComp.level, sComp.xpIntoCurrentLevel, sComp.xpToNextLevel,
          lComp.level, lComp.xpIntoCurrentLevel, lComp.xpToNextLevel,
          cap, snap?.freshness ?: 0.0,
          AnalyticsSharedHelpers.evaluateNeglectState(cap, acute, csCount, injured, config),
          csCount < config.coldStartSessionThreshold, injured, cap >= config.activeMuscleCapacityThreshold,
        )
      }

      CharacterSheetState(
        athleteHero = hero,
        muscleSkillGrid = skillGrid,
        bodyweightSummary = AnalyticsSharedHelpers.loadBodyweightSummary(bodyweightStore, today, prefs.unitSystem),
        achievements = CharacterAchievementHelper.buildLocalizedAchievements(achievements, prefs.unitSystem),
        archivedRewinds = rewinds,
      )
    }.flowOn(dispatchers.default)
  }

  override fun observeSubRegionOverlay(
    muscleId: MajorMuscleGroup,
    window: SubRegionWindow,
  ): Flow<SubRegionComparison> {
    val today = clockProvider.currentLocalDate()
    return combine(
      preferencesStore.observePreferences(),
      derivedCacheStore.observeDailySnapshots(today.minusDays(42), today),
    ) { prefs, _ ->
      val finalized = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1)).filter { agg ->
        agg.segments.any { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
      }
      val allExercises = exerciseStore.getAllExercises()
      val exercisesById = allExercises.associateBy { it.exercise.uuid }
      val versionsById = AnalyticsSharedHelpers.resolveVersionsById(exerciseStore, allExercises, finalized)
      val calib = calibrationStore.getAllCalibrationState()
      val setInputs = MuscleDeepDiveMetricsHelper.buildSubRegionSetInputs(
        muscleId, finalized, versionsById, exercisesById, calib,
      )
      val view = capacityEngine.computeSubRegionBalance(
        muscleId, setInputs, window, today, prefs.subRegionTargetSharesMap, config = config,
      )
      SubRegionComparison(
        muscleId = view.muscleId,
        window = view.window,
        rows = view.rows,
        l1Error = view.l1Error,
        recentBalanceBonusEarned = view.recentBalanceBonusEarned,
      )
    }.flowOn(dispatchers.default)
  }

  override fun observeRewindArchive(): Flow<List<QuarterlyRewindSummary>> =
    ledgerStore.observeArchivedRewinds()

  override fun observeRewind(seasonId: SeasonId): Flow<QuarterlyRewindSnapshot?> =
    ledgerStore.observeRewind(seasonId)

  override suspend fun markRewindViewed(seasonId: SeasonId) {
    ledgerStore.markRewindViewed(seasonId)
    preferencesStore.updatePreferences { prefs ->
      if (prefs.unviewedRewindSeasonId == seasonId) prefs.copy(unviewedRewindSeasonId = null) else prefs
    }
  }
}

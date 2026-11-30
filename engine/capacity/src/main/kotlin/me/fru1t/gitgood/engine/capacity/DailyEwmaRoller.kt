package me.fru1t.gitgood.engine.capacity

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import me.fru1t.gitgood.core.contracts.datalab.DailyEwmaRollResult
import me.fru1t.gitgood.core.contracts.datalab.DailyEwmaState
import me.fru1t.gitgood.core.contracts.datalab.DailyLoadInput
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.XpEconomyConfig

internal object DailyEwmaRoller {

  private const val DAYS_PER_WEEK = 7.0

  fun rollDailyEwmas(
    fromDate: LocalDate,
    toDate: LocalDate,
    dailyLoads: Map<LocalDate, DailyLoadInput>,
    recoveryWindows: List<RecoveryWindow>,
    priorState: DailyEwmaState,
    config: XpEconomyConfig,
  ): DailyEwmaRollResult {
    if (toDate.isBefore(fromDate)) {
      return DailyEwmaRollResult(snapshots = emptyList(), finalState = priorState)
    }

    val capacity42d = MajorMuscleGroup.entries.associateWith {
      (priorState.capacity42d[it] ?: 0.0).coerceAtLeast(0.0)
    }.toMutableMap()
    val acute7d = MajorMuscleGroup.entries.associateWith {
      (priorState.acute7d[it] ?: 0.0).coerceAtLeast(0.0)
    }.toMutableMap()
    val coldStartSessions = MajorMuscleGroup.entries.associateWith {
      (priorState.coldStartSessions[it] ?: 0).coerceAtLeast(0)
    }.toMutableMap()
    var consecutiveIdleDays = priorState.consecutiveIdleDays.coerceAtLeast(0)
    var layoffReentryStartDate = priorState.layoffReentryStartLocalDate
    val watermarkMap = priorState.subRegionWatermark.toMutableMap()
    val driftDaysByMuscle = mutableMapOf<MajorMuscleGroup, Int>()

    val alphaCap = config.ewmaAlpha(config.capacityTauDays)
    val alphaAcute = config.ewmaAlpha(config.acuteTauDays)

    val totalDays = ChronoUnit.DAYS.between(fromDate, toDate).toInt() + 1
    val snapshots = ArrayList<DerivedDailySnapshot>(totalDays * MajorMuscleGroup.entries.size)

    var date = fromDate
    while (!date.isAfter(toDate)) {
      val dayInput = dailyLoads[date]
      val hasQualifyingCommit = dayInput != null &&
        dayInput.commitCount > 0 &&
        (dayInput.qualifyingMuscles.isNotEmpty() || dayInput.muscleLoads.values.any { it > 0.0 })

      val activeWindows = recoveryWindows.filter { it.isActiveOn(date) }
      val vacationWindows = activeWindows.filter { it.type == RecoveryWindowType.VACATION }
      val injuryWindows = activeWindows.filter { it.type == RecoveryWindowType.INJURY }
      val deloadWindows = activeWindows.filter { it.type == RecoveryWindowType.DELOAD }

      val isVacationActive = vacationWindows.isNotEmpty()
      val maxVacationElapsedDays = vacationWindows.maxOfOrNull {
        ChronoUnit.DAYS.between(it.startLocalDate, date).toInt() + 1
      } ?: 0
      val isVacationLayoff = maxVacationElapsedDays >= config.layoffThresholdDays

      val inLayoffIdle: Boolean
      if (hasQualifyingCommit) {
        if (consecutiveIdleDays >= config.layoffThresholdDays || isVacationLayoff) {
          layoffReentryStartDate = date
          for (muscle in MajorMuscleGroup.entries) {
            acute7d[muscle] = 0.0
          }
        } else if (layoffReentryStartDate != null &&
          ChronoUnit.DAYS.between(layoffReentryStartDate, date) >= config.layoffRampDays
        ) {
          layoffReentryStartDate = null
        }
        consecutiveIdleDays = 0
        for (muscle in dayInput!!.qualifyingMuscles) {
          coldStartSessions[muscle] = (coldStartSessions[muscle] ?: 0) + 1
        }
        inLayoffIdle = false
      } else {
        if (layoffReentryStartDate != null &&
          ChronoUnit.DAYS.between(layoffReentryStartDate, date) >= config.layoffRampDays
        ) {
          layoffReentryStartDate = null
        }
        when {
          isVacationLayoff -> {
            consecutiveIdleDays = max(consecutiveIdleDays + 1, maxVacationElapsedDays)
            inLayoffIdle = true
          }
          isVacationActive -> {
            inLayoffIdle = false
          }
          else -> {
            consecutiveIdleDays += 1
            inLayoffIdle = consecutiveIdleDays >= config.layoffThresholdDays
          }
        }
      }

      val isInLayoffRamp = layoffReentryStartDate != null
      val dailySystemicLoad = dayInput?.systemicLoad ?: 0.0
      val dailyXp = dayInput?.dailyXp ?: 0
      val commitCount = dayInput?.commitCount ?: 0

      for (muscle in MajorMuscleGroup.entries) {
        val dailyLoad = dayInput?.muscleLoads?.get(muscle)?.coerceAtLeast(0.0) ?: 0.0
        val isInjured = injuryWindows.any { muscle in it.targetMuscleIds }
        val isDeload = deloadWindows.any {
          it.targetMuscleIds.isEmpty() || muscle in it.targetMuscleIds
        }

        val effectiveMode = RecoveryAndWatermarkHelpers.resolveEffectiveMode(
          inLayoffIdle = inLayoffIdle,
          isVacationActive = isVacationActive,
          hasQualifyingCommit = hasQualifyingCommit,
          isInjured = isInjured,
          isDeload = isDeload,
        )

        val prevCap = capacity42d.getValue(muscle)
        val prevAcute = acute7d.getValue(muscle)

        val (nextCap, nextAcute) = when (effectiveMode) {
          EffectiveRecoveryMode.LAYOFF_REENTRY -> ((1.0 - alphaCap) * prevCap) to 0.0
          EffectiveRecoveryMode.VACATION -> prevCap to prevAcute
          EffectiveRecoveryMode.DELOAD -> {
            val updatedAcute = (1.0 - alphaAcute) * prevAcute + alphaAcute * (DAYS_PER_WEEK * dailyLoad)
            prevCap to updatedAcute
          }
          EffectiveRecoveryMode.INJURY, EffectiveRecoveryMode.NONE -> {
            val updatedCap = (1.0 - alphaCap) * prevCap + alphaCap * (DAYS_PER_WEEK * dailyLoad)
            val updatedAcute = (1.0 - alphaAcute) * prevAcute + alphaAcute * (DAYS_PER_WEEK * dailyLoad)
            updatedCap to updatedAcute
          }
        }

        capacity42d[muscle] = nextCap
        acute7d[muscle] = nextAcute

        val l1Error = RecoveryAndWatermarkHelpers.updateWatermarkForDay(
          muscle = muscle,
          dayInput = dayInput,
          watermarkMap = watermarkMap,
          driftDaysByMuscle = driftDaysByMuscle,
          config = config,
        )

        snapshots += DerivedDailySnapshot(
          localDate = date,
          muscleId = muscle,
          dailyLoad = dailyLoad,
          capacity42d = nextCap,
          acute7d = nextAcute,
          freshness = nextCap - nextAcute,
          neglectRatio = if (nextCap > 0.0) nextAcute / nextCap else 0.0,
          dailySystemicLoad = dailySystemicLoad,
          dailyXp = dailyXp,
          commitCount = commitCount,
          activeRecoveryMask = RecoveryAndWatermarkHelpers.computeRecoveryMask(effectiveMode, isInLayoffRamp),
          subRegionL1Error = l1Error,
          subRegionWatermark = watermarkMap[muscle] ?: 0.0,
        )
      }

      date = date.plusDays(1)
    }

    return DailyEwmaRollResult(
      snapshots = snapshots,
      finalState = DailyEwmaState(
        capacity42d = capacity42d,
        acute7d = acute7d,
        coldStartSessions = coldStartSessions,
        consecutiveIdleDays = consecutiveIdleDays,
        layoffReentryStartLocalDate = layoffReentryStartDate,
        subRegionWatermark = watermarkMap,
      ),
    )
  }
}

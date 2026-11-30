package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerFilter
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.BodyweightSummary
import me.fru1t.gitgood.core.contracts.workout.BodyweightWriteReceipt
import me.fru1t.gitgood.core.contracts.workout.LogBodyweightUseCase
import me.fru1t.gitgood.core.domain.analytics.AnalyticsSharedHelpers
import me.fru1t.gitgood.core.model.BodyweightEff
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Handles Quick Bodyweight Entry (`View 4`) saves, edits, deletes (reversing same-day `+20 XP`
 * when the last reading for a `localDate` is deleted), and `Bodyweight_eff` summary observation.
 */
class LogBodyweightUseCaseImpl @Inject constructor(
  private val bodyweightStore: BodyweightStore,
  private val ledgerStore: LedgerStore,
  private val preferencesStore: PreferencesStore,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
) : LogBodyweightUseCase {

  private val config: XpEconomyConfig = XpEconomyConfig.Default
  private val summaryTick = MutableStateFlow(0L)

  override suspend fun save(
    recordId: String?,
    rawValue: Double,
    unit: WeightUnit,
    localDate: LocalDate,
  ): AppResult<BodyweightWriteReceipt> {
    if (!rawValue.isFinite() || rawValue <= 0.0) {
      return AppResult.Err(
        AppError.ValidationError("rawValue", "Bodyweight must be greater than 0."),
      )
    }
    val today = clockProvider.currentLocalDate()
    if (localDate.isAfter(today)) {
      return AppResult.Err(
        AppError.ValidationError("localDate", "Bodyweight date cannot be in the future."),
      )
    }

    return transactionRunner.inTransaction {
      val nowUtc = clockProvider.nowUtcMillis()
      val existing = if (recordId != null) {
        AnalyticsSharedHelpers.loadAllBodyweightRecords(bodyweightStore)
          .firstOrNull { it.id == recordId }
      } else {
        null
      }

      val resolvedId = recordId ?: "bw_${localDate}_${nowUtc}_${UUID.randomUUID().toString().take(8)}"
      val record = BodyweightRecord(
        id = resolvedId,
        timestampUtc = existing?.timestampUtc ?: nowUtc,
        createdAtUtc = existing?.createdAtUtc ?: nowUtc,
        utcOffsetMinutes = clockProvider.currentUtcOffsetMinutes(),
        ianaZoneId = clockProvider.currentZoneId(),
        localDate = localDate,
        rawValue = rawValue,
        unit = unit,
      )
      bodyweightStore.upsertRecord(record)

      if (existing != null && existing.localDate != localDate) {
        reverseCheckinXpIfEmpty(existing.localDate, today, nowUtc)
      }

      val currentSeason = SeasonId.fromLocalDate(today)
      var awardedXp = 0
      if (localDate == today && !bodyweightStore.hasTodayCheckinLedger(localDate)) {
        val targetSeason = SeasonId.fromLocalDate(localDate)
        ledgerStore.appendEntries(
          listOf(
            LedgerEntry(
              id = "xp_bw_${localDate}_${nowUtc}_${UUID.randomUUID().toString().take(6)}",
              localDate = localDate,
              createdAtUtc = nowUtc,
              seasonId = targetSeason,
              countsTowardSeasonal = targetSeason == currentSeason,
              sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN,
              bucket = XpBucket.B,
              xpDelta = config.bodyweightCheckinXp,
              muscleId = null,
              description = "Bodyweight check-in",
            ),
          ),
        )
        awardedXp = config.bodyweightCheckinXp
      }

      val allRecords = AnalyticsSharedHelpers.loadAllBodyweightRecords(bodyweightStore)
      val bwEffKg = BodyweightEff.compute(today, allRecords)?.bwEffKg
        ?: SiConversions.weightToKg(rawValue, unit)

      summaryTick.value += 1
      AppResult.Ok(
        BodyweightWriteReceipt(
          record = record,
          awardedCheckinXp = awardedXp,
          updatedBwEffKg = bwEffKg,
        ),
      )
    }
  }

  override suspend fun delete(recordId: String): AppResult<Unit> =
    transactionRunner.inTransaction {
      val existing = AnalyticsSharedHelpers.loadAllBodyweightRecords(bodyweightStore)
        .firstOrNull { it.id == recordId }
        ?: return@inTransaction AppResult.Err(AppError.NotFound("BodyweightRecord", recordId))

      bodyweightStore.deleteRecord(recordId)
      reverseCheckinXpIfEmpty(
        localDate = existing.localDate,
        today = clockProvider.currentLocalDate(),
        nowUtc = clockProvider.nowUtcMillis(),
      )
      summaryTick.value += 1
      AppResult.Ok(Unit)
    }

  override fun observeSummary(): Flow<BodyweightSummary> = combine(
    bodyweightStore.observeLatest(),
    preferencesStore.observePreferences(),
    summaryTick,
  ) { _, prefs, _ ->
    AnalyticsSharedHelpers.loadBodyweightSummary(
      bodyweightStore = bodyweightStore,
      today = clockProvider.currentLocalDate(),
      unitSystem = prefs.unitSystem,
    )
  }

  private suspend fun reverseCheckinXpIfEmpty(
    localDate: LocalDate,
    today: LocalDate,
    nowUtc: Long,
  ) {
    val remainingOnDate = bodyweightStore.getRecordsInWindow(localDate, localDate)
    if (remainingOnDate.isNotEmpty()) return

    val netCheckinXp = AnalyticsSharedHelpers.loadAllLedgerEntries(
      ledgerStore = ledgerStore,
      filter = LedgerFilter(sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN),
    ).filter { it.localDate == localDate }.sumOf { it.xpDelta }

    if (netCheckinXp <= 0) return

    val targetSeason = SeasonId.fromLocalDate(localDate)
    val currentSeason = SeasonId.fromLocalDate(today)
    ledgerStore.appendEntries(
      listOf(
        LedgerEntry(
          id = "xp_bw_rev_${localDate}_${nowUtc}_${UUID.randomUUID().toString().take(6)}",
          localDate = localDate,
          createdAtUtc = nowUtc,
          seasonId = targetSeason,
          countsTowardSeasonal = targetSeason == currentSeason,
          sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN,
          bucket = XpBucket.B,
          xpDelta = -netCheckinXp,
          muscleId = null,
          description = "Bodyweight check-in reversed",
        ),
      ),
    )
  }
}

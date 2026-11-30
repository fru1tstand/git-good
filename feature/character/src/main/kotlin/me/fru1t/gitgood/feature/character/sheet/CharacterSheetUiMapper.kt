package me.fru1t.gitgood.feature.character.sheet

import java.util.Locale
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.character.AthleteHeroSummary
import me.fru1t.gitgood.core.contracts.character.CharacterSheetState
import me.fru1t.gitgood.core.contracts.character.LocalizedAchievementItem
import me.fru1t.gitgood.core.contracts.character.MuscleSkillCard
import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindSummary
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.model.AchievementCadence
import me.fru1t.gitgood.core.model.BodyweightEffSource
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.ui.UnitFormatters

internal data class PagedSlice<T>(
  val items: List<T> = emptyList(),
  val nextCursor: PageCursor? = null,
  val hasMore: Boolean = false,
  val isLoading: Boolean = false,
  val errorMessage: String? = null,
)

internal object CharacterSheetUiMapper {

  fun mapContent(
    sheet: CharacterSheetState,
    unitSystem: UnitSystem,
    bodyweight: PagedSlice<BodyweightRecord>,
    achievementFilter: AchievementFilter,
    ledgerBucketFilter: LedgerBucketFilter,
    ledgerSourceFilter: LedgerSourceType?,
    ledger: PagedSlice<LedgerEntry>,
    deletedCommitIds: Set<String>,
  ): CharacterSheetContent {
    val allAchievements = sheet.achievements.map { mapAchievement(it, unitSystem) }
    val filteredAchievements = when (achievementFilter) {
      AchievementFilter.ALL -> allAchievements
      AchievementFilter.UNLOCKED -> allAchievements.filter { it.isUnlocked }
      AchievementFilter.LOCKED -> allAchievements.filter { !it.isUnlocked }
      AchievementFilter.ONE_OFF -> allAchievements.filter { it.cadence == AchievementCadence.ONE_OFF }
      AchievementFilter.RECURRING -> allAchievements.filter { it.cadence == AchievementCadence.RECURRING }
    }
    val bwEffLabel = sheet.bodyweightSummary.bwEffKg?.let { kg ->
      UnitFormatters.formatWeight(kg = kg, unitSystem = unitSystem, decimals = 1)
    }
    return CharacterSheetContent(
      athleteHero = mapHero(sheet.athleteHero, sheet.muscleSkillGrid),
      muscleSkillGrid = sheet.muscleSkillGrid.map(::mapMuscleCard),
      bodyweightEffLabel = bwEffLabel,
      bodyweightEffSourceLabel = formatBodyweightSource(sheet.bodyweightSummary.bwEffSource),
      todayCheckinLogged = sheet.bodyweightSummary.todayCheckinLogged,
      bodyweightItems = bodyweight.items.map { mapBodyweightRow(it, unitSystem) },
      bodyweightHasMore = bodyweight.hasMore,
      bodyweightLoadingMore = bodyweight.isLoading,
      bodyweightError = bodyweight.errorMessage,
      achievementFilter = achievementFilter,
      achievements = filteredAchievements,
      ledgerBucketFilter = ledgerBucketFilter,
      ledgerSourceFilter = ledgerSourceFilter,
      ledgerItems = ledger.items.map { entry -> mapLedgerEntry(entry, deletedCommitIds) },
      ledgerHasMore = ledger.hasMore,
      ledgerLoadingMore = ledger.isLoading,
      ledgerError = ledger.errorMessage,
      archivedRewinds = sheet.archivedRewinds.map(::mapRewindSummary),
      emptyRewindsMessage = "Your first Quarterly Rewind unlocks at the end of ${sheet.athleteHero.currentSeasonId.value}",
    )
  }

  fun mapHero(
    hero: AthleteHeroSummary,
    muscleGrid: List<MuscleSkillCard>,
  ): AthleteHeroUi {
    val seasonalTotal = (hero.seasonalXp + hero.seasonalXpToNext).coerceAtLeast(1)
    val lifetimeTotal = (hero.lifetimeXp + hero.lifetimeXpToNext).coerceAtLeast(1)
    val maxSeasonalMuscle = muscleGrid.maxOfOrNull { it.seasonalLevel } ?: 1
    val maxLifetimeMuscle = muscleGrid.maxOfOrNull { it.lifetimeLevel } ?: 1
    val wellRoundedPct = (hero.wellRoundedBonus * 100.0).roundToInt()
    val momentumPct = (hero.overloadMomentumBonus * 100.0).roundToInt()
    val staminaPct = (hero.cardioStaminaFill * 100.0).roundToInt().coerceIn(0, 100)

    return AthleteHeroUi(
      currentSeasonId = hero.currentSeasonId,
      seasonalLevel = hero.seasonalLevel,
      seasonalXpLabel = "${hero.seasonalXp} / $seasonalTotal XP (${hero.seasonalXpToNext} to next)",
      seasonalProgressFraction = (hero.seasonalXp.toFloat() / seasonalTotal.toFloat()).coerceIn(0f, 1f),
      lifetimeLevel = hero.lifetimeLevel,
      lifetimeXpLabel = "${hero.lifetimeXp} / $lifetimeTotal XP (${hero.lifetimeXpToNext} to next)",
      lifetimeProgressFraction = (hero.lifetimeXp.toFloat() / lifetimeTotal.toFloat()).coerceIn(0f, 1f),
      strengthTrackSummary = "Top Muscle Lv. $maxSeasonalMuscle (Season) / Lv. $maxLifetimeMuscle (Lifetime)",
      consistencyTrackSummary = "Cardio Stamina $staminaPct% | Streak ${hero.effectiveStreakDisplay.roundToInt()}d",
      streakLabel = "${hero.effectiveStreakDisplay.roundToInt()}d (${hero.streakStatus.name})",
      streakStatus = hero.streakStatus,
      freeRestLabel = "Free Rest: ${hero.freeRestRemaining} / ${hero.freeRestAllowed}",
      multiplierLabel = String.format(
        Locale.US,
        "Multiplier %.2fx (Well-Rounded +%d%%, Overload +%d%%)",
        hero.combinedMultiplier,
        wellRoundedPct,
        momentumPct,
      ),
      cardioStaminaLabel = "Cardio Stamina: $staminaPct%",
    )
  }

  fun mapMuscleCard(card: MuscleSkillCard): MuscleSkillUi = MuscleSkillUi(
    muscleId = card.muscleId,
    label = formatEnumLabel(card.muscleId.name),
    seasonalLevel = card.seasonalLevel,
    seasonalXpLabel = "${card.seasonalXp} (+${card.seasonalXpToNext} next)",
    lifetimeLevel = card.lifetimeLevel,
    lifetimeXpLabel = "${card.lifetimeXp} (+${card.lifetimeXpToNext} next)",
    capacityLabel = String.format(Locale.US, "42d Cap: %.1f", card.capacity42d),
    freshnessLabel = "Freshness: ${(card.freshness * 100.0).roundToInt()}%",
    neglectState = card.neglectState,
    isColdStart = card.isColdStart,
    isInjuryFlagged = card.isInjuryFlagged,
    activeThresholdMet = card.activeThresholdMet,
  )

  fun mapBodyweightRow(
    record: BodyweightRecord,
    unitSystem: UnitSystem,
  ): BodyweightRowUi {
    val kg = when (record.unit) {
      WeightUnit.KG -> record.rawValue
      WeightUnit.LB -> SiConversions.lbToKg(record.rawValue)
    }
    return BodyweightRowUi(
      id = record.id,
      localDate = record.localDate,
      dateLabel = record.localDate.toString(),
      valueLabel = UnitFormatters.formatWeight(kg = kg, unitSystem = unitSystem, decimals = 1),
    )
  }

  fun formatBodyweightSource(source: BodyweightEffSource?): String? = when (source) {
    BodyweightEffSource.TRAILING_7D_AVERAGE -> "7d Moving Average"
    BodyweightEffSource.MOST_RECENT_FALLBACK -> "Last Reading"
    null -> null
  }

  fun mapAchievement(
    item: LocalizedAchievementItem,
    unitSystem: UnitSystem,
  ): AchievementRowUi = AchievementRowUi(
    id = item.definition.id,
    title = item.definition.title,
    description = UnitFormatters.formatAchievementDescription(item.definition, unitSystem),
    progressLabel = UnitFormatters.formatAchievementProgress(
      progress = item.progress,
      definition = item.definition,
      unitSystem = unitSystem,
    ),
    progressFraction = item.progressFraction.toFloat().coerceIn(0f, 1f),
    cadence = item.definition.cadence,
    isUnlocked = item.progress.completionCount > 0,
    completionCount = item.progress.completionCount,
    xpReward = item.definition.xpReward,
  )

  fun mapLedgerEntry(
    entry: LedgerEntry,
    deletedCommitIds: Set<String>,
  ): LedgerRowUi {
    val commitId = entry.commitId
    val isDeleted = commitId != null && commitId in deletedCommitIds
    val sign = if (entry.xpDelta >= 0) "+" else ""
    return LedgerRowUi(
      id = entry.id,
      dateLabel = entry.localDate.toString(),
      sourceLabel = formatSourceType(entry.sourceType),
      bucketLabel = if (entry.bucket == XpBucket.A) "Bucket A" else "Bucket B",
      xpDeltaLabel = "$sign${entry.xpDelta} XP",
      muscleLabel = entry.muscleId?.let { formatEnumLabel(it.name) },
      description = if (isDeleted) "Deleted Workout (Audit Retained)" else entry.description,
      commitId = commitId,
      isCommitDeleted = isDeleted,
      isClickableCommit = commitId != null && !isDeleted,
    )
  }

  fun mapRewindSummary(summary: QuarterlyRewindSummary): QuarterlyRewindRowUi =
    QuarterlyRewindRowUi(
      seasonId = summary.seasonId,
      dateRangeLabel = "${summary.startLocalDate} to ${summary.endLocalDate}",
      summaryLabel = "Lv. ${summary.finalSeasonalAthleteLevel} • ${summary.totalCommits} commits",
      viewed = summary.viewed,
    )

  fun formatSourceType(sourceType: LedgerSourceType): String = when (sourceType) {
    LedgerSourceType.COMMIT -> "Commit"
    LedgerSourceType.AMEND_DELTA -> "Amend"
    LedgerSourceType.BODYWEIGHT_CHECKIN -> "Bodyweight"
    LedgerSourceType.WEEKLY_CLOSE -> "Weekly Close"
    LedgerSourceType.ACHIEVEMENT -> "Achievement"
  }

  private fun formatEnumLabel(enumName: String): String =
    enumName.split('_').joinToString(" ") { part ->
      part.lowercase(Locale.US).replaceFirstChar { ch -> ch.titlecase(Locale.US) }
    }
}

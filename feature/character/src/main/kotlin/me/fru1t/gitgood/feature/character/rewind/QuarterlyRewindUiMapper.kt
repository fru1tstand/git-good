package me.fru1t.gitgood.feature.character.rewind

import java.util.Locale
import me.fru1t.gitgood.core.model.AchievementCatalog
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters

internal object QuarterlyRewindUiMapper {

  fun map(
    snapshot: QuarterlyRewindSnapshot,
    unitSystem: UnitSystem,
  ): QuarterlyRewindContent {
    val muscleLevels = MajorMuscleGroup.entries.map { muscle ->
      RewindMuscleLevelUi(
        muscleId = muscle,
        label = formatLabel(muscle.name),
        finalSeasonalLevel = snapshot.muscleFinalLevels[muscle] ?: 1,
      )
    }

    val nonagonShares = snapshot.highlights.nonagonShares.entries
      .sortedByDescending { it.value }
      .map { (muscle, share) ->
        RewindShareUi(
          label = formatLabel(muscle.name),
          percentLabel = formatPercent(share),
        )
      }

    val subRegionShares = snapshot.highlights.subRegionShares.entries
      .sortedByDescending { it.value }
      .map { (subRegion, share) ->
        RewindShareUi(
          label = formatLabel(subRegion.name),
          percentLabel = formatPercent(share),
        )
      }

    return QuarterlyRewindContent(
      seasonId = snapshot.seasonId,
      dateRangeLabel = "${snapshot.startLocalDate} to ${snapshot.endLocalDate}",
      finalSeasonalAthleteLevel = snapshot.finalSeasonalAthleteLevel,
      totalSeasonalXp = snapshot.totalSeasonalXp,
      muscleLevels = muscleLevels,
      totalCommits = snapshot.totalCommits,
      totalWorkingSets = snapshot.totalWorkingSets,
      tonnageLabel = UnitFormatters.formatCompactMass(snapshot.totalEffectiveTonnageSi, unitSystem),
      cardioDistanceLabel = UnitFormatters.formatDistance(
        meters = snapshot.totalCardioDistanceSi,
        unitSystem = unitSystem,
        decimals = 1,
      ),
      longestStreakLabel = String.format(Locale.US, "%.0f d", snapshot.longestEffectiveStreak),
      completedBranchCyclesCount = snapshot.completedBranchCyclesCount,
      topPrs = snapshot.highlights.topPrs,
      capacityHighLabels = snapshot.highlights.capacityHighMuscles.map { formatLabel(it.name) },
      nonagonShareItems = nonagonShares,
      subRegionShareItems = subRegionShares,
      unlockedAchievementTitles = snapshot.highlights.unlockedAchievements.map { id ->
        AchievementCatalog.byId(id).title
      },
    )
  }

  private fun formatPercent(share: Double): String =
    String.format(Locale.US, "%.0f%%", share * 100.0)

  private fun formatLabel(enumName: String): String =
    enumName.split('_').joinToString(" ") { part ->
      part.lowercase(Locale.US).replaceFirstChar { ch -> ch.titlecase(Locale.US) }
    }
}

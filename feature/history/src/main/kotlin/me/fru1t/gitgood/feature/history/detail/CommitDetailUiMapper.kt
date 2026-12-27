package me.fru1t.gitgood.feature.history.detail

import java.math.BigDecimal
import java.util.Locale
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.displayName

/** Pure domain-to-UI mapping helpers for `View 22` (`CommitDetailScreen`). */
internal object CommitDetailUiMapper {

  fun mapToReadContent(
    aggregate: CommitAggregate,
    ledgerEntries: List<LedgerEntry>,
    branchNames: Map<String, String>,
    templateNames: Map<String, String>,
    unitSystem: UnitSystem,
    currentSeasonId: SeasonId,
    exercisesById: Map<String, ExerciseWithActiveVersion> = emptyMap(),
  ): CommitDetailContent {
    val commit = aggregate.commit
    val isClosedSeason = commit.seasonId != currentSeasonId
    val totalElapsedMs = aggregate.segments.sumOf { it.segment.elapsedDurationMs }
    val totalXp = ledgerEntries.sumOf { it.xpDelta }
    val totalSegments = aggregate.segments.size

    val segmentUis = aggregate.segments.mapIndexed { idx, segAgg ->
      mapSegment(
        segAgg = segAgg,
        segmentNumber = idx + 1,
        totalSegments = totalSegments,
        branchNames = branchNames,
        templateNames = templateNames,
        unitSystem = unitSystem,
        exercisesById = exercisesById,
      )
    }

    val ledgerUis = ledgerEntries.map { entry ->
      LedgerEntryUi(
        id = entry.id,
        description = entry.description,
        signedXpLabel = formatSignedXp(entry.xpDelta),
        countsTowardSeasonal = entry.countsTowardSeasonal,
      )
    }

    return CommitDetailContent(
      commitId = commit.id,
      localDate = commit.localDate,
      localDateLabel = commit.localDate.toString(),
      zoneLabel = formatZoneLabel(commit.ianaZoneId, commit.utcOffsetMinutes),
      seasonIdLabel = commit.seasonId.value,
      isClosedSeason = isClosedSeason,
      totalDurationLabel = UnitFormatters.formatDurationMs(totalElapsedMs),
      totalXpLabel = formatSignedXp(totalXp),
      commitNote = commit.note,
      segments = segmentUis,
      ledgerEntries = ledgerUis,
      netXpSummaries = buildNetXpSummaries(ledgerEntries),
      unitSystem = unitSystem,
    )
  }

  private fun buildNetXpSummaries(entries: List<LedgerEntry>): List<NetXpSummaryRow> {
    if (entries.isEmpty()) return emptyList()
    val grouped = entries.groupBy { it.bucket to it.muscleId }
    val muscleRows = grouped.entries
      .filter { (key, _) -> key.first == XpBucket.A && key.second != null }
      .mapNotNull { (key, list) ->
        val muscle = key.second ?: return@mapNotNull null
        val net = list.sumOf { it.xpDelta }
        NetXpSummaryRow(
          key = "a_${muscle.name}",
          label = "${muscle.displayName} XP",
          muscleId = muscle,
          netXp = net,
          signedXpLabel = formatSignedXp(net),
          isBucketB = false,
        )
      }
      .sortedWith(compareByDescending<NetXpSummaryRow> { it.netXp }.thenBy { it.muscleId?.ordinal ?: 0 })

    val generalBucketARows = grouped[XpBucket.A to null]?.let { list ->
      val net = list.sumOf { it.xpDelta }
      listOf(
        NetXpSummaryRow(
          key = "a_general",
          label = "Base Stimulus XP",
          netXp = net,
          signedXpLabel = formatSignedXp(net),
          isBucketB = false,
        ),
      )
    }.orEmpty()

    val bucketBRow = entries.filter { it.bucket == XpBucket.B }.takeIf { it.isNotEmpty() }?.let { list ->
      val net = list.sumOf { it.xpDelta }
      listOf(
        NetXpSummaryRow(
          key = "b_bonuses",
          label = "Session & Consistency Bonuses",
          netXp = net,
          signedXpLabel = formatSignedXp(net),
          isBucketB = true,
        ),
      )
    }.orEmpty()

    return muscleRows + generalBucketARows + bucketBRow
  }

  private fun mapSegment(
    segAgg: CommitSegmentAggregate,
    segmentNumber: Int,
    totalSegments: Int,
    branchNames: Map<String, String>,
    templateNames: Map<String, String>,
    unitSystem: UnitSystem,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): CommitSegmentDisplayUi {
    val seg = segAgg.segment
    val positiveLoads = seg.frozenLoads?.muscleLoads.orEmpty().filter { it.sessionLoad > 0.0 }
    val muscleLoadLabels = positiveLoads.map { load ->
      val highSuffix = if (load.isCapacityHigh) " (Cap High)" else ""
      "${load.muscleId.displayName}: ${String.format(Locale.US, "%.1f", load.sessionLoad)}$highSuffix"
    }
    val sysLoad = seg.frozenLoads?.systemicLoad?.takeIf { it > 0.0 }?.let {
      String.format(Locale.US, "%.1f", it)
    }

    val sectionUis = segAgg.sections.map { secAgg ->
      CommitSectionDisplayUi(
        sectionId = secAgg.section.id,
        isSupersetGroup = secAgg.section.isSupersetGroup,
        exercises = secAgg.exercises.map { exAgg ->
          val ex = exAgg.exercise
          val exDetail = exercisesById[ex.exerciseId]
          val primaryMuscles = exDetail?.activeVersion?.majorSubregionRatios
            ?.primaryMuscles()
            ?.toList()
            .orEmpty()
          val stationPresetName = exAgg.sets.firstOrNull()
            ?.stationSnapshot
            ?.presetName
            ?.takeIf { it.isNotBlank() }
          CommitExerciseDisplayUi(
            commitExerciseId = ex.id,
            exerciseId = ex.exerciseId,
            displayName = ex.customSectionTitle?.takeIf { it.isNotBlank() }
              ?: ex.canonicalNameSnapshot,
            rirFeedback = ex.rirFeedback,
            isCutShort = ex.isCutShort,
            wasSwapped = ex.wasSwapped,
            restSecondsUsed = ex.restSecondsUsed,
            sets = exAgg.sets.mapIndexed { setIdx, set ->
              CommitDetailSetMapper.mapSet(set, setIdx + 1, unitSystem, exDetail)
            },
            primaryMuscles = primaryMuscles,
            stationPresetName = stationPresetName,
          )
        },
      )
    }

    return CommitSegmentDisplayUi(
      segmentId = seg.id,
      segmentNumber = segmentNumber,
      totalSegments = totalSegments,
      originType = seg.originType,
      templateName = seg.workoutTemplateId?.let { templateNames[it] },
      branchName = seg.branchId?.let { branchNames[it] },
      effortSlider = seg.effortSlider,
      sentiment = seg.overallSentiment,
      debriefNote = seg.debriefNote,
      durationLabel = UnitFormatters.formatDurationMs(seg.elapsedDurationMs),
      templateCompletionStatus = seg.templateCompletionStatus,
      finalizationStatus = seg.finalizationStatus,
      lootboxOpened = seg.lootboxOpened,
      muscleLoadLabels = muscleLoadLabels,
      systemicLoadLabel = sysLoad,
      sections = sectionUis,
      muscleLoads = positiveLoads,
    )
  }

  fun buildAmendDraft(
    aggregate: CommitAggregate,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): AmendDraftState = buildCommitAmendDraft(aggregate, exercisesById)

  fun buildAttributeTags(attributes: SetAttributes): List<String> =
    CommitDetailSetMapper.buildAttributeTags(attributes)

  fun formatSignedXp(xp: Int): String = if (xp >= 0) "+$xp XP" else "$xp XP"

  fun formatCleanDecimal(value: Double): String {
    if (!value.isFinite()) return "0"
    val bd = BigDecimal.valueOf(value).stripTrailingZeros()
    return if (bd.compareTo(BigDecimal.ZERO) == 0) "0" else bd.toPlainString()
  }

  private fun formatZoneLabel(zoneId: String, offsetMinutes: Int): String {
    val sign = if (offsetMinutes >= 0) "+" else "-"
    val absMin = kotlin.math.abs(offsetMinutes)
    val hours = absMin / 60
    val mins = absMin % 60
    val offsetStr = if (mins == 0) "UTC$sign$hours" else "UTC$sign$hours:%02d".format(mins)
    return "$zoneId ($offsetStr)"
  }
}

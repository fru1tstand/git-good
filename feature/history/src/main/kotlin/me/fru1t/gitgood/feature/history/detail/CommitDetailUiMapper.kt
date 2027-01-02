package me.fru1t.gitgood.feature.history.detail

import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.MuscleSetCount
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

    val (headerTitleLabel, amendHeaderTitleLabel) = formatCommitHeaderTitles(aggregate)

    return CommitDetailContent(
      commitId = commit.id,
      localDate = commit.localDate,
      localDateLabel = commit.localDate.toString(),
      headerTitleLabel = headerTitleLabel,
      amendHeaderTitleLabel = amendHeaderTitleLabel,
      zoneLabel = formatZoneLabel(commit.ianaZoneId, commit.utcOffsetMinutes),
      seasonIdLabel = commit.seasonId.value,
      isClosedSeason = isClosedSeason,
      totalDurationLabel = UnitFormatters.formatDurationMs(totalElapsedMs),
      totalXpLabel = formatSignedXp(totalXp),
      commitNote = commit.note,
      segments = segmentUis,
      ledgerEntries = ledgerUis,
      netXpSummaries = buildCommitNetXpSummaries(ledgerEntries),
      hasAmendDeltas = ledgerEntries.any { it.sourceType == LedgerSourceType.AMEND_DELTA },
      hasLifetimeOnlyEntries = ledgerEntries.any { !it.countsTowardSeasonal },
      unitSystem = unitSystem,
    )
  }

  private fun formatCommitHeaderTitles(aggregate: CommitAggregate): Pair<String, String> {
    val commit = aggregate.commit
    val dateFmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
    val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    val zoneId = runCatching { ZoneId.of(commit.ianaZoneId) }
      .getOrElse { ZoneOffset.ofTotalSeconds(commit.utcOffsetMinutes * 60) }
    val zoned = Instant.ofEpochMilli(commit.timestampUtc).atZone(zoneId)
    val firstSegment = aggregate.segments.firstOrNull()?.segment
    val isSyntheticNoon = firstSegment != null &&
      (firstSegment.originType == OriginType.RETRO || firstSegment.originType == OriginType.IMPORT) &&
      zoned.hour == 12 &&
      zoned.minute == 0 &&
      zoned.second == 0 &&
      firstSegment.elapsedDurationMs == 0L
    val formattedDate = dateFmt.format(commit.localDate)
    val headerTitle = if (isSyntheticNoon) formattedDate else "$formattedDate @ ${timeFmt.format(zoned)}"
    return headerTitle to "Amend · $formattedDate"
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

    val workingCountsByMuscle = mutableMapOf<MajorMuscleGroup, Int>()
    val prMuscles = mutableSetOf<MajorMuscleGroup>()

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
          val primaryMuscle = exDetail?.activeVersion?.majorSubregionRatios?.primaryMuscleOrNull()
            ?: exDetail?.activeVersion?.majorSubregionRatios?.majorWeights?.maxByOrNull { it.value }?.key
            ?: exDetail?.family?.primaryMuscle
          if (primaryMuscle != null) {
            val workingSetCount = exAgg.sets.count { it.attributes.isWorkingSet }
            if (workingSetCount > 0) {
              workingCountsByMuscle[primaryMuscle] =
                (workingCountsByMuscle[primaryMuscle] ?: 0) + workingSetCount
            }
            if (exAgg.sets.any { it.prFlags.hasAnyPr }) {
              prMuscles += primaryMuscle
            }
          }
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

    val muscleSetCounts = workingCountsByMuscle.entries
      .filter { it.value > 0 }
      .sortedWith(compareByDescending<Map.Entry<MajorMuscleGroup, Int>> { it.value }.thenBy { it.key.ordinal })
      .map { (muscle, count) -> MuscleSetCount(muscle = muscle, setCount = count) }
    val peakMuscles = positiveLoads
      .filter { it.isCapacityHigh }
      .mapTo(mutableSetOf()) { it.muscleId }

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
      muscleSetCounts = muscleSetCounts,
      prMuscles = prMuscles,
      peakMuscles = peakMuscles,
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

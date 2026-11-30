package me.fru1t.gitgood.feature.history.detail

import java.math.BigDecimal
import java.util.Locale
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters

/** Pure domain-to-UI mapping helpers for `View 22` (`CommitDetailScreen`). */
internal object CommitDetailUiMapper {

  fun mapToReadContent(
    aggregate: CommitAggregate,
    ledgerEntries: List<LedgerEntry>,
    branchNames: Map<String, String>,
    templateNames: Map<String, String>,
    unitSystem: UnitSystem,
    currentSeasonId: SeasonId,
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
      hasPendingLootbox = aggregate.segments.any {
        it.segment.finalizationStatus == FinalizationStatus.FINALIZED && !it.segment.lootboxOpened
      },
      segments = segmentUis,
      ledgerEntries = ledgerUis,
      unitSystem = unitSystem,
    )
  }

  private fun mapSegment(
    segAgg: CommitSegmentAggregate,
    segmentNumber: Int,
    totalSegments: Int,
    branchNames: Map<String, String>,
    templateNames: Map<String, String>,
    unitSystem: UnitSystem,
  ): CommitSegmentDisplayUi {
    val seg = segAgg.segment
    val muscleLoads = seg.frozenLoads?.muscleLoads.orEmpty()
      .filter { it.sessionLoad > 0.0 }
      .map { load ->
        val name = load.muscleId.name.lowercase().replaceFirstChar { it.uppercaseChar() }
        val highSuffix = if (load.isCapacityHigh) " (Cap High)" else ""
        "$name: ${String.format(Locale.US, "%.1f", load.sessionLoad)}$highSuffix"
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
          CommitExerciseDisplayUi(
            commitExerciseId = ex.id,
            exerciseId = ex.exerciseId,
            displayName = ex.customSectionTitle?.takeIf { it.isNotBlank() }
              ?: ex.canonicalNameSnapshot,
            rirFeedback = ex.rirFeedback,
            isCutShort = ex.isCutShort,
            wasSwapped = ex.wasSwapped,
            restSecondsUsed = ex.restSecondsUsed,
            sets = exAgg.sets.mapIndexed { setIdx, set -> mapSet(set, setIdx + 1, unitSystem) },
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
      muscleLoadLabels = muscleLoads,
      systemicLoadLabel = sysLoad,
      sections = sectionUis,
    )
  }

  private fun mapSet(
    set: CommitSet,
    setNumber: Int,
    unitSystem: UnitSystem,
  ): CommitSetDisplayUi {
    val rawLabel = UnitFormatters.formatInputValue(set.rawAnchor, set.stationSnapshot.inputUnit)
    val effectiveLabel = UnitFormatters.formatWeight(set.effectiveLoadSi, unitSystem)
    val reactiveLabel = if (set.isUnilateralSplit &&
      set.actualReactiveLeft != null &&
      set.actualReactiveRight != null
    ) {
      "L ${set.actualReactiveLeft} / R ${set.actualReactiveRight}"
    } else {
      "${set.rawReactive}"
    }
    return CommitSetDisplayUi(
      setId = set.id,
      setNumber = setNumber,
      rawLabel = rawLabel,
      effectiveLoadLabel = effectiveLabel,
      reactiveLabel = reactiveLabel,
      attributeTags = buildAttributeTags(set.attributes),
      prTypes = set.prFlags.types,
      stimulusLabel = String.format(Locale.US, "%.1f", set.setStimulus),
      note = set.note,
    )
  }

  fun buildAmendDraft(
    aggregate: CommitAggregate,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): AmendDraftState {
    return AmendDraftState(
      commitNote = aggregate.commit.note.orEmpty(),
      segments = aggregate.segments.mapIndexed { segIdx, segAgg ->
        val seg = segAgg.segment
        AmendSegmentEditUi(
          segmentId = seg.id,
          segmentNumber = segIdx + 1,
          overallSentiment = seg.overallSentiment,
          debriefNote = seg.debriefNote.orEmpty(),
          sections = segAgg.sections.map { secAgg ->
            AmendSectionEditUi(
              localKey = secAgg.section.id,
              existingSectionId = secAgg.section.id,
              isSupersetGroup = secAgg.section.isSupersetGroup,
              exercises = secAgg.exercises.map { exAgg ->
                val ex = exAgg.exercise
                val isBwRel = exercisesById[ex.exerciseId]?.exercise?.isBodyweightRelative ?: false
                AmendExerciseEditUi(
                  localKey = ex.id,
                  existingCommitExerciseId = ex.id,
                  exerciseId = ex.exerciseId,
                  exerciseVersionId = ex.exerciseVersionId,
                  canonicalName = ex.canonicalNameSnapshot,
                  customSectionTitle = ex.customSectionTitle,
                  restSecondsUsed = ex.restSecondsUsed,
                  rirFeedback = ex.rirFeedback,
                  isCutShort = ex.isCutShort,
                  wasSwapped = ex.wasSwapped,
                  isBodyweightRelative = isBwRel,
                  sets = exAgg.sets.map { set ->
                    AmendSetEditUi(
                      localKey = set.id,
                      existingSetId = set.id,
                      exerciseVersionId = set.exerciseVersionId,
                      pinnedTupleKey = set.pinnedTupleKey,
                      pinnedValues = set.pinnedValues,
                      rawAnchorText = formatCleanDecimal(set.rawAnchor),
                      rawReactiveText = set.rawReactive.toString(),
                      isUnilateralSplit = set.isUnilateralSplit,
                      leftText = set.actualReactiveLeft?.toString().orEmpty(),
                      rightText = set.actualReactiveRight?.toString().orEmpty(),
                      stationSnapshot = set.stationSnapshot,
                      attributes = set.attributes,
                      note = set.note.orEmpty(),
                      completedAtUtc = set.completedAtUtc,
                    )
                  },
                )
              },
            )
          },
        )
      },
    )
  }

  fun buildAttributeTags(attributes: SetAttributes): List<String> = buildList {
    if (attributes.warmup) add("W")
    if (attributes.dropSet) add("D")
    if (attributes.failure) add("F")
    if (attributes.finisher) add("FIN")
    if (attributes.restPause) add("RP")
  }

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

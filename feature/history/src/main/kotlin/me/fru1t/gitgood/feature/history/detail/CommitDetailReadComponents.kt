package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Read-only display of all [CommitSegmentDisplayUi]s, frozen loads, ledger entries, and actions. */
@Composable
internal fun CommitDetailReadBody(
  content: CommitDetailContent,
  onEvent: (CommitDetailUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("commit_detail_read_body"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    CommitMetadataCard(content = content)
    CommitReadActionsCard(content = content, onEvent = onEvent)

    content.segments.forEach { segment ->
      CommitSegmentReadCard(
        segment = segment,
        onReplaySegment = { onEvent(CommitDetailUiEvent.ReplayDebriefClicked(segment.segmentId)) },
      )
    }

    if (content.ledgerEntries.isNotEmpty()) {
      LedgerEntriesCard(entries = content.ledgerEntries)
    }
  }
}

@Composable
private fun CommitMetadataCard(content: CommitDetailContent) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("commit_detail_metadata_card"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = "${content.localDateLabel} · ${content.zoneLabel}",
        modifier = Modifier.testTag("commit_detail_date"),
      )
      Text(
        text = "Season ${content.seasonIdLabel} · Duration ${content.totalDurationLabel} · ${content.totalXpLabel}",
        modifier = Modifier.testTag("commit_detail_summary"),
      )
      if (!content.commitNote.isNullOrBlank()) {
        Text(
          text = "Note: ${content.commitNote}",
          modifier = Modifier.testTag("commit_detail_note"),
        )
      }
    }
  }
}

@Composable
private fun CommitReadActionsCard(
  content: CommitDetailContent,
  onEvent: (CommitDetailUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Button(
      onClick = { onEvent(CommitDetailUiEvent.ReplayDebriefClicked(null)) },
      modifier = Modifier
        .fillMaxWidth()
        .testTag("commit_detail_replay_debrief_button"),
    ) {
      val label = if (content.hasPendingLootbox) {
        "Open Pending Loot Chest / Debrief"
      } else {
        "View Debrief / Replay Loot Chest"
      }
      Text(text = label)
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = { onEvent(CommitDetailUiEvent.CopyToTodayClicked) },
        enabled = !content.isCopying,
        modifier = Modifier
          .weight(1f)
          .testTag("commit_detail_copy_to_today_button"),
      ) {
        Text(text = if (content.isCopying) "Copying..." else "Copy to Today")
      }
      OutlinedButton(
        onClick = { onEvent(CommitDetailUiEvent.EnterAmendMode) },
        modifier = Modifier
          .weight(1f)
          .testTag("commit_detail_amend_button"),
      ) {
        Text(text = "git commit --amend")
      }
    }

    TextButton(
      onClick = { onEvent(CommitDetailUiEvent.RequestDeleteCommit) },
      enabled = !content.isDeleting,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("commit_detail_delete_button"),
    ) {
      Text(text = if (content.isDeleting) "Deleting..." else "Delete Commit")
    }
  }
}

@Composable
private fun CommitSegmentReadCard(
  segment: CommitSegmentDisplayUi,
  onReplaySegment: () -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("commit_segment_${segment.segmentId}"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Segment ${segment.segmentNumber} of ${segment.totalSegments} · ${segment.originType.name}",
            modifier = Modifier.testTag("commit_segment_header_${segment.segmentId}"),
          )
          val metaParts = buildList {
            segment.templateName?.let { add("Template: $it") }
            segment.branchName?.let { add("Branch: $it") }
            add("Effort ${segment.effortSlider}/10")
            add(segment.durationLabel)
          }
          Text(text = metaParts.joinToString(" · "))
        }
        if (segment.totalSegments > 1) {
          TextButton(
            onClick = onReplaySegment,
            modifier = Modifier.testTag("commit_segment_replay_${segment.segmentId}"),
          ) {
            Text(text = "Debrief")
          }
        }
      }

      val debriefMeta = buildList {
        segment.sentiment?.let { add("Sentiment: ${it.name}") }
        add("Template Status: ${segment.templateCompletionStatus.name}")
      }
      Text(text = debriefMeta.joinToString(" · "))
      if (!segment.debriefNote.isNullOrBlank()) {
        Text(
          text = "Debrief Note: ${segment.debriefNote}",
          modifier = Modifier.testTag("commit_segment_debrief_note_${segment.segmentId}"),
        )
      }

      if (segment.muscleLoadLabels.isNotEmpty() || segment.systemicLoadLabel != null) {
        val loadsText = buildString {
          if (segment.muscleLoadLabels.isNotEmpty()) {
            append("Loads: ${segment.muscleLoadLabels.joinToString(", ")}")
          }
          segment.systemicLoadLabel?.let {
            if (isNotEmpty()) append(" · ")
            append("Systemic: $it")
          }
        }
        Text(text = loadsText)
      }

      HorizontalDivider()

      segment.sections.forEach { section ->
        if (section.isSupersetGroup) {
          Text(text = "Superset")
        }
        section.exercises.forEach { ex ->
          CommitExerciseReadBlock(exercise = ex)
        }
      }
    }
  }
}

@Composable
private fun CommitExerciseReadBlock(exercise: CommitExerciseDisplayUi) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("commit_exercise_${exercise.commitExerciseId}"),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    val headerSuffix = buildList {
      exercise.rirFeedback?.let { add("RIR: ${it.name}") }
      if (exercise.isCutShort) add("Cut Short")
      if (exercise.wasSwapped) add("Swapped")
    }
    Text(
      text = if (headerSuffix.isEmpty()) {
        exercise.displayName
      } else {
        "${exercise.displayName} (${headerSuffix.joinToString(", ")})"
      },
    )
    exercise.sets.forEach { set ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("commit_set_${set.setId}"),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        val tags = buildList {
          addAll(set.attributeTags)
          set.prTypes.forEach { add("PR:${it.name}") }
        }
        val tagStr = if (tags.isEmpty()) "" else " [${tags.joinToString(" ")}]"
        Text(
          text = "Set ${set.setNumber}: ${set.rawLabel} (${set.effectiveLoadLabel}) × ${set.reactiveLabel}$tagStr",
          modifier = Modifier.weight(1f),
        )
        Text(text = "Stim ${set.stimulusLabel}")
      }
      if (!set.note.isNullOrBlank()) {
        Text(text = "  Note: ${set.note}")
      }
    }
  }
}

@Composable
private fun LedgerEntriesCard(entries: List<LedgerEntryUi>) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("commit_detail_ledger_card"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(text = "XP Ledger History")
      entries.forEach { entry ->
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("commit_ledger_${entry.id}"),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          val seasonTag = if (entry.countsTowardSeasonal) "" else " [Lifetime only]"
          Text(
            text = "${entry.description}$seasonTag",
            modifier = Modifier.weight(1f),
          )
          Text(text = entry.signedXpLabel)
        }
      }
    }
  }
}

package me.fru1t.gitgood.feature.character.sheet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun XpLedgerHeader(
  selectedBucket: LedgerBucketFilter,
  selectedSource: LedgerSourceType?,
  ledgerError: String?,
  isEmpty: Boolean,
  onBucketSelect: (LedgerBucketFilter) -> Unit,
  onSourceSelect: (LedgerSourceType?) -> Unit,
  onRetryClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("character_ledger_header"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(text = "XP Loot History (Ledger)")
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      LedgerBucketFilter.entries.forEach { bucket ->
        FilterChip(
          selected = selectedBucket == bucket,
          onClick = { onBucketSelect(bucket) },
          label = { Text(text = bucket.label) },
          modifier = Modifier.testTag("character_ledger_bucket_${bucket.name}"),
        )
      }
    }
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      FilterChip(
        selected = selectedSource == null,
        onClick = { onSourceSelect(null) },
        label = { Text(text = "All Sources") },
        modifier = Modifier.testTag("character_ledger_source_ALL"),
      )
      LedgerSourceType.entries.forEach { source ->
        FilterChip(
          selected = selectedSource == source,
          onClick = { onSourceSelect(source) },
          label = { Text(text = CharacterSheetUiMapper.formatSourceType(source)) },
          modifier = Modifier.testTag("character_ledger_source_${source.name}"),
        )
      }
    }
    if (ledgerError != null) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("character_ledger_error"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = ledgerError, modifier = Modifier.weight(1f))
        TextButton(
          onClick = onRetryClick,
          modifier = Modifier.testTag("character_ledger_retry"),
        ) {
          Text(text = "Retry")
        }
      }
    } else if (isEmpty) {
      Text(
        text = "No XP ledger entries yet.",
        modifier = Modifier.testTag("character_ledger_empty"),
      )
    }
  }
}

@Composable
internal fun XpLedgerRowItem(
  row: LedgerRowUi,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val cardModifier = modifier
    .fillMaxWidth()
    .testTag("character_ledger_row_${row.id}")
    .let { base -> if (row.isClickableCommit) base.clickable(onClick = onClick) else base }

  OutlinedCard(modifier = cardModifier) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(text = "${row.dateLabel} • ${row.sourceLabel} • ${row.bucketLabel}")
          Text(text = row.xpDeltaLabel)
        }
        if (row.muscleLabel != null) {
          Text(text = "Muscle: ${row.muscleLabel}")
        }
        if (row.isCommitDeleted) {
          Text(
            text = "Deleted Workout (Audit Retained)",
            modifier = Modifier.testTag("character_ledger_deleted_${row.id}"),
          )
        } else {
          Text(text = row.description)
        }
      }
      if (row.isClickableCommit) {
        RowOverflowFallbackMenu(
          actions = listOf(OverflowMenuAction(id = "view_commit", label = "View Commit")),
          onActionClick = { action ->
            if (action.id == "view_commit") onClick()
          },
          tagPrefix = "character_ledger_${row.id}",
        )
      }
    }
  }
}

@Composable
internal fun PastRewindsHeader(
  rewindsEmpty: Boolean,
  emptyRewindsMessage: String,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("character_rewinds_header"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(text = "Past Quarterly Rewinds")
    if (rewindsEmpty) {
      Text(
        text = emptyRewindsMessage,
        modifier = Modifier.testTag("character_rewinds_empty"),
      )
    }
  }
}

@Composable
internal fun PastRewindRowItem(
  row: QuarterlyRewindRowUi,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("character_rewind_row_${row.seasonId.value}")
      .clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = "Season ${row.seasonId.value}")
        Text(text = row.dateRangeLabel)
        Text(text = row.summaryLabel)
      }
      Text(text = if (row.viewed) "Viewed" else "New")
    }
  }
}

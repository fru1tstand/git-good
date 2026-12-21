package me.fru1t.gitgood.feature.datalab.recovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.layoffStripes
import me.fru1t.gitgood.core.ui.components.recoveryStripes
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun LayoffReentryCard(
  status: LayoffReentryCardUi,
) {
  val colors = GitGoodTheme.colors
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("recovery_layoff_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .then(if (status.isActive) Modifier.layoffStripes(colors) else Modifier)
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      val badge = if (status.isActive) "Active" else "Inactive"
      Text(text = "Layoff Re-Entry ($badge · System-Generated · Read-Only)")
      Text(text = status.summary)
      status.startDateLabel?.let { start ->
        Text(text = "Re-entry ramp started: $start")
      }
    }
  }
}

@Composable
internal fun InjuryCheckinPromptCard(
  item: RecoveryWindowItemUi,
  isFocused: Boolean,
  onEvent: (RecoveryWindowManagerUiEvent) -> Unit,
) {
  val cardTag = if (isFocused) {
    "recovery_checkin_focus_${item.id}"
  } else {
    "recovery_checkin_prompt_${item.id}"
  }
  val colors = GitGoodTheme.colors
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag(cardTag),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .recoveryStripes(RecoveryWindowType.INJURY, colors)
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      val heading = if (isFocused) {
        "Focused 14-Day Injury Check-In"
      } else {
        "14-Day Injury Check-In Due"
      }
      Text(text = heading)
      Text(text = "${item.scopeSummary} (${item.dateRangeLabel})")
      item.note?.let { Text(text = "Note: $it") }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = { onEvent(RecoveryWindowManagerUiEvent.SnoozeInjuryCheckin14d(item.id)) },
          modifier = Modifier
            .weight(1f)
            .testTag("recovery_checkin_snooze_${item.id}"),
        ) {
          Text(text = "Still Injured (Snooze 14d)")
        }
        Button(
          onClick = { onEvent(RecoveryWindowManagerUiEvent.ResolveInjuryCheckin(item.id)) },
          modifier = Modifier
            .weight(1f)
            .testTag("recovery_checkin_resolve_${item.id}"),
        ) {
          Text(text = "Resolved (End Injury)")
        }
      }
    }
  }
}

@Composable
internal fun RecoveryWindowsListSection(
  title: String,
  emptyMessage: String,
  windows: List<RecoveryWindowItemUi>,
  sectionTag: String,
  onEvent: (RecoveryWindowManagerUiEvent) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag(sectionTag),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = title)
      if (windows.isEmpty()) {
        Text(text = emptyMessage)
      } else {
        windows.forEach { window ->
          RecoveryWindowRow(window = window, onEvent = onEvent)
        }
      }
    }
  }
}

@Composable
private fun RecoveryWindowRow(
  window: RecoveryWindowItemUi,
  onEvent: (RecoveryWindowManagerUiEvent) -> Unit,
) {
  val actions = buildList {
    add(OverflowMenuAction(id = "edit", label = "Edit"))
    if (window.isActive) {
      add(OverflowMenuAction(id = "end_now", label = "Clear / End Now"))
    }
    add(OverflowMenuAction(id = "delete", label = "Delete", isDestructive = true))
  }

  val colors = GitGoodTheme.colors
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("recovery_window_row_${window.id}"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .recoveryStripes(window.type, colors)
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(text = "${window.typeLabel} · ${window.scopeSummary}")
          Text(text = window.dateRangeLabel)
        }
        RowOverflowFallbackMenu(
          actions = actions,
          tagPrefix = "recovery_window_${window.id}",
          onActionClick = { action ->
            when (action.id) {
              "edit" -> onEvent(RecoveryWindowManagerUiEvent.OpenEditForm(window.id))
              "end_now" -> onEvent(RecoveryWindowManagerUiEvent.EndWindowNowClicked(window.id))
              "delete" -> onEvent(RecoveryWindowManagerUiEvent.RequestDeleteWindow(window.id))
            }
          },
        )
      }
      Text(text = window.ruleSummary)
      window.note?.let { Text(text = "Note: $it") }
      if (window.isActive) {
        OutlinedButton(
          onClick = { onEvent(RecoveryWindowManagerUiEvent.EndWindowNowClicked(window.id)) },
          modifier = Modifier.testTag("recovery_end_now_${window.id}"),
        ) {
          Text(text = "Clear / End Now")
        }
      }
    }
  }
}

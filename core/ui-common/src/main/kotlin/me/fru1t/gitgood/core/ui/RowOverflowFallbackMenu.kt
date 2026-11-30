package me.fru1t.gitgood.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** Descriptor for an action exposed inside [RowOverflowFallbackMenu]. */
@Immutable
data class OverflowMenuAction(
  val id: String,
  val label: String,
  val enabled: Boolean = true,
  val isDestructive: Boolean = false,
)

/**
 * Mandatory `⋮` accessibility fallback menu (`ADR-014`) giving 1-tap parity for every
 * swipe or press-and-hold row gesture.
 */
@Composable
fun RowOverflowFallbackMenu(
  actions: List<OverflowMenuAction>,
  onActionClick: (OverflowMenuAction) -> Unit,
  tagPrefix: String,
  modifier: Modifier = Modifier,
  triggerContentDescription: String = "More actions",
) {
  var expanded by remember { mutableStateOf(false) }

  Box(modifier = modifier) {
    TextButton(
      onClick = { expanded = true },
      modifier = Modifier
        .testTag("${tagPrefix}_overflow_trigger")
        .semantics { contentDescription = triggerContentDescription },
    ) {
      Text(text = "⋮")
    }
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
    ) {
      actions.forEach { action ->
        DropdownMenuItem(
          text = { Text(text = action.label) },
          enabled = action.enabled,
          onClick = {
            expanded = false
            onActionClick(action)
          },
          modifier = Modifier.testTag("${tagPrefix}_overflow_${action.id}"),
        )
      }
    }
  }
}

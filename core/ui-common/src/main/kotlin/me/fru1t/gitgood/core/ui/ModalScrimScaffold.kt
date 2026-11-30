package me.fru1t.gitgood.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Structural bottom-scrim container with a header slot, dismiss button (`scrim_dismiss`),
 * scrollable body slot (`scrim_body`), optional footer slot, and tap-outside dismiss (`scrim_backdrop`).
 */
@Composable
fun ModalScrimScaffold(
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  dismissLabel: String = "Close",
  header: @Composable () -> Unit,
  footer: (@Composable () -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val backdropInteraction = remember { MutableInteractionSource() }
  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.BottomCenter,
  ) {
    Box(
      modifier = Modifier
        .matchParentSize()
        .testTag("scrim_backdrop")
        .clickable(
          interactionSource = backdropInteraction,
          indication = null,
          onClick = onDismiss,
        ),
    )
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("scrim_sheet")
        .pointerInput(Unit) {
          detectTapGestures { /* Consume taps inside sheet so backdrop is not triggered. */ }
        },
      tonalElevation = 2.dp,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(modifier = Modifier.weight(1f)) {
            header()
          }
          TextButton(
            onClick = onDismiss,
            modifier = Modifier
              .testTag("scrim_dismiss")
              .semantics { contentDescription = dismissLabel },
          ) {
            Text(text = dismissLabel)
          }
        }
        HorizontalDivider()
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .testTag("scrim_body"),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          content = content,
        )
        if (footer != null) {
          HorizontalDivider()
          footer()
        }
      }
    }
  }
}

/** Convenience overload of [ModalScrimScaffold] accepting a plain string [title]. */
@Composable
fun ModalScrimScaffold(
  title: String,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  dismissLabel: String = "Close",
  footer: (@Composable () -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  ModalScrimScaffold(
    onDismiss = onDismiss,
    modifier = modifier,
    dismissLabel = dismissLabel,
    header = { Text(text = title) },
    footer = footer,
    content = content,
  )
}

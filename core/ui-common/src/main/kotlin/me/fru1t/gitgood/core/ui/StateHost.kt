package me.fru1t.gitgood.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Structural async load state shared across feature screens. */
@Immutable
sealed interface UiLoadState<out T> {
  data object Loading : UiLoadState<Nothing>

  data class Empty(
    val message: String,
    val actionLabel: String? = null,
  ) : UiLoadState<Nothing>

  data class Error(
    val message: String,
    val retryLabel: String? = null,
  ) : UiLoadState<Nothing>

  data class Success<T>(
    val data: T,
  ) : UiLoadState<T>
}

/**
 * Structural state host rendering `Loading`, `Empty`, `Error`, and `Success` branches with
 * deterministic `testTag` hooks (`state_loading`, `state_empty`, `state_error`, `state_error_retry`,
 * `state_success`).
 */
@Composable
fun <T> StateHost(
  state: UiLoadState<T>,
  modifier: Modifier = Modifier,
  onRetry: (() -> Unit)? = null,
  onEmptyAction: (() -> Unit)? = null,
  loadingContent: (@Composable () -> Unit)? = null,
  emptyContent: (@Composable (UiLoadState.Empty) -> Unit)? = null,
  errorContent: (@Composable (UiLoadState.Error) -> Unit)? = null,
  content: @Composable (T) -> Unit,
) {
  when (state) {
    UiLoadState.Loading -> {
      Box(
        modifier = modifier
          .fillMaxWidth()
          .padding(16.dp)
          .testTag("state_loading"),
        contentAlignment = Alignment.Center,
      ) {
        if (loadingContent != null) {
          loadingContent()
        } else {
          CircularProgressIndicator()
        }
      }
    }

    is UiLoadState.Empty -> {
      Box(
        modifier = modifier
          .fillMaxWidth()
          .padding(16.dp)
          .testTag("state_empty"),
        contentAlignment = Alignment.Center,
      ) {
        if (emptyContent != null) {
          emptyContent(state)
        } else {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(text = state.message)
            val actionLabel = state.actionLabel
            if (actionLabel != null && onEmptyAction != null) {
              Button(
                onClick = onEmptyAction,
                modifier = Modifier.testTag("state_empty_action"),
              ) {
                Text(text = actionLabel)
              }
            }
          }
        }
      }
    }

    is UiLoadState.Error -> {
      Box(
        modifier = modifier
          .fillMaxWidth()
          .padding(16.dp)
          .testTag("state_error"),
        contentAlignment = Alignment.Center,
      ) {
        if (errorContent != null) {
          errorContent(state)
        } else {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(text = state.message)
            if (onRetry != null) {
              Button(
                onClick = onRetry,
                modifier = Modifier.testTag("state_error_retry"),
              ) {
                Text(text = state.retryLabel ?: "Retry")
              }
            }
          }
        }
      }
    }

    is UiLoadState.Success -> {
      Box(
        modifier = modifier.testTag("state_success"),
      ) {
        content(state.data)
      }
    }
  }
}

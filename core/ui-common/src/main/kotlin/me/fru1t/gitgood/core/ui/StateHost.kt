package me.fru1t.gitgood.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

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
 * Obsidian Forge state host rendering `Loading`, `Empty`, `Error`, and `Success` branches with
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
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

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
          CircularProgressIndicator(
            color = colors.xp,
            trackColor = colors.interactive,
          )
        }
      }
    }

    is UiLoadState.Empty -> {
      Box(
        modifier = modifier
          .fillMaxWidth()
          .then(if (emptyContent == null) Modifier.padding(16.dp) else Modifier)
          .testTag("state_empty"),
        contentAlignment = if (emptyContent != null) Alignment.TopStart else Alignment.Center,
      ) {
        if (emptyContent != null) {
          emptyContent(state)
        } else {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.md),
            color = colors.card,
            border = BorderStroke(1.dp, colors.border),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = state.message,
                style = typography.bodyMd,
                color = colors.inkSecondary,
                textAlign = TextAlign.Center,
              )
              val actionLabel = state.actionLabel
              if (actionLabel != null && onEmptyAction != null) {
                Button(
                  onClick = onEmptyAction,
                  shape = RoundedCornerShape(GitGoodRadii.sm),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = colors.xp,
                    contentColor = colors.inkInverse,
                  ),
                  modifier = Modifier.testTag("state_empty_action"),
                ) {
                  Text(text = actionLabel, style = typography.labelSm)
                }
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
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.md),
            color = colors.roughDaySurface,
            border = BorderStroke(1.dp, colors.roughDayBorder.copy(alpha = 0.45f)),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = state.message,
                style = typography.bodyMd,
                color = colors.roughDayInk,
                textAlign = TextAlign.Center,
              )
              if (onRetry != null) {
                Button(
                  onClick = onRetry,
                  shape = RoundedCornerShape(GitGoodRadii.sm),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = colors.xp,
                    contentColor = colors.inkInverse,
                  ),
                  modifier = Modifier.testTag("state_error_retry"),
                ) {
                  Text(text = state.retryLabel ?: "Retry", style = typography.labelSm)
                }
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

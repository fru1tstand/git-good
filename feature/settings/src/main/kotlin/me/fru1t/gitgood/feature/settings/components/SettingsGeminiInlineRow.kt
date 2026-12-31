package me.fru1t.gitgood.feature.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.settings.contract.SettingsBannerKind
import me.fru1t.gitgood.feature.settings.contract.SettingsContent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent

@Composable
internal fun GeminiInlineRow(
  content: SettingsContent,
  onEvent: (SettingsUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val focusRequester = remember { FocusRequester() }
  val busy = content.isSavingGeminiKey || content.isTestingGeminiConnection

  LaunchedEffect(content.focusGeminiInputNonce) {
    if (content.focusGeminiInputNonce > 0) {
      focusRequester.requestFocus()
    }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("settings_section_gemini"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Gemini API Key",
        style = typography.bodyMd,
        color = colors.inkPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(0.36f),
      )
      OutlinedTextField(
        value = content.geminiApiKeyDraft,
        onValueChange = { onEvent(SettingsUiEvent.GeminiApiKeyDraftChanged(it)) },
        placeholder = {
          Text(
            text = if (content.isGeminiKeyConfigured) "••••••••" else "Enter API key",
            style = typography.bodyMd,
            color = colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        singleLine = true,
        isError = content.geminiKeyInputError != null,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
          keyboardType = KeyboardType.Password,
          imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(
          onDone = { onEvent(SettingsUiEvent.SaveGeminiApiKeyClicked) },
        ),
        shape = RoundedCornerShape(GitGoodRadii.sm),
        textStyle = typography.bodyMd.copy(color = colors.inkPrimary),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = colors.interactive,
          unfocusedContainerColor = colors.interactive,
          focusedBorderColor = colors.xp,
          unfocusedBorderColor = colors.borderStrong,
          errorBorderColor = colors.destructive,
          focusedTextColor = colors.inkPrimary,
          unfocusedTextColor = colors.inkPrimary,
          cursorColor = colors.xp,
        ),
        modifier = Modifier
          .weight(0.64f)
          .focusRequester(focusRequester)
          .testTag("settings_gemini_key_input"),
      )
    }

    val showSave = content.geminiApiKeyDraft.isNotBlank() || content.isSavingGeminiKey
    if (showSave || content.isGeminiKeyConfigured || busy) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (busy) {
          CircularProgressIndicator(
            modifier = Modifier
              .size(16.dp)
              .testTag("settings_gemini_test_loading"),
            strokeWidth = 2.dp,
            color = colors.xp,
          )
        }
        if (showSave) {
          CompactActionPill(
            label = if (content.isSavingGeminiKey) "Saving..." else "Save",
            containerColor = colors.commit,
            contentColor = colors.inkInverse,
            borderColor = colors.commit,
            enabled = !busy,
            testTag = "settings_gemini_save_button",
            onClick = { onEvent(SettingsUiEvent.SaveGeminiApiKeyClicked) },
          )
        }
        if (content.isGeminiKeyConfigured) {
          CompactActionPill(
            label = if (content.isTestingGeminiConnection) "Testing..." else "Test",
            containerColor = colors.interactive,
            contentColor = colors.inkPrimary,
            borderColor = colors.borderStrong,
            enabled = !busy,
            testTag = "settings_gemini_test_button",
            onClick = { onEvent(SettingsUiEvent.TestGeminiConnectionClicked) },
          )
          CompactActionPill(
            label = "Remove",
            containerColor = colors.destructiveSoftFill,
            contentColor = colors.destructive,
            borderColor = colors.destructiveSoftBorder,
            enabled = !busy,
            testTag = "settings_gemini_remove_button",
            onClick = { onEvent(SettingsUiEvent.RequestRemoveGeminiApiKey) },
          )
        }
      }
    }

    val keyError = content.geminiKeyInputError
    val feedback = content.geminiFeedback
    if (keyError != null) {
      Text(
        text = keyError,
        style = typography.labelSm,
        color = colors.destructive,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("settings_gemini_key_error"),
      )
    } else if (feedback != null) {
      val feedbackColor = when (feedback.kind) {
        SettingsBannerKind.SUCCESS -> colors.commitHi
        SettingsBannerKind.ERROR -> colors.destructive
        SettingsBannerKind.INFO -> colors.xpHi
      }
      Text(
        text = feedback.message,
        style = typography.labelSm,
        color = feedbackColor,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("settings_gemini_test_feedback"),
      )
    }
  }
}

@Composable
private fun CompactActionPill(
  label: String,
  containerColor: Color,
  contentColor: Color,
  borderColor: Color,
  enabled: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  val typography = GitGoodTheme.typography
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(GitGoodRadii.sm),
    color = containerColor,
    contentColor = contentColor,
    border = BorderStroke(1.dp, borderColor),
    modifier = Modifier
      .defaultMinSize(minHeight = 36.dp)
      .testTag(testTag),
  ) {
    Text(
      text = label,
      style = typography.labelSm,
      color = contentColor,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
    )
  }
}

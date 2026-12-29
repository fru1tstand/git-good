package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.ui.components.InlineNumericInputField
import me.fru1t.gitgood.core.ui.shortLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun InlineRestRow(
  item: TemplateBuilderItemUi,
  restInput: String,
  onRestInputChange: (String) -> Unit,
  onNormalizeRestInput: () -> Unit,
  onStepSeconds: (Int) -> Unit,
  onClearOverride: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  var restHadFocus by remember { mutableStateOf(false) }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Rest", style = typography.labelSm, color = colors.inkSecondary)
      Box(
        modifier = Modifier.height(24.dp),
        contentAlignment = Alignment.CenterStart,
      ) {
        if (item.restSecondsOverride != null) {
          CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            Surface(
              onClick = {
                focusManager.clearFocus()
                keyboardController?.hide()
                onClearOverride()
              },
              shape = RoundedCornerShape(GitGoodRadii.full),
              color = colors.interactive,
              border = BorderStroke(1.dp, colors.borderStrong),
              modifier = Modifier
                .height(24.dp)
                .testTag("template_builder_rest_clear_${item.localId}"),
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(text = "Reset", style = typography.monoMicro, color = colors.inkSecondary)
              }
            }
          }
        }
      }
    }

    Row(
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      CompactRestStepButton(
        label = "−15s",
        tag = "template_builder_rest_${item.localId}_minus_15",
        onClick = { onStepSeconds(-15) },
      )
      Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.Center,
      ) {
        InlineNumericInputField(
          value = restInput,
          onValueChange = onRestInputChange,
          keyboardType = KeyboardType.Number,
          textStyle = typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold),
          placeholder = item.effectiveRestSeconds.toString(),
          onDone = onNormalizeRestInput,
          modifier = Modifier
            .widthIn(min = 38.dp, max = 52.dp)
            .onFocusChanged { focusState ->
              if (focusState.isFocused) {
                restHadFocus = true
              } else if (restHadFocus) {
                restHadFocus = false
                onNormalizeRestInput()
              }
            }
            .testTag("template_builder_rest_${item.localId}_input"),
        )
        Text(
          text = "s",
          style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
          color = colors.inkSecondary,
          modifier = Modifier.padding(start = 1.dp, bottom = 4.dp),
        )
      }
      CompactRestStepButton(
        label = "+15s",
        tag = "template_builder_rest_${item.localId}_plus_15",
        onClick = { onStepSeconds(15) },
      )
    }
  }
}

@Composable
private fun CompactRestStepButton(
  label: String,
  tag: String,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = {
        focusManager.clearFocus()
        keyboardController?.hide()
        onClick()
      },
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = colors.interactive,
      border = BorderStroke(1.dp, colors.borderStrong),
      modifier = Modifier
        .defaultMinSize(minWidth = 44.dp, minHeight = 34.dp)
        .testTag(tag),
    ) {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
        Text(
          text = label,
          style = typography.monoLabelSm.copy(fontWeight = FontWeight.ExtraBold),
          color = colors.inkPrimary,
          maxLines = 1,
          softWrap = false,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CardioZoneRow(
  item: TemplateBuilderItemUi,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "Zone",
      style = typography.labelSm,
      color = colors.inkSecondary,
      modifier = Modifier.padding(end = 8.dp),
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      BuilderChoiceChip(
        label = "Auto",
        selected = item.targetZone == null,
        onClick = {
          focusManager.clearFocus()
          keyboardController?.hide()
          onEvent(TemplateBuilderUiEvent.ItemTargetZoneChanged(item.localId, null))
        },
        testTag = "template_builder_zone_${item.localId}_AUTO",
      )
      CardioZone.entries.forEach { zone ->
        BuilderChoiceChip(
          label = zone.shortLabel(),
          selected = item.targetZone == zone,
          onClick = {
            focusManager.clearFocus()
            keyboardController?.hide()
            onEvent(TemplateBuilderUiEvent.ItemTargetZoneChanged(item.localId, zone))
          },
          testTag = "template_builder_zone_${item.localId}_${zone.name}",
        )
      }
    }
  }
}

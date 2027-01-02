package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Per-item Station preset override picker & Setup Notes override input for exact-exercise items
 * inside [TemplateBuilderExerciseCardControls].
 */
@Composable
internal fun TemplateBuilderStationNotesSection(
  item: TemplateBuilderItemUi,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Station",
          style = typography.bodyMd.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
          color = colors.inkSecondary,
          maxLines = 1,
        )
        if (item.isStationOverridden) {
          CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            Surface(
              onClick = {
                focusManager.clearFocus()
                keyboardController?.hide()
                onEvent(TemplateBuilderUiEvent.ItemClearStationOverride(item.localId))
              },
              shape = RoundedCornerShape(GitGoodRadii.full),
              color = colors.interactive,
              border = BorderStroke(1.dp, colors.borderStrong),
              modifier = Modifier
                .height(26.dp)
                .testTag("template_builder_station_reset_${item.localId}"),
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(text = "Reset", style = typography.monoLabelSm, color = colors.inkSecondary)
              }
            }
          }
        }
      }

      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Surface(
          onClick = {
            focusManager.clearFocus()
            keyboardController?.hide()
            onEvent(TemplateBuilderUiEvent.ItemPickStationClicked(item.localId))
          },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = if (item.isStationOverridden) colors.xpSoftFill else colors.interactive,
          border = BorderStroke(1.dp, if (item.isStationOverridden) colors.xpSoftBorder else colors.borderStrong),
          modifier = Modifier
            .weight(1f, fill = false)
            .padding(start = 10.dp)
            .heightIn(min = 36.dp)
            .testTag("template_builder_station_${item.localId}"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            GitGoodIcon(
              icon = GitGoodIconType.SETTINGS,
              contentDescription = null,
              tint = if (item.isStationOverridden) colors.xpHi else colors.inkSecondary,
              size = 15.dp,
            )
            Text(
              text = item.stationLabel,
              style = typography.labelSm.copy(fontWeight = FontWeight.SemiBold),
              color = if (item.isStationOverridden) colors.xpHi else colors.inkPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    if (item.needsStationDefaultPrompt) {
      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Surface(
          onClick = {
            focusManager.clearFocus()
            keyboardController?.hide()
            onEvent(TemplateBuilderUiEvent.ItemPickStationClicked(item.localId))
          },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.legendarySoftFill,
          border = BorderStroke(1.dp, colors.legendarySoftBorder),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .testTag("template_builder_station_removed_${item.localId}"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            GitGoodIcon(
              icon = GitGoodIconType.WARNING,
              contentDescription = null,
              tint = colors.legendaryHi,
              size = 15.dp,
            )
            Text(
              text = "Default station removed — Pick station",
              style = typography.labelSm.copy(fontWeight = FontWeight.SemiBold),
              color = colors.legendaryHi,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    OutlinedTextField(
      value = item.setupNotesText,
      onValueChange = { onEvent(TemplateBuilderUiEvent.ItemSetupNotesChanged(item.localId, it)) },
      label = {
        Text(
          text = if (item.isSetupNotesOverridden) "Setup Notes · Custom" else "Setup Notes",
          style = typography.labelSm,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      placeholder = {
        Text(
          text = item.inheritedSetupNotesHint ?: "Pins, seat height, grip…",
          style = typography.bodyMd,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      trailingIcon = if (item.isSetupNotesOverridden) {
        {
          IconButton(
            onClick = {
              focusManager.clearFocus()
              keyboardController?.hide()
              onEvent(TemplateBuilderUiEvent.ItemSetupNotesChanged(item.localId, ""))
            },
            modifier = Modifier.testTag("template_builder_setup_notes_reset_${item.localId}"),
          ) {
            GitGoodIcon(
              icon = GitGoodIconType.CLOSE,
              contentDescription = "Reset setup notes to exercise default",
              tint = colors.inkMuted,
              size = 16.dp,
            )
          }
        }
      } else {
        null
      },
      textStyle = typography.bodyMd,
      singleLine = false,
      maxLines = 3,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      colors = templateBuilderFieldColors().copy(
        focusedPlaceholderColor = colors.inkMuted,
        unfocusedPlaceholderColor = colors.inkMuted,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("template_builder_setup_notes_${item.localId}"),
    )
  }
}

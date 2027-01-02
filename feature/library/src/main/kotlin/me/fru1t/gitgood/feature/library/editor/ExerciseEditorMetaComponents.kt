package me.fru1t.gitgood.feature.library.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import me.fru1t.gitgood.core.model.BODYWEIGHT_FRACTION_TIERS
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.displayLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExerciseEditorMetaSection(
  content: ExerciseEditorContent,
  onEvent: (ExerciseEditorUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = "Default Load Mode",
        modifier = Modifier.align(Alignment.CenterVertically),
      )
      ImplementCountToggle(
        selectedCount = content.defaultImplementCount,
        onSelect = { onEvent(ExerciseEditorUiEvent.DefaultImplementCountSelected(it)) },
      )
    }
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      LoadMode.entries.forEach { mode ->
        FilterChip(
          selected = content.defaultLoadMode == mode,
          onClick = { onEvent(ExerciseEditorUiEvent.LoadModeSelected(mode)) },
          label = { Text(text = mode.displayLabel()) },
          modifier = Modifier.testTag("editor_load_mode_chip_${mode.name}"),
        )
      }
    }

    Text(text = "Bodyweight Fraction")
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      BODYWEIGHT_FRACTION_TIERS.forEach { tier ->
        val pct = (tier * 100).toInt()
        val label = when (pct) {
          0 -> "0% External"
          30 -> "30% Trunk/Leg"
          65 -> "65% Levered"
          100 -> "100% Full BW"
          else -> "$pct%"
        }
        FilterChip(
          selected = abs(content.bodyweightFraction - tier) <= 1e-6,
          onClick = { onEvent(ExerciseEditorUiEvent.BodyweightFractionSelected(tier)) },
          label = { Text(text = label) },
          modifier = Modifier.testTag("editor_bw_fraction_chip_$pct"),
        )
      }
    }

    Text(text = "Apparatus Fixtures")
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      FixtureTag.entries.forEach { fixture ->
        FilterChip(
          selected = fixture in content.fixtures,
          onClick = { onEvent(ExerciseEditorUiEvent.FixtureToggled(fixture)) },
          label = { Text(text = fixture.displayLabel()) },
          modifier = Modifier.testTag("editor_fixture_chip_${fixture.name}"),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val restLabel = content.defaultRestSeconds?.let { UnitFormatters.formatDuration(it) }
        ?: "Default (${UnitFormatters.formatDuration(content.globalDefaultRestSeconds)})"
      Text(
        text = "Default Rest: $restLabel",
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (content.defaultRestSeconds != null) {
          TextButton(
            onClick = { onEvent(ExerciseEditorUiEvent.ClearRestOverrideClicked) },
            modifier = Modifier.testTag("editor_rest_clear_button"),
          ) { Text(text = "Clear", maxLines = 1, softWrap = false) }
        }
        OutlinedButton(
          onClick = { onEvent(ExerciseEditorUiEvent.OpenRestPickerClicked) },
          modifier = Modifier.testTag("editor_rest_pick_button"),
        ) { Text(text = "Set Rest", maxLines = 1, softWrap = false) }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f).padding(end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = "Default Station: ${content.defaultStationLabel ?: "None"}",
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        if (content.needsStationDefaultPrompt) {
          CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            Surface(
              onClick = { onEvent(ExerciseEditorUiEvent.PickDefaultStationClicked) },
              shape = RoundedCornerShape(GitGoodRadii.xs),
              color = colors.legendarySoftFill,
              border = BorderStroke(1.dp, colors.legendarySoftBorder),
              modifier = Modifier.testTag("editor_station_removed_prompt"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                GitGoodIcon(
                  icon = GitGoodIconType.WARNING,
                  contentDescription = null,
                  tint = colors.legendaryHi,
                  size = 12.dp,
                )
                Text(
                  text = "Default station removed — Pick station",
                  style = typography.monoLabelSm,
                  color = colors.legendaryHi,
                )
              }
            }
          }
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (content.defaultStationPresetId != null || content.defaultStationLabel != null) {
          TextButton(
            onClick = { onEvent(ExerciseEditorUiEvent.ClearDefaultStationClicked) },
            modifier = Modifier.testTag("editor_station_clear_button"),
          ) { Text(text = "Clear", maxLines = 1, softWrap = false) }
        }
        OutlinedButton(
          onClick = { onEvent(ExerciseEditorUiEvent.PickDefaultStationClicked) },
          modifier = Modifier.testTag("editor_station_pick_button"),
        ) { Text(text = "Pick Station", maxLines = 1, softWrap = false) }
      }
    }

    OutlinedTextField(
      value = content.setupNotes,
      onValueChange = { onEvent(ExerciseEditorUiEvent.SetupNotesChanged(it)) },
      label = { Text(text = "Setup Notes (pins, seat height, grip)") },
      modifier = Modifier.fillMaxWidth().testTag("editor_setup_notes_input"),
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Hidden from Quick Search")
      Switch(
        checked = content.isHidden,
        onCheckedChange = { onEvent(ExerciseEditorUiEvent.HiddenToggled(it)) },
        modifier = Modifier.testTag("editor_hidden_switch"),
      )
    }

    if (content.versionHistory.isNotEmpty()) {
      VersionHistorySection(content = content, onEvent = onEvent)
    }
  }
}

@Composable
private fun ImplementCountToggle(
  selectedCount: Int,
  onSelect: (Int) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val options = listOf(
    1 to ("1× Single" to GitGoodIconType.HAND_SINGLE),
    2 to ("2× Pair" to GitGoodIconType.HAND_PAIR),
  )
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      options.forEach { (count, labelAndIcon) ->
        val (label, icon) = labelAndIcon
        val selected = selectedCount == count
        Surface(
          onClick = { onSelect(count) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = if (selected) colors.xpSoftFill else colors.card,
          border = BorderStroke(1.dp, if (selected) colors.xpSoftBorder else colors.borderStrong),
          modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .testTag("editor_implement_count_$count"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            GitGoodIcon(
              icon = icon,
              contentDescription = null,
              tint = if (selected) colors.xpHi else colors.inkSecondary,
              size = 14.dp,
            )
            Text(
              text = label,
              style = typography.labelSm,
              color = if (selected) colors.xpHi else colors.inkSecondary,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
      }
    }
  }
}

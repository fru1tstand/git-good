package me.fru1t.gitgood.feature.workout.station

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianActionButton
import me.fru1t.gitgood.core.ui.components.ObsidianActionButtonDefaults
import me.fru1t.gitgood.core.ui.components.ObsidianButtonSize
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun StationPickerAndManageBody(
  content: StationPresetContent,
  onEvent: (StationPresetUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isManageMode = content.activeView == StationSheetView.MANAGE

  Column(
    modifier = Modifier.fillMaxWidth().testTag("station_presets_section"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (!isManageMode && content.variantSetup != null) {
      StationVariantSetupStrip(variantSetup = content.variantSetup)
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (isManageMode) {
        Surface(
          onClick = { onEvent(StationPresetUiEvent.ToggleShowHiddenClicked) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = if (content.showHidden) colors.xpSoftFill else colors.interactive,
          border = BorderStroke(1.dp, if (content.showHidden) colors.xpSoftBorder else colors.border),
          modifier = Modifier.weight(1f).testTag("station_show_hidden_toggle"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            GitGoodIcon(
              icon = if (content.showHidden) GitGoodIconType.EYE else GitGoodIconType.EYE_OFF,
              contentDescription = null,
              tint = if (content.showHidden) colors.xpHi else colors.inkSecondary,
              size = 15.dp,
            )
            Text(
              text = if (content.showHidden) {
                "Showing Hidden (${content.hiddenPresetsCount})"
              } else {
                "Show Hidden (${content.hiddenPresetsCount})"
              },
              style = typography.labelSm,
              color = if (content.showHidden) colors.xpHi else colors.inkSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
      ObsidianActionButton(
        label = "+ New Station",
        onClick = { onEvent(StationPresetUiEvent.NewStationClicked) },
        size = ObsidianButtonSize.COMPACT,
        colors = ObsidianActionButtonDefaults.softAccent(),
        modifier = Modifier.testTag("station_new_button"),
      )
    }

    if (content.equipmentGroups.isEmpty()) {
      ObsidianCard(
        containerColor = colors.card,
        borderColor = colors.border,
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("station_presets_empty"),
      ) {
        Text(
          text = "No compatible stations yet. Tap + New Station to add one.",
          style = typography.bodyMd,
          color = colors.inkSecondary,
        )
      }
    } else {
      content.equipmentGroups.forEach { group ->
        StationEquipmentGroupCard(
          group = group,
          isManageMode = isManageMode,
          onEvent = onEvent,
        )
      }
    }
  }
}

@Composable
private fun StationVariantSetupStrip(variantSetup: VariantSetupUi) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val handIcon = if (variantSetup.implementCount > 1) {
    GitGoodIconType.HAND_PAIR
  } else {
    GitGoodIconType.HAND_SINGLE
  }
  val implementLabel = if (variantSetup.implementCount > 1) "2× Per Hand" else "1× Single"
  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.borderStrong,
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    modifier = Modifier.fillMaxWidth().testTag("station_variant_setup_strip"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      GitGoodIcon(icon = handIcon, contentDescription = null, tint = colors.xpHi, size = 18.dp)
      Text(
        text = "${variantSetup.exerciseName} · $implementLabel · ${variantSetup.loadModeLabel}",
        style = typography.labelSm,
        color = colors.inkPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun StationEquipmentGroupCard(
  group: StationEquipmentGroupUi,
  isManageMode: Boolean,
  onEvent: (StationPresetUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    contentPadding = PaddingValues(10.dp),
    modifier = Modifier.fillMaxWidth().testTag("station_group_${group.category.name}"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        GitGoodIcon(
          icon = group.category.iconType(),
          contentDescription = null,
          tint = colors.xpHi,
          size = 16.dp,
        )
        Text(
          text = group.category.displayName.uppercase(),
          style = typography.monoMicro,
          color = colors.inkSecondary,
        )
      }
      HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
      group.presets.forEach { preset ->
        StationPresetRowCard(
          preset = preset,
          isManageMode = isManageMode,
          onEvent = onEvent,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StationHardwareBadgesRow(
  badges: List<StationHardwareBadgeUi>,
  presetId: String,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    badges.forEach { badge ->
      val icon = when (badge.kind) {
        StationBadgeKind.PULLEY_1X -> GitGoodIconType.PULLEY_1X
        StationBadgeKind.PULLEY_HALF -> GitGoodIconType.PULLEY_HALF
        StationBadgeKind.STEP_INCREMENT -> GitGoodIconType.STEP_INCREMENT
        StationBadgeKind.BASE_WEIGHT -> GitGoodIconType.BASE_WEIGHT
      }
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = colors.interactive,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.testTag("station_badge_${presetId}_${badge.kind.name}"),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          GitGoodIcon(icon = icon, contentDescription = null, tint = colors.xpHi, size = 14.dp)
          Text(
            text = badge.label,
            style = typography.monoMicro,
            color = colors.inkSecondary,
            maxLines = 1,
          )
        }
      }
    }
  }
}

internal fun StationEquipmentCategory.iconType(): GitGoodIconType = when (this) {
  StationEquipmentCategory.BARBELLS -> GitGoodIconType.EQUIP_BARBELL
  StationEquipmentCategory.DUMBBELLS -> GitGoodIconType.EQUIP_DUMBBELL
  StationEquipmentCategory.KETTLEBELLS -> GitGoodIconType.EQUIP_KETTLEBELL
  StationEquipmentCategory.CABLES -> GitGoodIconType.EQUIP_CABLE
  StationEquipmentCategory.MACHINES -> GitGoodIconType.EQUIP_MACHINE
  StationEquipmentCategory.PNEUMATIC -> GitGoodIconType.EQUIP_PNEUMATIC
  StationEquipmentCategory.BODYWEIGHT_BELT -> GitGoodIconType.EQUIP_WEIGHT_BELT
  StationEquipmentCategory.OTHER -> GitGoodIconType.EQUIP_OTHER
}

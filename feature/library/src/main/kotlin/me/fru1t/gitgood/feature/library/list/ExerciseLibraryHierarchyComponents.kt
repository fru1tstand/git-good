package me.fru1t.gitgood.feature.library.list

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun LibraryMuscleGroupHeader(
  group: ExerciseLibraryMuscleGroupUi,
  isExpanded: Boolean,
  showHidden: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val hiddenSuffix = if (!showHidden && group.hiddenVariantCount > 0) {
    " · +${group.hiddenVariantCount} hidden"
  } else {
    ""
  }

  Row(
    modifier = modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(top = 6.dp, bottom = 2.dp)
      .testTag("library_muscle_header_${group.muscle.name}"),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "${group.muscle.displayName.uppercase()} (${group.visibleVariantCount})$hiddenSuffix",
      style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
      color = colors.xpHi,
    )
    Text(
      text = if (isExpanded) "Hide" else "Show",
      style = typography.monoMicro,
      color = colors.inkMuted,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryFamilyCard(
  family: ExerciseLibraryFamilyGroupUi,
  isExpanded: Boolean,
  showHidden: Boolean,
  isBulkMode: Boolean,
  selectedExerciseIds: Set<String>,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    contentPadding = PaddingValues(0.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("library_family_card_${family.familyId}"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onEvent(ExerciseLibraryUiEvent.ToggleFamilyExpanded(family.familyId)) }
          .padding(horizontal = 12.dp, vertical = 10.dp)
          .testTag("library_family_header_${family.familyId}"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        MuscleIcon(muscle = family.primaryMuscle, tint = colors.xpHi, size = 20.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = family.familyName,
            style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val countLabel = if (family.variants.size == 1) "1 variant" else "${family.variants.size} variants"
          val hiddenLabel = if (!showHidden && family.hiddenVariantCount > 0) " · +${family.hiddenVariantCount} hidden" else ""
          Text(
            text = "$countLabel · ${family.reactiveDimension.displayLabel()}$hiddenLabel",
            style = typography.labelSm,
            color = colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        GitGoodIcon(
          icon = GitGoodIconType.CHEVRON_DOWN,
          contentDescription = if (isExpanded) "Collapse variants" else "Expand variants",
          tint = colors.inkSecondary,
          size = 16.dp,
          modifier = Modifier.graphicsLayer { rotationZ = if (isExpanded) 0f else -90f },
        )
      }

      AnimatedVisibility(visible = isExpanded) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          HorizontalDivider(color = colors.border)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
          ) {
            family.variants.forEach { variant ->
              LibraryVariantChip(
                row = variant,
                isBulkMode = isBulkMode,
                isSelected = variant.id in selectedExerciseIds,
                onEvent = onEvent,
              )
            }
            if (!showHidden && family.hiddenVariantCount > 0) {
              CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                Surface(
                  onClick = { onEvent(ExerciseLibraryUiEvent.ShowHiddenToggled) },
                  shape = RoundedCornerShape(GitGoodRadii.md),
                  color = colors.completed,
                  border = BorderStroke(1.dp, colors.border.copy(alpha = 0.65f)),
                  modifier = Modifier.testTag("library_family_hidden_chip_${family.familyId}"),
                ) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  ) {
                    Text(
                      text = "+${family.hiddenVariantCount} hidden",
                      style = typography.labelSm,
                      color = colors.inkMuted,
                      maxLines = 1,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LibraryVariantChip(
  row: ExerciseLibraryRowUi,
  isBulkMode: Boolean,
  isSelected: Boolean,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val actions = listOf(
    OverflowMenuAction(id = "edit", label = "Edit"),
    OverflowMenuAction(id = "toggle_hidden", label = if (row.isHidden) "Unhide" else "Hide"),
    OverflowMenuAction(id = "merge", label = "Merge into Another Exercise"),
    OverflowMenuAction(id = "delete", label = "Delete", isDestructive = true),
  )

  Surface(
    shape = RoundedCornerShape(GitGoodRadii.md),
    color = when {
      isSelected -> colors.xpSoftFill
      row.isHidden -> colors.completed
      else -> colors.interactive
    },
    border = BorderStroke(1.dp, if (isSelected) colors.xp else colors.borderStrong),
    modifier = Modifier.testTag("library_variant_chip_${row.id}"),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(0.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.height(IntrinsicSize.Min),
    ) {
      Column(
        modifier = Modifier
          .clickable { onEvent(ExerciseLibraryUiEvent.ExerciseRowClicked(row.id)) }
          .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp)
          .testTag("library_row_${row.id}"),
        verticalArrangement = Arrangement.spacedBy(1.dp),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (isBulkMode && isSelected) {
            GitGoodIcon(icon = GitGoodIconType.CHECK, contentDescription = "Selected", tint = colors.xpHi, size = 12.dp)
          }
          Text(
            text = if (row.isHidden) "${row.variantChipLabel} [Hidden]" else row.variantChipLabel,
            style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
            color = if (row.isHidden) colors.inkMuted else colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(3.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = row.equipmentLabel, style = typography.monoMicro, color = colors.inkMuted, maxLines = 1)
          if (row.totalCommitsCount > 0) {
            Text(text = "· ${row.totalCommitsCount}", style = typography.monoMicro, color = colors.inkMuted)
            GitGoodIcon(icon = GitGoodIconType.CHECK, contentDescription = "times logged", tint = colors.inkMuted, size = 10.dp)
          }
        }
      }
      RowOverflowFallbackMenu(
        actions = actions,
        onActionClick = { action ->
          when (action.id) {
            "edit" -> onEvent(ExerciseLibraryUiEvent.ExerciseRowClicked(row.id))
            "toggle_hidden" -> onEvent(ExerciseLibraryUiEvent.ToggleExerciseHiddenClicked(row.id, row.isHidden))
            "merge" -> onEvent(ExerciseLibraryUiEvent.OpenMergeModal(row.id))
            "delete" -> onEvent(ExerciseLibraryUiEvent.RequestDeleteExercise(row.id))
          }
        },
        tagPrefix = "library_row_${row.id}",
        compact = true,
        compactHorizontalPadding = 10.dp,
        compactVerticalPadding = 8.dp,
        compactMinWidth = 32.dp,
        compactMinHeight = 36.dp,
        fillMaxHeightInCompact = true,
      )
    }
  }
}

internal fun ReactiveDimension.displayLabel(): String = when (this) {
  ReactiveDimension.REPS -> "Reps"
  ReactiveDimension.DURATION -> "Duration"
  ReactiveDimension.DISTANCE -> "Distance"
  ReactiveDimension.CYCLES -> "Cycles"
}

internal fun MovementVerb.displayLabel(): String = when (this) {
  MovementVerb.PRESS -> "Press"
  MovementVerb.ROW -> "Row"
  MovementVerb.FLY -> "Fly"
  MovementVerb.CURL -> "Curl"
  MovementVerb.EXTENSION -> "Extension"
  MovementVerb.RAISE -> "Raise"
  MovementVerb.PULLDOWN -> "Pulldown"
  MovementVerb.COMPOUND -> "Compound"
  MovementVerb.CONDITIONING -> "Conditioning"
}

package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.WorkoutSectionHeaderRow
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun TemplateBuilderSectionBlock(
  item: TemplateBuilderItemUi,
  supersetSlotIndex: Int,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
  cardInteractionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val supersetAccent = colors.supersetColor(supersetSlotIndex)
  val displayTitle = item.customSectionTitle.takeIf { it.isNotBlank() } ?: item.title
  val subtitleText = buildString {
    append(item.subtitle)
    if (item.isGroupedInSuperset) append(" · Superset")
  }
  val containerColor = if (item.isGroupedInSuperset) {
    supersetAccent.copy(alpha = 0.06f).compositeOver(colors.card)
  } else {
    colors.card
  }
  val borderColor = if (item.isGroupedInSuperset) {
    colors.softBorder(supersetAccent, 0.45f)
  } else {
    colors.border
  }

  ObsidianCard(
    containerColor = containerColor,
    borderColor = borderColor,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(0.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("template_builder_item_${item.localId}"),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(GitGoodRadii.md))
        .indication(cardInteractionSource, ripple())
        .drawBehind {
          if (item.isGroupedInSuperset) {
            drawRect(
              color = supersetAccent,
              topLeft = Offset.Zero,
              size = Size(3.dp.toPx(), size.height),
            )
          }
        }
        .padding(10.dp),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        WorkoutSectionHeaderRow(
          title = displayTitle,
          subtitle = subtitleText,
          restSeconds = null,
          isSupersetGroup = false,
          titleStyle = typography.titleMd.copy(
            fontSize = 18.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.Bold,
          ),
          subtitleStyle = typography.bodyMd,
          titleModifier = Modifier.testTag("template_builder_item_title_${item.localId}"),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("template_builder_section_header_${item.localId}"),
          trailingContent = {
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (item.isGroupedInSuperset || item.canPairWithNext) {
                  RowOverflowFallbackMenu(
                    actions = listOf(
                      OverflowMenuAction(
                        id = "superset",
                        label = if (item.isGroupedInSuperset) "Ungroup Superset" else "Pair Superset",
                      ),
                    ),
                    onActionClick = {
                      focusManager.clearFocus()
                      keyboardController?.hide()
                      if (item.isGroupedInSuperset) {
                        onEvent(TemplateBuilderUiEvent.ItemUngroupSuperset(item.localId))
                      } else {
                        onEvent(TemplateBuilderUiEvent.ItemToggleSupersetWithNext(item.localId))
                      }
                    },
                    tagPrefix = "template_builder_item_${item.localId}",
                    triggerContentDescription = "More actions for $displayTitle",
                    compact = true,
                  )
                }
                val isExactExercise = item.itemType == TemplateItemType.EXACT_EXERCISE
                IconButton(
                  onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    if (isExactExercise) {
                      onEvent(TemplateBuilderUiEvent.ClearExerciseToSlot(item.localId))
                    } else {
                      onEvent(TemplateBuilderUiEvent.ItemRemoved(item.localId))
                    }
                  },
                  modifier = Modifier
                    .size(36.dp)
                    .testTag("template_builder_remove_${item.localId}"),
                ) {
                  GitGoodIcon(
                    icon = GitGoodIconType.CLOSE,
                    contentDescription = if (isExactExercise) {
                      "Clear $displayTitle back to muscle slot"
                    } else {
                      "Remove $displayTitle"
                    },
                    tint = colors.inkMuted,
                    size = 18.dp,
                  )
                }
              }
            }
          },
        )

        if (item.isHiddenExercise) {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.xs),
            color = colors.interactive,
            border = BorderStroke(1.dp, colors.borderStrong),
            modifier = Modifier.testTag("template_builder_hidden_badge_${item.localId}"),
          ) {
            Text(
              text = "Hidden in Quick Search",
              style = typography.monoMicro,
              color = colors.inkSecondary,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }

        val rangeError = item.reactiveRangeError
        if (rangeError != null) {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = colors.destructiveSoftFill,
            border = BorderStroke(1.dp, colors.destructiveSoftBorder),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("template_builder_range_error_${item.localId}"),
          ) {
            Text(
              text = rangeError,
              style = typography.labelSm,
              color = colors.destructive,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }
        }

        TemplateBuilderExerciseCardControls(item = item, onEvent = onEvent)
      }
    }
  }
}

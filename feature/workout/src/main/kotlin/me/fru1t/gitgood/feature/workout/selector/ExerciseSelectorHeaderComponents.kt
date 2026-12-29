package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleCreditTier
import me.fru1t.gitgood.core.ui.components.CompactFilterPillChip
import me.fru1t.gitgood.core.ui.components.FadingHorizontalChipRow
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun ExerciseSelectorPinnedHeader(
  state: ExerciseSelectorUiState,
  onEvent: (ExerciseSelectorUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val muscleListState = rememberLazyListState()
  var isSearchFocused by remember { mutableStateOf(false) }

  LaunchedEffect(state.lockedMuscle) {
    val locked = state.lockedMuscle ?: return@LaunchedEffect
    val idx = MajorMuscleGroup.entries.indexOf(locked)
    if (idx >= 0) muscleListState.scrollToItem(idx)
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.md),
        color = colors.card,
        border = BorderStroke(1.dp, if (isSearchFocused) colors.xp else colors.border),
        modifier = Modifier
          .weight(1f)
          .height(48.dp)
          .testTag("selector_search_container"),
      ) {
        Row(
          modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GitGoodIcon(
            icon = GitGoodIconType.SEARCH,
            contentDescription = null,
            tint = colors.inkMuted,
            size = 18.dp,
          )
          Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
          ) {
            if (state.searchQuery.isEmpty()) {
              Text(
                text = "Search exercise or synonym…",
                style = typography.bodyMd,
                color = colors.inkMuted,
                maxLines = 1,
              )
            }
            BasicTextField(
              value = state.searchQuery,
              onValueChange = { onEvent(ExerciseSelectorUiEvent.SearchQueryChanged(it)) },
              singleLine = true,
              textStyle = typography.bodyMd.copy(color = colors.inkPrimary),
              cursorBrush = SolidColor(colors.xp),
              modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { isSearchFocused = it.isFocused }
                .testTag("selector_search_input"),
            )
          }
        }
      }

      Surface(
        onClick = { onEvent(ExerciseSelectorUiEvent.AddNewExerciseClicked) },
        shape = RoundedCornerShape(GitGoodRadii.md),
        color = colors.card,
        border = BorderStroke(1.dp, colors.commitSoftBorder),
        modifier = Modifier.size(48.dp).testTag("selector_add_new_exercise_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          GitGoodIcon(icon = GitGoodIconType.ADD, contentDescription = "Add new exercise", tint = colors.commitHi, size = 20.dp)
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FadingHorizontalChipRow(
        state = muscleListState,
        modifier = Modifier.weight(1f).testTag("selector_muscle_chips"),
      ) {
        items(MajorMuscleGroup.entries, key = { it.name }) { muscle ->
          val selected = state.selectedMuscle == muscle
          val locked = state.isMuscleLocked
          CompactFilterPillChip(
            label = muscle.displayName,
            selected = selected,
            enabled = !locked,
            onClick = { onEvent(ExerciseSelectorUiEvent.MuscleFilterToggled(muscle)) },
            selectedBorderColor = if (locked) colors.xp else colors.xpSoftBorder,
            leadingIcon = {
              MuscleIcon(
                muscle = muscle,
                tint = when {
                  selected -> colors.xpHi
                  locked -> colors.inkMuted
                  else -> colors.xp
                },
                size = 14.dp,
              )
            },
            modifier = Modifier.testTag("selector_filter_muscle_${muscle.name}"),
          )
        }
      }

      FiltersToggleIconButton(
        isExpanded = state.isFiltersExpanded,
        activeCount = state.activeSecondaryFilterCount,
        onClick = { onEvent(ExerciseSelectorUiEvent.ToggleFiltersExpanded) },
      )
    }

    if (state.showMuscleSlotOption && !state.isMuscleSlotPanelExpanded) {
      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Button(
          onClick = { onEvent(ExerciseSelectorUiEvent.ToggleMuscleSlotPanel) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          colors = ButtonDefaults.buttonColors(containerColor = colors.xpSoftFill, contentColor = colors.xpHi),
          border = BorderStroke(1.dp, colors.xpSoftBorder),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 38.dp).testTag("selector_add_muscle_slot_button"),
        ) {
          Text(text = "✦ Add Muscle Slot", style = typography.labelSm.copy(fontWeight = FontWeight.Bold))
        }
      }
    }

    AnimatedVisibility(visible = state.isFiltersExpanded) {
      ExerciseSelectorFiltersDrawer(state = state, onEvent = onEvent)
    }
  }
}

@Composable
private fun FiltersToggleIconButton(
  isExpanded: Boolean,
  activeCount: Int,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val highlighted = isExpanded || activeCount > 0

  Box {
    Surface(
      onClick = onClick,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = if (highlighted) colors.xpSoftFill else colors.card,
      border = BorderStroke(1.dp, if (highlighted) colors.xpSoftBorder else colors.borderStrong),
      modifier = Modifier.size(40.dp).testTag("selector_filters_toggle"),
    ) {
      Box(contentAlignment = Alignment.Center) {
        GitGoodIcon(
          icon = GitGoodIconType.FILTER,
          contentDescription = "Toggle movement and equipment filters",
          tint = if (highlighted) colors.xpHi else colors.inkSecondary,
          size = 16.dp,
        )
      }
    }
    if (activeCount > 0) {
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .offset(x = 3.dp, y = (-3).dp)
          .size(16.dp)
          .clip(CircleShape)
          .background(colors.xp),
        contentAlignment = Alignment.Center,
      ) {
        Text(text = "$activeCount", style = typography.monoMicro, color = colors.inkInverse)
      }
    }
  }
}

@Composable
internal fun ExerciseSelectorFocusHeader(
  section: ExerciseFocusSectionUi,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(top = 8.dp, bottom = 2.dp)
      .testTag("selector_focus_header_${section.tier.name}"),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    HorizontalDivider(
      color = colors.borderStrong.copy(alpha = 0.7f),
      modifier = Modifier
        .width(16.dp)
        .testTag("selector_focus_header_${section.tier.name}_leading_hr"),
    )
    Text(
      text = section.label.uppercase(),
      style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
      color = when (section.tier) {
        MuscleCreditTier.PRIMARY -> colors.commitHi
        MuscleCreditTier.SYNERGIST -> colors.xpHi
        MuscleCreditTier.STABILIZER -> colors.inkSecondary
      },
    )
    HorizontalDivider(
      color = colors.borderStrong.copy(alpha = 0.7f),
      modifier = Modifier.weight(1f),
    )
  }
}

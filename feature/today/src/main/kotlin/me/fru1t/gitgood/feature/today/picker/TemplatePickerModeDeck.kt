package me.fru1t.gitgood.feature.today.picker

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.HoloDeckTabBar
import me.fru1t.gitgood.core.ui.components.HoloDeckTabItem
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Recessed 3-mode Holo-Deck selector wrapping [HoloDeckTabBar] for Rotations, Workouts, and Vibes.
 */
@Composable
internal fun PickerModeDeck(
  selectedMode: PickerDeckMode,
  rotationsCount: Int,
  workoutsCount: Int,
  vibesCount: Int,
  onSelectMode: (PickerDeckMode) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val tabs = listOf(
    HoloDeckTabItem(
      id = PickerDeckMode.ROTATIONS.name,
      label = "Rotations",
      accent = colors.commit,
      testTag = "picker_tab_rotations",
      icon = GitGoodIconType.TAB_ROTATIONS,
      count = rotationsCount,
    ),
    HoloDeckTabItem(
      id = PickerDeckMode.WORKOUTS.name,
      label = "Workouts",
      accent = colors.xp,
      testTag = "picker_tab_workouts",
      icon = GitGoodIconType.TAB_WORKOUTS,
      count = workoutsCount,
    ),
    HoloDeckTabItem(
      id = PickerDeckMode.VIBES.name,
      label = "Vibes",
      accent = colors.failure,
      testTag = "picker_tab_vibes",
      icon = GitGoodIconType.TAB_VIBES,
      count = vibesCount,
    ),
  )

  HoloDeckTabBar(
    tabs = tabs,
    selectedTabId = selectedMode.name,
    onSelectTab = { tabId -> onSelectMode(PickerDeckMode.valueOf(tabId)) },
    modifier = Modifier.testTag("picker_mode_deck"),
    compact = false,
  )
}

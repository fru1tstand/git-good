package me.fru1t.gitgood.feature.today.hub

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import me.fru1t.gitgood.core.ui.components.HolographicBackdrop
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii

/**
 * Slow-motion holographic foil backdrop for [UnifiedCharacterCard], delegating to shared
 * `:core:ui-common` [HolographicBackdrop] while preserving the Today Hub test tag.
 */
@Composable
internal fun TodayHubHolographicBackdrop(
  modifier: Modifier = Modifier,
  cornerRadius: Dp = GitGoodRadii.lg,
) {
  HolographicBackdrop(
    modifier = modifier,
    cornerRadius = cornerRadius,
    testTag = "today_character_holo_backdrop",
  )
}

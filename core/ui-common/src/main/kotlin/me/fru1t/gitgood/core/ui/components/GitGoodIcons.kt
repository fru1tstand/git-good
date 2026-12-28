package me.fru1t.gitgood.core.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.R
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Crisp vector icon catalog backed by `:core:ui-common` Android VectorDrawables. */
enum class GitGoodIconType(@get:DrawableRes val resId: Int) {
  ARROW_BACK(R.drawable.ic_gg_arrow_back),
  CLOSE(R.drawable.ic_gg_close),
  SETTINGS(R.drawable.ic_gg_settings),
  COPY(R.drawable.ic_gg_copy),
  ADD(R.drawable.ic_gg_add),
  CHECK(R.drawable.ic_gg_check),
  FILTER(R.drawable.ic_gg_filter),
  PLAY(R.drawable.ic_gg_play),
  CHEVRON_DOWN(R.drawable.ic_gg_chevron_down),
  SEARCH(R.drawable.ic_gg_search),
  PLAYER(R.drawable.ic_gg_player),
  TAB_ROTATIONS(R.drawable.ic_gg_tab_rotations),
  TAB_WORKOUTS(R.drawable.ic_gg_tab_workouts),
  TAB_VIBES(R.drawable.ic_gg_tab_vibes),
}

/**
 * Renders a centered, tinted VectorDrawable from [GitGoodIconType] at [size].
 *
 * Replaces raw Unicode icon glyphs (`←`, `✕`, `⚙`, `+`, `▶`) so buttons align cleanly
 * across screen densities and font scales.
 */
@Composable
fun GitGoodIcon(
  icon: GitGoodIconType,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  tint: Color = GitGoodTheme.colors.inkPrimary,
  size: Dp = 20.dp,
) {
  Icon(
    painter = painterResource(id = icon.resId),
    contentDescription = contentDescription,
    tint = tint,
    modifier = modifier.size(size),
  )
}

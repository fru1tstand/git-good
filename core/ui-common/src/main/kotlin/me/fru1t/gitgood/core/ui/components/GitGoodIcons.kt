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
  PLUS_MINUS(R.drawable.ic_gg_plus_minus),
  CHECK(R.drawable.ic_gg_check),
  FILTER(R.drawable.ic_gg_filter),
  PLAY(R.drawable.ic_gg_play),
  CHEVRON_DOWN(R.drawable.ic_gg_chevron_down),
  SEARCH(R.drawable.ic_gg_search),
  PLAYER(R.drawable.ic_gg_player),
  TAB_ROTATIONS(R.drawable.ic_gg_tab_rotations),
  TAB_WORKOUTS(R.drawable.ic_gg_tab_workouts),
  TAB_VIBES(R.drawable.ic_gg_tab_vibes),
  TAB_EXERCISES(R.drawable.ic_gg_tab_exercises),
  TRASH(R.drawable.ic_gg_trash),
  ARROW_UP(R.drawable.ic_gg_arrow_up),
  ARROW_DOWN(R.drawable.ic_gg_arrow_down),
  TROPHY(R.drawable.ic_gg_trophy),
  REST(R.drawable.ic_gg_rest),
  FLAME(R.drawable.ic_gg_flame),
  WARNING(R.drawable.ic_gg_warning),
  STAR(R.drawable.ic_gg_star),
  HEART(R.drawable.ic_gg_heart),
  BOLT(R.drawable.ic_gg_bolt),
  SPARKLE(R.drawable.ic_gg_sparkle),
  SKIP_NEXT(R.drawable.ic_gg_skip_next),
  NOTE(R.drawable.ic_gg_note),
  TIMER(R.drawable.ic_gg_timer),
  STOPWATCH(R.drawable.ic_gg_stopwatch),
  PAUSE(R.drawable.ic_gg_pause),
  EDIT(R.drawable.ic_gg_edit),
  LINK(R.drawable.ic_gg_link),
  LINK_OFF(R.drawable.ic_gg_link_off),
  EFFORT_AUTO(R.drawable.ic_gg_effort_auto),
  EFFORT_MANUAL(R.drawable.ic_gg_effort_manual),
  SENTIMENT_DRAINED(R.drawable.ic_gg_sentiment_drained),
  SENTIMENT_ROUGH(R.drawable.ic_gg_sentiment_rough),
  SENTIMENT_NEUTRAL(R.drawable.ic_gg_sentiment_neutral),
  SENTIMENT_GOOD(R.drawable.ic_gg_sentiment_good),
  SENTIMENT_GREAT(R.drawable.ic_gg_flame),
  MORE_VERT(R.drawable.ic_gg_more_vert),
  TAB_FEED(R.drawable.ic_gg_tab_feed),
  TAB_CALENDAR(R.drawable.ic_gg_tab_calendar),
  TAB_GRAPH(R.drawable.ic_gg_tab_graph),
  EQUIP_BARBELL(R.drawable.ic_gg_equip_barbell),
  EQUIP_DUMBBELL(R.drawable.ic_gg_equip_dumbbell),
  EQUIP_KETTLEBELL(R.drawable.ic_gg_equip_kettlebell),
  EQUIP_CABLE(R.drawable.ic_gg_equip_cable),
  EQUIP_MACHINE(R.drawable.ic_gg_equip_machine),
  EQUIP_PNEUMATIC(R.drawable.ic_gg_equip_pneumatic),
  EQUIP_WEIGHT_BELT(R.drawable.ic_gg_equip_weight_belt),
  EQUIP_OTHER(R.drawable.ic_gg_equip_other),
  HAND_SINGLE(R.drawable.ic_gg_hand_single),
  HAND_PAIR(R.drawable.ic_gg_hand_pair),
  PULLEY_1X(R.drawable.ic_gg_pulley_1x),
  PULLEY_HALF(R.drawable.ic_gg_pulley_half),
  STEP_INCREMENT(R.drawable.ic_gg_step_inc),
  BASE_WEIGHT(R.drawable.ic_gg_base_weight),
  EYE(R.drawable.ic_gg_eye),
  EYE_OFF(R.drawable.ic_gg_eye_off),
}

/**
 * Renders a centered, tinted VectorDrawable from [GitGoodIconType] at [size].
 *
 * Replaces raw Unicode icon glyphs so buttons align cleanly across screen densities and font
 * scales.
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

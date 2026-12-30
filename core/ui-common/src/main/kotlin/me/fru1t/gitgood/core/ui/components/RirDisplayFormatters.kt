package me.fru1t.gitgood.core.ui.components

import me.fru1t.gitgood.core.model.RirFeedback

/**
 * Two-line RIR selector labels shared between Active Workout (`QuickRirSelectorRow`) and
 * Debrief (`ExerciseRirSelectorRow`).
 */
object RirDisplayFormatters {

  /** Returns `(primaryTitle, rirRangeSubtitle)` for [rir]. */
  fun splitLabel(rir: RirFeedback): Pair<String, String> = when (rir) {
    RirFeedback.EASY -> "Easy" to "(4+ RIR)"
    RirFeedback.MODERATE -> "Moderate" to "(~2 RIR)"
    RirFeedback.HARD -> "Hard" to "(0–1 RIR)"
  }

  /** Single-line combined RIR label (`"Easy (4+ RIR)"`, `"Moderate (~2 RIR)"`, `"Hard (0–1 RIR)"`). */
  fun fullLabel(rir: RirFeedback): String {
    val (title, range) = splitLabel(rir)
    return "$title $range"
  }
}

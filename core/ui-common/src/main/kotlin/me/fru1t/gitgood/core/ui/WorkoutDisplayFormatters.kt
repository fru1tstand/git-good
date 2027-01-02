package me.fru1t.gitgood.core.ui

import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.components.displayName

/**
 * Resolves a human-readable workout title in priority order:
 * non-blank [templateName] -> non-blank [aiPrompt] -> top 3 distinct [primaryMuscles]
 * (`"<Muscles> Workout"`) -> `"Logged Workout"`.
 */
fun formatWorkoutFallbackTitle(
  templateName: String?,
  aiPrompt: String?,
  primaryMuscles: List<MajorMuscleGroup>,
): String {
  templateName?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
  aiPrompt?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }

  val names = primaryMuscles.distinct().take(3).map { it.displayName }
  return when (names.size) {
    0 -> "Logged Workout"
    1 -> "${names[0]} Workout"
    2 -> "${names[0]} & ${names[1]} Workout"
    else -> "${names[0]}, ${names[1]} & ${names[2]} Workout"
  }
}

/** Human-readable provenance label for an [OriginType]. */
fun formatOriginLabel(originType: OriginType): String = when (originType) {
  OriginType.TEMPLATE -> "Template"
  OriginType.BLANK -> "Blank Slate"
  OriginType.AI -> "AI Plan"
  OriginType.LOCAL_PLAN -> "Local Plan"
  OriginType.COPY -> "Copied"
  OriginType.RETRO -> "Retroactive"
  OriginType.IMPORT -> "Imported"
}

/** Human-readable label for a [WorkoutSentiment] matching the Debrief `Rough -> Dialed` scale. */
fun formatWorkoutSentimentLabel(sentiment: WorkoutSentiment): String = when (sentiment) {
  WorkoutSentiment.DRAINED -> "Rough"
  WorkoutSentiment.ROUGH -> "Heavy"
  WorkoutSentiment.NEUTRAL -> "Normal"
  WorkoutSentiment.GOOD -> "Solid"
  WorkoutSentiment.GREAT -> "Dialed"
}

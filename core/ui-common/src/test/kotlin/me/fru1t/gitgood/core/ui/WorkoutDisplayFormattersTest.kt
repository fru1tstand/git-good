package me.fru1t.gitgood.core.ui

import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.WorkoutSentiment
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutDisplayFormattersTest {

  @Test
  fun formatWorkoutFallbackTitle_prioritizesTemplateThenAiPromptThenMuscles() {
    assertEquals(
      "Upper Push A",
      formatWorkoutFallbackTitle(
        templateName = "  Upper Push A  ",
        aiPrompt = "Heavy chest day",
        primaryMuscles = listOf(MajorMuscleGroup.LEGS),
      ),
    )
    assertEquals(
      "Heavy chest day",
      formatWorkoutFallbackTitle(
        templateName = "   ",
        aiPrompt = " Heavy chest day ",
        primaryMuscles = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.TRICEPS),
      ),
    )
    assertEquals(
      "Legs Workout",
      formatWorkoutFallbackTitle(
        templateName = null,
        aiPrompt = "",
        primaryMuscles = listOf(MajorMuscleGroup.LEGS, MajorMuscleGroup.LEGS),
      ),
    )
    assertEquals(
      "Chest & Back Workout",
      formatWorkoutFallbackTitle(
        templateName = null,
        aiPrompt = null,
        primaryMuscles = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.BACK),
      ),
    )
    assertEquals(
      "Legs, Back & Shoulders Workout",
      formatWorkoutFallbackTitle(
        templateName = null,
        aiPrompt = null,
        primaryMuscles = listOf(
          MajorMuscleGroup.LEGS,
          MajorMuscleGroup.BACK,
          MajorMuscleGroup.LEGS,
          MajorMuscleGroup.SHOULDERS,
          MajorMuscleGroup.CORE,
        ),
      ),
    )
    assertEquals(
      "Logged Workout",
      formatWorkoutFallbackTitle(
        templateName = null,
        aiPrompt = null,
        primaryMuscles = emptyList(),
      ),
    )
  }

  @Test
  fun formatOriginLabel_mapsAllOrigins() {
    assertEquals("Template", formatOriginLabel(OriginType.TEMPLATE))
    assertEquals("Blank Slate", formatOriginLabel(OriginType.BLANK))
    assertEquals("AI Plan", formatOriginLabel(OriginType.AI))
    assertEquals("Local Plan", formatOriginLabel(OriginType.LOCAL_PLAN))
    assertEquals("Copied", formatOriginLabel(OriginType.COPY))
    assertEquals("Retroactive", formatOriginLabel(OriginType.RETRO))
    assertEquals("Imported", formatOriginLabel(OriginType.IMPORT))
  }

  @Test
  fun formatWorkoutSentimentLabel_mapsAllSentiments() {
    assertEquals("Rough", formatWorkoutSentimentLabel(WorkoutSentiment.DRAINED))
    assertEquals("Heavy", formatWorkoutSentimentLabel(WorkoutSentiment.ROUGH))
    assertEquals("Normal", formatWorkoutSentimentLabel(WorkoutSentiment.NEUTRAL))
    assertEquals("Solid", formatWorkoutSentimentLabel(WorkoutSentiment.GOOD))
    assertEquals("Dialed", formatWorkoutSentimentLabel(WorkoutSentiment.GREAT))
  }
}

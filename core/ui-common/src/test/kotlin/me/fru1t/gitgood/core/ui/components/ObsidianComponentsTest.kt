package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ObsidianComponentsTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun compactEffortStrip_rendersBandsToggleAndConditionalResetPill() {
    var effort by mutableStateOf(0.0f)
    var fixedThree by mutableStateOf(true)
    var hasPins by mutableStateOf(false)
    var toggleCount = 0
    var resetCount = 0

    composeRule.setContent {
      GitGoodTheme {
        CompactEffortStrip(
          effortValue = effort,
          onEffortChange = { effort = it },
          isFixedThreeSets = fixedThree,
          onToggleSetCountMode = {
            toggleCount++
            fixedThree = !fixedThree
          },
          hasManualPins = hasPins,
          onResetManualPins = { resetCount++ },
        )
      }
    }

    composeRule.onNodeWithTag("effort_strip_intensity").assertTextContains("Recovery")
    composeRule.onNodeWithTag("effort_strip_summary").assertTextContains("-10.0% · ~5 RIR")
    composeRule.onNodeWithTag("effort_strip_set_mode_toggle").assertTextContains("Working sets: 3")
    composeRule.onNodeWithTag("effort_strip_reset_pins").assertDoesNotExist()

    composeRule.onNodeWithTag("effort_strip_set_mode_toggle").performClick()
    assertEquals(1, toggleCount)
    composeRule.onNodeWithTag("effort_strip_set_mode_toggle").assertTextContains("Working sets: Auto")

    effort = 1.0f
    composeRule.onNodeWithTag("effort_strip_intensity").assertTextContains("Light")
    effort = 2.0f
    composeRule.onNodeWithTag("effort_strip_intensity").assertTextContains("Maintaining")
    composeRule.onNodeWithTag("effort_strip_summary").assertTextContains("+0.0% · ~2–3 RIR")
    effort = 3.0f
    composeRule.onNodeWithTag("effort_strip_intensity").assertTextContains("Improvement")
    composeRule.onNodeWithTag("effort_strip_summary").assertTextContains("+1.5% · ~2 RIR")

    effort = 4.0f
    hasPins = true
    composeRule.onNodeWithTag("effort_strip_intensity").assertTextContains("Hard Push")
    composeRule.onNodeWithTag("effort_strip_summary").assertTextContains("+3.0% · ~1 RIR")
    composeRule.onNodeWithTag("effort_strip_reset_pins").assertIsDisplayed().performClick()
    assertEquals(1, resetCount)

    effort = 5.0f
    composeRule.onNodeWithTag("effort_strip_intensity").assertTextContains("All-Out")

    effort = 6.0f
    composeRule.onNodeWithTag("effort_strip_intensity").assertTextContains("To Failure")
    composeRule.onNodeWithTag("effort_strip_summary").assertTextContains("+6.5% · To Failure")
  }

  @Test
  fun muscleSlotCard_invokesPickAutoFillAndRemoveActions() {
    var picked = 0
    var autoFilled = 0
    var removed = 0

    composeRule.setContent {
      GitGoodTheme {
        MuscleSlotCard(
          muscle = MajorMuscleGroup.CHEST,
          targetWorkingSets = 3,
          suggestedExerciseName = "Incline Dumbbell Press",
          onPickExercise = { picked++ },
          onAutoFill = { autoFilled++ },
          onRemove = { removed++ },
        )
      }
    }

    composeRule.onNodeWithText("✦ Chest Slot").assertIsDisplayed()
    composeRule.onNodeWithText("3 sets").assertIsDisplayed()
    composeRule.onNodeWithText("×3 sets").assertDoesNotExist()
    composeRule.onNodeWithTag("muscle_slot_chest_suggestion")
      .assertTextContains("Incline Dumbbell Press", substring = true)
    composeRule.onNodeWithTag("muscle_slot_chest_pick").performClick()
    composeRule.onNodeWithTag("muscle_slot_chest_autofill").performClick()
    composeRule.onNodeWithTag("muscle_slot_chest_remove").performClick()

    assertEquals(1, picked)
    assertEquals(1, autoFilled)
    assertEquals(1, removed)
  }

  @Test
  fun addExerciseMuscleCard_listsAllNineMusclesAndInvokesCallbacks() {
    val clickedMuscles = mutableListOf<MajorMuscleGroup>()
    var searchClicks = 0

    composeRule.setContent {
      GitGoodTheme {
        AddExerciseMuscleCard(
          onMuscleClick = { clickedMuscles += it },
          onSearchAllClick = { searchClicks++ },
          highlightedMuscles = setOf(MajorMuscleGroup.BACK),
        )
      }
    }

    MajorMuscleGroup.entries.forEach { muscle ->
      composeRule.onNodeWithTag("add_exercise_card_muscle_${muscle.name.lowercase()}")
        .assertIsDisplayed()
    }
    composeRule.onNodeWithTag("add_exercise_card_muscle_back").performClick()
    composeRule.onNodeWithTag("add_exercise_card_muscle_legs").performClick()
    composeRule.onNodeWithTag("add_exercise_card_search").assertTextContains("All").performClick()

    assertEquals(listOf(MajorMuscleGroup.BACK, MajorMuscleGroup.LEGS), clickedMuscles)
    assertEquals(1, searchClicks)
  }

  @Test
  fun holdFillButton_distinguishesShortTapFromLongClickAndPointerHold() {
    var shortTaps = 0
    var holdCompletions = 0

    composeRule.setContent {
      GitGoodTheme {
        HoldFillButton(
          onHoldComplete = { holdCompletions++ },
          onShortTap = { shortTaps++ },
          holdDurationMs = 200L,
          modifier = Modifier.testTag("hold_btn"),
        ) {
          Text(text = "6")
        }
      }
    }

    // Short click triggers onShortTap only.
    composeRule.onNodeWithTag("hold_btn").performClick()
    assertEquals(1, shortTaps)
    assertEquals(0, holdCompletions)

    // Deterministic SemanticsActions.OnLongClick triggers onHoldComplete only.
    composeRule.onNodeWithTag("hold_btn").performSemanticsAction(SemanticsActions.OnLongClick)
    assertEquals(1, shortTaps)
    assertEquals(1, holdCompletions)

    // Real pointer hold past holdDurationMs triggers onHoldComplete without firing onShortTap.
    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag("hold_btn").performTouchInput { down(center) }
    composeRule.mainClock.advanceTimeBy(260L)
    composeRule.onNodeWithTag("hold_btn").performTouchInput { up() }
    composeRule.mainClock.advanceTimeBy(150L)
    assertEquals(1, shortTaps)
    assertEquals(2, holdCompletions)
  }

  @Test
  fun nonagonRadar_rendersFullInteractiveAndBeforeAfterAndMiniModes() {
    val clicked = mutableListOf<MajorMuscleGroup>()
    val shares = MajorMuscleGroup.entries.associateWith { it.defaultNonagonShare.toFloat() * 1.1f }
    val beforeShares = MajorMuscleGroup.entries.associateWith { it.defaultNonagonShare.toFloat() * 0.8f }

    composeRule.setContent {
      GitGoodTheme {
        NonagonRadar(
          shares = shares,
          beforeShares = beforeShares,
          neglectedMuscles = setOf(MajorMuscleGroup.FOREARMS),
          onAxisClick = { clicked += it },
        )
        NonagonRadar(
          shares = shares,
          mini = true,
          tagPrefix = "nonagon_mini",
        )
      }
    }

    composeRule.onNodeWithTag("nonagon_radar").assertIsDisplayed()
    composeRule.onNodeWithTag("nonagon_mini").assertIsDisplayed()
    composeRule.onNodeWithText("Target").assertIsDisplayed()
    composeRule.onNodeWithTag("nonagon_radar_axis_legs").assertIsDisplayed()
    composeRule.onNodeWithTag("nonagon_radar_axis_chest").performClick()
    assertEquals(listOf(MajorMuscleGroup.CHEST), clicked)
  }

  @Test
  fun skillBadgeCardioHpBarAndMuscleSetChips_renderAndInvokeClicks() {
    var badgeClicks = 0
    val chipClicks = mutableListOf<MajorMuscleGroup>()
    composeRule.setContent {
      GitGoodTheme {
        ObsidianCard {
          SkillBadge(
            muscle = MajorMuscleGroup.LEGS,
            seasonalLevel = 12,
            lifetimeLevel = 48,
            readinessPct = 82f,
            deltaXpLabel = "+60 XP",
            onClick = { badgeClicks++ },
          )
          CardioHpBar(seasonalLevel = 9, hpPercent = 108, lifetimeLevel = 54, acuteLoad = 270, weeklyCap = 250, zoneLabel = "Overdrive")
          CardioHpBar(seasonalLevel = 9, hpPercent = 76, compact = true, tagPrefix = "cardio_compact")
          MuscleSetChips(
            counts = listOf(MuscleSetCount(MajorMuscleGroup.CHEST, 6), MuscleSetCount(MajorMuscleGroup.TRICEPS, 4), MuscleSetCount(MajorMuscleGroup.SHOULDERS, 3)),
            maxVisible = 2,
            onChipClick = { chipClicks += it },
          )
        }
      }
    }

    composeRule.onNodeWithTag("skill_badge_legs_level", useUnmergedTree = true).assertTextContains("Lv.12")
    composeRule.onNodeWithTag("skill_badge_legs_lifetime", useUnmergedTree = true).assertTextContains("/48")
    composeRule.onNodeWithTag("skill_badge_legs_status", useUnmergedTree = true).assertTextContains("Fresh")
    composeRule.onNodeWithTag("skill_badge_legs_delta", useUnmergedTree = true).assertTextContains("+60 XP")
    composeRule.onNodeWithTag("skill_badge_legs").performClick()
    assertEquals(1, badgeClicks)
    composeRule.onNodeWithTag("cardio_hp_bar_pct").assertTextContains("100%")
    composeRule.onNodeWithTag("cardio_compact_level", useUnmergedTree = true).assertTextContains("HP Lv.9")
    composeRule.onNodeWithTag("muscle_set_chip_chest").performClick()
    composeRule.onNodeWithTag("muscle_set_chip_overflow").assertTextContains("+1")
    assertEquals(listOf(MajorMuscleGroup.CHEST), chipClicks)
  }

  @OptIn(ExperimentalLayoutApi::class)
  @Test
  fun gitGoodIcon_rendersAllVectorDrawableTypes() {
    composeRule.setContent {
      GitGoodTheme {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          GitGoodIconType.entries.forEach { iconType ->
            GitGoodIcon(
              icon = iconType,
              contentDescription = iconType.name,
              modifier = Modifier.testTag("icon_${iconType.name.lowercase()}"),
            )
          }
        }
      }
    }

    GitGoodIconType.entries.forEach { iconType ->
      composeRule.onNodeWithTag("icon_${iconType.name.lowercase()}").assertIsDisplayed()
    }
  }

  @Test
  fun obsidianActionButton_invokesEnabledClickBlocksDisabledAndExposesButtonRole() {
    var enabledClicks = 0
    var disabledClicks = 0
    composeRule.setContent {
      GitGoodTheme {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          ObsidianActionButton(
            label = "+ Add Existing",
            onClick = { enabledClicks++ },
            modifier = Modifier.testTag("btn_enabled"),
          )
          ObsidianActionButton(
            label = "+ Create New",
            enabled = false,
            onClick = { disabledClicks++ },
            modifier = Modifier.testTag("btn_disabled"),
          )
        }
      }
    }

    val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
    composeRule.onNodeWithTag("btn_enabled").assert(isButton).assertIsEnabled().performClick()
    composeRule.onNodeWithTag("btn_disabled").assert(isButton).assertIsNotEnabled().performClick()
    assertEquals(1, enabledClicks)
    assertEquals(0, disabledClicks)
  }
}

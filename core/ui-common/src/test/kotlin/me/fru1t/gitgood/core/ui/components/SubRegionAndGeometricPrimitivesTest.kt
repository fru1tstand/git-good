package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SubRegionAndGeometricPrimitivesTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun compactSubRegionBars_andDeltaBars_fitWithinFoldedWidth() {
    composeRule.setContent {
      val colors = GitGoodTheme.colors
      GitGoodTheme {
        Column(
          modifier = Modifier.width(344.dp).padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          CompactSubRegionBarRow(
            title = "Upper Chest",
            projectedShare = 0.30f,
            targetShare = 0.25f,
            scaleMax = 0.50f,
            projectedPercentLabel = "30%",
            targetPercentLabel = "25%",
            isBonusOnly = false,
            barColor = colors.commit,
            valueColor = colors.commitHi,
            rowTestTag = "sub_target_row",
            bonusTestTag = "sub_target_bonus",
            animationLabel = "sub_target_anim",
          )
          CompactSubRegionBarRow(
            title = "Brachialis",
            projectedShare = 0.14f,
            targetShare = 0f,
            scaleMax = 0.50f,
            projectedPercentLabel = "14%",
            targetPercentLabel = "0%",
            isBonusOnly = true,
            barColor = colors.xp,
            valueColor = colors.xpHi,
            rowTestTag = "sub_bonus_row",
            bonusTestTag = "sub_bonus_pill",
            animationLabel = "sub_bonus_anim",
          )
          CompactSubRegionDeltaBarRow(
            title = "Mid Chest",
            beforePct = 40,
            afterPct = 46,
            deltaPct = 6,
            deltaLabel = "+6%",
            hasAbsorbedXp = true,
            accentColor = colors.xp,
            rowTestTag = "sub_delta_gain",
          )
          CompactSubRegionDeltaBarRow(
            title = "Lower Chest",
            beforePct = 34,
            afterPct = 28,
            deltaPct = -6,
            deltaLabel = "−6%",
            hasAbsorbedXp = true,
            accentColor = colors.xp,
            rowTestTag = "sub_delta_loss",
          )
        }
      }
    }

    composeRule.onNodeWithTag("sub_target_row").assertIsDisplayed()
    composeRule.onNodeWithTag("sub_bonus_pill").assertIsDisplayed()
    composeRule.onNodeWithTag("sub_delta_gain").assertIsDisplayed()
    composeRule.onNodeWithTag("sub_delta_loss").assertIsDisplayed()
    composeRule.onNodeWithText("46%", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("+6%", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("28%", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("−6%", useUnmergedTree = true).assertIsDisplayed()

    val gainBounds = composeRule.onNodeWithTag("sub_delta_gain").getUnclippedBoundsInRoot()
    assertTrue("Expected row right <= 344.dp, got ${gainBounds.right}", gainBounds.right <= 344.dp)
  }

  @Test
  fun floatingGeometricBackdrop_handlesClampingZeroSizeAndScrollParallaxWithoutHanging() {
    var scrollPx by mutableFloatStateOf(0f)
    composeRule.setContent {
      GitGoodTheme {
        Column {
          Box(modifier = Modifier.fillMaxWidth().height(160.dp)) {
            FloatingGeometricBackdrop(
              shapeCount = 25,
              scrollOffsetPx = { scrollPx },
              modifier = Modifier.matchParentSize(),
            )
          }
          Box(modifier = Modifier.size(0.dp)) {
            FloatingGeometricBackdrop(
              shapeCount = 0,
              testTag = "zero_size_backdrop",
              modifier = Modifier.matchParentSize(),
            )
          }
          GitGoodIcon(
            icon = GitGoodIconType.PLUS_MINUS,
            contentDescription = "Sign toggle",
            modifier = Modifier.testTag("plus_minus_icon"),
          )
        }
      }
    }

    composeRule.onNodeWithTag("floating_geometric_backdrop").assertIsDisplayed()
    composeRule.onNodeWithTag("plus_minus_icon").assertIsDisplayed()
    scrollPx = 240f
    composeRule.waitForIdle()
  }

  @Test
  fun nonagonWithBeforeShares_modalScrollState_andCompactOverflowPadding_workCleanly() {
    val shares = MajorMuscleGroup.entries.associateWith { it.defaultNonagonShare.toFloat() }
    val beforeShares = MajorMuscleGroup.entries.associateWith { it.defaultNonagonShare.toFloat() * 0.8f }
    composeRule.setContent {
      val scrollState = rememberScrollState()
      GitGoodTheme {
        ModalScrimScaffold(
          title = "Test",
          onDismiss = {},
          bodyScrollState = scrollState,
        ) {
          NonagonRadar(
            shares = shares,
            beforeShares = beforeShares,
            morphProgress = 0.5f,
            tagPrefix = "morphed_nonagon",
          )
          RowOverflowFallbackMenu(
            actions = listOf(OverflowMenuAction("a", "Action")),
            onActionClick = {},
            tagPrefix = "tight_menu",
            compact = true,
            compactHorizontalPadding = 4.dp,
          )
        }
      }
    }

    composeRule.onNodeWithTag("morphed_nonagon").assertIsDisplayed()
    val triggerNode = composeRule.onNodeWithTag("tight_menu_overflow_trigger")
      .assertIsDisplayed()
      .fetchSemanticsNode()
    assertEquals(triggerNode.boundsInRoot.left, triggerNode.touchBoundsInRoot.left, 0.5f)
    assertEquals(triggerNode.boundsInRoot.top, triggerNode.touchBoundsInRoot.top, 0.5f)
    assertEquals(triggerNode.boundsInRoot.right, triggerNode.touchBoundsInRoot.right, 0.5f)
    assertEquals(triggerNode.boundsInRoot.bottom, triggerNode.touchBoundsInRoot.bottom, 0.5f)
  }

  @Test
  fun depthFixedFactor_mapsFarMidNearLayersExactly() {
    assertEquals(1.00f, depthFixedFactor(0.38f), 0.0001f)
    assertEquals(0.90f, depthFixedFactor(0.68f), 0.0001f)
    assertEquals(0.80f, depthFixedFactor(1.00f), 0.0001f)
  }

  @Test
  fun compactSubRegionDeltaBarRow_respectsStaggerDelayAndNonagonZeroDetailAlpha() {
    var absorbed by mutableStateOf(false)
    composeRule.setContent {
      val colors = GitGoodTheme.colors
      GitGoodTheme {
        Column(modifier = Modifier.width(344.dp).padding(12.dp)) {
          CompactSubRegionDeltaBarRow(
            title = "Upper Back",
            beforePct = 20,
            afterPct = 55,
            deltaPct = 35,
            deltaLabel = "+35%",
            hasAbsorbedXp = absorbed,
            accentColor = colors.xp,
            rowTestTag = "delayed_sub_row",
            animationDelayMillis = 160,
          )
          NonagonRadar(
            shares = defaultNonagonTargetShares(),
            detailAlpha = 0f,
            tagPrefix = "zero_detail_nonagon",
          )
        }
      }
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithText("20%", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("zero_detail_nonagon").assertExists()

    composeRule.mainClock.autoAdvance = false
    Snapshot.withMutableSnapshot { absorbed = true }
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.mainClock.advanceTimeBy(80L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithText("20%", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("55%", useUnmergedTree = true).assertDoesNotExist()

    composeRule.mainClock.advanceTimeBy(340L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithText("55%", useUnmergedTree = true).assertIsDisplayed()
  }
}

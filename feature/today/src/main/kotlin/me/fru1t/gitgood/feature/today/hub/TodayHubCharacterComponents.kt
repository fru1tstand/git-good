package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.ui.components.CardioHpBar
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

internal enum class HudFocusMode {
  OVERVIEW,
  NONAGON,
  SKILL,
}

internal val LEFT_FLANK_MUSCLES = listOf(
  MajorMuscleGroup.CHEST,
  MajorMuscleGroup.SHOULDERS,
  MajorMuscleGroup.BICEPS,
)

@Composable
internal fun UnifiedCharacterCard(
  summary: CharacterSummaryCardUi,
  bodyweightCard: BodyweightCardUi,
  onBodyweightClick: () -> Unit,
  onHeaderClick: () -> Unit,
  onMuscleClick: (MajorMuscleGroup) -> Unit,
) {
  val colors = GitGoodTheme.colors
  var hudMode by remember { mutableStateOf(HudFocusMode.OVERVIEW) }
  var activeMuscle by remember { mutableStateOf(MajorMuscleGroup.CHEST) }

  val isSkillOpen = hudMode == HudFocusMode.SKILL
  val isNonagonOpen = hudMode == HudFocusMode.NONAGON
  val isLeftSide = activeMuscle in LEFT_FLANK_MUSCLES || activeMuscle == MajorMuscleGroup.TRICEPS

  val musclesById = remember(summary.muscles) { summary.muscles.associateBy { it.muscleId } }
  val scoresMap = remember(summary.muscles) { summary.muscles.associate { it.muscleId to it.nonagonScore } }
  val readinessMap = remember(summary.muscles) { summary.muscles.associate { it.muscleId to it.freshnessPct } }
  val neglectedSet = remember(summary.muscles) {
    summary.muscles.filter { it.neglectState == NeglectState.NEGLECTED }.map { it.muscleId }.toSet()
  }

  fun openSkill(group: MajorMuscleGroup) {
    if (hudMode == HudFocusMode.SKILL && activeMuscle == group) {
      hudMode = HudFocusMode.OVERVIEW
    } else {
      activeMuscle = group
      hudMode = HudFocusMode.SKILL
    }
  }

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_character_card"),
    containerColor = colors.card,
    borderColor = colors.borderStrong,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        BodyweightCornerChip(
          card = bodyweightCard,
          onClick = onBodyweightClick,
          modifier = Modifier.weight(1f, fill = false),
        )
        CardioHpBar(
          seasonalLevel = musclesById[MajorMuscleGroup.CARDIO]?.seasonalLevel ?: 1,
          hpPercent = summary.cardioHpPercent,
          compact = true,
          onClick = onHeaderClick,
          tagPrefix = "today_cardio_hp",
          modifier = Modifier
            .padding(start = 10.dp)
            .width(124.dp),
        )
      }

      MuscleBalanceExpandableStrip(
        balancePercent = summary.balancePercent,
        scores = scoresMap,
        readinessByMuscle = readinessMap,
        neglectedMuscles = neglectedSet,
        expanded = isNonagonOpen,
        dimmedForSkill = isSkillOpen,
        onToggle = {
          hudMode = if (isNonagonOpen) HudFocusMode.OVERVIEW else HudFocusMode.NONAGON
        },
        onAxisClick = { muscle -> openSkill(muscle) },
      )

      // Reversible Expanded Level Badge Rail above body stage
      AnimatedVisibility(
        visible = isSkillOpen,
        enter = expandVertically(tween(HUD_DURATION_MS, easing = HUD_EASE)) +
          fadeIn(tween(340, easing = HUD_EASE)),
        exit = shrinkVertically(tween(420, easing = HUD_EASE)) +
          fadeOut(tween(240)),
      ) {
        ExpandedSkillLevelHeaderCard(
          group = activeMuscle,
          node = musclesById[activeMuscle],
          seasonLabel = summary.seasonLabel,
          isLeftSide = isLeftSide,
          visible = isSkillOpen,
          onClose = { hudMode = HudFocusMode.OVERVIEW },
        )
      }

      CharacterBodyStage(
        hudMode = hudMode,
        activeMuscle = activeMuscle,
        isLeftSide = isLeftSide,
        stickFigureMode = summary.stickFigureMode,
        musclesById = musclesById,
        onOpenSkill = { openSkill(it) },
        onResetOverview = { hudMode = HudFocusMode.OVERVIEW },
        onMuscleClick = onMuscleClick,
      )

      AccessoryMusclesRow(
        musclesById = musclesById,
        isSkillOpen = isSkillOpen,
        isNonagonOpen = isNonagonOpen,
        activeMuscle = activeMuscle,
        onOpenSkill = { openSkill(it) },
      )

      HorizontalDivider(color = colors.border)

      AthleteXpStrip(summary = summary, onClick = onHeaderClick)
    }
  }
}

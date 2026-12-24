package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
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
  MajorMuscleGroup.LEGS,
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
  val isLeftSide = activeMuscle in LEFT_FLANK_MUSCLES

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
    contentPadding = PaddingValues(0.dp),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      TodayHubHolographicBackdrop(
        cornerRadius = GitGoodRadii.lg,
        modifier = Modifier.matchParentSize(),
      )

      BoxWithConstraints(
        modifier = Modifier
          .fillMaxWidth()
          .padding(14.dp),
      ) {
        val isCompactCard = maxWidth < 340.dp
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            BodyweightCornerChip(
              card = bodyweightCard,
              compact = isCompactCard,
              onClick = onBodyweightClick,
              modifier = Modifier
                .weight(1f, fill = false)
                .padding(end = 10.dp),
            )
            CardioHpCornerWidget(
              seasonalLevel = musclesById[MajorMuscleGroup.CARDIO]?.seasonalLevel ?: 1,
              hpPercent = summary.cardioHpPercent,
              compact = isCompactCard,
              onClick = onHeaderClick,
              tagPrefix = "today_cardio_hp",
              modifier = Modifier.width(if (isCompactCard) 128.dp else 156.dp),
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

          HorizontalDivider(color = colors.border)

          AthleteXpStrip(summary = summary, onClick = onHeaderClick)
        }
      }
    }
  }
}

@Composable
private fun CardioHpCornerWidget(
  seasonalLevel: Int,
  hpPercent: Int,
  compact: Boolean,
  onClick: () -> Unit,
  tagPrefix: String,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val clampedPct = hpPercent.coerceAtLeast(0)
  val visualFraction by animateFloatAsState(
    targetValue = (clampedPct / 100f).coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 380),
    label = "today_cardio_hp_fill",
  )
  val fillBrush = if (clampedPct > 100) {
    Brush.horizontalGradient(listOf(colors.cardioDeep, colors.cardio, colors.legendaryHi))
  } else {
    Brush.horizontalGradient(listOf(colors.cardioDeep, colors.cardio))
  }
  val labelStyle = if (compact) {
    typography.monoLabelSm.copy(fontWeight = FontWeight.Bold)
  } else {
    typography.monoBodyMd.copy(fontWeight = FontWeight.Bold)
  }
  val trackShape = RoundedCornerShape(GitGoodRadii.xs)

  Column(
    modifier = modifier
      .defaultMinSize(minHeight = 52.dp)
      .clip(RoundedCornerShape(GitGoodRadii.sm))
      .clickable(onClick = onClick)
      .padding(horizontal = 4.dp, vertical = 6.dp)
      .testTag(tagPrefix),
    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "♥ HP Lv.$seasonalLevel",
        style = labelStyle,
        color = colors.cardio,
        maxLines = 1,
        modifier = Modifier.testTag("${tagPrefix}_level"),
      )
      Text(
        text = "$clampedPct%",
        style = labelStyle,
        color = colors.roughDayInk,
        maxLines = 1,
        modifier = Modifier.testTag("${tagPrefix}_pct"),
      )
    }

    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(11.dp)
        .clip(trackShape)
        .background(colors.canvas)
        .border(1.dp, colors.cardioSoftBorder, trackShape)
        .padding(1.5.dp),
    ) {
      Box(
        modifier = Modifier
          .fillMaxHeight()
          .fillMaxWidth(visualFraction)
          .clip(RoundedCornerShape(2.dp))
          .background(fillBrush),
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.4f)
            .background(colors.inkPrimary.copy(alpha = 0.18f)),
        )
      }
      Row(modifier = Modifier.fillMaxSize()) {
        for (i in 0 until 4) {
          Spacer(modifier = Modifier.weight(1f))
          if (i < 3) {
            Box(
              modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(colors.canvas.copy(alpha = 0.55f)),
            )
          }
        }
      }
    }
  }
}

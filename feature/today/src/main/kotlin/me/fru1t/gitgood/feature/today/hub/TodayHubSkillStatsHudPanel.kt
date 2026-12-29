package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.ui.components.CompactSubRegionBarRow
import me.fru1t.gitgood.core.ui.components.HudCornerReticles
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

@Composable
internal fun InlineSkillStatsHudPanel(
  selection: HudSelection,
  node: MuscleNodeUi?,
  musclesById: Map<MajorMuscleGroup, MuscleNodeUi>,
  onMuscleClick: (MajorMuscleGroup) -> Unit,
  onBackClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val freshnessPct = node?.freshnessPct ?: 100f
  val isNeglected = node?.neglectState == NeglectState.NEGLECTED
  val style = ReadinessStyle.from(readinessPct = freshnessPct, isNeglected = isNeglected)
  var selectedWindow by remember(selection) { mutableStateOf("42d") }
  val shape = RoundedCornerShape(GitGoodRadii.lg)
  val primaryMuscle = when (selection) {
    HudSelection.Arms -> TodayHubMuscleMapper.lowestReadinessArmMuscle(musclesById)
    is HudSelection.Single -> selection.muscle
  }

  Box(
    modifier = modifier
      .clip(shape)
      .background(Brush.linearGradient(listOf(colors.elevated.copy(alpha = 0.94f), colors.canvas.copy(alpha = 0.97f))))
      .border(1.dp, if (isNeglected) colors.borderStrong else style.stroke.copy(alpha = 0.55f), shape)
      .testTag("today_muscle_detail_panel"),
  ) {
    HudCornerReticles(color = colors.xp.copy(alpha = 0.45f), modifier = Modifier.matchParentSize())
    Column(
      modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      when (selection) {
        is HudSelection.Single -> SingleMuscleHudBody(
          group = selection.muscle,
          selectedWindow = selectedWindow,
          onWindowSelect = { selectedWindow = it },
          accentStroke = style.stroke,
        )
        HudSelection.Arms -> ArmsHudBreakdownBody(musclesById = musclesById, onMuscleClick = onMuscleClick)
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
          onClick = { onMuscleClick(primaryMuscle) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.xpSoftFill,
          border = BorderStroke(1.dp, colors.xpSoftBorder),
          modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).testTag("today_muscle_detail_open"),
        ) {
          Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(text = "Deep-Dive →", style = typography.monoBodyMd.copy(fontWeight = FontWeight.Bold), color = colors.xpHi, maxLines = 1)
          }
        }
        Surface(
          onClick = onBackClick,
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.interactive,
          border = BorderStroke(1.dp, colors.border),
          modifier = Modifier.defaultMinSize(minHeight = 44.dp).testTag("today_muscle_detail_back"),
        ) {
          Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(text = "Back", style = typography.monoBodyMd, color = colors.inkSecondary, maxLines = 1)
          }
        }
      }
    }
  }
}

@Composable
private fun SingleMuscleHudBody(
  group: MajorMuscleGroup,
  selectedWindow: String,
  onWindowSelect: (String) -> Unit,
  accentStroke: Color,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val subRegions = remember(group) { subRegionEstimatesFor(group) }
  val shiftedRows = remember(subRegions, selectedWindow) {
    subRegions.map { sr ->
      val shift = when (selectedWindow) {
        "7d" -> if (sr.isGap) -4 else 3
        "Season" -> 1
        else -> 0
      }
      val minPct = if (sr.isBonusOnly) 0 else 6
      sr to (sr.actualPct + shift).coerceIn(minPct, 86)
    }
  }
  val scaleMax = remember(shiftedRows) {
    val maxActual = shiftedRows.maxOfOrNull { it.second / 100f } ?: 0f
    val maxTarget = shiftedRows.maxOfOrNull { it.first.targetPct / 100f } ?: 0f
    maxOf(maxActual, maxTarget).coerceAtLeast(0.01f)
  }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      Row(
        modifier = Modifier.clip(RoundedCornerShape(GitGoodRadii.sm)).background(colors.canvas).border(1.dp, colors.border, RoundedCornerShape(GitGoodRadii.sm)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        listOf("7d", "42d", "Season").forEach { tab ->
          val active = selectedWindow == tab
          Box(
            modifier = Modifier.defaultMinSize(minHeight = 36.dp).clip(RoundedCornerShape(GitGoodRadii.xs)).background(if (active) colors.interactive else Color.Transparent).clickable { onWindowSelect(tab) }.padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(text = tab, style = typography.monoLabelSm, color = if (active) colors.inkPrimary else colors.inkMuted, maxLines = 1)
          }
        }
      }
      Text(text = "Sub-Regions", style = typography.monoLabelSm, color = colors.inkMuted, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      shiftedRows.forEach { (sr, actual) ->
        CompactSubRegionBarRow(
          title = sr.name,
          projectedShare = actual / 100f,
          targetShare = sr.targetPct / 100f,
          scaleMax = scaleMax,
          projectedPercentLabel = "$actual%",
          targetPercentLabel = "${sr.targetPct}%",
          isBonusOnly = sr.isBonusOnly,
          barColor = if (sr.isGap) colors.legendary else accentStroke,
          valueColor = if (sr.isGap) colors.legendaryHi else colors.inkSecondary,
          rowTestTag = "today_hud_subregion_${sr.subRegion.name}",
          bonusTestTag = "today_hud_subregion_bonus_${sr.subRegion.name}",
          animationLabel = "today_subregion_${sr.subRegion.name}",
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArmsHudBreakdownBody(
  musclesById: Map<MajorMuscleGroup, MuscleNodeUi>,
  onMuscleClick: (MajorMuscleGroup) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      Text(text = "ARM BREAKDOWN", style = typography.monoLabelSm, color = colors.xp)
      Text(text = "3 Muscles", style = typography.monoLabelSm, color = colors.inkMuted)
    }
    MajorLiftingMuscle.ARMS.memberMuscles.forEach { member ->
      val mNode = musclesById[member]
      val pct = mNode?.freshnessPct ?: 100f
      val neglected = mNode?.neglectState == NeglectState.NEGLECTED
      val mStyle = ReadinessStyle.from(readinessPct = pct, isNeglected = neglected)
      val animFill by animateFloatAsState(targetValue = if (neglected) 0f else (pct / 100f).coerceIn(0.04f, 1f), animationSpec = tween(420, easing = HUD_EASE), label = "arms_member_${member.name}")
      HudStatBarRow(
        title = "${member.displayName} Lv.${mNode?.seasonalLevel ?: 1}/${mNode?.lifetimeLevel ?: 1}",
        valueLabel = if (neglected) "—" else "${pct.roundToInt()}%",
        valueColor = mStyle.ink,
        fillFraction = animFill,
        fillColor = mStyle.stroke,
      )
    }
    FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      MajorLiftingMuscle.ARMS.memberMuscles.forEach { member ->
        Surface(
          onClick = { onMuscleClick(member) },
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = colors.canvas,
          border = BorderStroke(1.dp, colors.borderStrong),
          modifier = Modifier.defaultMinSize(minHeight = 32.dp).testTag("today_arms_deepdive_${member.name}"),
        ) {
          Text(text = "${member.displayName} →", style = typography.monoLabelSm, color = colors.xpHi, maxLines = 1, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
        }
      }
    }
  }
}

@Composable
private fun HudStatBarRow(
  title: String,
  valueLabel: String,
  valueColor: Color,
  fillFraction: Float,
  fillColor: Color,
  targetTrackFraction: Float? = null,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      Text(text = title, style = typography.labelSm, color = colors.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 6.dp))
      Text(text = valueLabel, style = typography.monoLabelSm, color = valueColor, maxLines = 1)
    }
    Box(modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(GitGoodRadii.xs)).background(colors.canvas).border(1.dp, colors.border, RoundedCornerShape(GitGoodRadii.xs))) {
      if (targetTrackFraction != null) Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(targetTrackFraction).background(colors.inkMuted.copy(alpha = 0.2f)))
      Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(fillFraction.coerceIn(0f, 1f)).background(fillColor))
    }
  }
}

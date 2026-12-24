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
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

@Composable
internal fun InlineSkillStatsHudPanel(
  group: MajorMuscleGroup,
  node: MuscleNodeUi?,
  onDeepDiveClick: () -> Unit,
  onBackClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val freshnessPct = node?.freshnessPct ?: 100f
  val isNeglected = node?.neglectState == NeglectState.NEGLECTED
  val style = ReadinessStyle.from(readinessPct = freshnessPct, isNeglected = isNeglected)
  var selectedWindow by remember(group) { mutableStateOf("42d") }

  val subRegions = remember(group) { subRegionEstimatesFor(group) }
  val shape = RoundedCornerShape(GitGoodRadii.lg)

  Box(
    modifier = modifier
      .clip(shape)
      .background(
        Brush.linearGradient(
          listOf(colors.elevated.copy(alpha = 0.94f), colors.canvas.copy(alpha = 0.97f)),
        ),
      )
      .border(1.dp, if (isNeglected) colors.borderStrong else style.stroke.copy(alpha = 0.55f), shape)
      .testTag("today_muscle_detail_panel"),
  ) {
    HudCornerReticles(
      color = colors.xp.copy(alpha = 0.45f),
      modifier = Modifier.matchParentSize(),
    )

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(12.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(GitGoodRadii.sm))
            .background(colors.canvas)
            .border(1.dp, colors.border, RoundedCornerShape(GitGoodRadii.sm))
            .padding(3.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          listOf("7d", "42d", "Season").forEach { tab ->
            val active = selectedWindow == tab
            Box(
              modifier = Modifier
                .defaultMinSize(minHeight = 36.dp)
                .clip(RoundedCornerShape(GitGoodRadii.xs))
                .background(if (active) colors.interactive else Color.Transparent)
                .clickable { selectedWindow = tab }
                .padding(horizontal = 8.dp, vertical = 6.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = tab,
                style = typography.monoLabelSm,
                color = if (active) colors.inkPrimary else colors.inkMuted,
                maxLines = 1,
              )
            }
          }
        }
        Text(
          text = "Sub-Regions",
          style = typography.monoLabelSm,
          color = colors.inkMuted,
          textAlign = TextAlign.End,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        subRegions.forEach { sr ->
          val shift = when (selectedWindow) {
            "7d" -> if (sr.isGap) -4 else 3
            "Season" -> 1
            else -> 0
          }
          val actual = (sr.actualPct + shift).coerceIn(6, 86)
          val animatedFill by animateFloatAsState(
            targetValue = actual / 100f,
            animationSpec = tween(420, easing = HUD_EASE),
            label = "subregion_${sr.name}",
          )

          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = sr.name,
                style = typography.bodyMd,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                  .weight(1f)
                  .padding(end = 6.dp),
              )
              Text(
                text = "$actual%/${sr.targetPct}%",
                style = typography.monoLabelSm,
                color = if (sr.isGap) colors.legendaryHi else colors.inkSecondary,
                maxLines = 1,
              )
            }
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(GitGoodRadii.xs))
                .background(colors.canvas)
                .border(1.dp, colors.border, RoundedCornerShape(GitGoodRadii.xs)),
            ) {
              Box(
                modifier = Modifier
                  .fillMaxHeight()
                  .fillMaxWidth((sr.targetPct / 100f).coerceIn(0.05f, 1f))
                  .background(colors.inkMuted.copy(alpha = 0.2f)),
              )
              Box(
                modifier = Modifier
                  .fillMaxHeight()
                  .fillMaxWidth(animatedFill)
                  .background(if (sr.isGap) colors.legendary else style.stroke),
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          onClick = onDeepDiveClick,
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.xpSoftFill,
          border = BorderStroke(1.dp, colors.xpSoftBorder),
          modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 44.dp)
            .testTag("today_muscle_detail_open"),
        ) {
          Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "Deep-Dive →",
              style = typography.monoBodyMd.copy(fontWeight = FontWeight.Bold),
              color = colors.xpHi,
              maxLines = 1,
            )
          }
        }
        Surface(
          onClick = onBackClick,
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.interactive,
          border = BorderStroke(1.dp, colors.border),
          modifier = Modifier
            .defaultMinSize(minHeight = 44.dp)
            .testTag("today_muscle_detail_back"),
        ) {
          Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "Back",
              style = typography.monoBodyMd,
              color = colors.inkSecondary,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

private data class HudSubRegionEstimate(
  val name: String,
  val targetPct: Int,
  val actualPct: Int,
  val isGap: Boolean = false,
)

private fun subRegionEstimatesFor(group: MajorMuscleGroup): List<HudSubRegionEstimate> = when (group) {
  MajorMuscleGroup.CHEST -> listOf(
    HudSubRegionEstimate("Mid / Sternal", 50, 54),
    HudSubRegionEstimate("Upper Chest", 35, 28, isGap = true),
    HudSubRegionEstimate("Lower Chest", 15, 18),
  )
  MajorMuscleGroup.BACK -> listOf(
    HudSubRegionEstimate("Lats", 45, 48),
    HudSubRegionEstimate("Mid-Back", 35, 34),
    HudSubRegionEstimate("Upper Traps", 20, 18),
  )
  MajorMuscleGroup.SHOULDERS -> listOf(
    HudSubRegionEstimate("Side Delts", 45, 37, isGap = true),
    HudSubRegionEstimate("Front Delts", 25, 38),
    HudSubRegionEstimate("Rear Delts", 30, 25),
  )
  MajorMuscleGroup.LEGS -> listOf(
    HudSubRegionEstimate("Quads", 45, 47),
    HudSubRegionEstimate("Hamstrings", 30, 26, isGap = true),
    HudSubRegionEstimate("Glutes / Calves", 25, 27),
  )
  MajorMuscleGroup.BICEPS -> listOf(
    HudSubRegionEstimate("Long Head", 45, 46),
    HudSubRegionEstimate("Short Head", 35, 34),
    HudSubRegionEstimate("Brachialis", 20, 20),
  )
  MajorMuscleGroup.TRICEPS -> listOf(
    HudSubRegionEstimate("Long Head", 45, 40, isGap = true),
    HudSubRegionEstimate("Lateral Head", 35, 39),
    HudSubRegionEstimate("Medial Head", 20, 21),
  )
  MajorMuscleGroup.CORE -> listOf(
    HudSubRegionEstimate("Upper Abs", 45, 48),
    HudSubRegionEstimate("Lower Abs", 35, 31, isGap = true),
    HudSubRegionEstimate("Obliques", 20, 21),
  )
  MajorMuscleGroup.FOREARMS -> listOf(
    HudSubRegionEstimate("Flexors", 55, 58),
    HudSubRegionEstimate("Extensors", 45, 42),
  )
  MajorMuscleGroup.CARDIO -> listOf(
    HudSubRegionEstimate("Zone 2 Base", 65, 68),
    HudSubRegionEstimate("Threshold Z4", 25, 22),
    HudSubRegionEstimate("VO2 Max Z5", 10, 10),
  )
}

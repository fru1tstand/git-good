package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.FloatingGeometricBackdrop
import me.fru1t.gitgood.core.ui.components.HudCornerReticles
import me.fru1t.gitgood.core.ui.components.NonagonRadar
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun WorkoutBalanceTabContent(
  content: TemplateBuilderContent,
  showSubRegions: Boolean,
  onToggleSubRegions: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val includedRows = remember(content.workoutBalancePreview.nonagonRows) {
    content.workoutBalancePreview.nonagonRows.filter { it.projectedShare > 0f }
  }
  val subGroups = remember(content.workoutBalancePreview.subRegionGroups) {
    content.workoutBalancePreview.subRegionGroups.associateBy { it.muscle }
  }

  if (content.items.isEmpty() || includedRows.isEmpty()) {
    ObsidianCard(
      containerColor = colors.card,
      borderColor = colors.border,
      cornerRadius = GitGoodRadii.md,
      contentPadding = PaddingValues(14.dp),
      modifier = Modifier.fillMaxWidth().testTag("template_builder_empty_balance"),
    ) {
      Text(
        text = "Add an exercise to see muscle balance",
        style = typography.bodyMd,
        color = colors.inkSecondary,
      )
    }
    return
  }

  SubRegionTogglePill(
    showSubRegions = showSubRegions,
    onClick = onToggleSubRegions,
    testTag = "template_builder_toggle_subregions",
  )
  MuscleBalanceBarList(
    nonagonRows = includedRows,
    subRegionGroupsByMuscle = subGroups,
    showSubRegions = showSubRegions,
    showMajorTargetMarkers = false,
  )
}

@Composable
internal fun RotationBalanceTabContent(
  content: TemplateBuilderContent,
  showSubRegions: Boolean,
  onToggleSubRegions: () -> Unit,
  scrollOffsetPx: () -> Float = { 0f },
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val preview = content.rotationBalancePreview

  if (!content.hasRotationContext || preview == null) {
    ObsidianCard(
      containerColor = colors.card,
      borderColor = colors.border,
      cornerRadius = GitGoodRadii.md,
      contentPadding = PaddingValues(14.dp),
      modifier = Modifier.fillMaxWidth().testTag("template_builder_no_rotation_balance"),
    ) {
      Text(
        text = "Add this workout to a rotation to see rotation balance",
        style = typography.bodyMd,
        color = colors.inkSecondary,
      )
    }
    return
  }

  content.rotationContextName?.let { name ->
    Text(
      text = "Rotation: $name",
      style = typography.labelSm,
      color = colors.inkSecondary,
      modifier = Modifier.testTag("template_builder_rotation_name"),
    )
  }

  val hudShape = RoundedCornerShape(GitGoodRadii.lg)
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .clip(hudShape)
      .background(Brush.linearGradient(listOf(colors.elevated.copy(alpha = 0.94f), colors.canvas.copy(alpha = 0.97f))))
      .border(1.dp, colors.xp.copy(alpha = 0.45f), hudShape),
  ) {
    FloatingGeometricBackdrop(
      cornerRadius = GitGoodRadii.lg,
      shapeCount = 7,
      seed = 64,
      scrollOffsetPx = scrollOffsetPx,
      modifier = Modifier.matchParentSize(),
    )
    HudCornerReticles(color = colors.xp.copy(alpha = 0.55f), modifier = Modifier.matchParentSize())
    Box(
      modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
      contentAlignment = Alignment.Center,
    ) {
      NonagonRadar(
        shares = preview.nonagonRows.associate { it.muscle to it.projectedShare },
        targetShares = preview.nonagonRows.associate { it.muscle to it.targetShare },
        mini = false,
        size = 200.dp,
        actualLegendLabel = "Projected",
        tagPrefix = "template_builder_rotation_nonagon",
      )
    }
  }

  SubRegionTogglePill(
    showSubRegions = showSubRegions,
    onClick = onToggleSubRegions,
    testTag = "template_builder_rotation_toggle_subregions",
  )

  val subGroups = remember(preview.subRegionGroups) { preview.subRegionGroups.associateBy { it.muscle } }
  if (preview.nonagonRows.isNotEmpty()) {
    MuscleBalanceBarList(
      nonagonRows = preview.nonagonRows,
      subRegionGroupsByMuscle = subGroups,
      showSubRegions = showSubRegions,
      showMajorTargetMarkers = true,
    )
  }
}

@Composable
private fun SubRegionTogglePill(
  showSubRegions: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
    Surface(
      onClick = onClick,
      shape = RoundedCornerShape(GitGoodRadii.full),
      color = colors.interactive,
      border = BorderStroke(1.dp, if (showSubRegions) colors.xpSoftBorder else colors.borderStrong),
      modifier = Modifier.defaultMinSize(minHeight = 34.dp).testTag(testTag),
    ) {
      Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
        Text(
          text = if (showSubRegions) "Hide sub-regions" else "Show sub-regions",
          style = typography.labelSm,
          color = if (showSubRegions) colors.xpHi else colors.inkPrimary,
        )
      }
    }
  }
}

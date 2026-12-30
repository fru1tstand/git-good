package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Shared Obsidian Forge `[W] [D] [F]` (with non-red `#C084FC` failure badge) plus optional
 * `[RP]` and `[FIN]` attribute pills, reusable in interactive workout rows and read-only history.
 */
@Composable
fun SetAttributePills(
  attributes: SetAttributes,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
  showInactiveWdf: Boolean = true,
  onClick: (() -> Unit)? = null,
) {
  val colors = GitGoodTheme.colors
  val basePills = listOf(
    Triple("W", attributes.warmup, colors.warmup),
    Triple("D", attributes.dropSet, colors.dropset),
    Triple("F", attributes.failure, colors.failure),
  ).filter { showInactiveWdf || it.second }

  val hasAny = basePills.isNotEmpty() || attributes.restPause || attributes.finisher
  if (!hasAny) return

  Row(
    horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
  ) {
    basePills.forEach { (code, active, accent) ->
      AttributeCodePill(code = code, active = active, accent = accent, compact = compact)
    }
    if (attributes.restPause) {
      AttributeCodePill(code = "RP", active = true, accent = colors.modifier, compact = compact)
    }
    if (attributes.finisher) {
      AttributeCodePill(code = "FIN", active = true, accent = colors.modifier, compact = compact)
    }
  }
}

@Composable
private fun AttributeCodePill(
  code: String,
  active: Boolean,
  accent: Color,
  compact: Boolean,
) {
  val colors = GitGoodTheme.colors
  val minDim = if (compact) 20.dp else 24.dp
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = if (active) colors.softFill(accent, 0.20f) else colors.canvas.copy(alpha = 0.55f),
    border = BorderStroke(1.dp, if (active) colors.softBorder(accent, 0.55f) else colors.border),
    modifier = Modifier.defaultMinSize(minWidth = minDim, minHeight = minDim),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(horizontal = if (code.length > 1) 4.dp else 0.dp),
    ) {
      Text(
        text = code,
        style = GitGoodTheme.typography.monoLabelSm.copy(
          fontSize = if (compact) 9.5.sp else 11.sp,
          fontWeight = FontWeight.ExtraBold,
        ),
        color = if (active) accent else colors.inkMuted,
      )
    }
  }
}

/**
 * Shared Obsidian Forge exercise section header with optional superset left rail, subtitle,
 * rest pill (`Ns`), or custom trailing badge slot.
 */
@Composable
fun WorkoutSectionHeaderRow(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  subtitleColor: Color? = null,
  restSeconds: Int? = null,
  isSupersetGroup: Boolean = false,
  supersetAccent: Color? = null,
  titleModifier: Modifier = Modifier,
  titleStyle: TextStyle? = null,
  subtitleStyle: TextStyle? = null,
  trailingContent: (@Composable () -> Unit)? = null,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val resolvedSupersetAccent = supersetAccent ?: colors.supersetColor(0)

  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (isSupersetGroup) {
      Box(
        modifier = Modifier
          .width(4.dp)
          .height(24.dp)
          .clip(RoundedCornerShape(GitGoodRadii.full))
          .background(resolvedSupersetAccent),
      )
    }
    Column(
      modifier = Modifier.weight(1f).then(titleModifier),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = title,
        style = titleStyle ?: typography.titleMd.copy(fontWeight = FontWeight.Bold),
        color = colors.inkPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = subtitleStyle ?: typography.labelSm,
          color = subtitleColor ?: colors.inkMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    if (trailingContent != null) {
      trailingContent()
    } else if (restSeconds != null) {
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GitGoodIcon(
            icon = GitGoodIconType.REST,
            contentDescription = null,
            tint = colors.inkSecondary,
            size = 13.dp,
          )
          Text(
            text = "${restSeconds}s",
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
          )
        }
      }
    }
  }
}

/** Read-only achieved-set badge matching `CompletedWorkoutSetRow` (`commit` green or `legendary` gold). */
@Composable
fun SetAchievedBadge(
  label: String,
  isPr: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  Surface(
    shape = RoundedCornerShape(GitGoodRadii.sm),
    color = if (isPr) colors.legendarySoftFill else colors.commitSoftFill,
    border = BorderStroke(1.dp, if (isPr) colors.legendarySoftBorder else colors.commitSoftBorder),
    modifier = modifier.defaultMinSize(minWidth = 42.dp, minHeight = 28.dp),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
      Text(
        text = label,
        style = GitGoodTheme.typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
        color = if (isPr) colors.legendaryHi else colors.commitHi,
        maxLines = 1,
        softWrap = false,
      )
    }
  }
}

/** Legendary gold PR pill shared across workout rows and commit history cards. */
@Composable
fun SetPrBadge(
  label: String = "PR",
  modifier: Modifier = Modifier,
  icon: GitGoodIconType? = GitGoodIconType.TROPHY,
) {
  val colors = GitGoodTheme.colors
  Surface(
    shape = RoundedCornerShape(GitGoodRadii.xs),
    color = colors.legendarySoftFill,
    border = BorderStroke(1.dp, colors.legendarySoftBorder),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
      horizontalArrangement = Arrangement.spacedBy(3.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (icon != null) {
        GitGoodIcon(
          icon = icon,
          contentDescription = null,
          tint = colors.legendaryHi,
          size = 12.dp,
        )
      }
      Text(
        text = label,
        style = GitGoodTheme.typography.monoMicro.copy(fontWeight = FontWeight.ExtraBold),
        color = colors.legendaryHi,
      )
    }
  }
}

/** Compact accented status pill (`SUPERSET`, `SWAPPED`, `RIR: ...`, `CUT SHORT`). */
@Composable
fun SetStatusTagPill(
  label: String,
  accent: Color,
  modifier: Modifier = Modifier,
  leadingIcon: GitGoodIconType? = null,
) {
  val colors = GitGoodTheme.colors
  Surface(
    shape = RoundedCornerShape(GitGoodRadii.xs),
    color = colors.softFill(accent, alpha = 0.16f),
    border = BorderStroke(1.dp, colors.softBorder(accent, alpha = 0.45f)),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
      horizontalArrangement = Arrangement.spacedBy(3.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (leadingIcon != null) {
        GitGoodIcon(
          icon = leadingIcon,
          contentDescription = null,
          tint = accent,
          size = 11.dp,
        )
      }
      Text(
        text = label,
        style = GitGoodTheme.typography.monoMicro.copy(fontWeight = FontWeight.Bold),
        color = accent,
      )
    }
  }
}

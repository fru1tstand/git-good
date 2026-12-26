package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Planned exercise / superset section header matching mock (`Title` + `💤 Ns` badge).
 * Tap opens Exercise Scrim; stationary hold-drag reorders sections; TalkBack `customActions`
 * expose accessible Move Section Up/Down parity per ADR-016 without any visible `⋮` button.
 */
@Composable
fun ActiveWorkoutSectionHeader(
  section: ActiveDraftSectionItem,
  sectionIndex: Int,
  totalSections: Int,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
  dragModifier: Modifier = Modifier,
  canClickHeader: () -> Boolean = { true },
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val primary = section.exercises.first()
  val titleText = if (section.isSupersetGroup && section.exercises.size > 1) {
    section.exercises.joinToString(" + ") { it.customSectionTitle ?: it.canonicalName }
  } else {
    primary.customSectionTitle ?: primary.canonicalName
  }

  val talkBackActions = buildList {
    add(
      CustomAccessibilityAction("Open exercise details") {
        onEvent(ActiveWorkoutUiEvent.ExerciseHeaderClicked(primary.draftExerciseId))
        true
      },
    )
    if (sectionIndex > 0) {
      add(
        CustomAccessibilityAction("Move section up") {
          onEvent(ActiveWorkoutUiEvent.MoveSection(section.sectionId, -1))
          true
        },
      )
    }
    if (sectionIndex < totalSections - 1) {
      add(
        CustomAccessibilityAction("Move section down") {
          onEvent(ActiveWorkoutUiEvent.MoveSection(section.sectionId, 1))
          true
        },
      )
    }
  }

  val summary = buildList {
    primary.stationSnapshot.presetName?.let { add(it) }
    primary.setupNotes?.takeIf { it.isNotBlank() }?.let { add(it) }
    if (primary.hasActiveInjury) add("⚠ Injury")
    if (primary.isCutShort) add("Cut Short")
    if (section.isSupersetGroup) add("Superset")
  }.joinToString(" · ")

  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(top = 6.dp)
      .then(dragModifier)
      .clip(RoundedCornerShape(GitGoodRadii.md))
      .semantics { customActions = talkBackActions }
      .testTag("workout_section_${section.sectionId}_header")
      .clickable {
        if (canClickHeader()) {
          onEvent(ActiveWorkoutUiEvent.ExerciseHeaderClicked(primary.draftExerciseId))
        }
      }
      .padding(horizontal = 6.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (section.isSupersetGroup) {
      Box(
        modifier = Modifier
          .width(4.dp)
          .height(24.dp)
          .clip(RoundedCornerShape(GitGoodRadii.full))
          .background(colors.supersetColor(0)),
      )
    }
    Column(
      modifier = Modifier
        .weight(1f)
        .testTag("workout_exercise_${primary.draftExerciseId}_header"),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = titleText,
        style = typography.titleMd.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
        color = colors.inkPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (summary.isNotEmpty()) {
        Text(
          text = summary,
          style = typography.labelSm,
          color = if (primary.hasActiveInjury) colors.injury else colors.inkMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    Surface(
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = colors.card,
      border = BorderStroke(1.dp, colors.border),
    ) {
      Text(
        text = "💤 ${primary.restSecondsEffective}s",
        style = typography.monoLabelSm,
        color = colors.inkSecondary,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      )
    }
  }
}

/** Helper resolving the owning [ActiveDraftExerciseItem] for a set inside a section. */
fun resolveExerciseForSet(
  section: ActiveDraftSectionItem,
  draftExerciseId: String,
): ActiveDraftExerciseItem =
  section.exercises.firstOrNull { it.draftExerciseId == draftExerciseId }
    ?: section.exercises.first()

package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.ui.components.FadingHorizontalChipRow
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.WorkoutSectionHeaderRow
import me.fru1t.gitgood.core.ui.components.shortLabel
import me.fru1t.gitgood.core.ui.displayLabel
import me.fru1t.gitgood.core.ui.shortLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

/**
 * Planned exercise / superset section header matching mock (`Title` + rest `Ns` badge).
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

  val snap = primary.stationSnapshot
  val riggingParts = buildList {
    if (snap.implementCount > 1) add("${snap.implementCount}×")
    if (snap.pulleyRatio != 1.0) add("${snap.pulleyRatio}:1")
  }
  val summary = buildList {
    snap.presetName?.let { add(it) }
    if (riggingParts.isNotEmpty()) add(riggingParts.joinToString(" "))
    if (primary.defaultLoadMode != LoadMode.COMBINED_BILATERAL) {
      add(primary.defaultLoadMode.displayLabel())
    }
    primary.targetZone?.let { add(it.shortLabel()) }
    primary.setupNotes?.takeIf { it.isNotBlank() }?.let { add(it) }
    if (primary.isCutShort) add("Cut Short")
    if (section.isSupersetGroup) add("Superset")
  }.joinToString(" · ")

  val fatigueWarnings = remember(section.exercises) {
    section.exercises
      .flatMap { it.preFatigueWarnings }
      .groupBy { it.muscleId }
      .values
      .mapNotNull { group -> group.minByOrNull { it.readinessPct } }
      .sortedBy { it.readinessPct }
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(top = 6.dp)
      .then(dragModifier),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    WorkoutSectionHeaderRow(
      title = titleText,
      subtitle = summary.takeIf { it.isNotEmpty() },
      subtitleColor = if (primary.hasActiveInjury) colors.injury else colors.inkMuted,
      restSeconds = primary.restSecondsEffective,
      isSupersetGroup = section.isSupersetGroup,
      supersetAccent = colors.supersetColor(0),
      titleModifier = Modifier.testTag("workout_exercise_${primary.draftExerciseId}_header"),
      trailingContent = if (primary.hasActiveInjury) {
        {
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = RoundedCornerShape(GitGoodRadii.sm),
              color = colors.legendarySoftFill,
              border = BorderStroke(1.dp, colors.legendarySoftBorder),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                GitGoodIcon(GitGoodIconType.WARNING, contentDescription = null, tint = colors.injury, size = 12.dp)
                Text("Injury", style = GitGoodTheme.typography.monoLabelSm, color = colors.injury)
              }
            }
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
                GitGoodIcon(GitGoodIconType.REST, contentDescription = null, tint = colors.inkSecondary, size = 13.dp)
                Text("${primary.restSecondsEffective}s", style = GitGoodTheme.typography.monoLabelSm, color = colors.inkSecondary)
              }
            }
          }
        }
      } else null,
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(GitGoodRadii.md))
        .semantics { customActions = talkBackActions }
        .testTag("workout_section_${section.sectionId}_header")
        .clickable {
          if (canClickHeader()) {
            onEvent(ActiveWorkoutUiEvent.ExerciseHeaderClicked(primary.draftExerciseId))
          }
        }
        .padding(horizontal = 6.dp, vertical = 6.dp),
    )

    if (fatigueWarnings.isNotEmpty()) {
      FadingHorizontalChipRow(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 6.dp)
          .testTag("workout_section_${section.sectionId}_fatigue_pills"),
      ) {
        items(fatigueWarnings, key = { it.muscleId.name }) { warning ->
          val style = ReadinessStyle.from(warning.readinessPct)
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.full),
            color = style.fill,
            border = BorderStroke(1.dp, style.stroke.copy(alpha = 0.65f)),
            modifier = Modifier
              .semantics(mergeDescendants = true) {}
              .testTag("workout_fatigue_pill_${section.sectionId}_${warning.muscleId.name.lowercase()}"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              MuscleIcon(muscle = warning.muscleId, tint = style.stroke, size = 13.dp)
              Text(
                text = "${warning.muscleId.shortLabel} ${warning.readinessPct.roundToInt()}%",
                style = GitGoodTheme.typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
                color = style.ink,
                maxLines = 1,
              )
            }
          }
        }
      }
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

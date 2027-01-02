package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.RirDisplayFormatters
import me.fru1t.gitgood.core.ui.components.horizontalEdgeFade
import me.fru1t.gitgood.core.ui.formatWorkoutSentimentLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun AmendSegmentCard(
  segment: AmendSegmentEditUi,
  totalSegments: Int,
  unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  onEvent: (CommitDetailUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(12.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("amend_segment_${segment.segmentId}"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      if (totalSegments > 1) {
        Text(
          text = "Workout ${segment.segmentNumber} of $totalSegments",
          style = typography.titleMd,
          color = colors.inkPrimary,
        )
      }

      val sentimentScrollState = rememberScrollState()
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalEdgeFade(sentimentScrollState)
          .horizontalScroll(sentimentScrollState),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        WorkoutSentiment.entries.forEach { sentiment ->
          val selected = segment.overallSentiment == sentiment
          FilterChip(
            selected = selected,
            onClick = {
              val next = if (selected) null else sentiment
              onEvent(CommitDetailUiEvent.AmendSegmentSentimentSelected(segment.segmentId, next))
            },
            label = { Text(text = formatWorkoutSentimentLabel(sentiment), style = typography.monoMicro) },
            colors = amendFilterChipColors(),
            modifier = Modifier.testTag("amend_sentiment_${segment.segmentId}_${sentiment.name}"),
          )
        }
      }

      OutlinedTextField(
        value = segment.debriefNote,
        onValueChange = {
          onEvent(CommitDetailUiEvent.AmendSegmentNoteChanged(segment.segmentId, it))
        },
        label = { Text(text = "Workout Debrief Note", style = typography.labelSm) },
        colors = amendTextFieldColors(),
        shape = RoundedCornerShape(GitGoodRadii.sm),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("amend_segment_note_${segment.segmentId}"),
      )

      HorizontalDivider(color = colors.border)

      segment.sections.forEach { section ->
        section.exercises.forEach { ex ->
          AmendExerciseEditorCard(
            segmentId = segment.segmentId,
            exercise = ex,
            unitSystem = unitSystem,
            onEvent = onEvent,
          )
        }
      }

      OutlinedButton(
        onClick = { onEvent(CommitDetailUiEvent.AmendRequestAddExercise(segment.segmentId)) },
        shape = RoundedCornerShape(GitGoodRadii.sm),
        border = BorderStroke(1.dp, colors.xpSoftBorder),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = colors.xpSoftFill,
          contentColor = colors.xpHi,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("amend_add_exercise_${segment.segmentId}"),
      ) {
        Text(text = "+ Add Exercise", style = typography.labelSm.copy(fontWeight = FontWeight.Bold))
      }
    }
  }
}

@Composable
private fun AmendExerciseEditorCard(
  segmentId: String,
  exercise: AmendExerciseEditUi,
  unitSystem: UnitSystem,
  onEvent: (CommitDetailUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp)
      .testTag("amend_exercise_${exercise.localKey}"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = exercise.canonicalName,
        style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
        color = colors.inkPrimary,
        modifier = Modifier.weight(1f),
      )
      RowOverflowFallbackMenu(
        actions = listOf(
          OverflowMenuAction(id = "add_set", label = "+ Add Set"),
          OverflowMenuAction(id = "remove_ex", label = "Remove Exercise", isDestructive = true),
        ),
        onActionClick = { action ->
          when (action.id) {
            "add_set" -> onEvent(CommitDetailUiEvent.AmendAddSet(segmentId, exercise.localKey))
            "remove_ex" -> onEvent(
              CommitDetailUiEvent.AmendRemoveExercise(segmentId, exercise.localKey),
            )
          }
        },
        tagPrefix = "amend_ex_${exercise.localKey}",
      )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      RirFeedback.entries.forEach { rir ->
        val selected = exercise.rirFeedback == rir
        FilterChip(
          selected = selected,
          onClick = {
            onEvent(
              CommitDetailUiEvent.AmendExerciseRirSelected(
                segmentId = segmentId,
                exerciseKey = exercise.localKey,
                rir = if (selected) null else rir,
              ),
            )
          },
          label = { Text(text = RirDisplayFormatters.splitLabel(rir).first, style = typography.monoMicro) },
          colors = amendFilterChipColors(),
          modifier = Modifier.testTag("amend_rir_${exercise.localKey}_${rir.name}"),
        )
      }
    }

    exercise.sets.forEachIndexed { idx, set ->
      val anchorUnitLabel = UnitFormatters.anchorUnitLabel(
        dimension = exercise.anchorDimension,
        inputUnit = set.stationSnapshot.inputUnit,
        unitSystem = unitSystem,
        preferredSpeedUnit = exercise.preferredSpeedUnit,
      )
      val reactiveUnitLabel = UnitFormatters.reactiveUnitLabel(
        dimension = exercise.reactiveDimension,
        unitSystem = unitSystem,
      ).replaceFirstChar { it.uppercase() }
      AmendSetRowEditor(
        segmentId = segmentId,
        exerciseKey = exercise.localKey,
        setIndex = idx,
        totalSets = exercise.sets.size,
        set = set,
        anchorLabel = anchorUnitLabel,
        reactiveLabel = reactiveUnitLabel,
        onEvent = onEvent,
      )
    }

    TextButton(
      onClick = { onEvent(CommitDetailUiEvent.AmendAddSet(segmentId, exercise.localKey)) },
      modifier = Modifier.testTag("amend_add_set_${exercise.localKey}"),
    ) {
      Text(text = "+ Add Set", style = typography.labelSm, color = colors.xpHi)
    }
  }
}

@Composable
internal fun amendTextFieldColors() = OutlinedTextFieldDefaults.colors(
  focusedTextColor = GitGoodTheme.colors.inkPrimary,
  unfocusedTextColor = GitGoodTheme.colors.inkPrimary,
  focusedBorderColor = GitGoodTheme.colors.xp,
  unfocusedBorderColor = GitGoodTheme.colors.borderStrong,
  focusedLabelColor = GitGoodTheme.colors.xpHi,
  unfocusedLabelColor = GitGoodTheme.colors.inkSecondary,
  cursorColor = GitGoodTheme.colors.xp,
)

@Composable
private fun amendFilterChipColors() = FilterChipDefaults.filterChipColors(
  containerColor = GitGoodTheme.colors.completed,
  labelColor = GitGoodTheme.colors.inkSecondary,
  selectedContainerColor = GitGoodTheme.colors.xpSoftFill,
  selectedLabelColor = GitGoodTheme.colors.xpHi,
)

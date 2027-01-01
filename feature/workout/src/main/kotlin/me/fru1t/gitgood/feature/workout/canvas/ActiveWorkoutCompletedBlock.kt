package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.RirDisplayFormatters
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val COMPLETED_SLIDE_ZINDEX_MS = 360L

internal data class CompletedSetAnimStates(
  val burstingPrSetIds: MutableState<Set<String>>,
  val slidingSetIds: State<Set<String>>,
)

/** Tracks newly-completed PR bursts and transient slide-up z-index elevation on [content]. */
@Composable
internal fun rememberCompletedSetAnimStates(content: ActiveWorkoutSuccessContent): CompletedSetAnimStates {
  val animScope = rememberCoroutineScope()
  var initialCompletedIds by remember(content.draftId) {
    mutableStateOf(content.unifiedCompletedSets.map { it.set.setId }.toSet())
  }
  var seenBurstIds by remember(content.draftId) { mutableStateOf<Set<String>>(emptySet()) }
  var seenSlidingIds by remember(content.draftId) {
    mutableStateOf(content.unifiedCompletedSets.map { it.set.setId }.toSet())
  }
  val burstingPrSetIdsState = remember(content.draftId) { mutableStateOf<Set<String>>(emptySet()) }
  val slidingSetIdsState = remember(content.draftId) { mutableStateOf<Set<String>>(emptySet()) }
  val completedSnapshotKey = remember(content.unifiedCompletedSets) {
    content.unifiedCompletedSets.map { it.set.setId to it.set.isPrFlagged }
  }

  LaunchedEffect(content.draftId, completedSnapshotKey) {
    val currentIds = content.unifiedCompletedSets.map { it.set.setId }.toSet()
    initialCompletedIds = initialCompletedIds.intersect(currentIds)
    seenBurstIds = seenBurstIds.intersect(currentIds)
    seenSlidingIds = seenSlidingIds.intersect(currentIds)
    slidingSetIdsState.value = slidingSetIdsState.value.intersect(currentIds)

    val newlyCompletedPr = content.unifiedCompletedSets
      .filter { it.set.isPrFlagged && it.set.setId !in initialCompletedIds && it.set.setId !in seenBurstIds }
      .map { it.set.setId }
    if (newlyCompletedPr.isNotEmpty()) {
      seenBurstIds = seenBurstIds + newlyCompletedPr
      burstingPrSetIdsState.value = burstingPrSetIdsState.value + newlyCompletedPr
    }
    val newlySlid = currentIds - seenSlidingIds
    if (newlySlid.isNotEmpty()) {
      seenSlidingIds = seenSlidingIds + newlySlid
      slidingSetIdsState.value = slidingSetIdsState.value + newlySlid
      animScope.launch {
        delay(COMPLETED_SLIDE_ZINDEX_MS)
        slidingSetIdsState.value = slidingSetIdsState.value - newlySlid
      }
    }
  }
  return remember(burstingPrSetIdsState, slidingSetIdsState) {
    CompletedSetAnimStates(burstingPrSetIdsState, slidingSetIdsState)
  }
}

/** Emits the Unified Completed Block header, completed rows, and Quick RIR prompts into [LazyColumn]. */
internal fun LazyListScope.unifiedCompletedBlockItems(
  content: ActiveWorkoutSuccessContent,
  unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  animStates: CompletedSetAnimStates,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  itemAnimModifier: LazyItemScope.() -> Modifier,
) {
  if (content.unifiedCompletedSets.isEmpty()) return

  item(key = "unified_completed_header") {
    SectionBlockLabel(
      text = "COMPLETED · ${content.unifiedCompletedSets.size}",
      tag = "workout_completed_block_header",
      accentColor = GitGoodTheme.colors.commit,
      modifier = itemAnimModifier(),
    )
  }
  items(items = content.unifiedCompletedSets, key = { "set_${it.set.setId}" }) { row ->
    val isBursting = row.set.setId in animStates.burstingPrSetIds.value
    val isSliding = row.set.setId in animStates.slidingSetIds.value
    val rowZIndex = when {
      isBursting -> 30f
      isSliding -> 20f
      else -> 0f
    }
    Box(modifier = itemAnimModifier().zIndex(rowZIndex)) {
      CompletedWorkoutSetRow(
        row = row,
        callbacks = remember(onEvent) { activeWorkoutSetRowCallbacks(onEvent) },
        unitSystem = unitSystem,
        isPrBursting = isBursting,
        onPrBurstFinished = {
          animStates.burstingPrSetIds.value = animStates.burstingPrSetIds.value - row.set.setId
        },
      )
    }
  }
  if (content.finishedExercisesForRir.isNotEmpty()) {
    item(key = "unified_completed_rir") {
      Column(modifier = itemAnimModifier(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        content.finishedExercisesForRir.forEach { ex ->
          QuickRirSelectorRow(
            draftExerciseId = ex.draftExerciseId,
            exerciseName = ex.customSectionTitle ?: ex.canonicalName,
            selectedRir = ex.rirFeedback,
            onHeaderClick = { onEvent(ActiveWorkoutUiEvent.ExerciseHeaderClicked(ex.draftExerciseId)) },
            onSelect = { rir -> onEvent(ActiveWorkoutUiEvent.SetExerciseRir(ex.draftExerciseId, rir)) },
          )
        }
      }
    }
  }
}

/** Per-exercise Quick RIR selector (`Easy (4+ RIR)` / `Moderate (~2 RIR)` / `Hard (0–1 RIR)`). */
@Composable
fun QuickRirSelectorRow(
  draftExerciseId: String,
  exerciseName: String,
  selectedRir: RirFeedback?,
  onHeaderClick: () -> Unit,
  onSelect: (RirFeedback?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isAnswered = selectedRir != null
  val animSpecColor = tween<androidx.compose.ui.graphics.Color>(durationMillis = 240)
  val animSpecDp = tween<Dp>(durationMillis = 240)

  val cardContainer by animateColorAsState(
    targetValue = if (isAnswered) colors.card.copy(alpha = 0.55f) else colors.card,
    animationSpec = animSpecColor,
    label = "rir_card_bg",
  )
  val cardBorder by animateColorAsState(
    targetValue = if (isAnswered) colors.border.copy(alpha = 0.6f) else colors.commitSoftBorder,
    animationSpec = animSpecColor,
    label = "rir_card_border",
  )
  val cardVerticalPad by animateDpAsState(if (isAnswered) 6.dp else 10.dp, animSpecDp, label = "rir_vpad")
  val columnSpacing by animateDpAsState(if (isAnswered) 4.dp else 8.dp, animSpecDp, label = "rir_gap")
  val btnVerticalPad by animateDpAsState(if (isAnswered) 4.dp else 8.dp, animSpecDp, label = "rir_btn_pad")
  val titleColor by animateColorAsState(
    targetValue = if (isAnswered) colors.inkMuted else colors.inkPrimary,
    animationSpec = animSpecColor,
    label = "rir_title_ink",
  )

  ObsidianCard(
    containerColor = cardContainer,
    borderColor = cardBorder,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = cardVerticalPad),
    modifier = modifier.fillMaxWidth().testTag("workout_rir_$draftExerciseId"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(columnSpacing)) {
      Text(
        text = exerciseName,
        style = if (isAnswered) typography.labelSm else typography.bodyMd.copy(fontWeight = FontWeight.Bold),
        color = titleColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clickable(onClick = onHeaderClick),
      )
      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
            RirFeedback.EASY to colors.commit,
            RirFeedback.MODERATE to colors.xp,
            RirFeedback.HARD to colors.failure,
          ).forEach { (rir, accent) ->
            val (title, range) = RirDisplayFormatters.splitLabel(rir)
            val selected = selectedRir == rir
            val nextValue = if (selected) null else rir
            val btnContainer by animateColorAsState(
              targetValue = when {
                selected && isAnswered -> colors.softFill(accent, 0.14f)
                selected -> colors.softFill(accent, 0.24f)
                isAnswered -> colors.canvas.copy(alpha = 0.45f)
                else -> colors.interactive
              },
              animationSpec = animSpecColor,
              label = "rir_btn_bg_${rir.name}",
            )
            val btnBorder by animateColorAsState(
              targetValue = when {
                selected && isAnswered -> colors.softBorder(accent, 0.35f)
                selected -> accent
                isAnswered -> colors.border.copy(alpha = 0.45f)
                else -> colors.borderStrong
              },
              animationSpec = animSpecColor,
              label = "rir_btn_border_${rir.name}",
            )
            val btnInk by animateColorAsState(
              targetValue = when {
                selected && isAnswered -> accent.copy(alpha = 0.78f)
                selected -> accent
                isAnswered -> colors.inkMuted
                else -> colors.inkSecondary
              },
              animationSpec = animSpecColor,
              label = "rir_btn_ink_${rir.name}",
            )
            Surface(
              onClick = { onSelect(nextValue) },
              shape = RoundedCornerShape(GitGoodRadii.sm),
              color = btnContainer,
              border = BorderStroke(1.dp, btnBorder),
              modifier = Modifier
                .weight(1f)
                .testTag("workout_rir_${draftExerciseId}_${rir.name.lowercase()}"),
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = btnVerticalPad),
              ) {
                Text(
                  text = title,
                  style = typography.monoLabelSm.copy(
                    fontSize = if (isAnswered) 10.sp else 11.5.sp,
                    fontWeight = if (selected || !isAnswered) FontWeight.Bold else FontWeight.Medium,
                  ),
                  color = btnInk,
                  maxLines = 1,
                  softWrap = false,
                )
                Text(
                  text = range,
                  style = typography.monoMicro.copy(
                    fontSize = if (isAnswered) 9.sp else 10.sp,
                  ),
                  color = btnInk.copy(alpha = 0.85f),
                  maxLines = 1,
                  softWrap = false,
                )
              }
            }
          }
        }
      }
    }
  }
}

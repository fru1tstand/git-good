package me.fru1t.gitgood.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private val ScrimSlideEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private const val SCRIM_FADE_MS = 240
private const val SHEET_SLIDE_MS = 260
private const val SHEET_EXIT_MS = 200

/**
 * Obsidian Forge bottom-scrim container with:
 * - `240ms` scrim fade-in (`scrim_backdrop`)
 * - `260ms` `CubicBezier(0.22, 1, 0.36, 1)` slide-up sheet entrance (`scrim_sheet`)
 * - vertical drag-down-to-dismiss gesture on the top drag handle (`scrim_drag_handle`)
 * - optional dismiss button (`scrim_dismiss`), optional drag handle hint (`scrim_drag_handle_hint`),
 *   scrollable body (`scrim_body`), and optional footer slot.
 */
@Composable
fun ModalScrimScaffold(
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  dismissBehavior: ScrimDismissBehavior = ScrimDismissBehavior.CLOSE,
  dismissLabel: String = dismissBehavior.defaultDismissLabel,
  dismissAsCloseIcon: Boolean = false,
  showDismissButton: Boolean = true,
  dragHandleHint: String? = dismissBehavior.defaultDragHandleHint,
  dismissSignal: Int = 0,
  bodyScrollState: ScrollState = rememberScrollState(),
  header: @Composable () -> Unit,
  footer: (@Composable () -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val scope = rememberCoroutineScope()
  val currentOnDismiss by rememberUpdatedState(onDismiss)
  val backdropInteraction = remember { MutableInteractionSource() }

  val scrimAlpha = remember { Animatable(0f) }
  val sheetProgress = remember { Animatable(0f) }
  val dragOffsetY = remember { Animatable(0f) }
  var sheetHeightPx by remember { mutableFloatStateOf(0f) }
  var isDismissing by remember { mutableStateOf(false) }

  val fallbackSlidePx = remember(density) { with(density) { 48.dp.toPx() } }
  val maxDismissDragPx = remember(density) { with(density) { 110.dp.toPx() } }

  LaunchedEffect(Unit) {
    launch { scrimAlpha.animateTo(1f, tween(SCRIM_FADE_MS)) }
    launch { sheetProgress.animateTo(1f, tween(SHEET_SLIDE_MS, easing = ScrimSlideEase)) }
  }

  val animatedDismiss: () -> Unit = {
    focusManager.clearFocus()
    keyboardController?.hide()
    if (!isDismissing) {
      isDismissing = true
      scope.launch {
        try {
          val fadeJob = launch { scrimAlpha.animateTo(0f, tween(SHEET_EXIT_MS)) }
          val slideJob = launch { sheetProgress.animateTo(0f, tween(SHEET_EXIT_MS, easing = ScrimSlideEase)) }
          fadeJob.join()
          slideJob.join()
          currentOnDismiss()
          // Yield one frame so a normal unmounting host leaves composition without an alpha=1f flash.
          withFrameNanos { }
          if (coroutineContext.isActive) {
            dragOffsetY.snapTo(0f)
            scrimAlpha.snapTo(1f)
            sheetProgress.snapTo(1f)
          }
        } finally {
          isDismissing = false
        }
      }
    }
  }

  val slideSpanPx = if (sheetHeightPx > 0f) sheetHeightPx else fallbackSlidePx
  val dismissThresholdPx = (sheetHeightPx * 0.28f)
    .takeIf { sheetHeightPx > 0f }
    ?.coerceAtMost(maxDismissDragPx)
    ?: with(density) { 72.dp.toPx() }
  val dragScrimFactor = (1f - (dragOffsetY.value / (dismissThresholdPx * 2.2f))).coerceIn(0.25f, 1f)
  val snapBack: () -> Unit = {
    if (!isDismissing) {
      scope.launch {
        dragOffsetY.animateTo(0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
      }
    }
  }

  LaunchedEffect(dismissSignal) {
    if (dismissSignal > 0) animatedDismiss()
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
    Box(
      modifier = Modifier
        .matchParentSize()
        .graphicsLayer { alpha = scrimAlpha.value * dragScrimFactor }
        .background(colors.scrim)
        .testTag("scrim_backdrop")
        .clickable(interactionSource = backdropInteraction, indication = null, onClick = animatedDismiss),
    )
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .onSizeChanged { sheetHeightPx = it.height.toFloat() }
        .graphicsLayer {
          translationY = (1f - sheetProgress.value) * slideSpanPx + dragOffsetY.value
          alpha = sheetProgress.value.coerceIn(0f, 1f)
        }
        .testTag("scrim_sheet")
        .pointerInput(Unit) {
          detectTapGestures {
            // Clear numeric input focus and consume taps inside sheet so backdrop is not triggered.
            focusManager.clearFocus()
            keyboardController?.hide()
          }
        },
      shape = RoundedCornerShape(topStart = GitGoodRadii.lg, topEnd = GitGoodRadii.lg),
      color = colors.elevated,
      contentColor = colors.inkPrimary,
      border = BorderStroke(1.dp, colors.borderStrong),
      shadowElevation = 12.dp,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding().imePadding()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ScrimDragHandle(dragOffsetY, dismissThresholdPx, isDismissing, scope, animatedDismiss, snapBack, dragHandleHint)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(modifier = Modifier.weight(1f)) { header() }
          if (showDismissButton) {
            ScrimDismissButton(dismissLabel = dismissLabel, dismissAsCloseIcon = dismissAsCloseIcon, onClick = animatedDismiss)
          }
        }
        HorizontalDivider(color = colors.border.copy(alpha = 0.55f))
        Column(
          modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(bodyScrollState).testTag("scrim_body"),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          content = content,
        )
        if (footer != null) {
          HorizontalDivider(color = colors.border.copy(alpha = 0.55f))
          footer()
        }
      }
    }
  }
}

/** Convenience overload of [ModalScrimScaffold] accepting a plain string [title]. */
@Composable
fun ModalScrimScaffold(
  title: String,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  dismissBehavior: ScrimDismissBehavior = ScrimDismissBehavior.CLOSE,
  dismissLabel: String = dismissBehavior.defaultDismissLabel,
  dismissAsCloseIcon: Boolean = false,
  showDismissButton: Boolean = true,
  dragHandleHint: String? = dismissBehavior.defaultDragHandleHint,
  dismissSignal: Int = 0,
  bodyScrollState: ScrollState = rememberScrollState(),
  footer: (@Composable () -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  ModalScrimScaffold(
    onDismiss = onDismiss, modifier = modifier, dismissBehavior = dismissBehavior, dismissLabel = dismissLabel,
    dismissAsCloseIcon = dismissAsCloseIcon, showDismissButton = showDismissButton, dragHandleHint = dragHandleHint,
    dismissSignal = dismissSignal, bodyScrollState = bodyScrollState,
    header = {
      Text(title, style = GitGoodTheme.typography.titleMd.copy(fontWeight = FontWeight.Bold), color = GitGoodTheme.colors.inkPrimary)
    },
    footer = footer, content = content,
  )
}

@Composable
private fun ScrimDismissButton(dismissLabel: String, dismissAsCloseIcon: Boolean, onClick: () -> Unit) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = onClick,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = if (dismissAsCloseIcon) colors.interactive else colors.elevated,
      modifier = (if (dismissAsCloseIcon) Modifier.size(32.dp) else Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 36.dp))
        .testTag("scrim_dismiss")
        .semantics { contentDescription = dismissLabel },
    ) {
      Box(contentAlignment = Alignment.Center, modifier = if (dismissAsCloseIcon) Modifier else Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
        if (dismissAsCloseIcon) {
          GitGoodIcon(GitGoodIconType.CLOSE, contentDescription = null, tint = colors.inkSecondary, size = 16.dp)
        } else {
          Text(text = dismissLabel, style = typography.labelSm.copy(fontWeight = FontWeight.Bold), color = colors.inkSecondary)
        }
      }
    }
  }
}

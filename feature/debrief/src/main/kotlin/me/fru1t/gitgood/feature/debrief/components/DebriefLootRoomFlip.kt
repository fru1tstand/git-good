package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** Computed GPU transform parameters for the Loot Room portal-bounds FLIP transition. */
internal data class PortalFlipTransform(
  val translationX: Float,
  val translationY: Float,
  val scaleX: Float,
  val scaleY: Float,
  val cornerRadiusDp: Float,
  val transformOrigin: TransformOrigin,
  val usesPortalBounds: Boolean,
)

/** Shared-element card feed transform parameters for nestling onto summary receipt cards. */
internal data class CardNestleTransform(
  val translationX: Float,
  val translationY: Float,
  val uniformScale: Float,
  val clipHeightPx: Float,
  val borderRestingBlend: Float,
  val validTarget: Boolean,
)

/** Clips the Loot Room window to an exact interpolated [RoundRect] without squashing content. */
internal class PortalWindowClipShape(
  private val rect: Rect,
  private val cornerRadiusPx: Float,
) : Shape {
  override fun createOutline(
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
  ): Outline {
    val left = rect.left.coerceIn(0f, size.width)
    val top = rect.top.coerceIn(0f, size.height)
    val right = rect.right.coerceIn(left, size.width)
    val bottom = rect.bottom.coerceIn(top, size.height)
    return Outline.Rounded(
      RoundRect(
        left = left,
        top = top,
        right = right,
        bottom = bottom,
        cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
      ),
    )
  }
}

/**
 * Interpolates the Loot Room overlay between [targetBounds] (`progress = 0f`) and full screen
 * (`progress = 1f`), falling back to a subtle center scale when [targetBounds] is unavailable.
 */
internal fun computePortalFlipTransform(
  progress: Float,
  targetBounds: Rect?,
  containerWidthPx: Float,
  containerHeightPx: Float,
): PortalFlipTransform {
  val p = progress.coerceIn(0f, 1f)
  val validTarget = targetBounds?.takeIf {
    it.width > 1f && it.height > 1f && containerWidthPx > 1f && containerHeightPx > 1f
  }
  if (validTarget == null) {
    val fallbackScale = 0.90f + 0.10f * p
    return PortalFlipTransform(
      translationX = 0f,
      translationY = 0f,
      scaleX = fallbackScale,
      scaleY = fallbackScale,
      cornerRadiusDp = 16f * (1f - p),
      transformOrigin = TransformOrigin.Center,
      usesPortalBounds = false,
    )
  }

  val startScaleX = (validTarget.width / containerWidthPx).coerceIn(0.15f, 1f)
  val startScaleY = (validTarget.height / containerHeightPx).coerceIn(0.12f, 1f)
  return PortalFlipTransform(
    translationX = validTarget.left * (1f - p),
    translationY = validTarget.top * (1f - p),
    scaleX = startScaleX + (1f - startScaleX) * p,
    scaleY = startScaleY + (1f - startScaleY) * p,
    cornerRadiusDp = 20f * (1f - p),
    transformOrigin = TransformOrigin(0f, 0f),
    usesPortalBounds = true,
  )
}

/**
 * Interpolates the Loot Room camera window rect and corner radius between [portalBounds]
 * (`progress = 0f`) and full screen (`progress = 1f`).
 */
internal fun computeWindowPullbackRect(
  progress: Float,
  portalBounds: Rect?,
  containerW: Float,
  containerH: Float,
  portalCornerRadiusPx: Float = 0f,
): Pair<Rect, Float> {
  val p = progress.coerceIn(0f, 1f)
  val w = containerW.coerceAtLeast(1f)
  val h = containerH.coerceAtLeast(1f)
  val full = Rect(0f, 0f, w, h)
  val validPortal = portalBounds?.takeIf { it.width > 1f && it.height > 1f }
    ?: return full to 0f

  val rect = Rect(
    left = validPortal.left * (1f - p),
    top = validPortal.top * (1f - p),
    right = validPortal.right + (w - validPortal.right) * p,
    bottom = validPortal.bottom + (h - validPortal.bottom) * p,
  )
  val corner = portalCornerRadiusPx.coerceAtLeast(0f) * (1f - p)
  return rect to corner
}

/**
 * Computes uniform-scale FLIP parameters to nestle the room reward feed directly onto
 * [targetCardsBounds] (`progress = 0f` at room feed -> `progress = 1f` at summary receipt).
 * Returns `validTarget = false` when [targetCardsBounds] is null, zero-sized, or off-screen.
 */
internal fun computeCardNestleTransform(
  progress: Float,
  roomFeedBounds: Rect?,
  targetCardsBounds: Rect?,
  containerH: Float,
): CardNestleTransform {
  val p = progress.coerceIn(0f, 1f)
  val feed = roomFeedBounds?.takeIf { it.width > 1f && it.height > 1f }
  val target = targetCardsBounds?.takeIf {
    it.width > 1f &&
      it.height > 1f &&
      containerH > 1f &&
      it.top >= 0f &&
      it.bottom <= containerH
  }
  if (feed == null || target == null) {
    return CardNestleTransform(
      translationX = 0f,
      translationY = 0f,
      uniformScale = 1f,
      clipHeightPx = feed?.height ?: 0f,
      borderRestingBlend = 0f,
      validTarget = false,
    )
  }

  val targetScale = (target.width / feed.width).coerceIn(0.5f, 1.5f)
  return CardNestleTransform(
    translationX = (target.left - feed.left) * p,
    translationY = (target.top - feed.top) * p,
    uniformScale = 1f + (targetScale - 1f) * p,
    clipHeightPx = feed.height + (target.height - feed.height) * p,
    borderRestingBlend = p,
    validTarget = true,
  )
}

/** Computes responsive vertical clearance above the Loot Room chest based on viewport height. */
internal fun computeLootChestTopClearanceDp(roomHeightDp: Float): Float =
  (roomHeightDp * 0.11f).coerceIn(68f, 124f)

/**
 * Compensates for [TransformOrigin(0f, 0f)] on the full-width feed container when reward cards are
 * inset by [horizontalInsetPx] via `LazyColumn` `contentPadding`, keeping 1:1 FLIP nestle math.
 */
internal fun computeCardNestleBoxTranslationX(
  nestle: CardNestleTransform,
  horizontalInsetPx: Float,
): Float = nestle.translationX + horizontalInsetPx * (1f - nestle.uniformScale)

/** Returns [raw] inset horizontally by [horizontalInsetPx] and trimmed by [bottomInsetPx] for card-feed FLIP measurement. */
internal fun insetFeedRect(
  raw: Rect,
  horizontalInsetPx: Float,
  bottomInsetPx: Float = 0f,
): Rect = Rect(
  left = raw.left + horizontalInsetPx,
  top = raw.top,
  right = raw.right - horizontalInsetPx,
  bottom = (raw.bottom - bottomInsetPx).coerceAtLeast(raw.top + 1f),
)

/** Inverts a center-anchored scale transform on [rect] back to unscaled container coordinates. */
internal fun unzoomCenterRect(rect: Rect, width: Float, height: Float, zoom: Float): Rect {
  val z = zoom.coerceAtLeast(0.1f)
  if (z > 0.999f) return rect
  val cx = width * 0.5f
  val cy = height * 0.5f
  return Rect(
    left = cx + (rect.left - cx) / z,
    top = cy + (rect.top - cy) / z,
    right = cx + (rect.right - cx) / z,
    bottom = cy + (rect.bottom - cy) / z,
  )
}

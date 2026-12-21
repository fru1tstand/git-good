package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin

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

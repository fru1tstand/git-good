package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Renders four L-shaped HUD corner reticles inside the host container bounds. */
@Composable
fun HudCornerReticles(
  color: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val len = 8.dp.toPx()
    val inset = 10.dp.toPx()
    val stroke = 1.2.dp.toPx()
    val w = size.width
    val h = size.height
    drawLine(color, Offset(inset, inset), Offset(inset + len, inset), stroke)
    drawLine(color, Offset(inset, inset), Offset(inset, inset + len), stroke)
    drawLine(color, Offset(w - inset - len, inset), Offset(w - inset, inset), stroke)
    drawLine(color, Offset(w - inset, inset), Offset(w - inset, inset + len), stroke)
    drawLine(color, Offset(inset, h - inset), Offset(inset + len, h - inset), stroke)
    drawLine(color, Offset(inset, h - inset - len), Offset(inset, h - inset), stroke)
    drawLine(color, Offset(w - inset - len, h - inset), Offset(w - inset, h - inset), stroke)
    drawLine(color, Offset(w - inset, h - inset - len), Offset(w - inset, h - inset), stroke)
  }
}

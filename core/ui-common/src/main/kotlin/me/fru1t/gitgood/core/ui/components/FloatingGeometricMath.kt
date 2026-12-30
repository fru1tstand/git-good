package me.fru1t.gitgood.core.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import me.fru1t.gitgood.core.ui.theme.GitGoodColors

private const val TWO_PI = (2.0 * PI).toFloat()

internal enum class GeometricShapeKind {
  TRIANGLE_2D,
  HEXAGON_2D,
  DIAMOND_2D,
  RING_2D,
  CUBE_3D,
  OCTAHEDRON_3D,
  TETRAHEDRON_3D,
}

internal enum class GeometricAccent {
  XP,
  MODIFIER,
  FAILURE,
  LEGENDARY,
  INK_SECONDARY,
}

internal data class FloatingShapeSpec(
  val kind: GeometricShapeKind,
  val accent: GeometricAccent,
  val baseXFrac: Float,
  val baseYFrac: Float,
  val wrapCyclesX: Int,
  val wrapCyclesY: Int,
  val clockIndex: Int,
  val depthZ: Float,
  val baseRadiusDp: Float,
  val spinCyclesX: Int,
  val spinCyclesY: Int,
  val spinCyclesZ: Int,
  val phaseOffset: Float,
)

private data class Vec3(val x: Float, val y: Float, val z: Float)

private val DIRECTION_VECTORS = listOf(
  2 to 1, -2 to 1, 2 to -1, -2 to -1,
  1 to 2, -1 to 2, 1 to -2, -1 to -2,
  1 to 1, -1 to 1, 1 to -1, -1 to -1,
)

private val DEPTH_LAYERS = floatArrayOf(0.38f, 0.68f, 1.0f)

private val CUBE_VERTICES = listOf(
  Vec3(-1f, -1f, -1f), Vec3(1f, -1f, -1f), Vec3(1f, 1f, -1f), Vec3(-1f, 1f, -1f),
  Vec3(-1f, -1f, 1f), Vec3(1f, -1f, 1f), Vec3(1f, 1f, 1f), Vec3(-1f, 1f, 1f),
)
private val CUBE_EDGES = listOf(
  0 to 1, 1 to 2, 2 to 3, 3 to 0,
  4 to 5, 5 to 6, 6 to 7, 7 to 4,
  0 to 4, 1 to 5, 2 to 6, 3 to 7,
)
private val CUBE_FRONT_FACE = intArrayOf(4, 5, 6, 7)

private val OCTA_VERTICES = listOf(
  Vec3(0f, -1.25f, 0f), Vec3(1.1f, 0f, 0f), Vec3(0f, 0f, 1.1f),
  Vec3(-1.1f, 0f, 0f), Vec3(0f, 0f, -1.1f), Vec3(0f, 1.25f, 0f),
)
private val OCTA_EDGES = listOf(
  0 to 1, 0 to 2, 0 to 3, 0 to 4,
  5 to 1, 5 to 2, 5 to 3, 5 to 4,
  1 to 2, 2 to 3, 3 to 4, 4 to 1,
)
private val OCTA_ACCENT_FACE = intArrayOf(0, 1, 2)

private val TETRA_VERTICES = listOf(
  Vec3(0f, -1.2f, 0f),
  Vec3(1.05f, 0.75f, 0.6f),
  Vec3(-1.05f, 0.75f, 0.6f),
  Vec3(0f, 0.75f, -1.1f),
)
private val TETRA_EDGES = listOf(0 to 1, 0 to 2, 0 to 3, 1 to 2, 2 to 3, 3 to 1)
private val TETRA_ACCENT_FACE = intArrayOf(0, 1, 2)

internal fun buildFloatingShapes(count: Int, seed: Int): List<FloatingShapeSpec> {
  val rng = Random(seed)
  val kinds = GeometricShapeKind.entries
  val accents = GeometricAccent.entries
  return List(count) { idx ->
    val dir = DIRECTION_VECTORS[(idx * 3 + rng.nextInt(DIRECTION_VECTORS.size)) % DIRECTION_VECTORS.size]
    val depthZ = DEPTH_LAYERS[(idx + rng.nextInt(DEPTH_LAYERS.size)) % DEPTH_LAYERS.size]
    val spinSign = if (rng.nextBoolean()) 1 else -1
    FloatingShapeSpec(
      kind = kinds[(idx + rng.nextInt(2)) % kinds.size],
      accent = accents[(idx + rng.nextInt(accents.size)) % accents.size],
      baseXFrac = rng.nextFloat(),
      baseYFrac = rng.nextFloat(),
      wrapCyclesX = dir.first,
      wrapCyclesY = dir.second,
      clockIndex = idx % 3,
      depthZ = depthZ,
      baseRadiusDp = 12f + rng.nextFloat() * 11f,
      spinCyclesX = spinSign * (1 + rng.nextInt(2)),
      spinCyclesY = -spinSign * (1 + rng.nextInt(2)),
      spinCyclesZ = spinSign * (1 + rng.nextInt(2)),
      phaseOffset = rng.nextFloat(),
    )
  }
}

internal fun GeometricAccent.resolveColor(colors: GitGoodColors): Color = when (this) {
  GeometricAccent.XP -> colors.xp
  GeometricAccent.MODIFIER -> colors.modifier
  GeometricAccent.FAILURE -> colors.failure
  GeometricAccent.LEGENDARY -> colors.legendary
  GeometricAccent.INK_SECONDARY -> colors.inkSecondary
}

internal fun depthFixedFactor(depthZ: Float): Float = when {
  depthZ <= 0.45f -> 1.00f
  depthZ <= 0.80f -> 0.90f
  else -> 0.80f
}

internal fun DrawScope.drawFloatingShape(
  spec: FloatingShapeSpec,
  phase: Float,
  scrollOffsetPx: Float,
  baseColor: Color,
) {
  val radius = spec.baseRadiusDp.dp.toPx() * (0.68f + 0.42f * spec.depthZ)
  val margin = radius * 1.4f
  val spanW = size.width + margin * 2f
  val spanH = size.height + margin * 2f
  val t = (phase + spec.phaseOffset) % 1f

  val fixedFactor = depthFixedFactor(spec.depthZ)
  val rawX = spec.baseXFrac * spanW + t * spec.wrapCyclesX * spanW
  val rawY = spec.baseYFrac * spanH + t * spec.wrapCyclesY * spanH + scrollOffsetPx * fixedFactor
  val cx = wrapPositive(rawX, spanW) - margin
  val cy = wrapPositive(rawY, spanH) - margin

  val strokeAlpha = 0.08f + 0.08f * spec.depthZ
  val fillAlpha = 0.022f + 0.024f * spec.depthZ
  val strokeColor = baseColor.copy(alpha = strokeAlpha)
  val fillColor = baseColor.copy(alpha = fillAlpha)
  val strokeWidth = (0.85f + 0.35f * spec.depthZ).dp.toPx()

  val rx = t * spec.spinCyclesX * TWO_PI
  val ry = t * spec.spinCyclesY * TWO_PI
  val rz = t * spec.spinCyclesZ * TWO_PI

  when (spec.kind) {
    GeometricShapeKind.TRIANGLE_2D -> drawRegularPolygon2D(cx, cy, radius, 3, rz, fillColor, strokeColor, strokeWidth)
    GeometricShapeKind.HEXAGON_2D -> drawRegularPolygon2D(cx, cy, radius, 6, rz, fillColor, strokeColor, strokeWidth)
    GeometricShapeKind.DIAMOND_2D -> drawRegularPolygon2D(cx, cy, radius, 4, rz, fillColor, strokeColor, strokeWidth)
    GeometricShapeKind.RING_2D -> {
      drawCircle(color = fillColor, radius = radius * 0.85f, center = Offset(cx, cy))
      drawCircle(color = strokeColor, radius = radius * 0.85f, center = Offset(cx, cy), style = Stroke(strokeWidth))
      drawCircle(color = strokeColor.copy(alpha = strokeAlpha * 0.65f), radius = radius * 0.45f, center = Offset(cx, cy), style = Stroke(strokeWidth * 0.8f))
    }
    GeometricShapeKind.CUBE_3D -> drawWireframe3D(CUBE_VERTICES, CUBE_EDGES, CUBE_FRONT_FACE, cx, cy, radius * 0.68f, rx, ry, rz, fillColor, strokeColor, strokeWidth)
    GeometricShapeKind.OCTAHEDRON_3D -> drawWireframe3D(OCTA_VERTICES, OCTA_EDGES, OCTA_ACCENT_FACE, cx, cy, radius * 0.85f, rx, ry, rz, fillColor, strokeColor, strokeWidth)
    GeometricShapeKind.TETRAHEDRON_3D -> drawWireframe3D(TETRA_VERTICES, TETRA_EDGES, TETRA_ACCENT_FACE, cx, cy, radius * 0.88f, rx, ry, rz, fillColor, strokeColor, strokeWidth)
  }
}

private fun wrapPositive(value: Float, span: Float): Float {
  if (span <= 0f) return 0f
  val mod = value % span
  return if (mod < 0f) mod + span else mod
}

private fun DrawScope.drawRegularPolygon2D(
  cx: Float,
  cy: Float,
  radius: Float,
  sides: Int,
  rotationRad: Float,
  fillColor: Color,
  strokeColor: Color,
  strokeWidth: Float,
) {
  val path = Path().apply {
    for (i in 0 until sides) {
      val angle = rotationRad + (TWO_PI * i) / sides
      val px = cx + radius * cos(angle)
      val py = cy + radius * sin(angle)
      if (i == 0) moveTo(px, py) else lineTo(px, py)
    }
    close()
  }
  drawPath(path = path, color = fillColor)
  drawPath(path = path, color = strokeColor, style = Stroke(width = strokeWidth))
}

private fun DrawScope.drawWireframe3D(
  vertices: List<Vec3>,
  edges: List<Pair<Int, Int>>,
  accentFace: IntArray,
  cx: Float,
  cy: Float,
  radius: Float,
  rx: Float,
  ry: Float,
  rz: Float,
  fillColor: Color,
  strokeColor: Color,
  strokeWidth: Float,
) {
  val cosX = cos(rx); val sinX = sin(rx)
  val cosY = cos(ry); val sinY = sin(ry)
  val cosZ = cos(rz); val sinZ = sin(rz)
  val focal = 3.4f

  val projected = vertices.map { v ->
    val y1 = v.y * cosX - v.z * sinX
    val z1 = v.y * sinX + v.z * cosX
    val x2 = v.x * cosY + z1 * sinY
    val z2 = -v.x * sinY + z1 * cosY
    val x3 = x2 * cosZ - y1 * sinZ
    val y3 = x2 * sinZ + y1 * cosZ
    val scale = focal / (focal - z2).coerceAtLeast(1.2f)
    Offset(cx + x3 * scale * radius, cy + y3 * scale * radius)
  }

  val facePath = Path().apply {
    accentFace.forEachIndexed { idx, vIdx ->
      val pt = projected[vIdx]
      if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
    }
    close()
  }
  drawPath(path = facePath, color = fillColor)

  edges.forEach { (a, b) ->
    drawLine(color = strokeColor, start = projected[a], end = projected[b], strokeWidth = strokeWidth)
  }
}

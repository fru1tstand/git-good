package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.ui.graphics.Color

internal data class AmbientCardData(
  val header: String,
  val line1: String,
  val line2: String,
  val accent: Color,
)

internal val COL1_ITEMS = listOf(
  AmbientCardData("GIT COMMITS", "46 commits · 13wk", "Streak Active 🔥", Color(0xFF22C55E)),
  AmbientCardData("SET LOG · LIVE", "Top Set PR 🏆", "Clean Reps ✓", Color(0xFF38BDF8)),
  AmbientCardData("BRANCH CYCLE", "Upper / Lower", "Sequence Intact", Color(0xFFA78BFA)),
  AmbientCardData("CAPACITY LAB", "Freshness Updated", "Sub-Regions +4%", Color(0xFFFBBF24)),
  AmbientCardData("SEASON REWIND", "Quarterly Archive", "Peak Overload", Color(0xFF38BDF8)),
)

internal val COL2_ITEMS = listOf(
  AmbientCardData("SKILLS MATRIX", "Chest · Back · Legs", "XP Banked ✦", Color(0xFF38BDF8)),
  AmbientCardData("STRENGTH CURVE", "A₁ Calibrated", "1r → 30r Curve", Color(0xFFFBBF24)),
  AmbientCardData("BALANCE 9-AXIS", "Nonagon Synced", "Target 1.0× Ring", Color(0xFF22C55E)),
  AmbientCardData("CALIBRATION", "Clamped ±5%", "kₑ Refined", Color(0xFF4ADE80)),
  AmbientCardData("ATHLETE TRACK", "Season & Lifetime", "Level Progress", Color(0xFFC084FC)),
)

internal val COL3_ITEMS = listOf(
  AmbientCardData("PULL FAMILY", "Leverage sₑ Sync", "History Mapped", Color(0xFFC084FC)),
  AmbientCardData("SQUAT FAMILY", "MSI Index Live", "Unilateral L/R", Color(0xFF94A3B8)),
  AmbientCardData("CONSISTENCY", "Momentum Bonus", "Zero Decay", Color(0xFF22C55E)),
  AmbientCardData("PR MATRIX", "Crit Multiplier", "Overload Logged", Color(0xFFFBBF24)),
  AmbientCardData("TONNAGE LAB", "Effective Volume", "Commit Finalized", Color(0xFF38BDF8)),
)

internal data class AmbientGlyph(
  val xFrac: Float,
  val text: String,
  val color: Color,
  val phase: Float,
)

internal val AMBIENT_GLYPHS = listOf(
  AmbientGlyph(0.10f, "+XP", Color(0xFF38BDF8), 0.00f),
  AmbientGlyph(0.28f, "🏆", Color(0xFFFBBF24), 0.18f),
  AmbientGlyph(0.46f, "⚡", Color(0xFFFDE047), 0.36f),
  AmbientGlyph(0.64f, "✦", Color(0xFFC084FC), 0.54f),
  AmbientGlyph(0.82f, "🔥", Color(0xFFFB923C), 0.72f),
  AmbientGlyph(0.20f, "+PR", Color(0xFFFBBF24), 0.85f),
)

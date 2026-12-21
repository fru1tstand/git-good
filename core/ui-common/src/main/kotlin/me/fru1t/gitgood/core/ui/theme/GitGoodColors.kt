package me.fru1t.gitgood.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Obsidian Forge & Commit Grid color tokens mirroring `DESIGN_TOKENS.md` and
 * `v1 UI_DESIGN_HANDOFF.md` §2.1.
 */
@Immutable
data class GitGoodColors(
  // Semantic surfaces (dark-mode-first)
  val canvas: Color = Color(0xFF0B0E14),
  val card: Color = Color(0xFF121721),
  val elevated: Color = Color(0xFF1A2130),
  val interactive: Color = Color(0xFF222B3E),
  val completed: Color = Color(0xFF0E131B),
  val scrim: Color = Color(0xBD05080D),
  val border: Color = Color(0xFF232C3D),
  val borderStrong: Color = Color(0xFF334158),

  // Ink / foreground hierarchy
  val inkPrimary: Color = Color(0xFFF1F5F9),
  val inkSecondary: Color = Color(0xFF94A3B8),
  val inkMuted: Color = Color(0xFF64748B),
  val inkInverse: Color = Color(0xFF090D14),

  // Primary & secondary RPG accents
  val commit: Color = Color(0xFF22C55E),
  val commitHi: Color = Color(0xFF4ADE80),
  val xp: Color = Color(0xFF38BDF8),
  val xpHi: Color = Color(0xFF7DD3FC),
  val legendary: Color = Color(0xFFF59E0B),
  val legendaryHi: Color = Color(0xFFFBBF24),
  val cardio: Color = Color(0xFFFB7185),
  val cardioDeep: Color = Color(0xFFF43F5E),
  val resume: Color = Color(0xFFF97316),
  val resumeHi: Color = Color(0xFFFB923C),

  // Merged superset ledger palette
  val supersetSlotA: Color = Color(0xFF38BDF8),
  val supersetSlotB: Color = Color(0xFFA78BFA),
  val supersetSlotC: Color = Color(0xFF2DD4BF),
  val supersetSlotD: Color = Color(0xFFF472B6),

  // Set attributes & status framing
  val warmup: Color = Color(0xFF60A5FA),
  val dropset: Color = Color(0xFFF59E0B),
  val failure: Color = Color(0xFFC084FC),
  val modifier: Color = Color(0xFF2DD4BF),
  val destructive: Color = Color(0xFFEF4444),
  val roughDaySurface: Color = Color(0xFF171E2E),
  val roughDayBorder: Color = Color(0xFF818CF8),
  val roughDayInk: Color = Color(0xFFCBD5E1),

  // Recovery windows & commit heatmap
  val deload: Color = Color(0xFF38BDF8),
  val injury: Color = Color(0xFFF59E0B),
  val vacation: Color = Color(0xFFA78BFA),
  val layoff: Color = Color(0xFF64748B),
  val commitEmpty: Color = Color(0xFF161C28),

  // Neglected / dormant muscle styling
  val neglectedFill: Color = Color(0xFF131720),
  val neglectedStroke: Color = Color(0xFF334155),
  val neglectedInk: Color = Color(0xFF64748B),
) {
  val commitSoftFill: Color get() = commit.copy(alpha = 0.14f)
  val commitSoftBorder: Color get() = commit.copy(alpha = 0.38f)

  val xpSoftFill: Color get() = xp.copy(alpha = 0.14f)
  val xpSoftBorder: Color get() = xp.copy(alpha = 0.38f)

  val legendarySoftFill: Color get() = legendary.copy(alpha = 0.15f)
  val legendarySoftBorder: Color get() = legendary.copy(alpha = 0.45f)

  val cardioSoftFill: Color get() = cardio.copy(alpha = 0.14f)
  val cardioSoftBorder: Color get() = cardio.copy(alpha = 0.38f)

  val resumeSoftFill: Color get() = resume.copy(alpha = 0.16f)
  val resumeSoftBorder: Color get() = resume.copy(alpha = 0.45f)

  val destructiveSoftFill: Color get() = destructive.copy(alpha = 0.15f)
  val destructiveSoftBorder: Color get() = destructive.copy(alpha = 0.42f)

  /** Returns a soft tinted surface fill (`14%–16%` alpha) for [accent]. */
  fun softFill(accent: Color, alpha: Float = 0.15f): Color = accent.copy(alpha = alpha)

  /** Returns a soft tinted border (`38%–45%` alpha) for [accent]. */
  fun softBorder(accent: Color, alpha: Float = 0.40f): Color = accent.copy(alpha = alpha)

  /** Resolves the superset ledger rail color for a zero-based [slotIndex]. */
  fun supersetColor(slotIndex: Int): Color = when (((slotIndex % 4) + 4) % 4) {
    0 -> supersetSlotA
    1 -> supersetSlotB
    2 -> supersetSlotC
    else -> supersetSlotD
  }
}

val ObsidianForgeColors: GitGoodColors = GitGoodColors()

val LocalGitGoodColors = staticCompositionLocalOf { ObsidianForgeColors }

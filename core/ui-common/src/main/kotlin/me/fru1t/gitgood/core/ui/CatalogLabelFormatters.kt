package me.fru1t.gitgood.core.ui

import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MuscleCreditTier
import me.fru1t.gitgood.core.model.MuscleSubRegion

/** Human-friendly label for each of the 24 canonical [EquipmentType] values. */
fun EquipmentType.displayLabel(): String = when (this) {
  EquipmentType.BARBELL -> "Barbell"
  EquipmentType.EZ_BAR -> "EZ-Bar"
  EquipmentType.TRAP_BAR -> "Trap Bar"
  EquipmentType.DUMBBELL -> "Dumbbell"
  EquipmentType.KETTLEBELL -> "Kettlebell"
  EquipmentType.PLATE -> "Plate"
  EquipmentType.PIN_STACK_MACHINE -> "Pin-Stack Machine"
  EquipmentType.PLATE_LOADED_MACHINE -> "Plate-Loaded Machine"
  EquipmentType.PNEUMATIC_MACHINE -> "Pneumatic Machine"
  EquipmentType.SMITH_MACHINE -> "Smith Machine"
  EquipmentType.CABLE -> "Cable"
  EquipmentType.TREADMILL -> "Treadmill"
  EquipmentType.ELLIPTICAL -> "Elliptical"
  EquipmentType.ROWING_MACHINE -> "Rowing Machine"
  EquipmentType.SKI_MACHINE -> "Ski Machine"
  EquipmentType.STATIONARY_BIKE -> "Stationary Bike"
  EquipmentType.AIR_BIKE -> "Air Bike"
  EquipmentType.STAIR_CLIMBER -> "Stair Climber"
  EquipmentType.BODYWEIGHT -> "Bodyweight"
  EquipmentType.SUSPENSION -> "Suspension"
  EquipmentType.BAND -> "Band"
  EquipmentType.SLED -> "Sled"
  EquipmentType.SANDBAG -> "Sandbag"
  EquipmentType.OTHER -> "Other"
}

/** True for ergometers whose canonical pace display defaults to `min/500m`. */
fun EquipmentType.is500mErgDefault(): Boolean =
  this == EquipmentType.ROWING_MACHINE || this == EquipmentType.SKI_MACHINE

/** Human-friendly label for each [FixtureTag]. */
fun FixtureTag.displayLabel(): String = when (this) {
  FixtureTag.FLAT_BENCH -> "Flat Bench"
  FixtureTag.INCLINE_BENCH -> "Incline Bench"
  FixtureTag.DECLINE_BENCH -> "Decline Bench"
  FixtureTag.PREACHER_BENCH -> "Preacher Bench"
  FixtureTag.PULL_UP_BAR -> "Pull-Up Bar"
  FixtureTag.DIP_BARS -> "Dip Bars"
  FixtureTag.GHD -> "GHD"
  FixtureTag.BACK_EXTENSION_BENCH -> "Back Extension Bench"
  FixtureTag.BOX -> "Box"
}

/** Human-friendly label for each [LoadMode]. */
fun LoadMode.displayLabel(): String = when (this) {
  LoadMode.COMBINED_BILATERAL -> "Combined Bilateral"
  LoadMode.SYMMETRIC_PER_SIDE -> "Symmetric (Per Side)"
  LoadMode.INDEPENDENT_PER_SIDE -> "Independent (L/R)"
  LoadMode.WHOLE_BODY -> "Whole Body"
}

/** Human-friendly label for each [CardioZone]. */
fun CardioZone.displayLabel(): String = when (this) {
  CardioZone.ZONE_2 -> "Zone 2 (Aerobic)"
  CardioZone.ZONE_3_4 -> "Zone 3–4 (Tempo)"
  CardioZone.ZONE_5 -> "Zone 5 (VO₂ Max)"
}

/** Compact chip label for a [CardioZone] (`Z2`, `Z3–Z4`, `Z5`). */
fun CardioZone.shortLabel(): String = when (this) {
  CardioZone.ZONE_2 -> "Z2"
  CardioZone.ZONE_3_4 -> "Z3–Z4"
  CardioZone.ZONE_5 -> "Z5"
}

/** Name-first credit label for [MuscleCreditTier] (`"Primary - 1.0x"`, etc.). */
fun MuscleCreditTier.displayLabel(): String = when (this) {
  MuscleCreditTier.PRIMARY -> "Primary - 1.0x"
  MuscleCreditTier.SYNERGIST -> "Synergist - 0.5x"
  MuscleCreditTier.STABILIZER -> "Stabilizer - 0.25x"
}

/** Human-friendly label for each of the 31 canonical [MuscleSubRegion] values. */
val MuscleSubRegion.displayName: String
  get() = when (this) {
    MuscleSubRegion.QUADS -> "Quads"
    MuscleSubRegion.HAMSTRINGS -> "Hamstrings"
    MuscleSubRegion.GLUTES -> "Glutes"
    MuscleSubRegion.CALVES -> "Calves"
    MuscleSubRegion.ADDUCTORS -> "Adductors"
    MuscleSubRegion.ABDUCTORS -> "Abductors"
    MuscleSubRegion.LATS -> "Lats"
    MuscleSubRegion.UPPER_BACK -> "Upper Back"
    MuscleSubRegion.TRAPS -> "Traps"
    MuscleSubRegion.LOWER_BACK -> "Lower Back"
    MuscleSubRegion.MID_CHEST -> "Mid Chest"
    MuscleSubRegion.UPPER_CHEST -> "Upper Chest"
    MuscleSubRegion.LOWER_CHEST -> "Lower Chest"
    MuscleSubRegion.SIDE_DELT -> "Side Delt"
    MuscleSubRegion.REAR_DELT -> "Rear Delt"
    MuscleSubRegion.FRONT_DELT -> "Front Delt"
    MuscleSubRegion.ZONE_2 -> "Zone 2"
    MuscleSubRegion.ZONE_3_4 -> "Zone 3–4"
    MuscleSubRegion.ZONE_5 -> "Zone 5"
    MuscleSubRegion.UPPER_ABS -> "Upper Abs"
    MuscleSubRegion.LOWER_ABS -> "Lower Abs"
    MuscleSubRegion.OBLIQUES -> "Obliques"
    MuscleSubRegion.LONG_HEAD -> "Long Head"
    MuscleSubRegion.LATERAL_HEAD -> "Lateral Head"
    MuscleSubRegion.MEDIAL_HEAD -> "Medial Head"
    MuscleSubRegion.LONG_HEAD_BICEPS -> "Long Head"
    MuscleSubRegion.SHORT_HEAD_BICEPS -> "Short Head"
    MuscleSubRegion.BRACHIALIS -> "Brachialis"
    MuscleSubRegion.BRACHIORADIALIS -> "Brachioradialis"
    MuscleSubRegion.WRIST_FLEXORS_GRIP -> "Wrist Flexors"
    MuscleSubRegion.WRIST_EXTENSORS -> "Wrist Extensors"
  }

private val TRAILING_PAREN_REGEX = Regex("""\s*(\([^)]+\))\s*$""")
private val TOKEN_TRIM_REGEX = Regex("""^[^a-z0-9-]+|[^a-z0-9-]+$""")
private val WHITESPACE_REGEX = Regex("""\s+""")

/**
 * Derives a concise 1-step variant chip label by stripping redundant [familyName] words from
 * [canonicalName] while preserving trailing parenthetical qualifiers such as `(1-hand)` or `(1-leg)`
 * and falling back to [canonicalName] when all tokens match.
 */
fun deriveVariantChipLabel(canonicalName: String, familyName: String): String {
  val trimmedCanonical = canonicalName.trim()
  if (trimmedCanonical.isEmpty()) return ""
  val familyTokens = familyName.trim()
    .lowercase()
    .split(WHITESPACE_REGEX)
    .filter { it.isNotEmpty() }
    .toSet()
  if (familyTokens.isEmpty()) return trimmedCanonical

  val parenMatch = TRAILING_PAREN_REGEX.find(trimmedCanonical)
  val qualifier = parenMatch?.groupValues?.getOrNull(1)
  val base = if (parenMatch != null) {
    trimmedCanonical.substring(0, parenMatch.range.first).trim()
  } else {
    trimmedCanonical
  }

  val remaining = base.split(WHITESPACE_REGEX)
    .filter { it.isNotEmpty() }
    .filter { token ->
      val normalized = token.lowercase().replace(TOKEN_TRIM_REGEX, "")
      normalized !in familyTokens
    }

  if (remaining.isEmpty()) return trimmedCanonical
  val joined = remaining.joinToString(" ")
  return if (qualifier != null) "$joined $qualifier" else joined
}

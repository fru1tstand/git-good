package me.fru1t.gitgood.feature.today.hub

import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle
import me.fru1t.gitgood.core.ui.components.shortLabel

internal enum class HudFocusMode {
  OVERVIEW,
  NONAGON,
  SKILL,
}

internal val LEFT_FLANK_MUSCLES = listOf(
  MajorMuscleGroup.CHEST,
  MajorMuscleGroup.SHOULDERS,
  MajorMuscleGroup.LEGS,
)

/** Target muscle or aggregated `Arms` group open inside TodayHub's inline skill HUD. */
internal sealed interface HudSelection {
  data class Single(val muscle: MajorMuscleGroup) : HudSelection
  data object Arms : HudSelection
}

internal fun HudSelection.displayLabel(node: MuscleNodeUi?): String = when (this) {
  HudSelection.Arms -> MajorLiftingMuscle.ARMS.displayName
  is HudSelection.Single -> node?.label ?: muscle.shortLabel
}

internal fun HudSelection.iconMuscle(): MajorMuscleGroup = when (this) {
  HudSelection.Arms -> MajorLiftingMuscle.ARMS.iconMuscle
  is HudSelection.Single -> muscle
}

internal fun HudSelection.selectedBodyMuscles(): Set<MajorMuscleGroup> = when (this) {
  HudSelection.Arms -> MajorLiftingMuscle.ARMS.memberMuscles.toSet()
  is HudSelection.Single -> setOf(muscle)
}

internal fun HudSelection.reticleAnchor(): MajorMuscleGroup = when (this) {
  HudSelection.Arms -> MajorLiftingMuscle.ARMS.iconMuscle
  is HudSelection.Single -> muscle
}

internal data class HudSubRegionEstimate(
  val name: String,
  val targetPct: Int,
  val actualPct: Int,
  val isGap: Boolean = false,
)

internal fun subRegionEstimatesFor(group: MajorMuscleGroup): List<HudSubRegionEstimate> = when (group) {
  MajorMuscleGroup.CHEST -> listOf(
    HudSubRegionEstimate("Mid / Sternal", 50, 54),
    HudSubRegionEstimate("Upper Chest", 35, 28, isGap = true),
    HudSubRegionEstimate("Lower Chest", 15, 18),
  )
  MajorMuscleGroup.BACK -> listOf(
    HudSubRegionEstimate("Lats", 45, 48),
    HudSubRegionEstimate("Mid-Back", 35, 34),
    HudSubRegionEstimate("Upper Traps", 20, 18),
  )
  MajorMuscleGroup.SHOULDERS -> listOf(
    HudSubRegionEstimate("Side Delts", 45, 37, isGap = true),
    HudSubRegionEstimate("Front Delts", 25, 38),
    HudSubRegionEstimate("Rear Delts", 30, 25),
  )
  MajorMuscleGroup.LEGS -> listOf(
    HudSubRegionEstimate("Quads", 45, 47),
    HudSubRegionEstimate("Hamstrings", 30, 26, isGap = true),
    HudSubRegionEstimate("Glutes / Calves", 25, 27),
  )
  MajorMuscleGroup.BICEPS -> listOf(
    HudSubRegionEstimate("Long Head", 45, 46),
    HudSubRegionEstimate("Short Head", 35, 34),
    HudSubRegionEstimate("Brachialis", 20, 20),
  )
  MajorMuscleGroup.TRICEPS -> listOf(
    HudSubRegionEstimate("Long Head", 45, 40, isGap = true),
    HudSubRegionEstimate("Lateral Head", 35, 39),
    HudSubRegionEstimate("Medial Head", 20, 21),
  )
  MajorMuscleGroup.CORE -> listOf(
    HudSubRegionEstimate("Upper Abs", 45, 48),
    HudSubRegionEstimate("Lower Abs", 35, 31, isGap = true),
    HudSubRegionEstimate("Obliques", 20, 21),
  )
  MajorMuscleGroup.FOREARMS -> listOf(
    HudSubRegionEstimate("Flexors", 55, 58),
    HudSubRegionEstimate("Extensors", 45, 42),
  )
  MajorMuscleGroup.CARDIO -> listOf(
    HudSubRegionEstimate("Zone 2 Base", 65, 68),
    HudSubRegionEstimate("Threshold Z4", 25, 22),
    HudSubRegionEstimate("VO2 Max Z5", 10, 10),
  )
}

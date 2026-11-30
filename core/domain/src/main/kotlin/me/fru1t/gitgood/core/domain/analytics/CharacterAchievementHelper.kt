package me.fru1t.gitgood.core.domain.analytics

import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.character.LocalizedAchievementItem
import me.fru1t.gitgood.core.model.AchievementCadence
import me.fru1t.gitgood.core.model.AchievementCatalog
import me.fru1t.gitgood.core.model.AchievementDefinition
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.UnitSystem

/** Achievement SI localization and progress fraction helpers for [ObserveCharacterUseCaseImpl]. */
internal object CharacterAchievementHelper {

  fun buildLocalizedAchievements(
    persisted: List<AchievementProgress>,
    unitSystem: UnitSystem,
  ): List<LocalizedAchievementItem> {
    val byId = persisted.associateBy { it.achievementId }
    return AchievementCatalog.all.map { def ->
      val prog = byId[def.id] ?: AchievementProgress(
        achievementId = def.id,
        completionCount = 0,
        currentSiProgress = 0.0,
        nextSiTarget = def.targetSi,
      )
      val desc = localizeDescription(def, unitSystem)
      val fraction = when (def.cadence) {
        AchievementCadence.ONE_OFF -> if (prog.completionCount >= 1) 1.0 else {
          if (def.targetSi > 0.0) (prog.currentSiProgress / def.targetSi).coerceIn(0.0, 1.0) else 0.0
        }
        AchievementCadence.RECURRING -> {
          val prevTarget = (prog.nextSiTarget - def.targetSi).coerceAtLeast(0.0)
          if (def.targetSi > 0.0) {
            ((prog.currentSiProgress - prevTarget) / def.targetSi).coerceIn(0.0, 1.0)
          } else {
            0.0
          }
        }
      }
      LocalizedAchievementItem(def, prog, desc, fraction)
    }
  }

  private fun localizeDescription(def: AchievementDefinition, unitSystem: UnitSystem): String =
    when (def.id) {
      AchievementId.IM_GONNA_BE -> if (unitSystem == UnitSystem.IMPERIAL) {
        val miles = SiConversions.metersToMiles(def.targetSi).roundToInt()
        "Log $miles mi of cardio distance."
      } else {
        val km = SiConversions.metersToKm(def.targetSi).roundToInt()
        "Log $km km of cardio distance."
      }
      AchievementId.HEAVY_HAULER -> if (unitSystem == UnitSystem.IMPERIAL) {
        val lb = SiConversions.kgToLb(def.targetSi).roundToInt()
        "Move %,d lb of quarterly effective tonnage.".format(lb)
      } else {
        val kg = def.targetSi.roundToInt()
        "Move %,d kg of quarterly effective tonnage.".format(kg)
      }
      else -> def.description
    }
}

package me.fru1t.gitgood.feature.history.detail

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.is500mErgDefault

/** Pure set-level display formatting for `View 22` (`CommitDetailScreen`). */
internal object CommitDetailSetMapper {

  fun mapSet(
    set: CommitSet,
    setNumber: Int,
    unitSystem: UnitSystem,
    exDetail: ExerciseWithActiveVersion?,
  ): CommitSetDisplayUi {
    val profile = exDetail?.activeVersion?.measurementProfile
    val equipmentType = exDetail?.exercise?.equipmentType
    val is500mErg = equipmentType?.is500mErgDefault() == true
    val anchorDim = profile?.anchorDimension ?: AnchorDimension.WEIGHT
    val reactiveDim = profile?.reactiveDimension ?: ReactiveDimension.REPS
    val bwFraction = if (anchorDim == AnchorDimension.WEIGHT) {
      set.stationSnapshot.bodyweightFraction.takeIf { it > 0.0 }
        ?: exDetail?.exercise?.bodyweightFraction?.takeIf { it > 0.0 }
        ?: 0.0
    } else {
      0.0
    }
    val bwValueLabel = if (bwFraction > 0.0) {
      UnitFormatters.formatBodyweightAnchorValue(set.rawAnchor, bwFraction)
    } else {
      null
    }
    val anchorValueLabel = when {
      bwValueLabel != null -> bwValueLabel
      anchorDim == AnchorDimension.SPEED -> UnitFormatters.formatPaceValue(set.rawAnchor, unitSystem, is500mErg = is500mErg)
      anchorDim == AnchorDimension.DURATION -> UnitFormatters.formatDurationMmSs(set.rawAnchor.roundToInt())
      else -> NumpadValidator.formatNumber(set.rawAnchor)
    }
    val rawAnchorUnitLabel = UnitFormatters.anchorUnitLabel(
      dimension = anchorDim,
      inputUnit = set.stationSnapshot.inputUnit,
      unitSystem = unitSystem,
      is500mErg = is500mErg,
    )
    val anchorUnitLabel = if (bwValueLabel != null && abs(set.rawAnchor) < 0.005) {
      ""
    } else {
      rawAnchorUnitLabel
    }
    val isSplit = set.isUnilateralSplit &&
      set.actualReactiveLeft != null &&
      set.actualReactiveRight != null
    val (reactiveValueLabel, reactiveUnitLabel) = when {
      isSplit -> "${set.actualReactiveLeft}/${set.actualReactiveRight}" to "L/R"
      reactiveDim == ReactiveDimension.DURATION ->
        UnitFormatters.formatDurationMmSs(set.rawReactive) to ""
      reactiveDim == ReactiveDimension.DISTANCE -> {
        val isShortDist = profile?.id == "P03"
        if (isShortDist) {
          val localized = if (unitSystem == UnitSystem.IMPERIAL) {
            SiConversions.metersToFeet(set.rawReactive.toDouble())
          } else {
            set.rawReactive.toDouble()
          }
          NumpadValidator.formatNumber(localized) to UnitFormatters.shortDistanceUnitLabel(unitSystem)
        } else {
          UnitFormatters.formatDistanceValue(set.rawReactive.toDouble(), unitSystem) to
            UnitFormatters.distanceUnitLabel(unitSystem)
        }
      }
      else -> "${set.rawReactive}" to UnitFormatters.reactiveUnitLabel(reactiveDim, unitSystem)
    }
    val bwFullLabel = if (bwFraction > 0.0) {
      UnitFormatters.formatBodyweightAnchorFull(set.rawAnchor, bwFraction, set.stationSnapshot.inputUnit)
    } else {
      null
    }
    val rawLabel = when {
      bwFullLabel != null -> bwFullLabel
      profile != null -> UnitFormatters.formatAnchorValue(
        rawAnchor = set.rawAnchor,
        profile = profile,
        inputUnit = set.stationSnapshot.inputUnit,
        unitSystem = unitSystem,
        equipmentType = equipmentType,
      )
      else -> UnitFormatters.formatInputValue(set.rawAnchor, set.stationSnapshot.inputUnit)
    }
    val effectiveLabel = UnitFormatters.formatWeight(set.effectiveLoadSi, unitSystem)
    val reactiveLabel = if (isSplit) {
      "L ${set.actualReactiveLeft} / R ${set.actualReactiveRight}"
    } else {
      "${set.rawReactive}"
    }
    val showEffHint = anchorDim == AnchorDimension.WEIGHT && (
      set.stationSnapshot.loadMode != LoadMode.COMBINED_BILATERAL ||
        set.stationSnapshot.implementCount != 1 ||
        set.stationSnapshot.pulleyRatio != 1.0 ||
        set.stationSnapshot.baseWeightSi > 0.0 ||
        set.stationSnapshot.bodyweightFraction > 0.0 ||
        (exDetail?.exercise?.isBodyweightRelative == true)
      )
    val effHint = if (showEffHint) {
      if (set.stationSnapshot.loadMode.activeLimbDivisor > 1.0 && set.perSideEffectiveLoadSi > 0.0) {
        "Eff $effectiveLabel (${UnitFormatters.formatWeight(set.perSideEffectiveLoadSi, unitSystem)}/side)"
      } else {
        "Eff $effectiveLabel"
      }
    } else {
      null
    }

    return CommitSetDisplayUi(
      setId = set.id,
      setNumber = setNumber,
      rawLabel = rawLabel,
      effectiveLoadLabel = effectiveLabel,
      reactiveLabel = reactiveLabel,
      attributeTags = buildAttributeTags(set.attributes),
      prTypes = set.prFlags.types,
      stimulusLabel = String.format(Locale.US, "%.1f", set.setStimulus),
      attributes = set.attributes,
      anchorValueLabel = anchorValueLabel,
      anchorUnitLabel = anchorUnitLabel,
      reactiveValueLabel = reactiveValueLabel,
      reactiveUnitLabel = reactiveUnitLabel,
      achievedBoxLabel = "✓ $reactiveValueLabel",
      isUnilateralSplit = isSplit,
      showEffectiveLoadHint = showEffHint,
      effectiveLoadHint = effHint,
    )
  }

  fun buildAttributeTags(attributes: SetAttributes): List<String> = buildList {
    if (attributes.warmup) add("W")
    if (attributes.dropSet) add("D")
    if (attributes.failure) add("F")
    if (attributes.finisher) add("FIN")
    if (attributes.restPause) add("RP")
  }
}

package me.fru1t.gitgood.feature.today.bodyweight

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.workout.BodyweightSummary
import me.fru1t.gitgood.core.model.BodyweightEffSource
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.ui.UnitFormatters

internal object QuickBodyweightUiMapper {

  fun buildInitialContent(
    summary: BodyweightSummary,
    editRecord: BodyweightRecord?,
    callerContext: BodyweightCallerContext,
    today: LocalDate,
  ): QuickBodyweightContent {
    val selectedUnit = editRecord?.unit ?: summary.preferredWeightUnit
    val initialWeightText = when {
      editRecord != null -> formatInputDecimal(editRecord.rawValue)
      summary.latest != null -> {
        val latest = summary.latest!!
        val valueInUnit = if (latest.unit == selectedUnit) {
          latest.rawValue
        } else {
          SiConversions.kgToWeight(
            SiConversions.weightToKg(latest.rawValue, latest.unit),
            selectedUnit,
          )
        }
        formatInputDecimal(valueInUnit)
      }

      else -> ""
    }
    val initialDate = editRecord?.localDate ?: today
    val (bwLabel, sourceLabel) = formatBwEffLabels(summary)
    return QuickBodyweightContent(
      isEditMode = editRecord != null,
      editRecordId = editRecord?.id,
      callerContext = callerContext,
      weightInput = initialWeightText,
      selectedUnit = selectedUnit,
      selectedDate = initialDate,
      dateInputText = initialDate.toString(),
      today = today,
      bwEffLabel = bwLabel,
      bwEffSourceLabel = sourceLabel,
      hasPriorBodyweight = summary.latest != null,
      todayCheckinXpAvailable = !summary.todayCheckinLogged,
      callerContextNote = buildContextNote(callerContext, summary.bwEffKg != null),
    )
  }

  fun stepWeightInput(
    currentInput: String,
    unit: WeightUnit,
    delta: Double,
  ): String {
    val parsed = currentInput.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    val base = parsed ?: when (unit) {
      WeightUnit.KG -> DEFAULT_STEP_BASE_KG
      WeightUnit.LB -> DEFAULT_STEP_BASE_LB
    }
    val stepped = (BigDecimal.valueOf(base) + BigDecimal.valueOf(delta))
      .setScale(1, RoundingMode.HALF_UP)
      .coerceAtLeast(MIN_STEPPED_WEIGHT)
    return stepped.toPlainString()
  }

  fun formatBwEffLabels(summary: BodyweightSummary): Pair<String?, String?> {
    val unitSystem = when (summary.preferredWeightUnit) {
      WeightUnit.LB -> UnitSystem.IMPERIAL
      WeightUnit.KG -> UnitSystem.METRIC
    }
    val bwLabel = summary.bwEffKg?.let { UnitFormatters.formatWeight(it, unitSystem) }
    val sourceLabel = when (summary.bwEffSource) {
      BodyweightEffSource.TRAILING_7D_AVERAGE ->
        "7-day avg (${summary.trailing7dSampleCount} readings)"

      BodyweightEffSource.MOST_RECENT_FALLBACK -> "Last reading"
      null -> null
    }
    return bwLabel to sourceLabel
  }

  fun buildContextNote(
    context: BodyweightCallerContext,
    hasBwEff: Boolean,
  ): String = when {
    context == BodyweightCallerContext.ACTIVE_WORKOUT && !hasBwEff ->
      "Log bodyweight for accurate Bodyweight-relative loads, or dismiss to display relative-only load."

    !hasBwEff ->
      "No prior bodyweight — Bodyweight_eff will initialize from this reading."

    context == BodyweightCallerContext.CHARACTER_SHEET ->
      "Manage bodyweight check-in for Character progression and effective load."

    context == BodyweightCallerContext.DATA_LAB ->
      "Bodyweight entries update Bodyweight_eff charts without altering frozen past Commit XP."

    else ->
      "Log bodyweight check-in (+20 XP once daily when dated today)."
  }

  fun formatAppError(error: AppError): String = when (error) {
    is AppError.ValidationError -> "${error.field}: ${error.reason}"
    is AppError.InvariantBlocked -> error.reason
    is AppError.NotFound -> "${error.entity} not found"
    else -> "Unable to save bodyweight entry."
  }

  private fun formatInputDecimal(value: Double): String {
    if (!value.isFinite()) return ""
    val scaled = BigDecimal.valueOf(value)
      .setScale(1, RoundingMode.HALF_UP)
      .stripTrailingZeros()
    return if (scaled.compareTo(BigDecimal.ZERO) == 0) "0" else scaled.toPlainString()
  }

  private const val DEFAULT_STEP_BASE_KG: Double = 79.0
  private const val DEFAULT_STEP_BASE_LB: Double = 174.0
  private val MIN_STEPPED_WEIGHT: BigDecimal = BigDecimal("1.0")
}

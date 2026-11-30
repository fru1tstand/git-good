package me.fru1t.gitgood.core.model

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlinx.serialization.Serializable

/** Canonical SI conversion factors and PR epsilon comparison helpers. */
object SiConversions {
  const val KG_PER_LB: Double = 0.45359237
  const val METERS_PER_MILE: Double = 1609.344
  const val METERS_PER_KM: Double = 1000.0
  const val METERS_PER_FOOT: Double = 0.3048
  const val PR_EPSILON_KG: Double = 0.25

  fun lbToKg(lb: Double): Double = lb * KG_PER_LB

  fun kgToLb(kg: Double): Double = kg / KG_PER_LB

  fun weightToKg(value: Double, unit: WeightUnit): Double = when (unit) {
    WeightUnit.LB -> lbToKg(value)
    WeightUnit.KG -> value
  }

  fun kgToWeight(kg: Double, unit: WeightUnit): Double = when (unit) {
    WeightUnit.LB -> kgToLb(kg)
    WeightUnit.KG -> kg
  }

  fun inputToSi(value: Double, unit: InputUnit): Double = when (unit) {
    InputUnit.LB -> lbToKg(value)
    InputUnit.KG, InputUnit.PSI, InputUnit.LEVEL -> value
  }

  fun siToInput(siValue: Double, unit: InputUnit): Double = when (unit) {
    InputUnit.LB -> kgToLb(siValue)
    InputUnit.KG, InputUnit.PSI, InputUnit.LEVEL -> siValue
  }

  fun milesToMeters(miles: Double): Double = miles * METERS_PER_MILE

  fun metersToMiles(meters: Double): Double = meters / METERS_PER_MILE

  fun kmToMeters(km: Double): Double = km * METERS_PER_KM

  fun metersToKm(meters: Double): Double = meters / METERS_PER_KM

  fun feetToMeters(feet: Double): Double = feet * METERS_PER_FOOT

  fun metersToFeet(meters: Double): Double = meters / METERS_PER_FOOT

  fun distanceToMeters(value: Double, unit: DistanceUnit): Double = when (unit) {
    DistanceUnit.MI -> milesToMeters(value)
    DistanceUnit.KM -> kmToMeters(value)
  }

  fun metersToDistance(meters: Double, unit: DistanceUnit): Double = when (unit) {
    DistanceUnit.MI -> metersToMiles(meters)
    DistanceUnit.KM -> metersToKm(meters)
  }

  fun isStrictlyBetter(
    candidateSi: Double,
    currentBestSi: Double,
    epsilonSi: Double = PR_EPSILON_KG,
  ): Boolean = candidateSi > currentBestSi + epsilonSi

  fun isAtLeast(
    candidateSi: Double,
    baselineSi: Double,
    epsilonSi: Double = PR_EPSILON_KG,
  ): Boolean = candidateSi >= baselineSi - epsilonSi

  fun areApproximatelyEqual(
    aSi: Double,
    bSi: Double,
    epsilonSi: Double = PR_EPSILON_KG,
  ): Boolean = abs(aSi - bSi) <= epsilonSi
}

/** Canonical Effective Load calculation (`v1 PRD.md` §2.3 & `DATA_MODEL.md` §3). */
object EffectiveLoad {
  fun compute(
    rawInputSi: Double,
    pulleyRatio: Double,
    baseWeightSi: Double,
    loadMode: LoadMode,
    isBodyweightRelative: Boolean,
    bwEffKg: Double?,
  ): Double {
    val modeMultiplier = when (loadMode) {
      LoadMode.PER_HAND -> 2.0
      LoadMode.TOTAL, LoadMode.UNILATERAL -> 1.0
    }
    val bwComponent = if (isBodyweightRelative) (bwEffKg ?: 0.0) else 0.0
    return max(0.0, (rawInputSi * pulleyRatio + baseWeightSi) * modeMultiplier + bwComponent)
  }
}

/** How [BodyweightEffResult.bwEffKg] was derived. */
@Serializable
enum class BodyweightEffSource {
  TRAILING_7D_AVERAGE,
  MOST_RECENT_FALLBACK,
}

/** Result of computing effective bodyweight for a target calendar date. */
@Serializable
data class BodyweightEffResult(
  val bwEffKg: Double,
  val source: BodyweightEffSource,
  val sampleCount: Int,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val latestRecordDate: LocalDate,
)

/**
 * Computes `Bodyweight_eff(localDate)`: trailing 7-day moving average (`[targetDate - 6d, targetDate]`)
 * when `>= 2` readings exist in that window, else falling back to the single most recent reading on
 * or before `targetDate` (all converted to canonical `kg`).
 */
object BodyweightEff {
  fun compute(targetDate: LocalDate, records: List<BodyweightRecord>): BodyweightEffResult? {
    val eligible = records.filter { !it.localDate.isAfter(targetDate) }
    if (eligible.isEmpty()) return null

    val windowStart = targetDate.minusDays(6)
    val windowRecords = eligible.filter { !it.localDate.isBefore(windowStart) }
    val latestRecord = eligible.maxWith(
      compareBy<BodyweightRecord> { it.localDate }
        .thenBy { it.createdAtUtc }
        .thenBy { it.id },
    )

    return if (windowRecords.size >= 2) {
      val avgKg = windowRecords
        .map { SiConversions.weightToKg(it.rawValue, it.unit) }
        .average()
      BodyweightEffResult(
        bwEffKg = avgKg,
        source = BodyweightEffSource.TRAILING_7D_AVERAGE,
        sampleCount = windowRecords.size,
        latestRecordDate = latestRecord.localDate,
      )
    } else {
      BodyweightEffResult(
        bwEffKg = SiConversions.weightToKg(latestRecord.rawValue, latestRecord.unit),
        source = BodyweightEffSource.MOST_RECENT_FALLBACK,
        sampleCount = 1,
        latestRecordDate = latestRecord.localDate,
      )
    }
  }
}

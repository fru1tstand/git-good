package me.fru1t.gitgood.core.model

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlinx.serialization.Serializable

/** Canonical bodyweight fraction tiers permitted on an [Exercise]. */
val BODYWEIGHT_FRACTION_TIERS: List<Double> = listOf(0.0, 0.3, 0.65, 1.0)

/** Canonical SI conversion factors and PR epsilon comparison helpers. */
object SiConversions {
  const val KG_PER_LB: Double = 0.45359237
  const val METERS_PER_MILE: Double = 1609.344
  const val METERS_PER_KM: Double = 1000.0
  const val METERS_PER_FOOT: Double = 0.3048
  const val METERS_PER_500M: Double = 500.0
  const val SECONDS_PER_HOUR: Double = 3600.0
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
    InputUnit.KG, InputUnit.PSI, InputUnit.INTENSITY -> value
  }

  fun siToInput(siValue: Double, unit: InputUnit): Double = when (unit) {
    InputUnit.LB -> kgToLb(siValue)
    InputUnit.KG, InputUnit.PSI, InputUnit.INTENSITY -> siValue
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

  fun speedMpsToMph(speedMps: Double): Double =
    speedMps * SECONDS_PER_HOUR / METERS_PER_MILE

  fun mphToSpeedMps(mph: Double): Double =
    mph * METERS_PER_MILE / SECONDS_PER_HOUR

  fun speedMpsToKmh(speedMps: Double): Double =
    speedMps * SECONDS_PER_HOUR / METERS_PER_KM

  fun kmhToSpeedMps(kmh: Double): Double =
    kmh * METERS_PER_KM / SECONDS_PER_HOUR

  fun speedMpsToPaceSecPerMile(speedMps: Double): Double =
    if (speedMps > 0.0) METERS_PER_MILE / speedMps else 0.0

  fun paceSecPerMileToSpeedMps(secPerMile: Double): Double =
    if (secPerMile > 0.0) METERS_PER_MILE / secPerMile else 0.0

  fun speedMpsToPaceSecPerKm(speedMps: Double): Double =
    if (speedMps > 0.0) METERS_PER_KM / speedMps else 0.0

  fun paceSecPerKmToSpeedMps(secPerKm: Double): Double =
    if (secPerKm > 0.0) METERS_PER_KM / secPerKm else 0.0

  fun speedMpsToPaceSecPer500m(speedMps: Double): Double =
    if (speedMps > 0.0) METERS_PER_500M / speedMps else 0.0

  fun paceSecPer500mToSpeedMps(secPer500m: Double): Double =
    if (secPer500m > 0.0) METERS_PER_500M / secPer500m else 0.0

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

/** Dual effective-load output separating combined tonnage from per-side calibration/MSI load. */
@Serializable
data class EffectiveLoadResult(
  val totalEffectiveLoadSi: Double,
  val perSideEffectiveLoadSi: Double,
)

/** Canonical Dual Effective Load calculation (`Catalog SSoT` §1.2). */
object EffectiveLoad {
  fun computeDual(
    rawInputSi: Double,
    pulleyRatio: Double,
    implementCount: Int,
    baseWeightSi: Double,
    loadMode: LoadMode,
    bodyweightFraction: Double,
    bwEffKg: Double?,
  ): EffectiveLoadResult {
    val total = computeTotal(
      rawInputSi = rawInputSi,
      pulleyRatio = pulleyRatio,
      implementCount = implementCount,
      baseWeightSi = baseWeightSi,
      bodyweightFraction = bodyweightFraction,
      bwEffKg = bwEffKg,
    )
    return EffectiveLoadResult(
      totalEffectiveLoadSi = total,
      perSideEffectiveLoadSi = computePerSide(total, loadMode),
    )
  }

  fun computeTotal(
    rawInputSi: Double,
    pulleyRatio: Double,
    implementCount: Int,
    baseWeightSi: Double,
    bodyweightFraction: Double,
    bwEffKg: Double?,
  ): Double {
    val bwComponent = (bwEffKg ?: 0.0) * bodyweightFraction
    val externalLoad = rawInputSi * pulleyRatio * implementCount + baseWeightSi
    return max(0.0, externalLoad + bwComponent)
  }

  fun computePerSide(
    totalEffectiveLoadSi: Double,
    loadMode: LoadMode,
  ): Double = max(0.0, totalEffectiveLoadSi) / loadMode.activeLimbDivisor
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

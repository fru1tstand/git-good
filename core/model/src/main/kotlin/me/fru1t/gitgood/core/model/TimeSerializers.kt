package me.fru1t.gitgood.core.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** Serializes [LocalDate] as an ISO-8601 `YYYY-MM-DD` string. */
object LocalDateAsIsoStringSerializer : KSerializer<LocalDate> {
  override val descriptor: SerialDescriptor =
    PrimitiveSerialDescriptor("java.time.LocalDate", PrimitiveKind.STRING)

  override fun serialize(encoder: Encoder, value: LocalDate) {
    encoder.encodeString(value.toString())
  }

  override fun deserialize(decoder: Decoder): LocalDate =
    LocalDate.parse(decoder.decodeString())
}

/** Serializes [YearMonth] as an ISO-8601 `YYYY-MM` string. */
object YearMonthAsIsoStringSerializer : KSerializer<YearMonth> {
  override val descriptor: SerialDescriptor =
    PrimitiveSerialDescriptor("java.time.YearMonth", PrimitiveKind.STRING)

  override fun serialize(encoder: Encoder, value: YearMonth) {
    encoder.encodeString(value.toString())
  }

  override fun deserialize(decoder: Decoder): YearMonth =
    YearMonth.parse(decoder.decodeString())
}

/** Serializes [DayOfWeek] using its canonical enum constant name. */
object DayOfWeekAsNameSerializer : KSerializer<DayOfWeek> {
  override val descriptor: SerialDescriptor =
    PrimitiveSerialDescriptor("java.time.DayOfWeek", PrimitiveKind.STRING)

  override fun serialize(encoder: Encoder, value: DayOfWeek) {
    encoder.encodeString(value.name)
  }

  override fun deserialize(decoder: Decoder): DayOfWeek =
    DayOfWeek.valueOf(decoder.decodeString())
}

/**
 * Canonical calendar-quarter identifier (`YYYY-Q[1-4]`) governing Seasonal Levels and
 * Quarterly Rewinds.
 */
@SerializableAsString
@kotlinx.serialization.Serializable(with = SeasonIdSerializer::class)
data class SeasonId(val value: String) : Comparable<SeasonId> {
  val year: Int
  val quarter: Int

  init {
    val match = SEASON_REGEX.matchEntire(value)
      ?: throw IllegalArgumentException("Invalid SeasonId '$value'; expected YYYY-Q[1-4].")
    year = match.groupValues[1].toInt()
    quarter = match.groupValues[2].toInt()
  }

  val startLocalDate: LocalDate
    get() = LocalDate.of(year, (quarter - 1) * 3 + 1, 1)

  val endLocalDate: LocalDate
    get() = startLocalDate.plusMonths(3).minusDays(1)

  fun previous(): SeasonId =
    if (quarter == 1) of(year - 1, 4) else of(year, quarter - 1)

  fun next(): SeasonId =
    if (quarter == 4) of(year + 1, 1) else of(year, quarter + 1)

  override fun compareTo(other: SeasonId): Int =
    compareValuesBy(this, other, { it.year }, { it.quarter })

  override fun toString(): String = value

  companion object {
    private val SEASON_REGEX = Regex("""^(\d{4})-Q([1-4])$""")

    fun of(year: Int, quarter: Int): SeasonId {
      require(year in 1..9999) { "Year out of range: $year" }
      require(quarter in 1..4) { "Quarter must be 1..4, was $quarter" }
      return SeasonId("%04d-Q%d".format(year, quarter))
    }

    fun fromLocalDate(date: LocalDate): SeasonId {
      val q = ((date.monthValue - 1) / 3) + 1
      return of(date.year, q)
    }

    fun parse(raw: String): SeasonId = SeasonId(raw)
  }
}

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
private annotation class SerializableAsString

/** Serializes [SeasonId] directly as its `YYYY-Q[1-4]` string representation. */
object SeasonIdSerializer : KSerializer<SeasonId> {
  override val descriptor: SerialDescriptor =
    PrimitiveSerialDescriptor("me.fru1t.gitgood.core.model.SeasonId", PrimitiveKind.STRING)

  override fun serialize(encoder: Encoder, value: SeasonId) {
    encoder.encodeString(value.value)
  }

  override fun deserialize(decoder: Decoder): SeasonId =
    SeasonId.parse(decoder.decodeString())
}

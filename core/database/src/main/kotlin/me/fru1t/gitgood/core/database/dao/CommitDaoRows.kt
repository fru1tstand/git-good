package me.fru1t.gitgood.core.database.dao

import androidx.room.ColumnInfo
import java.time.LocalDate
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.SetAttributes

data class PendingDebriefSegmentRow(
  val commitId: String,
  val segmentId: String,
  val localDate: LocalDate,
  val segmentIndex: Int,
  val originType: OriginType,
  val finishedAtUtc: Long,
)

data class PendingLootboxQueryRow(
  val commitId: String,
  val segmentId: String,
  val localDate: LocalDate,
  val originType: OriginType,
  val xpDeltaTotal: Int,
)

data class DailySetAttributesRow(
  val localDate: LocalDate,
  @ColumnInfo(name = "attributes_json")
  val attributes: SetAttributes,
)

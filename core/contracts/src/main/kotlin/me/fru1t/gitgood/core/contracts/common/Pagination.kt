package me.fru1t.gitgood.core.contracts.common

import java.time.LocalDate
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer

/**
 * Deterministic keyset cursor ordered strictly `(localDate DESC, createdAtUtc DESC, id DESC)`.
 */
@Serializable
data class PageCursor(
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val createdAtUtc: Long,
  val id: String,
)

/**
 * Keyset-paginated slice of domain rows.
 */
data class CursorPage<T>(
  val items: List<T>,
  val nextCursor: PageCursor?,
  val hasMore: Boolean,
) {
  init {
    require(!hasMore || nextCursor != null) {
      "nextCursor must be non-null when hasMore is true."
    }
    require(items.isNotEmpty() || !hasMore) {
      "hasMore cannot be true when items is empty."
    }
  }

  companion object {
    fun <T> empty(): CursorPage<T> = CursorPage(
      items = emptyList(),
      nextCursor = null,
      hasMore = false,
    )
  }
}

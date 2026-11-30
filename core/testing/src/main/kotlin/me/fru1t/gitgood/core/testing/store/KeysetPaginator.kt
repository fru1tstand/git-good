package me.fru1t.gitgood.core.testing.store

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.common.CursorPage
import me.fru1t.gitgood.core.contracts.common.PageCursor

/**
 * Shared keyset pagination helper enforcing strict `(localDate DESC, createdAtUtc DESC, id DESC)`
 * ordering across Commit, Ledger, and Bodyweight fake stores.
 */
internal fun <T, R> paginateKeysetDesc(
  items: Iterable<T>,
  cursor: PageCursor?,
  limit: Int,
  localDateOf: (T) -> LocalDate,
  createdAtUtcOf: (T) -> Long,
  idOf: (T) -> String,
  mapper: (T) -> R,
): CursorPage<R> {
  val safeLimit = limit.coerceAtLeast(1)
  val sorted = items.sortedWith(
    compareByDescending(localDateOf)
      .thenByDescending(createdAtUtcOf)
      .thenByDescending(idOf),
  )
  val afterCursor = if (cursor == null) {
    sorted
  } else {
    sorted.filter { item ->
      isStrictlyAfterCursorDesc(
        localDate = localDateOf(item),
        createdAtUtc = createdAtUtcOf(item),
        id = idOf(item),
        cursor = cursor,
      )
    }
  }
  val pageItems = afterCursor.take(safeLimit)
  val hasMore = afterCursor.size > safeLimit
  val nextCursor = if (hasMore) {
    val last = pageItems.last()
    PageCursor(
      localDate = localDateOf(last),
      createdAtUtc = createdAtUtcOf(last),
      id = idOf(last),
    )
  } else {
    null
  }
  return CursorPage(
    items = pageItems.map(mapper),
    nextCursor = nextCursor,
    hasMore = hasMore,
  )
}

private fun isStrictlyAfterCursorDesc(
  localDate: LocalDate,
  createdAtUtc: Long,
  id: String,
  cursor: PageCursor,
): Boolean {
  val dateCmp = localDate.compareTo(cursor.localDate)
  if (dateCmp != 0) return dateCmp < 0
  val utcCmp = createdAtUtc.compareTo(cursor.createdAtUtc)
  if (utcCmp != 0) return utcCmp < 0
  return id < cursor.id
}

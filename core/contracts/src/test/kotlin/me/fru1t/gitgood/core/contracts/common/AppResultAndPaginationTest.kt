package me.fru1t.gitgood.core.contracts.common

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppResultAndPaginationTest {

  @Test
  fun okResultCombinatorsWorkAsExpected() {
    val result: AppResult<Int> = AppResult.Ok(21)

    assertTrue(result.isOk)
    assertFalse(result.isErr)
    assertEquals(21, result.getOrNull())
    assertNull(result.errorOrNull())

    val doubled = result.map { it * 2 }
    assertEquals(AppResult.Ok(42), doubled)

    val folded = doubled.fold(
      onOk = { "value=$it" },
      onErr = { "error=$it" },
    )
    assertEquals("value=42", folded)
  }

  @Test
  fun errResultCombinatorsShortCircuitAndPreserveError() {
    val error = AppError.ValidationError(field = "reps", reason = "must be >= 0")
    val result: AppResult<Int> = AppResult.Err(error)

    assertFalse(result.isOk)
    assertTrue(result.isErr)
    assertNull(result.getOrNull())
    assertEquals(error, result.errorOrNull())

    var mappedInvoked = false
    val mapped = result.map {
      mappedInvoked = true
      it * 2
    }
    assertFalse(mappedInvoked)
    assertEquals(AppResult.Err(error), mapped)

    val folded = mapped.fold(
      onOk = { "ok" },
      onErr = { (it as AppError.ValidationError).field },
    )
    assertEquals("reps", folded)
  }

  @Test
  fun allAppErrorVariantsAreDistinctAndConstructible() {
    val errors: List<AppError> = listOf(
      AppError.ValidationError("field", "reason"),
      AppError.InvariantBlocked("DELETE_USED", "has commits"),
      AppError.Conflict("DRAFT_EXISTS", "active draft present"),
      AppError.Offline,
      AppError.AuthUnconfigured,
      AppError.AuthInvalid,
      AppError.RateLimited,
      AppError.Timeout20s,
      AppError.SchemaInvalid("missing exercises"),
      AppError.StorageCorrupt("bad sqlite header"),
      AppError.UnsupportedSchemaVersion(found = 99, maxSupported = 1),
      AppError.NotFound(entity = "Commit", id = "c-1"),
    )
    assertEquals(12, errors.toSet().size)
  }

  @Test
  fun cursorPageEnforcesPaginationInvariants() {
    val empty = CursorPage.empty<String>()
    assertTrue(empty.items.isEmpty())
    assertNull(empty.nextCursor)
    assertFalse(empty.hasMore)

    val cursor = PageCursor(
      localDate = LocalDate.of(2026, 11, 29),
      createdAtUtc = 1_700_000_000_000L,
      id = "commit-1",
    )
    val validPage = CursorPage(
      items = listOf("a", "b"),
      nextCursor = cursor,
      hasMore = true,
    )
    assertEquals(2, validPage.items.size)
    assertTrue(validPage.hasMore)
    assertEquals(cursor, validPage.nextCursor)

    val terminalPage = CursorPage(
      items = listOf("c"),
      nextCursor = null,
      hasMore = false,
    )
    assertFalse(terminalPage.hasMore)

    assertThrows(IllegalArgumentException::class.java) {
      CursorPage(items = listOf("a"), nextCursor = null, hasMore = true)
    }
    assertThrows(IllegalArgumentException::class.java) {
      CursorPage(items = emptyList<String>(), nextCursor = cursor, hasMore = true)
    }
  }
}

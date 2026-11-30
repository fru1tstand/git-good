package me.fru1t.gitgood.core.database.db

import androidx.room.withTransaction
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.common.TransactionRunner

/** Room-backed [TransactionRunner] wrapping suspending blocks in `db.withTransaction`. */
class RoomTransactionRunner @Inject constructor(
  private val db: GitGoodDatabase,
) : TransactionRunner {
  override suspend fun <T> inTransaction(block: suspend () -> T): T =
    db.withTransaction { block() }
}

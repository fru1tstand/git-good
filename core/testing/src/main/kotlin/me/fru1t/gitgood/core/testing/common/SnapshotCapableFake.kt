package me.fru1t.gitgood.core.testing.common

/**
 * Implemented by stateful in-memory fake stores to participate in [FakeTransactionRunner]
 * atomic commit/rollback snapshots.
 */
interface SnapshotCapableFake {
  fun captureSnapshot(): Any

  fun restoreSnapshot(snapshot: Any)
}

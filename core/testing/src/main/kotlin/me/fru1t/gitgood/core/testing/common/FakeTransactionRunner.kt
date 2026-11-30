package me.fru1t.gitgood.core.testing.common

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.TransactionRunner

/**
 * Pure-JVM [TransactionRunner] that snapshots all registered [SnapshotCapableFake] stores before
 * executing [block] and rolls them back atomically if [block] throws any [Throwable] (including
 * `CancellationException`). Supports nested calls on the same coroutine without deadlocking.
 */
@Singleton
class FakeTransactionRunner(
  initialStores: Collection<SnapshotCapableFake> = emptyList(),
) : TransactionRunner {
  @Inject
  constructor() : this(emptyList())

  private val mutex = Mutex()
  private val stores = LinkedHashSet<SnapshotCapableFake>(initialStores)

  @Volatile
  var transactionCount: Int = 0
    private set

  @Volatile
  var committedCount: Int = 0
    private set

  @Volatile
  var rolledBackCount: Int = 0
    private set

  fun registerStore(store: SnapshotCapableFake) {
    stores.add(store)
  }

  fun registerStores(vararg storesToAdd: SnapshotCapableFake) {
    stores.addAll(storesToAdd)
  }

  fun clearStores() {
    stores.clear()
  }

  fun resetCounters() {
    transactionCount = 0
    committedCount = 0
    rolledBackCount = 0
  }

  override suspend fun <T> inTransaction(block: suspend () -> T): T {
    return if (coroutineContext[ActiveTransactionKey] != null) {
      executeWithSnapshots(block)
    } else {
      mutex.withLock {
        withContext(ActiveTransactionMarker) {
          executeWithSnapshots(block)
        }
      }
    }
  }

  private suspend fun <T> executeWithSnapshots(block: suspend () -> T): T {
    transactionCount += 1
    val snapshots = stores.map { store -> store to store.captureSnapshot() }
    return try {
      val result = block()
      committedCount += 1
      result
    } catch (t: Throwable) {
      for ((store, snapshot) in snapshots) {
        store.restoreSnapshot(snapshot)
      }
      rolledBackCount += 1
      throw t
    }
  }

  private object ActiveTransactionKey : CoroutineContext.Key<ActiveTransactionMarker>

  private object ActiveTransactionMarker : CoroutineContext.Element {
    override val key: CoroutineContext.Key<*> = ActiveTransactionKey
  }
}

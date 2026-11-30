package me.fru1t.gitgood.core.testing.common

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider

/**
 * Deterministic [DispatcherProvider] defaulting all dispatchers to a single shared [UnconfinedTestDispatcher].
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class FakeDispatcherProvider(
  override val main: CoroutineDispatcher = UnconfinedTestDispatcher(),
  override val io: CoroutineDispatcher = main,
  override val default: CoroutineDispatcher = main,
) : DispatcherProvider {
  @Inject
  constructor() : this(UnconfinedTestDispatcher())
}

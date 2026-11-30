package me.fru1t.gitgood.core.testing.store

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import me.fru1t.gitgood.core.contracts.settings.CredentialStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.testing.common.SnapshotCapableFake

/** In-memory [PreferencesStore] holding non-secret [UserPreferences]. */
@Singleton
class FakePreferencesStore(
  initialPreferences: UserPreferences = UserPreferences(),
) : PreferencesStore, SnapshotCapableFake {
  @Inject
  constructor() : this(UserPreferences())

  private val preferencesFlow = MutableStateFlow(initialPreferences)

  override fun observePreferences(): Flow<UserPreferences> = preferencesFlow.asStateFlow()

  override suspend fun getPreferences(): UserPreferences = preferencesFlow.value

  override suspend fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
    preferencesFlow.value = transform(preferencesFlow.value)
  }

  override fun captureSnapshot(): Any = Snapshot(preferencesFlow.value)

  override fun restoreSnapshot(snapshot: Any) {
    preferencesFlow.value = (snapshot as Snapshot).preferences
  }

  private data class Snapshot(val preferences: UserPreferences)
}

/** In-memory [CredentialStore] backing the optional Gemini API key in tests and walking skeleton. */
@Singleton
class FakeCredentialStore(
  initialApiKey: String? = null,
) : CredentialStore, SnapshotCapableFake {
  @Inject
  constructor() : this(null)

  private val apiKeyFlow = MutableStateFlow(initialApiKey)

  override fun isGeminiKeyConfigured(): Flow<Boolean> =
    apiKeyFlow.map { !it.isNullOrBlank() }

  override suspend fun getGeminiApiKey(): String? = apiKeyFlow.value

  override suspend fun saveGeminiApiKey(rawKey: String) {
    apiKeyFlow.value = rawKey
  }

  override suspend fun clearGeminiApiKey() {
    apiKeyFlow.value = null
  }

  override fun captureSnapshot(): Any = Snapshot(apiKeyFlow.value)

  override fun restoreSnapshot(snapshot: Any) {
    apiKeyFlow.value = (snapshot as Snapshot).apiKey
  }

  private data class Snapshot(val apiKey: String?)
}

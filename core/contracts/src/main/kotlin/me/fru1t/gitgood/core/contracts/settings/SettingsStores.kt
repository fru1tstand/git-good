package me.fru1t.gitgood.core.contracts.settings

import kotlinx.coroutines.flow.Flow
import me.fru1t.gitgood.core.model.UserPreferences

/** Persistence port for non-secret [UserPreferences] (`:core:prefs` Preferences DataStore). */
interface PreferencesStore {
  fun observePreferences(): Flow<UserPreferences>

  suspend fun getPreferences(): UserPreferences

  suspend fun updatePreferences(transform: (UserPreferences) -> UserPreferences)
}

/**
 * Persistence port for the user's optional Gemini API key stored via Keystore-backed Tink AEAD
 * (`:core:prefs`). Never persisted in Room or included in data file exports.
 */
interface CredentialStore {
  fun isGeminiKeyConfigured(): Flow<Boolean>

  suspend fun getGeminiApiKey(): String?

  suspend fun saveGeminiApiKey(rawKey: String)

  suspend fun clearGeminiApiKey()
}

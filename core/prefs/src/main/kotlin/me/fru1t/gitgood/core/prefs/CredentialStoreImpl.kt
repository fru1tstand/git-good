package me.fru1t.gitgood.core.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.crypto.tink.Aead
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.Base64
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import me.fru1t.gitgood.core.contracts.settings.CredentialStore
import me.fru1t.gitgood.core.prefs.di.PrefsQualifiers

/**
 * Keystore-backed Tink AEAD implementation of [CredentialStore] storing Base64 ciphertext in a
 * dedicated Preferences DataStore (`gitgood_credentials.preferences_pb`) isolated from
 * `UserPreferences` and Room.
 */
@Singleton
class CredentialStoreImpl @Inject constructor(
  @param:Named(PrefsQualifiers.CREDENTIALS_DATA_STORE)
  private val dataStore: DataStore<Preferences>,
  private val aead: Aead,
) : CredentialStore {

  override fun isGeminiKeyConfigured(): Flow<Boolean> =
    dataStore.data
      .catch { exception ->
        if (exception is IOException) {
          emit(emptyPreferences())
        } else {
          throw exception
        }
      }
      .map { prefs -> !prefs[KEY_GEMINI_API_KEY_CIPHERTEXT].isNullOrBlank() }

  override suspend fun getGeminiApiKey(): String? {
    val encoded = dataStore.data
      .catch { exception ->
        if (exception is IOException) {
          emit(emptyPreferences())
        } else {
          throw exception
        }
      }
      .first()[KEY_GEMINI_API_KEY_CIPHERTEXT]
      ?.takeIf { it.isNotBlank() }
      ?: return null

    return try {
      val cipherBytes = Base64.getDecoder().decode(encoded)
      val plainBytes = aead.decrypt(cipherBytes, GEMINI_KEY_AAD)
      String(plainBytes, Charsets.UTF_8)
    } catch (_: IllegalArgumentException) {
      null
    } catch (_: GeneralSecurityException) {
      null
    }
  }

  override suspend fun saveGeminiApiKey(rawKey: String) {
    val trimmed = rawKey.trim()
    if (trimmed.isEmpty()) {
      clearGeminiApiKey()
      return
    }
    val cipherBytes = aead.encrypt(trimmed.toByteArray(Charsets.UTF_8), GEMINI_KEY_AAD)
    val encoded = Base64.getEncoder().encodeToString(cipherBytes)
    dataStore.edit { mutablePrefs ->
      mutablePrefs[KEY_GEMINI_API_KEY_CIPHERTEXT] = encoded
    }
  }

  override suspend fun clearGeminiApiKey() {
    dataStore.edit { mutablePrefs ->
      mutablePrefs.remove(KEY_GEMINI_API_KEY_CIPHERTEXT)
    }
  }

  companion object {
    internal val KEY_GEMINI_API_KEY_CIPHERTEXT =
      stringPreferencesKey("gemini_api_key_ciphertext")
    internal val GEMINI_KEY_AAD = "gemini_api_key_v1".toByteArray(Charsets.UTF_8)
  }
}

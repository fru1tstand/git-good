package me.fru1t.gitgood.core.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import java.io.IOException
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.prefs.di.PrefsQualifiers

/**
 * Preferences DataStore implementation of [PreferencesStore] holding all non-secret
 * [UserPreferences] fields and enforcing Nonagon / Sub-Region target share sum invariants.
 */
@Singleton
class PreferencesStoreImpl @Inject constructor(
  @param:Named(PrefsQualifiers.USER_PREFERENCES_DATA_STORE)
  private val dataStore: DataStore<Preferences>,
) : PreferencesStore {

  override fun observePreferences(): Flow<UserPreferences> =
    dataStore.data
      .catch { exception ->
        if (exception is IOException) {
          emit(emptyPreferences())
        } else {
          throw exception
        }
      }
      .map { prefs -> PreferencesCodec.decode(prefs) }

  override suspend fun getPreferences(): UserPreferences = observePreferences().first()

  override suspend fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
    dataStore.edit { mutablePrefs ->
      val current = PreferencesCodec.decode(mutablePrefs)
      val updated = transform(current)
      PreferencesValidator.validate(updated)
      PreferencesCodec.encode(updated, mutablePrefs)
    }
  }
}

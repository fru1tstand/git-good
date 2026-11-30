package me.fru1t.gitgood.core.prefs.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.settings.CredentialStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.prefs.CredentialStoreImpl
import me.fru1t.gitgood.core.prefs.PreferencesStoreImpl

/** DI qualifier constants for `:core:prefs` DataStore instances. */
object PrefsQualifiers {
  const val USER_PREFERENCES_DATA_STORE = "user_preferences_data_store"
  const val CREDENTIALS_DATA_STORE = "credentials_data_store"
}

/** Hilt bindings and providers for Preferences DataStore and Keystore-backed Tink AEAD vault. */
@Module
@InstallIn(SingletonComponent::class)
abstract class PrefsModule {

  @Binds
  @Singleton
  abstract fun bindPreferencesStore(impl: PreferencesStoreImpl): PreferencesStore

  @Binds
  @Singleton
  abstract fun bindCredentialStore(impl: CredentialStoreImpl): CredentialStore

  companion object {
    private const val USER_PREFERENCES_FILE_NAME = "gitgood_user_preferences"
    private const val CREDENTIALS_FILE_NAME = "gitgood_credentials"
    private const val TINK_KEYSET_NAME = "gitgood_credentials_keyset"
    private const val TINK_PREF_FILE_NAME = "gitgood_credentials_keyset_prefs"
    private const val MASTER_KEY_URI = "android-keystore://gitgood_credentials_master_key"

    @Provides
    @Singleton
    @Named(PrefsQualifiers.USER_PREFERENCES_DATA_STORE)
    fun provideUserPreferencesDataStore(
      @ApplicationContext context: Context,
      dispatcherProvider: DispatcherProvider,
    ): DataStore<Preferences> =
      PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = CoroutineScope(dispatcherProvider.io + SupervisorJob()),
        produceFile = { context.preferencesDataStoreFile(USER_PREFERENCES_FILE_NAME) },
      )

    @Provides
    @Singleton
    @Named(PrefsQualifiers.CREDENTIALS_DATA_STORE)
    fun provideCredentialsDataStore(
      @ApplicationContext context: Context,
      dispatcherProvider: DispatcherProvider,
    ): DataStore<Preferences> =
      PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = CoroutineScope(dispatcherProvider.io + SupervisorJob()),
        produceFile = { context.preferencesDataStoreFile(CREDENTIALS_FILE_NAME) },
      )

    @Provides
    @Singleton
    fun provideCredentialsAead(
      @ApplicationContext context: Context,
    ): Aead {
      AeadConfig.register()
      val keysetHandle = AndroidKeysetManager.Builder()
        .withSharedPref(context, TINK_KEYSET_NAME, TINK_PREF_FILE_NAME)
        .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
        .withMasterKeyUri(MASTER_KEY_URI)
        .build()
        .keysetHandle
      return keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }
  }
}

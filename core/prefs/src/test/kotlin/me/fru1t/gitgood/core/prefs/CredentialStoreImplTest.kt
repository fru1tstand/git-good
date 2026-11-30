package me.fru1t.gitgood.core.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import app.cash.turbine.test
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import java.io.File
import java.security.GeneralSecurityException
import java.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CredentialStoreImplTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var dataStoreScope: CoroutineScope
  private lateinit var credentialsFile: File
  private lateinit var userPrefsFile: File
  private lateinit var credentialsDataStore: DataStore<Preferences>
  private lateinit var userPrefsDataStore: DataStore<Preferences>
  private lateinit var aead: Aead
  private lateinit var credentialStore: CredentialStoreImpl
  private lateinit var preferencesStore: PreferencesStoreImpl

  @Before
  fun setUp() {
    AeadConfig.register()
    aead = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
      .getPrimitive(RegistryConfiguration.get(), Aead::class.java)

    dataStoreScope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    credentialsFile = File(tempFolder.root, "gitgood_credentials.preferences_pb")
    userPrefsFile = File(tempFolder.root, "gitgood_user_preferences.preferences_pb")

    credentialsDataStore = PreferenceDataStoreFactory.create(
      scope = dataStoreScope,
      produceFile = { credentialsFile },
    )
    userPrefsDataStore = PreferenceDataStoreFactory.create(
      scope = dataStoreScope,
      produceFile = { userPrefsFile },
    )

    credentialStore = CredentialStoreImpl(credentialsDataStore, aead)
    preferencesStore = PreferencesStoreImpl(userPrefsDataStore)
  }

  @After
  fun tearDown() {
    dataStoreScope.cancel()
  }

  @Test
  fun initialState_isNotConfiguredAndReturnsNull() = runTest {
    assertFalse(credentialStore.isGeminiKeyConfigured().first())
    assertNull(credentialStore.getGeminiApiKey())
  }

  @Test
  fun saveDecryptClear_roundTripsWithRealTinkAeadAndReactiveFlow() = runTest {
    credentialStore.isGeminiKeyConfigured().test {
      assertFalse(awaitItem())

      credentialStore.saveGeminiApiKey("  AIzaSyntheticKey_Alpha_0123  ")
      assertTrue(awaitItem())
      assertEquals("AIzaSyntheticKey_Alpha_0123", credentialStore.getGeminiApiKey())

      credentialStore.clearGeminiApiKey()
      assertFalse(awaitItem())
      assertNull(credentialStore.getGeminiApiKey())

      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun saveBlankKey_clearsStoredCredential() = runTest {
    credentialStore.saveGeminiApiKey("AIzaSyntheticKey_Beta_4567")
    assertTrue(credentialStore.isGeminiKeyConfigured().first())

    credentialStore.saveGeminiApiKey("   \t\n  ")
    assertFalse(credentialStore.isGeminiKeyConfigured().first())
    assertNull(credentialStore.getGeminiApiKey())
  }

  @Test
  fun rawPlaintextNeverAppearsOnDiskOrInUserPreferences() = runTest {
    val syntheticApiKey = "AIzaSyntheticSecret_MustBeEncrypted_987654321"

    credentialStore.saveGeminiApiKey(syntheticApiKey)
    preferencesStore.updatePreferences { it.copy(activeBranchId = "branch-1") }

    assertTrue(credentialsFile.exists())
    val credentialsFileText = credentialsFile.readBytes().toString(Charsets.UTF_8)
    assertTrue(credentialsFileText.isNotEmpty())
    assertFalse(
      "Raw API key must never appear in gitgood_credentials.preferences_pb",
      credentialsFileText.contains(syntheticApiKey),
    )

    val userPrefsText = userPrefsFile.readBytes().toString(Charsets.UTF_8)
    assertFalse(
      "API key must never appear in gitgood_user_preferences.preferences_pb",
      userPrefsText.contains(syntheticApiKey),
    )
    assertFalse(
      "API key must never appear in UserPreferences",
      preferencesStore.getPreferences().toString().contains(syntheticApiKey),
    )
  }

  @Test
  fun associatedDataAndWrongKey_preventUnauthorizedDecryption() = runTest {
    val syntheticApiKey = "AIzaSyntheticKey_AadBound_5555"
    credentialStore.saveGeminiApiKey(syntheticApiKey)

    val encoded = credentialsDataStore.data.first()[CredentialStoreImpl.KEY_GEMINI_API_KEY_CIPHERTEXT]
    assertNotNull(encoded)
    val cipherBytes = Base64.getDecoder().decode(encoded)

    // Decrypting with wrong AAD must fail
    var wrongAadFailed = false
    try {
      aead.decrypt(cipherBytes, "wrong_aad".toByteArray(Charsets.UTF_8))
    } catch (_: GeneralSecurityException) {
      wrongAadFailed = true
    }
    assertTrue("Expected wrong AAD to fail AEAD verification", wrongAadFailed)

    // Decrypting with a different AEAD keyset returns null gracefully
    val otherAead = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
      .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    val otherStore = CredentialStoreImpl(credentialsDataStore, otherAead)
    assertNull(otherStore.getGeminiApiKey())
  }
}

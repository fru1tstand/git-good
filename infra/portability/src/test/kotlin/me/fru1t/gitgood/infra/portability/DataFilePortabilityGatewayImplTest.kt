package me.fru1t.gitgood.infra.portability

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DataFilePortabilityGatewayImplTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var context: Context
  private lateinit var clock: FakeClockProvider
  private lateinit var dispatchers: FakeDispatcherProvider
  private lateinit var gateway: DataFilePortabilityGatewayImpl

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    clock = FakeClockProvider()
    dispatchers = FakeDispatcherProvider()
    gateway = DataFilePortabilityGatewayImpl(
      context = context,
      dispatcherProvider = dispatchers,
      clockProvider = clock,
    )
  }

  @Test
  fun writeInspectAndRead_roundTripPreservesRichSnapshotAndExcludesSecrets() = runTest {
    val snapshot = PortabilityTestFixtures.richSnapshot()
    val file = tempFolder.newFile("gitgood_export.json")
    val uriString = Uri.fromFile(file).toString()

    val writeResult = gateway.writeDataFile(uriString, snapshot)
    assertTrue("Expected Ok export receipt, got $writeResult", writeResult is AppResult.Ok)
    val receipt = (writeResult as AppResult.Ok).value
    assertEquals(uriString, receipt.destUri)
    assertEquals(DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION, receipt.schemaVersion)
    assertEquals(snapshot.commits.size, receipt.commitCount)
    assertTrue(receipt.byteCount > 0L)

    val rawJson = file.readText(Charsets.UTF_8)
    val lowerJson = rawJson.lowercase()
    assertFalse("Export must never contain apiKey", lowerJson.contains("apikey"))
    assertFalse("Export must never contain gemini secrets", lowerJson.contains("gemini"))
    assertFalse("Export must never contain credential fields", lowerJson.contains("credential"))

    val inspectResult = gateway.inspectDataFile(uriString)
    assertTrue("Expected Ok meta, got $inspectResult", inspectResult is AppResult.Ok)
    val meta = (inspectResult as AppResult.Ok).value
    assertEquals(DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION, meta.schemaVersion)
    assertEquals(snapshot.exportedAtUtc, meta.exportedAtUtc)
    assertEquals(snapshot.appVersion, meta.appVersion)
    assertEquals(snapshot.commits.size, meta.commitCount)
    assertEquals(snapshot.exercises.size, meta.exerciseCount)
    assertEquals(snapshot.workoutTemplates.size, meta.templateCount)
    assertFalse(meta.migrationRequired)

    val readResult = gateway.readAndMigrateDataFile(uriString)
    assertTrue("Expected Ok snapshot, got $readResult", readResult is AppResult.Ok)
    assertEquals(snapshot, (readResult as AppResult.Ok).value)
  }

  @Test
  fun contentUriRoundTrip_viaContentResolverStreams() = runTest {
    val snapshot = PortabilityTestFixtures.richSnapshot()
    val contentUri = Uri.parse("content://me.fru1t.gitgood.test/export.json")
    val captureStream = ByteArrayOutputStream()
    val shadowResolver = shadowOf(context.contentResolver)
    shadowResolver.registerOutputStream(contentUri, captureStream)

    val writeResult = gateway.writeDataFile(contentUri.toString(), snapshot)
    assertTrue(writeResult is AppResult.Ok)

    val writtenBytes = captureStream.toByteArray()
    assertTrue(writtenBytes.isNotEmpty())
    shadowResolver.registerInputStream(contentUri, ByteArrayInputStream(writtenBytes))

    val readResult = gateway.readAndMigrateDataFile(contentUri.toString())
    assertTrue(readResult is AppResult.Ok)
    assertEquals(snapshot, (readResult as AppResult.Ok).value)
  }

  @Test
  fun tamperedJsonWithExtraApiKeyFields_isStrippedAndIgnoredOnRead() = runTest {
    val snapshot = PortabilityTestFixtures.richSnapshot()
    val file = tempFolder.newFile("tampered_with_secret.json")
    val uriString = Uri.fromFile(file).toString()
    assertTrue(gateway.writeDataFile(uriString, snapshot) is AppResult.Ok)

    val originalObj = Json.parseToJsonElement(file.readText(Charsets.UTF_8)) as JsonObject
    val tampered = JsonObject(
      originalObj + mapOf(
        "apiKey" to JsonPrimitive("AIza-synthetic-do-not-use"),
        "geminiApiKey" to JsonPrimitive("secret-value"),
      ),
    )
    file.writeText(Json.encodeToString(JsonObject.serializer(), tampered), Charsets.UTF_8)

    val readResult = gateway.readAndMigrateDataFile(uriString)
    assertTrue("Expected Ok after stripping tampered secret keys, got $readResult", readResult is AppResult.Ok)
    assertEquals(snapshot, (readResult as AppResult.Ok).value)
  }

  @Test
  fun corruptTruncatedOrEmptyFiles_failWithStorageCorrupt() = runTest {
    val truncatedFile = tempFolder.newFile("truncated.json")
    truncatedFile.writeText("""{"schemaVersion":1,"exportedAtUtc":1768478400000,"commits":[""", Charsets.UTF_8)

    val truncatedResult = gateway.readAndMigrateDataFile(Uri.fromFile(truncatedFile).toString())
    assertTrue(truncatedResult is AppResult.Err)
    assertTrue(truncatedResult.errorOrNull() is AppError.StorageCorrupt)

    val emptyFile = tempFolder.newFile("empty.json")
    emptyFile.writeText("", Charsets.UTF_8)
    val emptyInspect = gateway.inspectDataFile(Uri.fromFile(emptyFile).toString())
    assertTrue(emptyInspect is AppResult.Err)
    assertTrue(emptyInspect.errorOrNull() is AppError.StorageCorrupt)
  }

  @Test
  fun missingOrNonPositiveSchemaVersion_rejectedAsSchemaInvalid() = runTest {
    val missingVersionFile = tempFolder.newFile("missing_version.json")
    missingVersionFile.writeText("""{"exportedAtUtc":1768478400000,"appVersion":"1.0"}""", Charsets.UTF_8)
    val missingResult = gateway.readAndMigrateDataFile(Uri.fromFile(missingVersionFile).toString())
    assertTrue(missingResult.errorOrNull() is AppError.SchemaInvalid)

    val zeroVersionFile = tempFolder.newFile("zero_version.json")
    zeroVersionFile.writeText(
      """{"schemaVersion":0,"exportedAtUtc":1768478400000,"appVersion":"0.9"}""",
      Charsets.UTF_8,
    )
    val zeroResult = gateway.readAndMigrateDataFile(Uri.fromFile(zeroVersionFile).toString())
    assertTrue(zeroResult.errorOrNull() is AppError.SchemaInvalid)

    val negativeVersionFile = tempFolder.newFile("negative_version.json")
    negativeVersionFile.writeText(
      """{"schemaVersion":-2,"exportedAtUtc":1768478400000,"appVersion":"0.1"}""",
      Charsets.UTF_8,
    )
    val negativeResult = gateway.inspectDataFile(Uri.fromFile(negativeVersionFile).toString())
    assertTrue(negativeResult.errorOrNull() is AppError.SchemaInvalid)
  }

  @Test
  fun newerSchemaVersion_rejectedWithUnsupportedSchemaVersion() = runTest {
    val futureVersion = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION + 1
    val futureFile = tempFolder.newFile("future_version.json")
    futureFile.writeText(
      """{"schemaVersion":$futureVersion,"exportedAtUtc":1768478400000,"appVersion":"9.9.0"}""",
      Charsets.UTF_8,
    )
    val uriString = Uri.fromFile(futureFile).toString()

    val inspectErr = gateway.inspectDataFile(uriString).errorOrNull()
    assertEquals(
      AppError.UnsupportedSchemaVersion(
        found = futureVersion,
        maxSupported = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
      ),
      inspectErr,
    )

    val readErr = gateway.readAndMigrateDataFile(uriString).errorOrNull()
    assertEquals(
      AppError.UnsupportedSchemaVersion(
        found = futureVersion,
        maxSupported = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
      ),
      readErr,
    )
  }

  @Test
  fun olderSchemaVersion_withRegisteredForwardMigrators_migratesSequentiallyEndToEnd() = runTest {
    val v1Snapshot = PortabilityTestFixtures.richSnapshot().copy(schemaVersion = 1)
    val v1File = tempFolder.newFile("v1_export.json")
    assertTrue(gateway.writeDataFile(Uri.fromFile(v1File).toString(), v1Snapshot) is AppResult.Ok)

    val v1ToV2 = object : SchemaMigrator {
      override val fromVersion: Int = 1
      override val toVersion: Int = 2
      override fun migrate(root: JsonObject): JsonObject =
        JsonObject(root + ("appVersion" to JsonPrimitive("${v1Snapshot.appVersion}+m2")))
    }
    val v2ToV3 = object : SchemaMigrator {
      override val fromVersion: Int = 2
      override val toVersion: Int = 3
      override fun migrate(root: JsonObject): JsonObject {
        val prev = (root["appVersion"] as JsonPrimitive).content
        return JsonObject(root + ("appVersion" to JsonPrimitive("$prev+m3")))
      }
    }
    val upgradedGateway = DataFilePortabilityGatewayImpl(
      context = context,
      dispatcherProvider = dispatchers,
      clockProvider = clock,
      migratorChain = SchemaMigratorChain(
        targetVersion = 3,
        minSupportedVersion = 1,
        migrators = listOf(v1ToV2, v2ToV3),
      ),
    )

    val uriString = Uri.fromFile(v1File).toString()
    val metaResult = upgradedGateway.inspectDataFile(uriString)
    assertTrue(metaResult is AppResult.Ok)
    val meta = (metaResult as AppResult.Ok).value
    assertEquals(1, meta.schemaVersion)
    assertTrue(meta.migrationRequired)

    val migratedResult = upgradedGateway.readAndMigrateDataFile(uriString)
    assertTrue("Expected Ok migrated snapshot, got $migratedResult", migratedResult is AppResult.Ok)
    val migrated = (migratedResult as AppResult.Ok).value
    assertEquals(3, migrated.schemaVersion)
    assertEquals("${v1Snapshot.appVersion}+m2+m3", migrated.appVersion)
    assertEquals(v1Snapshot.commits, migrated.commits)
  }

  @Test
  fun brokenReferentialIntegrityInFile_abortsReadWithSchemaInvalid() = runTest {
    val valid = PortabilityTestFixtures.richSnapshot()
    val broken = valid.copy(
      commitSets = valid.commitSets.map { it.copy(exerciseVersionId = "non_existent_version_id") },
    )
    val file = tempFolder.newFile("broken_fk.json")
    val uriString = Uri.fromFile(file).toString()
    assertTrue(gateway.writeDataFile(uriString, broken) is AppResult.Ok)

    val readResult = gateway.readAndMigrateDataFile(uriString)
    assertTrue(readResult is AppResult.Err)
    assertTrue(readResult.errorOrNull() is AppError.SchemaInvalid)
  }

  @Test
  fun unknownEnumInSnapshotJson_rejectedAsSchemaInvalid() = runTest {
    val file = tempFolder.newFile("legacy_enum.json")
    file.writeText(
      """
      {
        "schemaVersion": 1,
        "exportedAtUtc": 1768478400000,
        "appVersion": "1.0.0",
        "templateItems": [
          {
            "id": "ti_1",
            "templateId": "tpl_1",
            "sortOrder": 0,
            "itemType": "EXACT_EXERCISE",
            "targetSetCount": 3,
            "reactiveGoalMin": 8,
            "reactiveGoalMax": 12,
            "targetZone": "ZONE_99"
          }
        ]
      }
      """.trimIndent(),
      Charsets.UTF_8,
    )
    val result = gateway.readAndMigrateDataFile(Uri.fromFile(file).toString())
    assertTrue(result is AppResult.Err)
    assertTrue(result.errorOrNull() is AppError.SchemaInvalid)
  }

  @Test
  fun legacyUserPreferencesKeys_ignoredCleanlyViaIgnoreUnknownKeys() = runTest {
    val snapshot = PortabilityTestFixtures.richSnapshot()
    val file = tempFolder.newFile("legacy_prefs.json")
    val uriString = Uri.fromFile(file).toString()
    assertTrue(gateway.writeDataFile(uriString, snapshot) is AppResult.Ok)

    val originalObj = Json.parseToJsonElement(file.readText(Charsets.UTF_8)) as JsonObject
    val origPrefs = originalObj["userPreferences"] as JsonObject
    val legacyPrefs = JsonObject(
      origPrefs + mapOf(
        "defaultRestSeconds" to JsonPrimitive(90),
        "vibrateEnabled" to JsonPrimitive(false),
        "age" to JsonPrimitive(29),
        "sex" to JsonPrimitive("MALE"),
        "stickFigureMode" to JsonPrimitive(true),
      ),
    )
    val patched = JsonObject(originalObj + ("userPreferences" to legacyPrefs))
    file.writeText(Json.encodeToString(JsonObject.serializer(), patched), Charsets.UTF_8)

    val readResult = gateway.readAndMigrateDataFile(uriString)
    assertTrue("Expected Ok snapshot with legacy UserPreferences keys, got $readResult", readResult is AppResult.Ok)
    assertEquals(snapshot, (readResult as AppResult.Ok).value)
  }

  @Test
  fun missingFileUri_returnsNotFoundError() = runTest {
    val missingFile = File(tempFolder.root, "does_not_exist.json")
    val result = gateway.readAndMigrateDataFile(Uri.fromFile(missingFile).toString())
    assertTrue(result is AppResult.Err)
    assertTrue(result.errorOrNull() is AppError.NotFound)
  }
}

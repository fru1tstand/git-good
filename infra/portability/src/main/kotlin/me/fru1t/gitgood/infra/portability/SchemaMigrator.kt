package me.fru1t.gitgood.infra.portability

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway

/**
 * Single sequential forward migration step transforming a serialized snapshot JSON object
 * from [fromVersion] to [toVersion] (`fromVersion + 1`).
 */
interface SchemaMigrator {
  val fromVersion: Int
  val toVersion: Int

  fun migrate(root: JsonObject): JsonObject
}

/** Result of inspecting and sequentially migrating a JSON data file up to the target schema version. */
internal data class MigrationOutcome(
  val sourceVersion: Int,
  val migratedJson: JsonObject,
)

/**
 * Sanitizes parsed JSON envelopes by removing any secret/credential keys and normalizing
 * known header timestamp aliases before deserialization.
 */
internal object PortabilityJsonSanitizer {
  private val exactSecretKeys = setOf(
    "apikey",
    "api_key",
    "geminiapikey",
    "gemini_api_key",
    "credential",
    "credentials",
    "secret",
    "secrets",
    "authtoken",
    "oauthtoken",
  )

  fun isSecretKey(key: String): Boolean {
    val normalized = key.lowercase()
    if (normalized in exactSecretKeys) return true
    return normalized.contains("gemini") &&
      (normalized.contains("key") || normalized.contains("secret") || normalized.contains("token"))
  }

  fun stripSecrets(element: JsonElement): JsonElement = when (element) {
    is JsonObject -> {
      val filtered = LinkedHashMap<String, JsonElement>(element.size)
      for ((key, value) in element) {
        if (!isSecretKey(key)) {
          filtered[key] = stripSecrets(value)
        }
      }
      JsonObject(filtered)
    }
    is JsonArray -> JsonArray(element.map { stripSecrets(it) })
    is JsonPrimitive -> element
  }

  fun normalizeEnvelopeAliases(root: JsonObject): JsonObject {
    if ("exportedAtUtc" in root || "exportedAtUtcMillis" !in root) return root
    val updated = LinkedHashMap(root)
    val aliasValue = updated.remove("exportedAtUtcMillis")
    if (aliasValue != null) {
      updated["exportedAtUtc"] = aliasValue
    }
    return JsonObject(updated)
  }
}

/**
 * Validates top-level `schemaVersion` and applies sequential `vN -> vN+1` [SchemaMigrator] steps
 * up to [targetVersion].
 */
class SchemaMigratorChain(
  val targetVersion: Int = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
  val minSupportedVersion: Int = DEFAULT_MIN_SUPPORTED_VERSION,
  migrators: List<SchemaMigrator> = emptyList(),
) {
  private val migratorsBySourceVersion: Map<Int, SchemaMigrator>

  init {
    require(minSupportedVersion >= 0) { "minSupportedVersion must be >= 0, was $minSupportedVersion" }
    require(targetVersion >= minSupportedVersion) {
      "targetVersion ($targetVersion) must be >= minSupportedVersion ($minSupportedVersion)"
    }
    val mapped = LinkedHashMap<Int, SchemaMigrator>(migrators.size)
    for (migrator in migrators) {
      require(migrator.toVersion == migrator.fromVersion + 1) {
        "Migrator must advance sequentially by +1 (${migrator.fromVersion} -> ${migrator.toVersion})."
      }
      require(migrator.fromVersion !in mapped) {
        "Duplicate migrator registered for fromVersion=${migrator.fromVersion}."
      }
      mapped[migrator.fromVersion] = migrator
    }
    migratorsBySourceVersion = mapped
  }

  fun inspectVersion(root: JsonObject): AppResult<Int> {
    val rawVersion = root["schemaVersion"]
      ?: return AppResult.Err(AppError.SchemaInvalid("Missing required 'schemaVersion' field."))
    val primitive = rawVersion as? JsonPrimitive
      ?: return AppResult.Err(AppError.SchemaInvalid("'schemaVersion' must be an integer."))
    if (primitive.isString || primitive.booleanOrNull != null) {
      return AppResult.Err(AppError.SchemaInvalid("'schemaVersion' must be an integer."))
    }
    val version = primitive.content.toIntOrNull() ?: primitive.intOrNull
      ?: return AppResult.Err(AppError.SchemaInvalid("'schemaVersion' is not a valid integer."))
    if (version < minSupportedVersion) {
      return AppResult.Err(
        AppError.SchemaInvalid("Invalid or unsupported schemaVersion: $version."),
      )
    }
    if (version > targetVersion) {
      return AppResult.Err(
        AppError.UnsupportedSchemaVersion(found = version, maxSupported = targetVersion),
      )
    }
    return AppResult.Ok(version)
  }

  internal fun migrateToTarget(root: JsonObject): AppResult<MigrationOutcome> {
    val sanitized = PortabilityJsonSanitizer.normalizeEnvelopeAliases(
      PortabilityJsonSanitizer.stripSecrets(root) as JsonObject,
    )
    val sourceVersion = when (val versionResult = inspectVersion(sanitized)) {
      is AppResult.Ok -> versionResult.value
      is AppResult.Err -> return versionResult
    }
    var currentVersion = sourceVersion
    var currentObject = sanitized
    while (currentVersion < targetVersion) {
      val migrator = migratorsBySourceVersion[currentVersion]
        ?: return AppResult.Err(
          AppError.SchemaInvalid(
            "Missing schema migrator from v$currentVersion to v${currentVersion + 1}.",
          ),
        )
      val migrated = try {
        migrator.migrate(currentObject)
      } catch (e: RuntimeException) {
        return AppResult.Err(
          AppError.SchemaInvalid(
            "Schema migration from v$currentVersion to v${migrator.toVersion} failed: ${e.message}",
          ),
        )
      }
      val stripped = PortabilityJsonSanitizer.stripSecrets(migrated) as JsonObject
      val stamped = LinkedHashMap(stripped)
      stamped["schemaVersion"] = JsonPrimitive(migrator.toVersion)
      currentObject = JsonObject(stamped)
      currentVersion = migrator.toVersion
    }
    return AppResult.Ok(MigrationOutcome(sourceVersion = sourceVersion, migratedJson = currentObject))
  }

  companion object {
    const val DEFAULT_MIN_SUPPORTED_VERSION: Int = 1

    fun default(): SchemaMigratorChain = SchemaMigratorChain(
      targetVersion = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
      minSupportedVersion = DEFAULT_MIN_SUPPORTED_VERSION,
      migrators = emptyList(),
    )
  }
}

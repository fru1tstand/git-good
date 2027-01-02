package me.fru1t.gitgood.infra.portability

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchemaMigratorAndIntegrityTest {

  @Test
  fun migratorChain_migratesLegacyV0ToCurrentVersion_whenMinSupportedIsZero() {
    val v0ToV1 = object : SchemaMigrator {
      override val fromVersion: Int = 0
      override val toVersion: Int = 1
      override fun migrate(root: JsonObject): JsonObject =
        JsonObject(root + ("appVersion" to JsonPrimitive("0.9-migrated")))
    }
    val chain = SchemaMigratorChain(
      targetVersion = 1,
      minSupportedVersion = 0,
      migrators = listOf(v0ToV1),
    )
    val legacyJson = Json.parseToJsonElement(
      """
      {
        "schemaVersion": 0,
        "exportedAtUtcMillis": 1768478400000,
        "apiKey": "should-be-stripped",
        "nested": { "gemini_api_key": "also-stripped", "keep": "ok" }
      }
      """.trimIndent(),
    ) as JsonObject

    val result = chain.migrateToTarget(legacyJson)
    assertTrue(result is AppResult.Ok)
    val outcome = (result as AppResult.Ok).value
    assertEquals(0, outcome.sourceVersion)
    assertEquals(1, outcome.migratedJson["schemaVersion"]!!.jsonPrimitive.int)
    assertTrue("exportedAtUtc" in outcome.migratedJson)
    assertFalse("exportedAtUtcMillis" in outcome.migratedJson)
    assertFalse("apiKey" in outcome.migratedJson)
    val nested = outcome.migratedJson["nested"] as JsonObject
    assertFalse("gemini_api_key" in nested)
    assertEquals("ok", nested["keep"]!!.jsonPrimitive.content)
  }

  @Test
  fun migratorChain_missingIntermediateStep_returnsSchemaInvalid() {
    val chain = SchemaMigratorChain(
      targetVersion = 3,
      minSupportedVersion = 1,
      migrators = listOf(
        object : SchemaMigrator {
          override val fromVersion: Int = 1
          override val toVersion: Int = 2
          override fun migrate(root: JsonObject): JsonObject = root
        },
      ),
    )
    val v1Obj = JsonObject(mapOf("schemaVersion" to JsonPrimitive(1)))
    val result = chain.migrateToTarget(v1Obj)
    assertTrue(result.errorOrNull() is AppError.SchemaInvalid)
  }

  @Test
  fun integrityValidator_acceptsRichSnapshotAndNonCascadingLedgerAuditRefs() {
    val rich = PortabilityTestFixtures.richSnapshot()
    val orphanAuditLedger = SyntheticFixtures.ledgerEntry(
      id = "ledger_deleted_commit_audit",
      sourceType = LedgerSourceType.AMEND_DELTA,
      xpDelta = -45,
      commitId = "deleted_commit_id_retained_for_audit",
      segmentId = "deleted_segment_id",
    )
    val result = SnapshotIntegrityValidator.validate(
      rich.copy(ledgerEntries = rich.ledgerEntries + orphanAuditLedger),
    )
    assertTrue("Expected Ok for valid snapshot + audit ledger ref, got $result", result is AppResult.Ok)
  }

  @Test
  fun integrityValidator_rejectsDuplicatePrimaryKeys() {
    val rich = PortabilityTestFixtures.richSnapshot()

    val dupExercises = rich.copy(exercises = rich.exercises + rich.exercises.first())
    assertTrue(SnapshotIntegrityValidator.validate(dupExercises).errorOrNull() is AppError.SchemaInvalid)

    val dupCommits = rich.copy(commits = rich.commits + rich.commits.first())
    assertTrue(SnapshotIntegrityValidator.validate(dupCommits).errorOrNull() is AppError.SchemaInvalid)

    val dupBodyweight = rich.copy(bodyweightRecords = rich.bodyweightRecords + rich.bodyweightRecords.first())
    assertTrue(SnapshotIntegrityValidator.validate(dupBodyweight).errorOrNull() is AppError.SchemaInvalid)

    val dupRecovery = rich.copy(recoveryWindows = rich.recoveryWindows + rich.recoveryWindows.first())
    assertTrue(SnapshotIntegrityValidator.validate(dupRecovery).errorOrNull() is AppError.SchemaInvalid)

    val dupLedger = rich.copy(ledgerEntries = rich.ledgerEntries + rich.ledgerEntries.first())
    assertTrue(SnapshotIntegrityValidator.validate(dupLedger).errorOrNull() is AppError.SchemaInvalid)
  }

  @Test
  fun integrityValidator_rejectsDanglingForeignKeysAcrossSubsystems() {
    val rich = PortabilityTestFixtures.richSnapshot()

    val badActiveVersion = rich.copy(
      exercises = rich.exercises.map { it.copy(activeVersionId = "missing_version") },
    )
    assertTrue(SnapshotIntegrityValidator.validate(badActiveVersion).errorOrNull() is AppError.SchemaInvalid)

    val badImplementCount = rich.copy(
      exercises = rich.exercises.map { it.copy(defaultImplementCount = 3) },
    )
    assertTrue(SnapshotIntegrityValidator.validate(badImplementCount).errorOrNull() is AppError.SchemaInvalid)

    val badPresetRef = rich.copy(
      exercises = rich.exercises.map { it.copy(defaultStationPresetId = "missing_preset") },
    )
    assertTrue(SnapshotIntegrityValidator.validate(badPresetRef).errorOrNull() is AppError.SchemaInvalid)

    val badBranchLink = rich.copy(
      branchTemplateLinks = rich.branchTemplateLinks.map { it.copy(templateId = "missing_tpl") },
    )
    assertTrue(SnapshotIntegrityValidator.validate(badBranchLink).errorOrNull() is AppError.SchemaInvalid)

    val badCommitExercise = rich.copy(
      commitExercises = rich.commitExercises.map { it.copy(exerciseId = "missing_exercise") },
    )
    assertTrue(SnapshotIntegrityValidator.validate(badCommitExercise).errorOrNull() is AppError.SchemaInvalid)

    val badDraftExercise = rich.copy(
      draftExercises = rich.draftExercises.map { it.copy(exerciseId = "missing_exercise") },
    )
    assertTrue(SnapshotIntegrityValidator.validate(badDraftExercise).errorOrNull() is AppError.SchemaInvalid)

    val badTelemetry = rich.copy(
      predictionTelemetry = rich.predictionTelemetry.map { it.copy(commitSetId = "missing_set") },
    )
    assertTrue(SnapshotIntegrityValidator.validate(badTelemetry).errorOrNull() is AppError.SchemaInvalid)

    val multipleDrafts = rich.copy(
      drafts = rich.drafts + rich.drafts.first().copy(id = "draft_2"),
    )
    assertTrue(SnapshotIntegrityValidator.validate(multipleDrafts).errorOrNull() is AppError.SchemaInvalid)

    val emptySnapshot = FullDataSnapshot(exportedAtUtc = 1_000L, appVersion = "1.0.0")
    assertTrue(SnapshotIntegrityValidator.validate(emptySnapshot) is AppResult.Ok)

    val missingSlotFamilyId = rich.copy(
      templateItems = rich.templateItems + TemplateItem(
        id = "ti_missing_fam",
        templateId = rich.workoutTemplates.first().id,
        sortOrder = 9,
        itemType = TemplateItemType.FAMILY_SLOT,
        slotFamilyId = null,
        targetSetCount = 3,
        reactiveGoalMin = 8,
        reactiveGoalMax = 12,
      ),
    )
    assertTrue(SnapshotIntegrityValidator.validate(missingSlotFamilyId).errorOrNull() is AppError.SchemaInvalid)

    val danglingSlotFamilyId = rich.copy(
      templateItems = rich.templateItems + TemplateItem(
        id = "ti_dangling_fam",
        templateId = rich.workoutTemplates.first().id,
        sortOrder = 9,
        itemType = TemplateItemType.FAMILY_SLOT,
        slotFamilyId = "missing_family_id",
        targetSetCount = 3,
        reactiveGoalMin = 8,
        reactiveGoalMax = 12,
      ),
    )
    assertTrue(SnapshotIntegrityValidator.validate(danglingSlotFamilyId).errorOrNull() is AppError.SchemaInvalid)
  }
}

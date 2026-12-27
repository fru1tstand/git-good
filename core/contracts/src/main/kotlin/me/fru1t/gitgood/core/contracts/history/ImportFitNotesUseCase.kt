package me.fru1t.gitgood.core.contracts.history

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.WeightUnit

/** Confidence tier when auto-matching an imported FitNotes exercise name to the local catalog. */
@Serializable
enum class MatchConfidence {
  EXACT,
  SYNONYM,
  UNMATCHED,
}

/** Interactive unit/sign disambiguation prompt for Step 2 of `View 24`. */
@Serializable
enum class ImportDisambiguationKind {
  COUNTERWEIGHT_ASSISTED_BW,
  PNEUMATIC_PSI_UNIT,
  PER_SIDE_VS_TOTAL_WEIGHT,
}

/** Per-exercise auto-match and consolidation suggestion surfaced in Step 2 of `View 24`. */
@Serializable
data class ExerciseMatchCandidate(
  val importedName: String,
  val importedCategory: String? = null,
  val matchedExerciseId: String? = null,
  val matchedCanonicalName: String? = null,
  val confidence: MatchConfidence,
  val consolidationSuggestedName: String? = null,
  val importedSetupNotes: String? = null,
  val importedDefaultRestSeconds: Int? = null,
  val importedWeightIncrement: Double? = null,
  val importedExerciseTypeId: Int? = null,
  val disambiguationKind: ImportDisambiguationKind? = null,
  val suggestedInvertWeightSign: Boolean = false,
  val occurrenceCount: Int = 0,
)

/** Inferred `[W]` warmup set row (< 65% session top weight) surfaced for review in Step 3. */
@Serializable
data class WarmupCandidateRow(
  val rowKey: String,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val importedExerciseName: String,
  val rawWeight: Double,
  val weightUnit: WeightUnit,
  val reps: Int,
  val sessionTopWeight: Double,
  val inferredWarmup: Boolean = true,
)

/** Inspection summary returned before committing an external FitNotes import (`View 24`). */
@Serializable
data class ImportPreview(
  val sourceFormat: FitNotesSourceFormat,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val earliestLocalDate: LocalDate? = null,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val latestLocalDate: LocalDate? = null,
  val totalExercises: Int,
  val totalSets: Int,
  val totalBodyweightRows: Int,
  val ignoredNonBodyweightRowsCount: Int,
  val timedSessionsCount: Int,
  val commentsCount: Int,
  val exerciseCandidates: List<ExerciseMatchCandidate> = emptyList(),
  val duplicateSetsCount: Int = 0,
  val duplicateCommitsCount: Int = 0,
  val warmupCandidates: List<WarmupCandidateRow> = emptyList(),
  val parsedBundle: FitNotesParsedBundle,
)

/** User mapping resolution for an imported FitNotes exercise name. */
@Serializable
sealed interface ImportExerciseMapping {
  @Serializable
  data class MapToExisting(
    val targetExerciseId: String,
    val invertWeightSign: Boolean = false,
  ) : ImportExerciseMapping

  @Serializable
  data object Skip : ImportExerciseMapping
}

/** Confirmed import plan passed to [ImportFitNotesUseCase.runAtomicImport]. */
@Serializable
data class ImportPlan(
  val bundle: FitNotesParsedBundle,
  val exerciseMappings: Map<String, ImportExerciseMapping>,
  val warmupRowKeys: Set<String> = emptySet(),
  val skipDuplicates: Boolean = true,
)

/** Deterministic execution stages emitted during atomic FitNotes batch replay. */
@Serializable
enum class ImportStage {
  PARSING,
  DEDUPLICATING,
  REPLAYING,
  REBUILDING_CACHE,
  COMPLETED,
}

/** Final completion receipt card surfaced at the end of Step 4 (`View 24`). */
@Serializable
data class ImportSummaryCard(
  val sourceFormat: FitNotesSourceFormat,
  val importedCommitsCount: Int,
  val importedSetsCount: Int,
  val importedCommentsCount: Int,
  val importedBodyweightCount: Int,
  val importedTimedSessionsCount: Int,
  val skippedDuplicatesCount: Int,
  val ignoredNonBodyweightRowsCount: Int,
  val musclesExitingColdStart: List<MajorMuscleGroup> = emptyList(),
  val resultingLifetimeAthleteLevel: Int,
  val resultingCurrentSeasonalAthleteLevel: Int,
)

/** Live progress event streamed while executing [ImportFitNotesUseCase.runAtomicImport]. */
@Serializable
data class ImportProgress(
  val stage: ImportStage,
  val completedItems: Int = 0,
  val totalItems: Int = 0,
  val message: String? = null,
  val summaryCard: ImportSummaryCard? = null,
)

/**
 * Inspects `.fitnotes` SQLite backups or FitNotes CSV exports and executes an atomic,
 * rollback-safe chronological replay inside one `TransactionRunner` transaction.
 */
interface ImportFitNotesUseCase {
  suspend fun inspect(source: FitNotesSource): AppResult<ImportPreview>

  fun runAtomicImport(plan: ImportPlan): Flow<ImportProgress>
}

package me.fru1t.gitgood.core.testing.usecase

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.debrief.FinalizedReceipt
import me.fru1t.gitgood.core.contracts.history.AmendCommitUseCase
import me.fru1t.gitgood.core.contracts.history.AmendPatch
import me.fru1t.gitgood.core.contracts.history.AmendReceipt
import me.fru1t.gitgood.core.contracts.history.CopyCommitToDraftUseCase
import me.fru1t.gitgood.core.contracts.history.DeleteCommitUseCase
import me.fru1t.gitgood.core.contracts.history.DeleteReceipt
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.history.FitNotesSource
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.ImportFitNotesUseCase
import me.fru1t.gitgood.core.contracts.history.ImportPlan
import me.fru1t.gitgood.core.contracts.history.ImportPreview
import me.fru1t.gitgood.core.contracts.history.ImportProgress
import me.fru1t.gitgood.core.contracts.history.ImportStage
import me.fru1t.gitgood.core.contracts.history.ImportSummaryCard
import me.fru1t.gitgood.core.contracts.history.LogRetroWorkoutUseCase
import me.fru1t.gitgood.core.contracts.history.RetroDraft
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures

@Singleton
class FakeAmendCommitUseCase(
  var nextResult: AppResult<AmendReceipt>? = null,
) : AmendCommitUseCase {
  @Inject
  constructor() : this(null)

  val recordedAmends = mutableListOf<Pair<String, AmendPatch>>()

  override suspend fun amend(commitId: String, patch: AmendPatch): AppResult<AmendReceipt> {
    recordedAmends.add(commitId to patch)
    return nextResult ?: AppResult.Ok(
      AmendReceipt(
        commitId = commitId,
        localDate = SyntheticFixtures.DEFAULT_DATE,
        seasonId = SyntheticFixtures.DEFAULT_SEASON_ID,
        isClosedSeason = false,
        xpDeltaTotal = 0,
      ),
    )
  }
}

@Singleton
class FakeDeleteCommitUseCase(
  var nextResult: AppResult<DeleteReceipt>? = null,
) : DeleteCommitUseCase {
  @Inject
  constructor() : this(null)

  val recordedCommitIds = mutableListOf<String>()

  override suspend fun deleteHard(commitId: String): AppResult<DeleteReceipt> {
    recordedCommitIds.add(commitId)
    return nextResult ?: AppResult.Ok(
      DeleteReceipt(
        commitId = commitId,
        localDate = SyntheticFixtures.DEFAULT_DATE,
        seasonId = SyntheticFixtures.DEFAULT_SEASON_ID,
        isClosedSeason = false,
        xpDeltaTotal = 0,
      ),
    )
  }
}

@Singleton
class FakeLogRetroWorkoutUseCase(
  var nextResult: AppResult<FinalizedReceipt>? = null,
) : LogRetroWorkoutUseCase {
  @Inject
  constructor() : this(null)

  val recordedDrafts = mutableListOf<RetroDraft>()

  override suspend fun save(draft: RetroDraft): AppResult<FinalizedReceipt> {
    recordedDrafts.add(draft)
    return nextResult ?: AppResult.Ok(
      FinalizedReceipt(
        commitId = "retro_commit_${recordedDrafts.size}",
        segmentId = "retro_seg_${recordedDrafts.size}",
        localDate = draft.localDate,
        seasonId = SeasonId.fromLocalDate(draft.localDate),
      ),
    )
  }
}

@Singleton
class FakeCopyCommitToDraftUseCase(
  var nextResult: AppResult<String> = AppResult.Ok("draft_copy_1"),
) : CopyCommitToDraftUseCase {
  @Inject
  constructor() : this(AppResult.Ok("draft_copy_1"))

  val recordedCopies = mutableListOf<Pair<String, Boolean>>()

  override suspend fun copy(commitId: String, discardExistingDraft: Boolean): AppResult<String> {
    recordedCopies.add(commitId to discardExistingDraft)
    return nextResult
  }
}

@Singleton
class FakeImportFitNotesUseCase : ImportFitNotesUseCase {
  @Inject
  constructor()

  var nextInspectResult: AppResult<ImportPreview>? = null
  var progressEmissions: List<ImportProgress> = listOf(
    ImportProgress(stage = ImportStage.PARSING),
    ImportProgress(
      stage = ImportStage.COMPLETED,
      summaryCard = ImportSummaryCard(
        sourceFormat = FitNotesSourceFormat.FITNOTES_SQLITE,
        importedCommitsCount = 1,
        importedSetsCount = 4,
        importedCommentsCount = 1,
        importedBodyweightCount = 2,
        importedTimedSessionsCount = 1,
        skippedDuplicatesCount = 0,
        ignoredNonBodyweightRowsCount = 2,
        resultingLifetimeAthleteLevel = 2,
        resultingCurrentSeasonalAthleteLevel = 2,
      ),
    ),
  )

  val recordedSources = mutableListOf<FitNotesSource>()
  val recordedPlans = mutableListOf<ImportPlan>()

  override suspend fun inspect(source: FitNotesSource): AppResult<ImportPreview> {
    recordedSources.add(source)
    return nextInspectResult ?: AppResult.Ok(
      ImportPreview(
        sourceFormat = when (source) {
          is FitNotesSource.SqliteBackup -> FitNotesSourceFormat.FITNOTES_SQLITE
          is FitNotesSource.CsvExports -> FitNotesSourceFormat.FITNOTES_CSV
        },
        totalExercises = 2,
        totalSets = 4,
        totalBodyweightRows = 2,
        ignoredNonBodyweightRowsCount = 2,
        timedSessionsCount = 1,
        commentsCount = 1,
        parsedBundle = FitNotesParsedBundle(sourceFormat = FitNotesSourceFormat.FITNOTES_SQLITE),
      ),
    )
  }

  override fun runAtomicImport(plan: ImportPlan): Flow<ImportProgress> {
    recordedPlans.add(plan)
    return flowOf(*progressEmissions.toTypedArray())
  }
}

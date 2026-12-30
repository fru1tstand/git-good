package me.fru1t.gitgood.core.database.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.datalab.AnalyticsChartStore
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.database.dao.CalibrationCacheDao
import me.fru1t.gitgood.core.database.dao.CatalogDao
import me.fru1t.gitgood.core.database.dao.CommitDao
import me.fru1t.gitgood.core.database.dao.DraftDao
import me.fru1t.gitgood.core.database.dao.PlanningDao
import me.fru1t.gitgood.core.database.dao.ProgressionRecoveryDao
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.db.RoomTransactionRunner
import me.fru1t.gitgood.core.database.seedloader.CatalogSeedLoader
import me.fru1t.gitgood.core.database.store.analytics.AnalyticsChartStoreImpl
import me.fru1t.gitgood.core.database.store.analytics.CalibrationStoreImpl
import me.fru1t.gitgood.core.database.store.analytics.DerivedCacheStoreImpl
import me.fru1t.gitgood.core.database.store.history.BodyweightStoreImpl
import me.fru1t.gitgood.core.database.store.history.CommitStoreImpl
import me.fru1t.gitgood.core.database.store.history.LedgerStoreImpl
import me.fru1t.gitgood.core.database.store.history.RecoveryStoreImpl
import me.fru1t.gitgood.core.database.store.planning.BranchTemplateStoreImpl
import me.fru1t.gitgood.core.database.store.planning.DraftStoreImpl
import me.fru1t.gitgood.core.database.store.planning.ExerciseStoreImpl

/** Hilt module providing [GitGoodDatabase], Room DAOs, [TransactionRunner], and all 10 Store ports. */
@Module
@InstallIn(SingletonComponent::class)
interface DatabaseModule {

  @Binds
  @Singleton
  fun bindTransactionRunner(impl: RoomTransactionRunner): TransactionRunner

  @Binds
  @Singleton
  fun bindExerciseStore(impl: ExerciseStoreImpl): ExerciseStore

  @Binds
  @Singleton
  fun bindBranchTemplateStore(impl: BranchTemplateStoreImpl): BranchTemplateStore

  @Binds
  @Singleton
  fun bindDraftStore(impl: DraftStoreImpl): DraftStore

  @Binds
  @Singleton
  fun bindCommitStore(impl: CommitStoreImpl): CommitStore

  @Binds
  @Singleton
  fun bindLedgerStore(impl: LedgerStoreImpl): LedgerStore

  @Binds
  @Singleton
  fun bindBodyweightStore(impl: BodyweightStoreImpl): BodyweightStore

  @Binds
  @Singleton
  fun bindRecoveryStore(impl: RecoveryStoreImpl): RecoveryStore

  @Binds
  @Singleton
  fun bindCalibrationStore(impl: CalibrationStoreImpl): CalibrationStore

  @Binds
  @Singleton
  fun bindDerivedCacheStore(impl: DerivedCacheStoreImpl): DerivedCacheStore

  @Binds
  @Singleton
  fun bindAnalyticsChartStore(impl: AnalyticsChartStoreImpl): AnalyticsChartStore

  companion object {
    @Provides
    @Singleton
    fun provideGitGoodDatabase(
      @ApplicationContext context: Context,
      seedLoaderProvider: Provider<CatalogSeedLoader>,
      dispatcherProvider: DispatcherProvider,
    ): GitGoodDatabase = Room.databaseBuilder(
      context,
      GitGoodDatabase::class.java,
      GitGoodDatabase.DATABASE_NAME,
    )
      .addMigrations(GitGoodDatabase.MIGRATION_1_2)
      .addCallback(
        object : RoomDatabase.Callback() {
          override fun onOpen(db: SupportSQLiteDatabase) {
            CoroutineScope(SupervisorJob() + dispatcherProvider.io).launch {
              seedLoaderProvider.get().seedFromAssetsIfPresent(context)
            }
          }
        },
      )
      .build()

    @Provides
    fun provideCatalogDao(db: GitGoodDatabase): CatalogDao = db.catalogDao()

    @Provides
    fun providePlanningDao(db: GitGoodDatabase): PlanningDao = db.planningDao()

    @Provides
    fun provideDraftDao(db: GitGoodDatabase): DraftDao = db.draftDao()

    @Provides
    fun provideCommitDao(db: GitGoodDatabase): CommitDao = db.commitDao()

    @Provides
    fun provideProgressionRecoveryDao(db: GitGoodDatabase): ProgressionRecoveryDao =
      db.progressionRecoveryDao()

    @Provides
    fun provideCalibrationCacheDao(db: GitGoodDatabase): CalibrationCacheDao =
      db.calibrationCacheDao()
  }
}

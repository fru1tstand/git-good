package me.fru1t.gitgood.integration

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.datalab.AnalyticsChartStore
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.CredentialStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.database.dao.CalibrationCacheDao
import me.fru1t.gitgood.core.database.dao.CatalogDao
import me.fru1t.gitgood.core.database.dao.CommitDao
import me.fru1t.gitgood.core.database.dao.DraftDao
import me.fru1t.gitgood.core.database.dao.PlanningDao
import me.fru1t.gitgood.core.database.dao.ProgressionRecoveryDao
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.db.RoomTransactionRunner
import me.fru1t.gitgood.core.database.di.DatabaseModule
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
import me.fru1t.gitgood.core.prefs.CredentialStoreImpl
import me.fru1t.gitgood.core.prefs.PreferencesStoreImpl
import me.fru1t.gitgood.core.prefs.di.PrefsModule
import me.fru1t.gitgood.core.prefs.di.PrefsQualifiers
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.di.ClockAndDispatchersModule

@Module
@TestInstallIn(
  components = [SingletonComponent::class],
  replaces = [DatabaseModule::class, ClockAndDispatchersModule::class, PrefsModule::class],
)
abstract class InMemoryCoreLoopTestModule {

  @Binds @Singleton abstract fun bindTransactionRunner(impl: RoomTransactionRunner): TransactionRunner
  @Binds @Singleton abstract fun bindExerciseStore(impl: ExerciseStoreImpl): ExerciseStore
  @Binds @Singleton abstract fun bindBranchTemplateStore(impl: BranchTemplateStoreImpl): BranchTemplateStore
  @Binds @Singleton abstract fun bindDraftStore(impl: DraftStoreImpl): DraftStore
  @Binds @Singleton abstract fun bindCommitStore(impl: CommitStoreImpl): CommitStore
  @Binds @Singleton abstract fun bindLedgerStore(impl: LedgerStoreImpl): LedgerStore
  @Binds @Singleton abstract fun bindBodyweightStore(impl: BodyweightStoreImpl): BodyweightStore
  @Binds @Singleton abstract fun bindRecoveryStore(impl: RecoveryStoreImpl): RecoveryStore
  @Binds @Singleton abstract fun bindCalibrationStore(impl: CalibrationStoreImpl): CalibrationStore
  @Binds @Singleton abstract fun bindDerivedCacheStore(impl: DerivedCacheStoreImpl): DerivedCacheStore
  @Binds @Singleton abstract fun bindAnalyticsChartStore(impl: AnalyticsChartStoreImpl): AnalyticsChartStore
  @Binds @Singleton abstract fun bindPreferencesStore(impl: PreferencesStoreImpl): PreferencesStore
  @Binds @Singleton abstract fun bindCredentialStore(impl: CredentialStoreImpl): CredentialStore
  @Binds @Singleton abstract fun bindClockProvider(impl: FakeClockProvider): ClockProvider

  companion object {
    private val dataStoreSeq = AtomicInteger(1)

    @Provides
    @Singleton
    fun provideInMemoryDatabase(@ApplicationContext context: Context): GitGoodDatabase =
      Room.inMemoryDatabaseBuilder(context, GitGoodDatabase::class.java)
        .allowMainThreadQueries()
        .build()

    @Provides fun provideCatalogDao(db: GitGoodDatabase): CatalogDao = db.catalogDao()
    @Provides fun providePlanningDao(db: GitGoodDatabase): PlanningDao = db.planningDao()
    @Provides fun provideDraftDao(db: GitGoodDatabase): DraftDao = db.draftDao()
    @Provides fun provideCommitDao(db: GitGoodDatabase): CommitDao = db.commitDao()
    @Provides fun provideProgressionRecoveryDao(db: GitGoodDatabase): ProgressionRecoveryDao = db.progressionRecoveryDao()
    @Provides fun provideCalibrationCacheDao(db: GitGoodDatabase): CalibrationCacheDao = db.calibrationCacheDao()

    @Provides
    @Singleton
    @Named(PrefsQualifiers.USER_PREFERENCES_DATA_STORE)
    fun provideTestUserPreferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> {
      val id = dataStoreSeq.getAndIncrement()
      return PreferenceDataStoreFactory.create(
        scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob()),
        produceFile = { File(context.cacheDir, "test_user_prefs_$id.preferences_pb") },
      )
    }

    @Provides
    @Singleton
    @Named(PrefsQualifiers.CREDENTIALS_DATA_STORE)
    fun provideTestCredentialsDataStore(@ApplicationContext context: Context): DataStore<Preferences> {
      val id = dataStoreSeq.getAndIncrement()
      return PreferenceDataStoreFactory.create(
        scope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob()),
        produceFile = { File(context.cacheDir, "test_creds_$id.preferences_pb") },
      )
    }

    @Provides
    @Singleton
    fun provideInMemoryTinkAead(): Aead {
      AeadConfig.register()
      val keysetHandle = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
      return keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    @Provides
    @Singleton
    fun provideUnconfinedDispatchers(): DispatcherProvider = object : DispatcherProvider {
      override val main: CoroutineDispatcher = Dispatchers.Unconfined
      override val io: CoroutineDispatcher = Dispatchers.Unconfined
      override val default: CoroutineDispatcher = Dispatchers.Unconfined
    }
  }
}

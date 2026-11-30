package me.fru1t.gitgood.nav

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.MainActivity
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.seedloader.CatalogSeedLoader
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.infra.timer.WorkoutTimerForegroundService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies AndroidManifest permissions & `specialUse` ForegroundService declaration,
 * `MainActivity` foreground `RunLazyCatchUpUseCase` execution, and release BuildConfig secret hygiene (`P5-T1a/b`).
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [35])
class ManifestAndReleaseHygieneTest {

  @get:Rule
  val hiltRule = HiltAndroidRule(this)

  @Inject lateinit var database: GitGoodDatabase
  @Inject lateinit var seedLoader: CatalogSeedLoader
  @Inject lateinit var exerciseStore: ExerciseStore
  @Inject lateinit var manageBranchCycle: ManageBranchCycleUseCase
  @Inject lateinit var startDraft: StartDraftUseCase
  @Inject lateinit var observeActiveDraft: ObserveActiveDraftUseCase
  @Inject lateinit var completeSet: CompleteSetUseCase
  @Inject lateinit var finishWorkout: FinishWorkoutUseCase
  @Inject lateinit var commitStore: CommitStore
  @Inject lateinit var timerController: TimerServiceController
  @Inject lateinit var fakeClock: FakeClockProvider

  @Before
  fun setUp() {
    hiltRule.inject()
  }

  @After
  fun tearDown() {
    timerController.stopAll()
    database.close()
  }

  @Test
  fun manifest_declaresRequiredPermissionsAndSpecialUseTimerService() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pm = context.packageManager

    val packageInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
    val permissions = packageInfo.requestedPermissions.orEmpty().toSet()

    assertTrue(permissions.contains(Manifest.permission.FOREGROUND_SERVICE))
    assertTrue(permissions.contains(Manifest.permission.FOREGROUND_SERVICE_SPECIAL_USE))
    assertTrue(permissions.contains(Manifest.permission.POST_NOTIFICATIONS))
    assertTrue(permissions.contains(Manifest.permission.INTERNET))
    assertTrue(permissions.contains(Manifest.permission.VIBRATE))

    val serviceComponent = ComponentName(context, WorkoutTimerForegroundService::class.java)
    val serviceInfo = pm.getServiceInfo(serviceComponent, PackageManager.GET_META_DATA)
    assertNotEquals(
      0,
      serviceInfo.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
    )
  }

  @Test
  fun mainActivityOnStart_triggersLazyCatchUpFinalizingPendingDebrief() = runBlocking {
    val catalogAssetFile = File("../core/database/src/main/assets/catalog/curated_exercises.json")
      .takeIf { it.isFile }
      ?: File("core/database/src/main/assets/catalog/curated_exercises.json")
    seedLoader.seedFromJson(catalogAssetFile.readText())

    fakeClock.setDateTime(date = LocalDate.of(2026, 3, 20), hour = 9, minute = 0, newZoneId = "America/Los_Angeles")
    val firstExercise = exerciseStore.getAllExercises().first { !it.exercise.isHidden }
    val templateId = (manageBranchCycle.saveTemplate(
      TemplateDraft(
        name = "CatchUp Check",
        items = listOf(
          TemplateItemDraft(
            itemType = TemplateItemType.EXACT_EXERCISE,
            exerciseId = firstExercise.exercise.uuid,
            targetSetCount = 1,
            reactiveGoalMin = 6,
            reactiveGoalMax = 10,
          ),
        ),
      ),
    ) as AppResult.Ok).value

    assertTrue(startDraft.start(LaunchSource.FromTemplate(templateId = templateId), effortSlider = 5) is AppResult.Ok)
    val setId = observeActiveDraft.observe().first()!!.sections.single().exercises.single().sets.first().setId
    assertTrue(completeSet.completeWithCustom(setId, 60.0, 8, null, null) is AppResult.Ok)

    val finishReceipt = (finishWorkout.finish() as AppResult.Ok).value
    assertEquals(
      FinalizationStatus.PENDING_DEBRIEF,
      commitStore.observeCommitDetail(finishReceipt.commitId).first()?.segments?.single()?.segment?.finalizationStatus,
    )

    // Launch MainActivity on the next day: ON_START must trigger RunLazyCatchUpUseCase and finalize PENDING_DEBRIEF
    fakeClock.setDateTime(date = LocalDate.of(2026, 3, 21), hour = 8, minute = 0, newZoneId = "America/Los_Angeles")
    ActivityScenario.launch(MainActivity::class.java).use {
      val updated = commitStore.observeCommitDetail(finishReceipt.commitId).first()
      assertEquals(
        FinalizationStatus.FINALIZED,
        updated?.segments?.single()?.segment?.finalizationStatus,
      )
    }
  }

  @Test
  fun releaseBuildConfig_neverEmbedsDeveloperGeminiKey() {
    val userDir = File(System.getProperty("user.dir") ?: ".")
    val appBuildFile = sequenceOf(
      File(userDir, "build.gradle.kts"),
      File(userDir, "app/build.gradle.kts"),
    ).first { it.isFile && it.readText().contains("namespace = \"me.fru1t.gitgood\"") }

    val content = appBuildFile.readText()
    val releaseBlock = content.substringAfter("release {").substringBefore("\n    }")
    assertTrue(
      "Release buildType must hardcode GEMINI_DEV_API_KEY to empty string",
      releaseBlock.contains("""buildConfigField("String", "GEMINI_DEV_API_KEY", "\"\"")"""),
    )
  }
}

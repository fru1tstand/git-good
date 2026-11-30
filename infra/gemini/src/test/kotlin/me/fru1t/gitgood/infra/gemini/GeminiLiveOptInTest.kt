package me.fru1t.gitgood.infra.gemini

import java.io.File
import java.util.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.branches.AnonymizedCatalogExercise
import me.fru1t.gitgood.core.contracts.branches.AnonymizedTrainingState
import me.fru1t.gitgood.core.contracts.branches.ExerciseSeedFields
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.store.FakeCredentialStore
import me.fru1t.gitgood.infra.gemini.di.GeminiModule
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test

/**
 * Optional local-only live Gemini verification test. Skipped cleanly in CI/headless environments
 * unless `GEMINI_DEV_API_KEY` is configured via Gradle system property or gitignored root
 * `secrets.properties`.
 */
class GeminiLiveOptInTest {

  @Test
  fun liveGemini_connectionAndStructuredJsonEndpoints_succeedWhenDevKeyConfigured(): Unit = runBlocking {
    val apiKey = resolveDevApiKey()
    Assume.assumeTrue("Skipping live Gemini test: GEMINI_DEV_API_KEY not configured", apiKey.isNotBlank())

    val config = GeminiClientConfig()
    val gateway = GeminiGatewayImpl(
      credentialStore = FakeCredentialStore(initialApiKey = apiKey),
      dispatcherProvider = FakeDispatcherProvider(
        main = Dispatchers.Unconfined,
        io = Dispatchers.IO,
        default = Dispatchers.Default,
      ),
      okHttpClient = GeminiModule.provideGeminiOkHttpClient(config),
      json = Json { ignoreUnknownKeys = true },
      config = config,
    )

    val probe = gateway.testConnection()
    assertTrue("Expected live testConnection Ok, got $probe", probe is AppResult.Ok)

    val assist = gateway.assistExerciseCreation(
      seedFields = ExerciseSeedFields(
        name = "Incline Dumbbell Curl",
        movementVerb = MovementVerb.CURL,
        equipmentType = EquipmentType.DUMBBELL,
        primaryMuscle = MajorMuscleGroup.BICEPS,
      ),
      freeformDescription = "Seated on 45-degree incline bench, curling dumbbells with supinated grip.",
      benchmarks = emptyList(),
    )
    assertTrue("Expected live assistExerciseCreation Ok, got $assist", assist is AppResult.Ok)

    val plan = gateway.generateSingleWorkoutPlan(
      constraints = PlannerConstraints(
        targetDurationMinutes = 35,
        targetMuscles = setOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.TRICEPS),
        availableEquipment = setOf(EquipmentType.BARBELL, EquipmentType.DUMBBELL),
        catalogScope = CatalogScope.ENABLED_ONLY,
      ),
      anonymizedState = AnonymizedTrainingState(
        muscleFreshness = mapOf(MajorMuscleGroup.CHEST to 0.95, MajorMuscleGroup.TRICEPS to 0.90),
        muscleNeglectRatios = mapOf(MajorMuscleGroup.CHEST to 1.1, MajorMuscleGroup.TRICEPS to 1.0),
        catalogExercises = listOf(
          AnonymizedCatalogExercise(
            exerciseId = "syn_bench",
            canonicalName = "Barbell Bench Press",
            movementVerb = MovementVerb.PRESS,
            equipmentType = EquipmentType.BARBELL,
            primaryMuscles = setOf(MajorMuscleGroup.CHEST),
            secondaryMuscles = setOf(MajorMuscleGroup.TRICEPS),
            reactiveDimension = ReactiveDimension.REPS,
          ),
          AnonymizedCatalogExercise(
            exerciseId = "syn_pushdown",
            canonicalName = "Dumbbell Skullcrusher",
            movementVerb = MovementVerb.EXTENSION,
            equipmentType = EquipmentType.DUMBBELL,
            primaryMuscles = setOf(MajorMuscleGroup.TRICEPS),
            reactiveDimension = ReactiveDimension.REPS,
          ),
        ),
      ),
      scope = CatalogScope.ENABLED_ONLY,
    )
    assertTrue("Expected live generateSingleWorkoutPlan Ok, got $plan", plan is AppResult.Ok)
  }

  private fun resolveDevApiKey(): String {
    System.getProperty("GEMINI_DEV_API_KEY")?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    var dir: File? = File(System.getProperty("user.dir") ?: ".")
    repeat(5) {
      val current = dir ?: return@repeat
      val secretsFile = File(current, "secrets.properties")
      if (secretsFile.isFile) {
        val props = Properties()
        secretsFile.inputStream().use { props.load(it) }
        return props.getProperty("GEMINI_DEV_API_KEY")?.trim().orEmpty()
      }
      dir = current.parentFile
    }
    return ""
  }
}

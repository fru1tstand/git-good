package me.fru1t.gitgood.infra.gemini

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.branches.AnonymizedCatalogExercise
import me.fru1t.gitgood.core.contracts.branches.AnonymizedTrainingState
import me.fru1t.gitgood.core.contracts.branches.BranchOutputMode
import me.fru1t.gitgood.core.contracts.branches.BranchPrompt
import me.fru1t.gitgood.core.contracts.branches.CatalogBenchmarkRef
import me.fru1t.gitgood.core.contracts.branches.ExerciseSeedFields
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.gateway.FakeGeminiGateway
import me.fru1t.gitgood.core.testing.store.FakeCredentialStore
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeminiGatewayEndpointsTest {

  private lateinit var server: MockWebServer
  private lateinit var gateway: GeminiGatewayImpl
  private val json = Json { ignoreUnknownKeys = true }

  @Before
  fun setUp() {
    server = MockWebServer()
    server.start()
    gateway = GeminiGatewayImpl(
      credentialStore = FakeCredentialStore(initialApiKey = "AIzaSyntheticTestKey000000000000"),
      dispatcherProvider = FakeDispatcherProvider(
        main = Dispatchers.Unconfined,
        io = Dispatchers.IO,
        default = Dispatchers.Default,
      ),
      okHttpClient = OkHttpClient.Builder().callTimeout(5_000L, TimeUnit.MILLISECONDS).build(),
      json = json,
      config = GeminiClientConfig(baseUrl = server.url("/").toString().trimEnd('/')),
    )
  }

  @After
  fun tearDown() {
    server.shutdown()
  }

  private fun candidateResponse(innerJson: String): MockResponse {
    val envelope = GeminiGenerateContentResponse(
      candidates = listOf(
        GeminiCandidate(
          content = GeminiContent(role = "model", parts = listOf(GeminiPart(text = innerJson))),
          finishReason = "STOP",
        ),
      ),
    )
    return MockResponse()
      .setResponseCode(200)
      .setHeader("Content-Type", "application/json")
      .setBody(json.encodeToString(envelope))
  }

  @Test
  fun happyPaths_assistWorkoutAndBranchProposal_parseAndAnonymizeOutboundBody(): Unit = runBlocking {
    val assistDto = FakeGeminiGateway.defaultExerciseAssistDto()
    val workoutDto = FakeGeminiGateway.defaultWorkoutPlanDto()
    val branchDto = FakeGeminiGateway.defaultBranchProposalDto()

    server.enqueue(candidateResponse(json.encodeToString(assistDto)))
    server.enqueue(candidateResponse(json.encodeToString(workoutDto)))
    server.enqueue(candidateResponse(json.encodeToString(branchDto)))

    val assistResult = gateway.assistExerciseCreation(
      seedFields = ExerciseSeedFields(name = "Synthetic Press"),
      freeformDescription = "Dumbbell chest press user@example.com",
      benchmarks = listOf(
        CatalogBenchmarkRef(
          exerciseId = "ex_1",
          canonicalName = "Bench Press",
          movementVerb = MovementVerb.PRESS,
          equipmentType = EquipmentType.BARBELL,
          majorSubregionRatios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CHEST to 1.0)),
          measurementProfile = MeasurementProfile(
            anchorDimension = AnchorDimension.WEIGHT,
            anchorUnitClass = AnchorUnitClass.MASS_KG,
            reactiveDimension = ReactiveDimension.REPS,
          ),
          systemicCostFactor = 1.0,
        ),
      ),
    )
    assertEquals(AppResult.Ok(assistDto), assistResult)
    val assistBody = server.takeRequest().body.readUtf8()
    assertFalse(assistBody.contains("user@example.com"))
    assertFalse(assistBody.contains("AIzaSyntheticTestKey"))

    val state = AnonymizedTrainingState(
      muscleFreshness = mapOf(MajorMuscleGroup.CHEST to 0.9),
      muscleNeglectRatios = mapOf(MajorMuscleGroup.BACK to 1.1),
      catalogExercises = listOf(
        AnonymizedCatalogExercise(
          exerciseId = "ex_press_1",
          canonicalName = "Synthetic Barbell Press",
          movementVerb = MovementVerb.PRESS,
          equipmentType = EquipmentType.BARBELL,
          primaryMuscles = setOf(MajorMuscleGroup.CHEST),
          reactiveDimension = ReactiveDimension.REPS,
          isHidden = false,
        ),
        AnonymizedCatalogExercise(
          exerciseId = "ex_hidden_1",
          canonicalName = "Hidden Exercise",
          movementVerb = MovementVerb.FLY,
          equipmentType = EquipmentType.CABLE,
          primaryMuscles = setOf(MajorMuscleGroup.CHEST),
          reactiveDimension = ReactiveDimension.REPS,
          isHidden = true,
        ),
      ),
    )
    val workoutResult = gateway.generateSingleWorkoutPlan(
      constraints = PlannerConstraints(targetDurationMinutes = 45, catalogScope = CatalogScope.ENABLED_ONLY),
      anonymizedState = state,
      scope = CatalogScope.ENABLED_ONLY,
      refinement = "More upper chest",
    )
    assertEquals(AppResult.Ok(workoutDto), workoutResult)
    val workoutBody = server.takeRequest().body.readUtf8()
    assertTrue(workoutBody.contains("ex_press_1"))
    assertFalse(workoutBody.contains("ex_hidden_1"))

    val branchResult = gateway.generateBranchProposal(
      prompt = BranchPrompt(
        outputMode = BranchOutputMode.BRANCH_SKELETON,
        templateCount = 2,
        goalPrompt = "2-day upper/lower split",
      ),
      anonymizedState = state,
    )
    assertEquals(AppResult.Ok(branchDto), branchResult)
    val branchReq = server.takeRequest()
    assertEquals("AIzaSyntheticTestKey000000000000", branchReq.getHeader("x-goog-api-key"))
  }

  @Test
  fun malformedAndInvalidTemplateCountResponses_returnSchemaInvalid(): Unit = runBlocking {
    val state = AnonymizedTrainingState(emptyMap(), emptyMap())

    server.enqueue(candidateResponse("{bad json"))
    val badJsonRes = gateway.generateSingleWorkoutPlan(
      constraints = PlannerConstraints(targetDurationMinutes = 40),
      anonymizedState = state,
      scope = CatalogScope.ENABLED_ONLY,
    )
    assertTrue((badJsonRes as AppResult.Err).error is AppError.SchemaInvalid)

    val singleTemplateBranch = FakeGeminiGateway.defaultBranchProposalDto().copy(
      templates = FakeGeminiGateway.defaultBranchProposalDto().templates.take(1),
    )
    server.enqueue(candidateResponse(json.encodeToString(singleTemplateBranch)))
    val branchErr = gateway.generateBranchProposal(
      prompt = BranchPrompt(BranchOutputMode.BRANCH_SKELETON, templateCount = 2, goalPrompt = "Test"),
      anonymizedState = state,
    )
    assertTrue((branchErr as AppResult.Err).error is AppError.SchemaInvalid)
  }
}

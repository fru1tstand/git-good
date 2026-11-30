package me.fru1t.gitgood.infra.gemini

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.store.FakeCredentialStore
import me.fru1t.gitgood.infra.gemini.di.GeminiModule
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeminiGatewayImplTest {

  private lateinit var server: MockWebServer
  private lateinit var credentialStore: FakeCredentialStore
  private val json = Json { ignoreUnknownKeys = true }
  private val dispatchers = FakeDispatcherProvider(
    main = Dispatchers.Unconfined,
    io = Dispatchers.IO,
    default = Dispatchers.Default,
  )

  @Before
  fun setUp() {
    server = MockWebServer()
    server.start()
    credentialStore = FakeCredentialStore(initialApiKey = "AIzaSyntheticTestKey000000000000")
  }

  @After
  fun tearDown() {
    server.shutdown()
  }

  private fun createGateway(
    timeoutMillis: Long = 5_000L,
    eventListener: EventListener? = null,
  ): GeminiGatewayImpl {
    val config = GeminiClientConfig(
      baseUrl = server.url("/").toString().trimEnd('/'),
      model = "gemini-2.5-flash",
      callTimeoutMillis = timeoutMillis,
    )
    val clientBuilder = OkHttpClient.Builder()
      .connectTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
      .readTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
      .writeTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
      .callTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
    if (eventListener != null) {
      clientBuilder.eventListener(eventListener)
    }
    return GeminiGatewayImpl(
      credentialStore = credentialStore,
      dispatcherProvider = dispatchers,
      okHttpClient = clientBuilder.build(),
      json = json,
      config = config,
    )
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
  fun diDefaultOkHttpClient_enforcesStrict20sTimeouts() {
    val client = GeminiModule.provideGeminiOkHttpClient(GeminiClientConfig())
    assertEquals(20_000, client.callTimeoutMillis)
    assertEquals(20_000, client.connectTimeoutMillis)
    assertEquals(20_000, client.readTimeoutMillis)
    assertEquals(20_000, client.writeTimeoutMillis)
  }

  @Test
  fun testConnection_sendsApiKeyOnlyInHeaderAndNotInUrlQuery() = runBlocking {
    server.enqueue(candidateResponse("""{"ok":true}"""))
    val gateway = createGateway()

    val result = gateway.testConnection()

    assertTrue(result is AppResult.Ok)
    val recorded = server.takeRequest()
    assertEquals("POST", recorded.method)
    assertEquals("/v1beta/models/gemini-2.5-flash:generateContent", recorded.requestUrl?.encodedPath)
    assertNull(recorded.requestUrl?.query)
    assertEquals("AIzaSyntheticTestKey000000000000", recorded.getHeader("x-goog-api-key"))
    assertFalse(recorded.path.orEmpty().contains("AIzaSyntheticTestKey"))
  }

  @Test
  fun missingCredentials_returnsAuthUnconfiguredWithoutNetworkCall() = runBlocking {
    credentialStore.clearGeminiApiKey()
    val gateway = createGateway()

    val result = gateway.testConnection()

    assertEquals(AppResult.Err(AppError.AuthUnconfigured), result)
    assertEquals(0, server.requestCount)
  }

  @Test
  fun httpErrorCodes_mapToTypedAppErrors() = runBlocking {
    val gateway = createGateway()

    server.enqueue(MockResponse().setResponseCode(401).setBody("{}"))
    assertEquals(AppResult.Err(AppError.AuthInvalid), gateway.testConnection())

    server.enqueue(MockResponse().setResponseCode(403).setBody("{}"))
    assertEquals(AppResult.Err(AppError.AuthInvalid), gateway.testConnection())

    server.enqueue(MockResponse().setResponseCode(429).setBody("{}"))
    assertEquals(AppResult.Err(AppError.RateLimited), gateway.testConnection())

    server.enqueue(MockResponse().setResponseCode(503).setBody("{}"))
    assertEquals(AppResult.Err(AppError.Offline), gateway.testConnection())
  }

  @Test
  fun timeoutExceeded_mapsToTimeout20s() = runBlocking {
    server.enqueue(
      candidateResponse("""{"ok":true}""")
        .setHeadersDelay(1_500, TimeUnit.MILLISECONDS),
    )
    val gateway = createGateway(timeoutMillis = 150L)

    val result = gateway.testConnection()

    assertEquals(AppResult.Err(AppError.Timeout20s), result)
  }

  @Test
  fun coroutineCancellation_cancelsInFlightOkHttpCall(): Unit = runBlocking {
    val requestArrived = CountDownLatch(1)
    val callCanceled = CountDownLatch(1)
    server.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse {
        requestArrived.countDown()
        return candidateResponse("""{"ok":true}""").setHeadersDelay(5, TimeUnit.SECONDS)
      }
    }
    val gateway = createGateway(
      timeoutMillis = 20_000L,
      eventListener = object : EventListener() {
        override fun canceled(call: Call) {
          callCanceled.countDown()
        }
      },
    )

    val job = async(Dispatchers.Default) { gateway.testConnection() }
    assertTrue(requestArrived.await(5, TimeUnit.SECONDS))
    job.cancelAndJoin()

    assertTrue(job.isCancelled)
    assertTrue(callCanceled.await(2, TimeUnit.SECONDS))
  }
}

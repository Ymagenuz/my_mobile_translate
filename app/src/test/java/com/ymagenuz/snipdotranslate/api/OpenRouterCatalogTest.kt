package com.ymagenuz.snipdotranslate.api

import com.ymagenuz.snipdotranslate.core.ModelDetails
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val MODEL = "deepseek/flash-1214"
private const val OFFERS = "/api/v1/models/$MODEL/endpoints"
private const val MODELS = "/api/v1/models"
private const val PRIVATE = "/api/v1/endpoints/zdr"

/** The desktop's tests of the same lists, against OpenRouter's answers served locally. */
class OpenRouterCatalogTest {
    private val server = MockWebServer()
    private val asked = CopyOnWriteArrayList<RecordedRequest>()
    private val answers = mutableMapOf<String, MockResponse>()
    private var clock = 0L
    private val catalog = OpenRouterCatalog(nowMs = { clock })

    @Before
    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                asked += request
                if (refuseKeys && request.getHeader("Authorization") != null) return MockResponse().setResponseCode(401)
                return answers[request.path] ?: MockResponse().setResponseCode(404).setBody("""{"error":{"message":"secret text"}}""")
            }
        }
        server.start()
    }

    private var refuseKeys = false

    @After
    fun stop() = server.shutdown()

    private fun endpoint(
        tag: String,
        name: String,
        pricing: String = """{"prompt":"0.0000001","completion":"0.0000003","discount":0}""",
        extra: String = "",
    ) = """{"tag":"$tag","provider_name":"$name","pricing":$pricing,"service_tier":null$extra}"""

    private fun serve(vararg endpoints: String, model: String = MODEL, listed: String = "", private: List<String> = emptyList()) {
        answers["/api/v1/models/$model/endpoints"] = MockResponse().setBody(
            """{"data":{"id":"$model","name":"DeepSeek: Flash 1214","created":1797250980,
               "architecture":{"input_modalities":["text","image"]},"endpoints":[${endpoints.joinToString()}]}}""",
        )
        answers[MODELS] = MockResponse().setBody(
            """{"data":[{"id":"other/model","reasoning":{"mandatory":true}},{"id":"$model"$listed}]}""",
        )
        answers[PRIVATE] = MockResponse().setBody(
            """{"data":[{"model_id":"other/model","tag":"keeper"}${private.joinToString("") { ",{\"model_id\":\"$model\",\"tag\":\"$it\"}" }}]}""",
        )
    }

    private fun details(model: String = MODEL, key: String = ""): ModelDetails =
        runBlocking { catalog.details(server.url("/api/v1").toString(), model, key) }

    private fun paths() = asked.map { it.path }

    @Test
    fun aModelIsDescribedWithItsProviders() {
        serve(
            endpoint(
                "morph/fp8", "Morph", """{"prompt":"0.00000012","completion":"0.00000027"}""",
                ""","latency_last_30m":{"p50":420},"throughput_last_30m":{"p50":205.4}""",
            ),
            endpoint("keeper", "Keeper", """{"prompt":"0.000000015","completion":"0.00000006","discount":0.9}"""),
            listed = ""","reasoning":{"mandatory":false,"supported_efforts":["high","none"]}""",
            private = listOf("morph/fp8"),
        )

        val details = details()

        assertEquals("Flash 1214", details.name)
        assertEquals(LocalDate.of(2026, 12, 14), details.released)
        assertTrue(details.readsImages)
        assertEquals(true, details.thinks)
        assertTrue(details.canSkipThinking)
        val (morph, keeper) = details.hosts
        assertEquals("morph/fp8" to "Morph", morph.slug to morph.name)
        assertEquals(0.12, morph.inputPrice, 1e-9)
        assertEquals(0.27, morph.outputPrice, 1e-9)
        assertEquals(0.42, morph.firstTextSeconds!!, 1e-9)
        assertEquals(205.4, morph.tokensPerSecond!!, 1e-9)
        assertTrue(morph.keepsNoText)
        // Being private for another model says nothing about this one.
        assertFalse(keeper.keepsNoText)
        assertEquals(0.9, keeper.discount, 1e-9)
        assertNull(keeper.firstTextSeconds)
    }

    @Test
    fun whetherThinkingCanBeTurnedOff() {
        val cases = mapOf(
            """,  "reasoning":null""" to (false to false),
            "" to (false to false),
            ""","reasoning":{"mandatory":true,"supported_efforts":["high"]}""" to (true to false),
            ""","reasoning":{"mandatory":false}""" to (true to true),
            ""","reasoning":{"mandatory":false,"supported_efforts":["high"]}""" to (true to false),
        )
        for ((listed, expected) in cases) {
            clock += 60 * 60 * 1000
            serve(endpoint("a", "A"), listed = listed)
            val details = details()
            assertEquals(listed, expected, details.thinks to details.canSkipThinking)
        }
    }

    @Test
    fun fasterAndSlowerTiersAreLeftOut() {
        serve(
            endpoint("particle-ai/us", "Particle AI"),
            """{"tag":"particle-ai/us/fast","provider_name":"Particle AI","pricing":{"prompt":"1","completion":"1"},"service_tier":"priority"}""",
            """{"tag":"fireworks/flex","provider_name":"Fireworks","pricing":{"prompt":"1","completion":"1"},"service_tier":"flex"}""",
        )
        // Alone, a provider needs no "(US)" to be told apart.
        assertEquals(listOf("particle-ai/us" to "Particle AI"), details().hosts.map { it.slug to it.name })
    }

    @Test
    fun offersOfOneProviderGetNamesThatDiffer() {
        serve(
            endpoint("doubleword/fp8", "Doubleword"),
            endpoint("doubleword/fp8/eu", "Doubleword"),
            endpoint("fireworks/us/spot", "Fireworks"),
            endpoint("fireworks/spot", "Fireworks"),
            endpoint("deepinfra/fp8", "DeepInfra"),
            endpoint("deepinfra/fp4", "DeepInfra"),
        )
        assertEquals(
            listOf("Doubleword", "Doubleword (EU)", "Fireworks (US, spot)", "Fireworks (spot)", "DeepInfra (fp8)", "DeepInfra (fp4)"),
            details().hosts.map { it.name },
        )
    }

    @Test
    fun anUnreadableOfferIsSkipped() {
        serve(
            "null", "\"text\"", "{}",
            endpoint("", "A"), endpoint("Not A Slug", "A"), endpoint("a", " "),
            endpoint("a", "A", """{"prompt":"-1","completion":"1"}"""),
            endpoint("a", "A", """{"prompt":"NaN","completion":"1"}"""),
            endpoint("a", "A", """{"prompt":"free","completion":"1"}"""),
            endpoint("a", "A", "null"),
            endpoint("good", "Good"),
        )
        assertEquals(listOf("good"), details().hosts.map { it.slug })
    }

    @Test
    fun theKeyGoesOnlyWithTheRequestItChanges() {
        serve(endpoint("a", "A"))
        details(key = "sk-test")
        assertEquals(
            mapOf(OFFERS to "Bearer sk-test", MODELS to null, PRIVATE to null),
            asked.associate { it.path to it.getHeader("Authorization") },
        )
    }

    @Test
    fun aRefusedOrUnusableKeyStillGetsThePublicDetails() {
        serve(endpoint("a", "A"))
        refuseKeys = true
        assertEquals(listOf("a"), details(key = "sk-mistyped").hosts.map { it.slug })
        assertEquals(listOf("a"), details(key = "sk-中").hosts.map { it.slug })
    }

    @Test
    fun theListsForAllModelsAreDownloadedOnce() {
        serve(endpoint("a", "A"))
        details()
        details()
        assertEquals(1, paths().count { it == MODELS })
        assertEquals(1, paths().count { it == PRIVATE })
        assertEquals(2, paths().count { it == OFFERS })

        // Prices and promises change; they aren't remembered for the whole session.
        clock += 16 * 60 * 1000
        details()
        assertEquals(2, paths().count { it == MODELS })
    }

    @Test
    fun aRoutingShortcutIsLookedUpWithoutItButAVariantKeepsItsSuffix() {
        serve(endpoint("a", "A"))
        assertEquals("$MODEL:nitro", details("$MODEL:nitro").model)

        clock += 60 * 60 * 1000
        serve(endpoint("a", "A"), model = "$MODEL:free")
        assertEquals(1, details("$MODEL:free").hosts.size)
    }

    @Test
    fun anUnknownModelIsToldApartFromAFailure() {
        serve(endpoint("a", "A"))
        assertThrows(UnknownModelException::class.java) { details("nobody/none") }
        assertThrows(UnknownModelException::class.java) { details("half-typed") }

        clock += 60 * 60 * 1000
        answers[PRIVATE] = MockResponse().setResponseCode(503).setBody("secret text")
        val failure = assertThrows(CatalogException::class.java) { details() }
        assertFalse(failure is UnknownModelException)
        assertFalse("secret text" in failure.stackTraceToString())
    }

    @Test
    fun anUnexpectedAnswerIsAFailure() {
        for (body in listOf("<html>", "[]", """{"data":"text"}""", "")) {
            serve(endpoint("a", "A"))
            answers[OFFERS] = MockResponse().setBody(body)
            assertThrows(body, CatalogException::class.java) { details() }
        }
    }
}

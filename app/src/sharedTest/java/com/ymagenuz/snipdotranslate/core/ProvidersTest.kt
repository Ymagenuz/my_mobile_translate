package com.ymagenuz.snipdotranslate.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProvidersTest {
    @Test
    fun providersMatchTheDesktopDefaults() {
        val gptsapi = apiProvider(DEFAULT_API_PROVIDER)
        assertEquals("https://api.gptsapi.net/v1", gptsapi.baseUrl)
        assertEquals("gpt-5.4-nano", gptsapi.model)

        val generic = apiProvider(OPENAI_COMPATIBLE_API_PROVIDER)
        assertEquals("https://api.openai.com/v1", generic.baseUrl)
        assertEquals("", generic.model)
        assertFalse(generic.supportsVision)
        assertTrue(generic.baseUrlEditable)

        assertTrue(apiProvider(DEEPSEEK_API_PROVIDER).disableThinking)
        assertEquals("openai/gpt-5.6-luna", apiProvider(OPENROUTER_API_PROVIDER).model)
    }

    @Test
    fun defaultConfigurationReconstructsEveryProvider() {
        API_PROVIDERS.forEach { provider ->
            assertEquals(provider, apiProvider(provider.providerId, providerDefaultConfig(provider.providerId)))
        }
    }

    @Test
    fun resolvedConfigurationIsNormalized() {
        val config = validatedProviderConfig(" https://example.org/custom/v1/// ", " chosen-model ", true, false)
        val resolved = apiProvider(DEEPSEEK_API_PROVIDER, config)

        assertEquals(DEEPSEEK_API_PROVIDER, resolved.providerId)
        assertEquals("https://example.org/custom/v1", resolved.baseUrl)
        assertEquals("chosen-model", resolved.model)
        assertTrue(resolved.supportsVision)
        assertNull(chatCompletionOptions(resolved).extraBody)
    }

    @Test
    fun thinkingIsDisabledThroughEachProvidersParameter() {
        val generic = apiProvider(
            OPENAI_COMPATIBLE_API_PROVIDER,
            ApiProviderConfig("https://example.org/v1", "local-model", false, true),
        )
        assertEquals(
            ChatCompletionOptions(
                model = "local-model",
                headers = mapOf("Accept" to "text/event-stream"),
                extraBody = buildJsonObject { putJsonObject("thinking") { put("type", "disabled") } },
            ),
            chatCompletionOptions(generic, streaming = true),
        )

        val openRouter = apiProvider(
            OPENROUTER_API_PROVIDER,
            ApiProviderConfig("https://openrouter.ai/api/v1", "m", true, true),
        )
        assertEquals(
            buildJsonObject { putJsonObject("reasoning") { put("effort", "none") } },
            chatCompletionOptions(openRouter, streaming = true).extraBody,
        )
    }

    private fun openRouterRequest(routing: ProviderRouting, disableThinking: Boolean = false): JsonObject? = chatCompletionOptions(
        apiProvider(
            OPENROUTER_API_PROVIDER,
            ApiProviderConfig("https://openrouter.ai/api/v1", "some/model", true, disableThinking, routing = routing),
        ),
    ).extraBody

    @Test
    fun chosenProvidersReachTheRequestAtStandardPrices() {
        // As the desktop sends it for the recommended model, accepted by OpenRouter in a live test on 2026-12-30.
        assertEquals(
            Json.parseToJsonElement(
                """{"reasoning":{"effort":"none"},"provider":{"order":["morph/fp8","particle-ai/us","deepinfra/fp8"],
                   "allow_fallbacks":true,"zdr":true},"service_tier":"default"}""",
            ),
            openRouterRequest(defaultRouting(OPENROUTER_API_PROVIDER, " $RECOMMENDED_OPENROUTER_MODEL "), disableThinking = true),
        )
        assertEquals(
            Json.parseToJsonElement("""{"provider":{"order":["particle-ai/us"],"allow_fallbacks":false},"service_tier":"default"}"""),
            openRouterRequest(ProviderRouting(listOf("particle-ai/us"), allowFallbacks = false)),
        )
        assertEquals(
            Json.parseToJsonElement("""{"provider":{"zdr":true},"service_tier":"default"}"""),
            openRouterRequest(ProviderRouting(zdr = true)),
        )
    }

    @Test
    fun automaticRoutingAddsNothingToTheRequest() {
        assertNull(openRouterRequest(AUTOMATIC_ROUTING))
        // Without a list, "no fallbacks" would mean "only the provider ranked first".
        assertNull(openRouterRequest(ProviderRouting(allowFallbacks = false)))
    }

    @Test
    fun onlyOpenRouterIsToldAboutProviders() {
        val config = ApiProviderConfig("https://example.org/v1", "m", false, routing = ProviderRouting(listOf("morph/fp8"), zdr = true))
        API_PROVIDERS.map { it.providerId }.filter { it != OPENROUTER_API_PROVIDER }.forEach {
            assertNull(chatCompletionOptions(apiProvider(it, config)).extraBody)
        }
    }

    @Test
    fun onlyTestedModelsStartWithChosenProviders() {
        assertEquals(AUTOMATIC_ROUTING, defaultRouting(OPENROUTER_API_PROVIDER, "openai/gpt-6-luna"))
        assertEquals(AUTOMATIC_ROUTING, defaultRouting(DEEPSEEK_API_PROVIDER, RECOMMENDED_OPENROUTER_MODEL))
    }

    @Test
    fun invalidProviderOrdersAreRefused() {
        listOf(listOf("morph", "morph"), listOf("Morph"), listOf("morph/"), listOf("")).forEach {
            assertThrows("should refuse: $it", IllegalArgumentException::class.java) { ProviderRouting(it) }
        }
    }

    @Test
    fun aListIsTickedMovedAndEmptied() {
        val two = ProviderRouting().toggled("a").toggled("b/fp8")
        assertEquals(listOf("a", "b/fp8"), two.order)
        assertEquals(listOf("b/fp8", "a"), two.moved("b/fp8", -1).order)
        assertEquals(two, two.moved("a", -1))
        assertEquals(two, two.moved("b/fp8", 5))
        assertEquals(two, two.moved("missing", 1))
        // An emptied list starts over with others allowed.
        assertEquals(AUTOMATIC_ROUTING, ProviderRouting(listOf("a"), allowFallbacks = false).toggled("a"))
    }

    private fun details(model: String, images: Boolean, thinks: Boolean?, canSkip: Boolean) =
        ModelDetails(model, model, null, images, thinks, canSkip, emptyList())

    @Test
    fun eachModelKeepsItsOwnOptions() {
        val choices = ModelChoices()
        val first = ModelOptions(supportsVision = true, disableThinking = false, routing = ProviderRouting(listOf("a")))

        // A new model starts with its own routing, and borrows the switches until its details load.
        val waiting = choices.change("x/one", "x/two", first)
        assertEquals(first.copy(routing = AUTOMATIC_ROUTING), waiting)
        val second = choices.apply(details("x/two", images = false, thinks = true, canSkip = true), waiting)
        assertEquals(ModelOptions(false, true, AUTOMATIC_ROUTING), second)
        // Only once, so a switch the user then changes stays.
        assertEquals(waiting, choices.apply(details("x/two", images = false, thinks = true, canSkip = true), waiting))

        assertEquals(first, choices.change("x/two", " x/one ", second))
        assertEquals(second, choices.change("x/one", "x/two", first))
        assertEquals(second, choices.change("x/two", "x/two ", second))
    }

    @Test
    fun aModelLeftBeforeItsDetailsLoadedStillGetsThemLater() {
        val choices = ModelChoices()
        val first = ModelOptions(supportsVision = true, disableThinking = true, routing = AUTOMATIC_ROUTING)
        val typing = choices.change("x/one", "x/tw", first)
        val two = choices.change("x/tw", "x/two", typing)
        assertEquals(two, choices.apply(details("x/tw", images = false, thinks = null, canSkip = false), two))
        choices.change("x/two", "x/tw", two)
        assertEquals(
            ModelOptions(false, true, AUTOMATIC_ROUTING),
            choices.apply(details("x/tw", images = false, thinks = null, canSkip = false), typing),
        )
    }

    @Test
    fun theRecommendedModelStartsWithItsProviders() {
        val options = ModelOptions(supportsVision = true, disableThinking = true, routing = AUTOMATIC_ROUTING)
        assertEquals(
            listOf("morph/fp8", "particle-ai/us", "deepinfra/fp8"),
            ModelChoices().change("x/one", RECOMMENDED_OPENROUTER_MODEL, options).routing.order,
        )
    }

    @Test
    fun lowPrecisionIsReadFromTheSlug() {
        mapOf("a/fp8" to false, "a" to false, "a/bf16" to false, "a/fp4/us" to true, "a/mxfp4" to true).forEach { (slug, low) ->
            assertEquals(slug, low, ModelHost(slug, "A", 1.0, 1.0).lowPrecision)
        }
    }

    @Test
    fun costsAreForAThousandRequests() {
        assertEquals(0.139, ModelHost("a", "A", inputPrice = 0.10, outputPrice = 0.30).costPerThousand(WORD_LOOKUP_TOKENS), 1e-9)
    }

    @Test
    fun halfTypedModelIdsAreNotLookedUp() {
        listOf("deepseek/flash-1214", " a/b:free ", "~a/b-latest").forEach { assertTrue(it, looksLikeModelId(it)) }
        listOf("", "gpt", "a/", "/b", "a/b c").forEach { assertFalse(it, looksLikeModelId(it)) }
    }

    @Test
    fun httpsAddressesAreAccepted() {
        listOf("https://example.org/v1", "https://example.org:8443/v1/", "https://[::1]:8080/v1", "https://my_host.example/v1")
            .forEach { assertEquals(it.trimEnd('/'), normalizeBaseUrl(it)) }
    }

    @Test
    fun plainHttpIsRefusedExceptLocallyWhenAllowed() {
        assertThrows(IllegalArgumentException::class.java) { normalizeBaseUrl("http://example.org/v1") }
        assertThrows(IllegalArgumentException::class.java) { normalizeBaseUrl("http://localhost:1234/v1") }
        assertThrows(IllegalArgumentException::class.java) {
            normalizeBaseUrl("http://example.org/v1", allowLocalHttp = true)
        }
        listOf("http://localhost:1234/v1", "http://127.0.0.1:8080", "http://[::1]:8080/v1").forEach {
            assertEquals(it, normalizeBaseUrl(it, allowLocalHttp = true))
        }
    }

    @Test
    fun invalidOrSecretBearingAddressesAreRefused() {
        listOf(
            "",
            "/v1",
            "example.org/v1",
            "ftp://example.org/v1",
            "https:///v1",
            "https://",
            "https://user:secret@example.org/v1",
            "https://user@example.org/v1",
            "https://@example.org/v1",
            "https://example.org/v1?api_key=secret",
            "https://example.org/v1?",
            "https://example.org/v1#secret",
            "https://example.org/v1#",
            "https://example.org:wrong/v1",
            "https://example.org:70000/v1",
            "https://[::1/v1",
            "https://example.org/my path",
            "https://example.org\\v1",
            "https://example.org/\n",
            "\thttps://example.org/v1",
            "https://example.org/\u0000",
            "https://example.org/\u007f",
            "https://example.org/\u0085",
        ).forEach { url ->
            assertThrows("should refuse: $url", IllegalArgumentException::class.java) { normalizeBaseUrl(url) }
        }
    }

    @Test
    fun invalidModelsAreRefused() {
        listOf("model\n", "model\u007f", "model\u0085").forEach { model ->
            assertThrows(IllegalArgumentException::class.java) {
                validatedProviderConfig("https://example.org/v1", model, false)
            }
        }
    }

    @Test
    fun unknownProviderIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { apiProvider("missing") }
    }

    @Test
    fun placeholderKeysAreRecognised() {
        listOf("", "  ", "YOUR_API_KEY", "your  api   key", "填这里", "请在这里填写").forEach {
            assertTrue("placeholder: $it", isPlaceholderApiKey(it))
        }
        assertFalse(isPlaceholderApiKey("sk-real-looking-key"))
    }

    @Test
    fun secretsAreTrimmedAndValidated() {
        assertEquals("sk-abc", prepareSecretForWrite("  sk-abc\n"))
        assertNull(prepareSecretForWrite("   "))
        assertNull(prepareSecretForWrite("sk\u0000abc"))
        assertNull(prepareSecretForWrite("a".repeat(1281)))
        assertEquals(1280, prepareSecretForWrite("a".repeat(1280))?.length)
    }
}

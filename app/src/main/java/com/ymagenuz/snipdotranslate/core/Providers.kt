package com.ymagenuz.snipdotranslate.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

const val DEFAULT_API_PROVIDER = "gptsapi"
const val DEEPSEEK_API_PROVIDER = "deepseek"
const val OPENROUTER_API_PROVIDER = "openrouter"
const val OPENAI_COMPATIBLE_API_PROVIDER = "openai_compatible"

/** The OpenRouter model tested with the app's own prompts, for which providers are recommended. */
const val RECOMMENDED_OPENROUTER_MODEL = "deepseek/deepseek-v4.1-flash-1214"

private val URL_SHAPE = Regex("""^([A-Za-z][A-Za-z0-9+.-]*)://([^/]*)(/.*)?$""", RegexOption.DOT_MATCHES_ALL)
private val AUTHORITY = Regex("""^(\[[0-9A-Fa-f:.]+\]|[^:\[\]@]+)(?::([0-9]*))?$""")
private val LOCAL_HOSTS = setOf("localhost", "127.0.0.1", "[::1]")

private fun hasControlCharacters(value: String): Boolean = value.any { Character.getType(it) == Character.CONTROL.toInt() }

/**
 * Validates a provider address. Unlike the desktop app, plain `http://` is refused,
 * because on a phone it would send API keys across shared networks.
 * [allowLocalHttp] exists for debug builds talking to a local test server.
 */
fun normalizeBaseUrl(value: String, allowLocalHttp: Boolean = false): String {
    require(!hasControlCharacters(value)) { "API base URL must not contain control characters" }
    val normalized = value.pyStrip().trimEnd('/')
    require(normalized.none { it.isWhitespace() } && '\\' !in normalized) {
        "API base URL must not contain whitespace or backslashes"
    }
    require('?' !in normalized && '#' !in normalized) {
        "API base URL must not contain a query or fragment"
    }

    val shape = requireNotNull(URL_SHAPE.matchEntire(normalized)) { "API base URL is invalid" }
    val scheme = shape.groupValues[1].lowercase()
    val authority = requireNotNull(AUTHORITY.matchEntire(shape.groupValues[2])) {
        "API base URL must have a host and no credentials"
    }
    val host = authority.groupValues[1].lowercase()
    val port = authority.groupValues[2]
    require(port.isEmpty() || (port.length <= 5 && port.toInt() <= 65535)) { "API base URL has an invalid port" }

    val allowed = scheme == "https" || (scheme == "http" && allowLocalHttp && host in LOCAL_HOSTS)
    require(allowed) { "API base URL must use HTTPS" }
    return normalized
}

// OpenRouter's own spelling, such as "morph/fp8": a provider, then where needed the variant,
// region and service tier.
private val ROUTE_SLUG = Regex("[a-z0-9][a-z0-9._-]*(?:/[a-z0-9][a-z0-9._-]*)*")

fun isRouteSlug(value: String): Boolean = ROUTE_SLUG.matches(value)

/**
 * Which of the providers behind OpenRouter may serve a model. [order] names them in the order
 * they're tried; empty leaves the choice to OpenRouter. With [allowFallbacks], any other
 * provider steps in once those are all down. With [zdr] (zero data retention), only providers
 * that keep no text are used. Throws [IllegalArgumentException] for names that can't be one.
 */
data class ProviderRouting(
    val order: List<String> = emptyList(),
    val allowFallbacks: Boolean = true,
    val zdr: Boolean = false,
) {
    init {
        require(order.all(::isRouteSlug)) { "provider order has an invalid name" }
        require(order.toSet().size == order.size) { "provider order names a provider twice" }
    }

    val isAutomatic: Boolean get() = order.isEmpty() && !zdr

    /** An emptied list starts over, since there's nothing left to fall back from. */
    fun withOrder(order: List<String>) = copy(order = order, allowFallbacks = allowFallbacks || order.isEmpty())

    fun toggled(slug: String) = withOrder(if (slug in order) order - slug else order + slug)

    /** With [slug] moved by [step] places, as far as the list goes. */
    fun moved(slug: String, step: Int): ProviderRouting {
        val from = order.indexOf(slug)
        if (from < 0) return this
        val rest = order - slug
        val to = (from + step).coerceIn(0, rest.size)
        return copy(order = rest.take(to) + slug + rest.drop(to))
    }
}

val AUTOMATIC_ROUTING = ProviderRouting()

/** As on the desktop: the fastest at a low price first, all at full fp8 precision and none keeping any text. */
val RECOMMENDED_ROUTING: Map<String, ProviderRouting> = mapOf(
    RECOMMENDED_OPENROUTER_MODEL to ProviderRouting(listOf("morph/fp8", "particle-ai/us", "deepinfra/fp8"), zdr = true),
)

/** The routing a newly chosen model starts with. */
fun defaultRouting(providerId: String, model: String): ProviderRouting =
    if (providerId == OPENROUTER_API_PROVIDER) RECOMMENDED_ROUTING[model.trim()] ?: AUTOMATIC_ROUTING else AUTOMATIC_ROUTING

data class ApiProviderConfig(
    val baseUrl: String,
    val model: String,
    val supportsVision: Boolean,
    val disableThinking: Boolean = false,
    val supportsAudio: Boolean = false,
    // Read only for OpenRouter, the one service that passes requests on.
    val routing: ProviderRouting = AUTOMATIC_ROUTING,
)

/** Validates user-entered provider settings; throws [IllegalArgumentException] if unusable. */
fun validatedProviderConfig(
    baseUrl: String,
    model: String,
    supportsVision: Boolean,
    disableThinking: Boolean = false,
    allowLocalHttp: Boolean = false,
    supportsAudio: Boolean = false,
    routing: ProviderRouting = AUTOMATIC_ROUTING,
): ApiProviderConfig {
    require(!hasControlCharacters(model)) { "API model must not contain control characters" }
    return ApiProviderConfig(
        baseUrl = normalizeBaseUrl(baseUrl, allowLocalHttp),
        model = model.pyStrip(),
        supportsVision = supportsVision,
        disableThinking = disableThinking,
        supportsAudio = supportsAudio,
        routing = routing,
    )
}

data class ApiProviderSpec(
    val providerId: String,
    val displayName: String,
    val shortName: String,
    val baseUrl: String,
    val model: String,
    val supportsVision: Boolean,
    val disableThinking: Boolean = false,
    val baseUrlEditable: Boolean = false,
    // Off for every provider: their default models don't take audio. Android-only, for interpretation.
    val supportsAudio: Boolean = false,
    val routing: ProviderRouting = AUTOMATIC_ROUTING,
)

val API_PROVIDERS: List<ApiProviderSpec> = listOf(
    ApiProviderSpec(
        providerId = DEFAULT_API_PROVIDER,
        displayName = "GPTSAPI",
        shortName = "GPTSAPI",
        baseUrl = "https://api.gptsapi.net/v1",
        model = "gpt-5.4-nano",
        supportsVision = true,
    ),
    ApiProviderSpec(
        providerId = DEEPSEEK_API_PROVIDER,
        displayName = "DeepSeek (official API)",
        shortName = "DeepSeek",
        baseUrl = "https://api.deepseek.com",
        model = "deepseek-v4-flash",
        supportsVision = false,
        disableThinking = true,
    ),
    ApiProviderSpec(
        providerId = OPENROUTER_API_PROVIDER,
        displayName = "OpenRouter",
        shortName = "OpenRouter",
        baseUrl = "https://openrouter.ai/api/v1",
        model = "openai/gpt-5.6-luna",
        supportsVision = true,
    ),
    ApiProviderSpec(
        providerId = OPENAI_COMPATIBLE_API_PROVIDER,
        displayName = "OpenAI-compatible (custom)",
        shortName = "OpenAI-compatible",
        baseUrl = "https://api.openai.com/v1",
        model = "",
        supportsVision = false,
        baseUrlEditable = true,
    ),
)

fun apiProvider(providerId: String, config: ApiProviderConfig? = null): ApiProviderSpec {
    val provider = requireNotNull(API_PROVIDERS.firstOrNull { it.providerId == providerId }) {
        "unsupported API provider"
    }
    return if (config == null) {
        provider
    } else {
        provider.copy(
            baseUrl = config.baseUrl,
            model = config.model,
            supportsVision = config.supportsVision,
            disableThinking = config.disableThinking,
            supportsAudio = config.supportsAudio,
            routing = config.routing,
        )
    }
}

fun providerDefaultConfig(providerId: String): ApiProviderConfig {
    val provider = apiProvider(providerId)
    return ApiProviderConfig(
        provider.baseUrl,
        provider.model,
        provider.supportsVision,
        provider.disableThinking,
        provider.supportsAudio,
        provider.routing,
    )
}

data class ChatCompletionOptions(
    val model: String,
    val headers: Map<String, String>,
    val extraBody: JsonObject?,
)

fun chatCompletionOptions(provider: ApiProviderSpec, streaming: Boolean = false): ChatCompletionOptions {
    val throughOpenRouter = provider.providerId == OPENROUTER_API_PROVIDER
    val extraBody = buildJsonObject {
        when {
            !provider.disableThinking -> Unit
            // OpenRouter uses its unified reasoning object and ignores DeepSeek's extension.
            throughOpenRouter -> putJsonObject("reasoning") { put("effort", "none") }
            else -> putJsonObject("thinking") { put("type", "disabled") }
        }
        val routing = provider.routing
        if (throughOpenRouter && !routing.isAutomatic) {
            putJsonObject("provider") {
                if (routing.order.isNotEmpty()) {
                    putJsonArray("order") { routing.order.forEach { add(it) } }
                    put("allow_fallbacks", routing.allowFallbacks)
                }
                if (routing.zdr) put("zdr", true)
            }
            // "particle-ai/us" also matches its priority tier, "particle-ai/us/fast", at several
            // times the price shown in Settings; keep to standard ones.
            put("service_tier", "default")
        }
    }
    return ChatCompletionOptions(
        model = provider.model,
        headers = if (streaming) mapOf("Accept" to "text/event-stream") else emptyMap(),
        extraBody = extraBody.takeIf { it.isNotEmpty() },
    )
}

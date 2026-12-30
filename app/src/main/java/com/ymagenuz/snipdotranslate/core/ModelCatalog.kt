package com.ymagenuz.snipdotranslate.core

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** Input and output tokens of a request. */
data class RequestTokens(val input: Int, val output: Int)

// What the apps' own requests used on average, measured on the desktop with DeepSeek V4.1
// Flash 1214 and thinking off. A picture sent for context adds to the input.
val WORD_LOOKUP_TOKENS = RequestTokens(460, 310)
val PASSAGE_TOKENS = RequestTokens(180, 83)

private val PRECISION = Regex("(?:mx)?(?:fp|int|bf|nf)[0-9]+")
private val LOW_PRECISION = Regex("(?:mx)?(?:fp|int|nf)[1-6]")

// Shortcuts added to a model ID in a request; no list has an entry for them.
private val ROUTING_SHORTCUTS = listOf(":nitro", ":floor", ":online", ":exacto")
private val STANDARD_TIERS = setOf("", "default", "standard")

/** One provider's offer of a model behind OpenRouter; prices are in $ per million tokens. */
data class ModelHost(
    val slug: String,
    val name: String,
    val inputPrice: Double,
    val outputPrice: Double,
    /** Taken off already; 0.9 means the prices are 90% below the usual ones. */
    val discount: Double = 0.0,
    val keepsNoText: Boolean = false,
    /** Medians over the last half hour, which only requests with an API key are told. */
    val firstTextSeconds: Double? = null,
    val tokensPerSecond: Double? = null,
) {
    val lowPrecision: Boolean get() = slug.split("/").drop(1).any(LOW_PRECISION::matches)

    /** $ for a thousand requests of this many tokens. */
    fun costPerThousand(tokens: RequestTokens): Double = (tokens.input * inputPrice + tokens.output * outputPrice) / 1000
}

data class ModelDetails(
    val model: String,
    val name: String,
    val released: LocalDate?,
    val readsImages: Boolean,
    /** Null if OpenRouter doesn't say. */
    val thinks: Boolean?,
    val canSkipThinking: Boolean,
    val hosts: List<ModelHost>,
)

/** A model's entry in OpenRouter's list of all models. */
data class ListedModel(
    val name: String?,
    val created: Double?,
    val inputs: List<String>?,
    val thinks: Boolean,
    val canSkipThinking: Boolean,
)

/** Whether OpenRouter could know [model], so half-typed IDs aren't looked up. */
fun looksLikeModelId(model: String): Boolean {
    val id = model.trim()
    val author = id.substringBefore('/', "")
    return author.isNotEmpty() && id.substringAfter('/').isNotEmpty() && id.none { it.isWhitespace() }
}

/** The ID OpenRouter's lists have [model] under. */
fun listedModelId(model: String): String =
    ROUTING_SHORTCUTS.fold(model.trim()) { id, shortcut -> id.removeSuffix(shortcut) }

private fun number(value: JsonElement?): Double? =
    (value as? JsonPrimitive)?.content?.toDoubleOrNull()?.takeIf { it >= 0 && it.isFinite() }

private fun text(value: JsonElement?): String? = (value as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun texts(value: JsonElement?): List<String>? = (value as? JsonArray)?.mapNotNull(::text)

private fun inputsOf(model: JsonObject): List<String>? = texts((model["architecture"] as? JsonObject)?.get("input_modalities"))

/** The list of all models, by ID, without what the app has no use for. */
fun parseListedModels(entries: JsonArray): Map<String, ListedModel> = buildMap {
    for (entry in entries) {
        val model = entry as? JsonObject ?: continue
        val id = text(model["id"]) ?: continue
        val reasoning = model["reasoning"] as? JsonObject
        val efforts = texts(reasoning?.get("supported_efforts"))
        put(
            id,
            ListedModel(
                name = text(model["name"]),
                created = number(model["created"]),
                inputs = inputsOf(model),
                thinks = reasoning != null,
                canSkipThinking = reasoning != null &&
                    (reasoning["mandatory"] as? JsonPrimitive)?.booleanOrNull != true &&
                    (efforts == null || "none" in efforts),
            ),
        )
    }
}

/** For each model, the slugs of the providers that keep no text (zero data retention). */
fun parsePrivateHosts(entries: JsonArray): Map<String, Set<String>> {
    val result = mutableMapOf<String, MutableSet<String>>()
    for (entry in entries) {
        val offer = entry as? JsonObject ?: continue
        val model = text(offer["model_id"]) ?: continue
        text(offer["tag"])?.let { result.getOrPut(model, ::mutableSetOf) += it }
    }
    return result
}

fun parseModelDetails(model: String, offers: JsonObject, listed: ListedModel?, privateSlugs: Set<String>): ModelDetails {
    val name = listed?.name ?: text(offers["name"]).orEmpty()
    val created = listed?.created ?: number(offers["created"])
    return ModelDetails(
        model = model,
        // "DeepSeek: DeepSeek V4.1 Flash" repeats what the model ID already says.
        name = name.substringAfter(": ").ifBlank { name }.trim().ifEmpty { model },
        released = created?.takeIf { it > 0 }?.let(::dateOf),
        readsImages = "image" in (listed?.inputs ?: inputsOf(offers)).orEmpty(),
        thinks = listed?.thinks,
        canSkipThinking = listed?.canSkipThinking == true,
        hosts = parseHosts(offers["endpoints"], privateSlugs),
    )
}

private fun dateOf(seconds: Double): LocalDate? = try {
    Instant.ofEpochSecond(seconds.toLong()).atZone(ZoneOffset.UTC).toLocalDate()
} catch (_: DateTimeException) {
    null
}

private fun parseHosts(endpoints: JsonElement?, privateSlugs: Set<String>): List<ModelHost> {
    val hosts = linkedMapOf<String, ModelHost>()
    for (endpoint in endpoints as? JsonArray ?: return emptyList()) {
        val offer = endpoint as? JsonObject ?: continue
        val slug = text(offer["tag"])?.takeIf(::isRouteSlug) ?: continue
        val name = text(offer["provider_name"])?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        // Faster or slower tiers come at another price; the app asks for the standard one.
        if (text(offer["service_tier"]).orEmpty() !in STANDARD_TIERS) continue
        val pricing = offer["pricing"] as? JsonObject ?: continue
        val input = number(pricing["prompt"]) ?: continue
        val output = number(pricing["completion"]) ?: continue
        hosts.getOrPut(slug) {
            ModelHost(
                slug = slug,
                name = name,
                inputPrice = input * 1_000_000,
                outputPrice = output * 1_000_000,
                discount = (number(pricing["discount"]) ?: 0.0).coerceAtMost(1.0),
                keepsNoText = slug in privateSlugs,
                firstTextSeconds = median(offer["latency_last_30m"])?.div(1000),
                tokensPerSecond = median(offer["throughput_last_30m"]),
            )
        }
    }
    return withDistinctNames(hosts.values.toList())
}

private fun median(value: JsonElement?): Double? = number((value as? JsonObject)?.get("p50"))

/** Tells one provider's offers apart: "Fireworks (US, spot)". */
private fun withDistinctNames(hosts: List<ModelHost>): List<ModelHost> {
    fun label(host: ModelHost, precision: Boolean): String {
        val variant = host.slug.split("/").drop(1)
            .filter { precision || !PRECISION.matches(it) }
            .joinToString(", ") { if (it.length == 2) it.uppercase() else it }
        return if (variant.isEmpty()) host.name else "${host.name} ($variant)"
    }

    val offers = hosts.groupingBy { it.name }.eachCount()
    val short = hosts.map { if (offers.getValue(it.name) > 1) label(it, precision = false) else it.name }
    val repeated = short.groupingBy { it }.eachCount()
    return hosts.mapIndexed { index, host ->
        host.copy(name = if (repeated.getValue(short[index]) == 1) short[index] else label(host, precision = true))
    }
}

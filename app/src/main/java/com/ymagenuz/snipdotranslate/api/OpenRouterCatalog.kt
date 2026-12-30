package com.ymagenuz.snipdotranslate.api

import com.ymagenuz.snipdotranslate.core.ModelDetails
import com.ymagenuz.snipdotranslate.core.listedModelId
import com.ymagenuz.snipdotranslate.core.looksLikeModelId
import com.ymagenuz.snipdotranslate.core.parseListedModels
import com.ymagenuz.snipdotranslate.core.parseModelDetails
import com.ymagenuz.snipdotranslate.core.parsePrivateHosts
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

private const val CATALOG_TIMEOUT_SECONDS = 10L

// The lists of all models and of providers that keep no text cover every model, so one
// download serves a whole visit to Settings. Prices and promises change, so not for longer.
private const val SHARED_LIST_MS = 15 * 60 * 1000L

/** OpenRouter could not be asked, or its answer made no sense. Never carries the answer's own text. */
open class CatalogException(message: String) : IOException(message)

/** OpenRouter has no model with this ID. */
class UnknownModelException : CatalogException("unknown model")

/** What OpenRouter publishes about a model and the providers that serve it. */
class OpenRouterCatalog(
    http: OkHttpClient = createHttpClient(),
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private class Loaded(val atMs: Long, val value: Any)

    private val http = http.newBuilder()
        .connectTimeout(CATALOG_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(CATALOG_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()
    private val shared = ConcurrentHashMap<String, Loaded>()

    /** Free to ask. [apiKey] goes only with the request for the model's providers, and adds their speed. */
    suspend fun details(baseUrl: String, model: String, apiKey: String = ""): ModelDetails {
        val listedAs = listedModelId(model)
        if (!looksLikeModelId(listedAs)) throw UnknownModelException()
        val root = try {
            baseUrl.trimEnd('/').toHttpUrl()
        } catch (_: IllegalArgumentException) {
            throw CatalogException("invalid address")
        }
        // Parsing a megabyte of JSON is too slow for the main thread.
        return withContext(Dispatchers.Default) {
            coroutineScope {
                val offers = async { data(root.with("models/$listedAs/endpoints"), apiKey) }
                val listed = async { shared(root.with("models"), ::parseListedModels) }
                val private = async { shared(root.with("endpoints/zdr"), ::parsePrivateHosts) }
                parseModelDetails(
                    model.trim(),
                    offers.await() as? JsonObject ?: throw CatalogException("unexpected answer"),
                    listed.await()[listedAs],
                    private.await()[listedAs].orEmpty(),
                )
            }
        }
    }

    private fun HttpUrl.with(path: String): HttpUrl = newBuilder().addPathSegments(path).build()

    private suspend fun <T : Any> shared(url: HttpUrl, parse: (JsonArray) -> T): T {
        val key = url.toString()
        val known = shared[key]?.takeIf { nowMs() - it.atMs <= SHARED_LIST_MS }
        @Suppress("UNCHECKED_CAST")
        if (known != null) return known.value as T
        val list = data(url) as? JsonArray ?: throw CatalogException("unexpected answer")
        return parse(list).also { shared[key] = Loaded(nowMs(), it) }
    }

    /** The "data" of a JSON answer. */
    private suspend fun data(url: HttpUrl, apiKey: String = ""): JsonElement? {
        var answer = fetch(url, apiKey)
        // A mistyped or expired key; everything but the speeds is public.
        if (apiKey.isNotEmpty() && (answer.first == 401 || answer.first == 403)) answer = fetch(url, "")
        val (status, body) = answer
        if (status == 404) throw UnknownModelException()
        if (status != 200) throw CatalogException("status $status")
        return try {
            (Json.parseToJsonElement(body) as? JsonObject)?.get("data")
        } catch (_: SerializationException) {
            null
        }
    }

    private suspend fun fetch(url: HttpUrl, apiKey: String): Pair<Int, String> {
        val request = Request.Builder().url(url)
        try {
            if (apiKey.isNotEmpty()) request.header("Authorization", "Bearer $apiKey")
        } catch (_: IllegalArgumentException) {
            // A key with characters that can't be sent is no use here, and is reported on saving.
        }
        val call = http.newCall(request.build())
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(CatalogException("no answer"))
                }

                override fun onResponse(call: Call, response: Response) {
                    val answer = try {
                        response.use { it.code to it.body.string() }
                    } catch (_: IOException) {
                        if (continuation.isActive) continuation.resumeWithException(CatalogException("no answer"))
                        return
                    }
                    continuation.resume(answer)
                }
            })
        }
    }
}

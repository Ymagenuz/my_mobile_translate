package com.ymagenuz.snipdotranslate.ocr

import android.graphics.Bitmap
import android.util.Base64
import androidx.core.graphics.Insets
import com.ymagenuz.snipdotranslate.SnipDoApp
import com.ymagenuz.snipdotranslate.api.visionMessageContent
import com.ymagenuz.snipdotranslate.core.Prompts
import com.ymagenuz.snipdotranslate.core.normalizeNewlines
import com.ymagenuz.snipdotranslate.domain.PagePicture
import com.ymagenuz.snipdotranslate.domain.ProviderAccess
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val MAX_IMAGE_SIDE = 2048

// Enough to read the page around the words, and quicker to send than a picture read for its text.
private const val MAX_CONTEXT_SIDE = 1600
private const val JPEG_QUALITY = 85

sealed interface VisionResult {
    data class Text(val text: String) : VisionResult

    data object NoKey : VisionResult

    data object NoModel : VisionResult

    data class Unsupported(val providerName: String) : VisionResult

    data object NoTextFound : VisionResult

    data class Failed(val message: String) : VisionResult
}

/** Encodes an image the way the provider expects, keeping uploads a sensible size. */
fun bitmapToDataUrl(bitmap: Bitmap, maxSide: Int = MAX_IMAGE_SIDE): String {
    val scale = maxSide.toFloat() / max(bitmap.width, bitmap.height)
    val scaled = if (scale < 1f) {
        Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).roundToInt().coerceAtLeast(1),
            (bitmap.height * scale).roundToInt().coerceAtLeast(1),
            true,
        )
    } else {
        bitmap
    }
    val bytes = ByteArrayOutputStream().use { output ->
        scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        output.toByteArray()
    }
    if (scaled !== bitmap) scaled.recycle()
    return "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
}

/**
 * The screenshot or photo that words were selected on, without the parts of it under [bars].
 * It's encoded when a translation first needs it and kept in memory for the next ones.
 */
class SelectedPage(private val app: SnipDoApp, private val image: Bitmap, private val bars: Insets) : PagePicture {
    private val encoding = Mutex()
    private var encoded: String? = null

    override suspend fun dataUrl(): String? {
        // Asked each time, so the picture is never sent on a setting that hasn't loaded yet.
        if (!app.settingsStore.current().pageContext) return null
        return encoding.withLock {
            encoded ?: withContext(Dispatchers.Default) { encode() }.also { encoded = it }
        }
    }

    private fun encode(): String {
        val width = image.width - bars.left - bars.right
        val height = image.height - bars.top - bars.bottom
        if (bars == Insets.NONE || width <= 0 || height <= 0) return bitmapToDataUrl(image, MAX_CONTEXT_SIDE)
        val page = Bitmap.createBitmap(image, bars.left, bars.top, width, height)
        return bitmapToDataUrl(page, MAX_CONTEXT_SIDE).also { page.recycle() }
    }
}

/** Reads the text in an image with the provider's vision model, as the desktop OCR does. */
suspend fun readImageWithVision(app: SnipDoApp, image: Bitmap): VisionResult {
    val access = when (val result = app.providerAccess()) {
        is ProviderAccess.Ready -> result
        ProviderAccess.MissingKey -> return VisionResult.NoKey
        ProviderAccess.MissingModel -> return VisionResult.NoModel
    }
    if (!access.provider.supportsVision) return VisionResult.Unsupported(access.provider.shortName)

    return try {
        val url = withContext(Dispatchers.Default) { bitmapToDataUrl(image) }
        val reply = app.chatClient.complete(access.provider, access.apiKey, visionMessageContent(Prompts.OCR, url))
        val text = normalizeNewlines(reply).trim()
        if (text.uppercase(Locale.ROOT) == Prompts.NO_TEXT_FOUND) VisionResult.NoTextFound else VisionResult.Text(text)
    } catch (failure: IOException) {
        VisionResult.Failed(failure.message ?: failure.javaClass.simpleName)
    }
}

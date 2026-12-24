package com.ymagenuz.snipdotranslate.core

/** Marks a translation copied in SnipDo, so the tile doesn't take it for new text to translate. */
const val RESULT_CLIP_LABEL = "SnipDo translation"

/** What Android tells about the clipboard without its text being read. */
data class ClipInfo(val label: String?, val copiedAtMs: Long, val sensitive: Boolean)

/**
 * Whether the tile translates the clipboard straight away instead of opening the box to type in.
 * It does once for each text copied, so an old one isn't sent again each time the user only
 * wants to type, and never for what its app marked as sensitive, such as a password.
 */
fun isNewClip(clip: ClipInfo, lastTileClipMs: Long): Boolean = when {
    clip.sensitive || clip.label == RESULT_CLIP_LABEL -> false
    // Not known when it was copied, so it may well be new.
    clip.copiedAtMs <= 0 -> true
    else -> clip.copiedAtMs != lastTileClipMs
}

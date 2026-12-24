package com.ymagenuz.snipdotranslate.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipRulesTest {
    private fun clip(label: String? = null, copiedAtMs: Long = 1_000, sensitive: Boolean = false) =
        ClipInfo(label, copiedAtMs, sensitive)

    @Test
    fun translatesEachCopiedTextOnce() {
        assertTrue(isNewClip(clip(), lastTileClipMs = 0))
        assertFalse(isNewClip(clip(), lastTileClipMs = 1_000))
        assertTrue(isNewClip(clip(copiedAtMs = 2_000), lastTileClipMs = 1_000))
        // The phone's clock was set back between the two copies.
        assertTrue(isNewClip(clip(copiedAtMs = 500), lastTileClipMs = 1_000))
    }

    @Test
    fun treatsTextCopiedAtAnUnknownTimeAsNew() {
        assertTrue(isNewClip(clip(copiedAtMs = 0), lastTileClipMs = 0))
        assertTrue(isNewClip(clip(copiedAtMs = 0), lastTileClipMs = 1_000))
    }

    @Test
    fun leavesSensitiveTextAndSnipDosOwnTranslationsAlone() {
        assertFalse(isNewClip(clip(sensitive = true), lastTileClipMs = 0))
        assertFalse(isNewClip(clip(label = RESULT_CLIP_LABEL), lastTileClipMs = 0))
        assertFalse(isNewClip(clip(copiedAtMs = 0, sensitive = true), lastTileClipMs = 0))
        assertTrue(isNewClip(clip(label = "translation"), lastTileClipMs = 0))
    }
}

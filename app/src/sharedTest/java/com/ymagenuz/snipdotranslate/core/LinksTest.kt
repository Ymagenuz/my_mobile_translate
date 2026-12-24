package com.ymagenuz.snipdotranslate.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinksTest {
    @Test
    fun opensWebAndMailLinks() {
        val expected = mapOf(
            "https://example.com" to "https://example.com",
            "  http://example.com/a?b=c#d " to "http://example.com/a?b=c#d",
            "HTTPS://Example.com/Path" to "https://Example.com/Path",
            "https://user@example.com:8080/" to "https://user@example.com:8080/",
            "https://zh.wikipedia.org/wiki/翻译" to "https://zh.wikipedia.org/wiki/翻译",
            "www.example.com/page" to "http://www.example.com/page",
            "mailto:someone@example.com?subject=Hi" to "mailto:someone@example.com?subject=Hi",
            "someone@example.com" to "mailto:someone@example.com",
        )
        for ((href, opened) in expected) assertEquals(href, opened, openableLink(href))
    }

    @Test
    fun leavesEverythingElseShut() {
        val shut = listOf(
            null, "", "   ", "#section", "docs/readme.md", "https://", "https:///path", "https://:80", "https://user@",
            "mailto:", "file:///sdcard/Download/a.apk", "content://media/external/images/1", "javascript:alert(1)",
            "intent://scan/#Intent;scheme=zxing;end", "tel:+123456", "market://details?id=x", "https://a.com b",
        )
        for (href in shut) assertNull(href, openableLink(href))
    }
}

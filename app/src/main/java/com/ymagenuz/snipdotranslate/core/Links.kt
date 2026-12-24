package com.ymagenuz.snipdotranslate.core

private val WEB_LINK = Regex("""https?://([^\s/?#\\]+)([/?#]\S*)?""", RegexOption.IGNORE_CASE)
private val MAIL_LINK = Regex("""mailto:[^\s?]+\S*""", RegexOption.IGNORE_CASE)
private val BARE_MAIL = Regex("""[^\s@:/]+@[^\s@:/]+\.[^\s@:/]+""")

/**
 * The web or mail address a link in a result opens, or null if it opens nothing. A translation
 * could carry a link to a file or into another app, and a tap must never follow one.
 */
fun openableLink(href: String?): String? {
    val written = href.orEmpty().trim()
    // Markdown makes links of bare addresses without saying the scheme.
    val address = when {
        written.startsWith("www.", ignoreCase = true) -> "http://$written"
        BARE_MAIL.matches(written) -> "mailto:$written"
        else -> written
    }
    val web = WEB_LINK.matchEntire(address)
    val opens = if (web != null) {
        web.groupValues[1].substringAfterLast('@').substringBefore(':').isNotEmpty()
    } else {
        MAIL_LINK.matches(address)
    }
    // Android only finds the app for a scheme in small letters.
    return if (opens) address.substringBefore(':').lowercase() + ":" + address.substringAfter(':') else null
}

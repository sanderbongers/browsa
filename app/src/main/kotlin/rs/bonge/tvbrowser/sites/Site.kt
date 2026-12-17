package rs.bonge.tvbrowser.sites

import androidx.compose.ui.graphics.Color
import rs.bonge.tvbrowser.data.bookmarks.Bookmark

/** A page as screens show it: a bookmark, a history entry, the page open now or a suggestion. */
data class Site(
    val title: String,
    val domain: String,
    val url: String,
    val tint: Color = Color.hsv(Math.floorMod(domain.hashCode(), 360).toFloat(), 0.65f, 0.58f),
    val bookmark: Bookmark? = null,
)

/** The site of the page at [url], named after its domain when it has no title. */
fun siteOf(
    url: String,
    title: String,
): Site {
    val domain = domainOf(url)
    return Site(title = title.ifBlank { domain }, domain = domain, url = url)
}

/** The host of [url] without "www." and the port, or [url] itself when it has none. */
internal fun domainOf(url: String): String =
    url
        .substringAfter("://", "")
        .takeWhile { it !in "/?#" }
        .substringAfterLast('@')
        .replace(Regex(":\\d*$"), "")
        .removePrefix("www.")
        .ifEmpty { url }

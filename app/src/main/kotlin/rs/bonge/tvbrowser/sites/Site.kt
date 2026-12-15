package rs.bonge.tvbrowser.sites

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import rs.bonge.tvbrowser.R

/** A page as screens show it: a bookmark, a history entry, the page open now or a suggestion. */
data class Site(
    val title: String,
    val domain: String,
    val url: String,
    val icon: ImageBitmap? = null,
    /** The main colour of the site's icon, which tints its tile (S11). */
    val tint: Color = Color.Gray,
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
private fun domainOf(url: String): String =
    url
        .substringAfter("://", "")
        .takeWhile { it !in "/?#" }
        .substringAfterLast('@')
        .replace(Regex(":\\d*$"), "")
        .removePrefix("www.")
        .ifEmpty { url }

/** The site's icon, or a globe when it has none. */
@Composable
fun Site.iconPainter(): Painter = icon?.let { BitmapPainter(it) } ?: painterResource(R.drawable.ic_public)

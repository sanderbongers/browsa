package rs.bonge.tvbrowser.browser

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

private val pageSchemes = setOf("http", "https", "about", "data", "blob", "javascript", "chrome")

/** Whether the WebView loads [url] itself. An address with any other scheme belongs to another app. */
internal fun loadsInPage(url: String) = url.substringBefore(':', "").lowercase() in pageSchemes

internal sealed interface LinkResult {
    data object Opened : LinkResult

    /** No app took the link, and it names a web page to show instead. */
    data class Fallback(
        val url: String,
    ) : LinkResult

    data object Unhandled : LinkResult
}

/** Hands [url] to the app that opens its scheme, as an `intent:` link describes or as a plain view of the address. */
internal fun openInOtherApp(
    context: Context,
    url: String,
): LinkResult {
    val intent =
        try {
            if (url.startsWith("intent:", ignoreCase = true)) {
                Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
            } else {
                Intent(Intent.ACTION_VIEW, url.toUri())
            }
        } catch (_: Exception) {
            // A page writes these links, and the parser throws more than it declares for a malformed one.
            return LinkResult.Unhandled
        }
    val scheme = intent.scheme?.lowercase()
    // A web address stays in this browser, and a file is never handed over.
    if (scheme == "http" || scheme == "https") return LinkResult.Fallback(intent.dataString.orEmpty())
    if (scheme == "file" || scheme == "content") return LinkResult.Unhandled
    // A page reaches only activities that accept links from browsers, never one it names itself.
    intent.addCategory(Intent.CATEGORY_BROWSABLE)
    intent.component = null
    intent.selector = null
    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
    return try {
        context.startActivity(intent)
        LinkResult.Opened
    } catch (_: Exception) {
        // No app, or one that refuses: the launch throws several kinds of exception for links a page controls.
        fallback(intent)
    }
}

private fun fallback(intent: Intent): LinkResult =
    intent
        .getStringExtra("browser_fallback_url")
        ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        ?.let(LinkResult::Fallback) ?: LinkResult.Unhandled

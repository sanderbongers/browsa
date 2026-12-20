package rs.bonge.browsa.data.settings

import java.net.URLEncoder

/** The search engines of SPEC 8.4, stored by [id]. In the addresses, %s is where the search terms go. */
enum class SearchEngine(
    val id: String,
    val searchTemplate: String? = null,
    val suggestTemplate: String? = null,
) {
    DuckDuckGo("duckduckgo", "https://duckduckgo.com/?q=%s", "https://duckduckgo.com/ac/?type=list&q=%s"),
    Google(
        "google",
        "https://www.google.com/search?q=%s",
        "https://suggestqueries.google.com/complete/search?client=firefox&ie=utf-8&oe=utf-8&q=%s",
    ),
    Kagi("kagi", "https://kagi.com/search?q=%s", "https://kagi.com/api/autosuggest?q=%s"),
    Custom("custom"),
    ;

    companion object {
        /** The engine stored as [id], or the default for an unknown or missing value. */
        fun fromId(id: String?): SearchEngine = entries.firstOrNull { it.id == id } ?: DuckDuckGo
    }
}

/** The page that was open last, for Continue on the start screen. */
data class LastPage(
    val url: String,
    val title: String,
)

/** The settings of SPEC 8.4, with their defaults. Zoom per site is read on its own, by domain. */
data class Settings(
    val searchEngine: SearchEngine = SearchEngine.DuckDuckGo,
    /** The custom engine's address with %s where the search terms go. */
    val customTemplate: String = "",
    val searchSuggestions: Boolean = false,
    // On until task 3.4 sets the final defaults (SPEC 8.4).
    val blockAds: Boolean = true,
    val hideCookieBanners: Boolean = true,
    val lastPage: LastPage? = null,
    /** Whether the tip about the browsing controls has been shown, or is not needed any more. */
    val controlsTipDone: Boolean = false,
)

/** Whether [template] can be searched with: a web address with a place for the search terms. */
fun isSearchTemplate(template: String) = WebAddress.containsMatchIn(template) && TERMS in template

/** The results page for [terms]. A custom engine without a usable address falls back to the default engine. */
fun Settings.searchUrl(terms: String): String {
    val custom = customTemplate.takeIf(::isSearchTemplate)
    val template = searchEngine.searchTemplate ?: custom ?: SearchEngine.DuckDuckGo.searchTemplate!!
    return template.fill(terms)
}

/** Where the engine suggests searches for [terms], or null for a custom engine, whose address is not known. */
fun Settings.suggestUrl(terms: String): String? = searchEngine.suggestTemplate?.fill(terms)

private const val TERMS = "%s"

// Anything else, such as "javascript:", could act on the page that is open.
private val WebAddress = Regex("^https?://", RegexOption.IGNORE_CASE)

// A space as %20 works anywhere in an address, the encoder's + only in a query.
private fun String.fill(terms: String) = replace(TERMS, URLEncoder.encode(terms, "UTF-8").replace("+", "%20"))

package rs.bonge.tvbrowser.data.settings

/** The search engines of SPEC 8.4, stored by [id]. */
enum class SearchEngine(
    val id: String,
) {
    DuckDuckGo("duckduckgo"),
    Google("google"),
    Kagi("kagi"),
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
)

package rs.bonge.browsa.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The settings of SPEC 8.4 in a Preferences DataStore. */
class SettingsStore(
    private val store: DataStore<Preferences>,
) {
    val settings: Flow<Settings> = store.data.map(::read).distinctUntilChanged()

    /** The zoom of a site in percent, or null when it has none of its own. */
    fun zoom(domain: String): Flow<Int?> = store.data.map { it[zoomKey(domain)] }.distinctUntilChanged()

    suspend fun setSearchEngine(engine: SearchEngine) = store.edit { it[Keys.SearchEngine] = engine.id }

    suspend fun setCustomTemplate(template: String) = store.edit { it[Keys.CustomTemplate] = template }

    suspend fun setSearchSuggestions(on: Boolean) = store.edit { it[Keys.SearchSuggestions] = on }

    suspend fun setBlockAds(on: Boolean) = store.edit { it[Keys.BlockAds] = on }

    suspend fun setHideCookieBanners(on: Boolean) = store.edit { it[Keys.HideCookieBanners] = on }

    /** Sets a site's zoom, or removes it with null so the site follows the default again. */
    suspend fun setZoom(
        domain: String,
        percent: Int?,
    ) = store.edit { if (percent == null) it.remove(zoomKey(domain)) else it[zoomKey(domain)] = percent }

    suspend fun setLastPage(page: LastPage) =
        store.edit {
            it[Keys.LastPageUrl] = page.url
            it[Keys.LastPageTitle] = page.title
        }

    suspend fun clearLastPage() =
        store.edit {
            it.remove(Keys.LastPageUrl)
            it.remove(Keys.LastPageTitle)
        }

    suspend fun setControlsTipDone(done: Boolean) = store.edit { it[Keys.ControlsTipDone] = done }

    private fun read(preferences: Preferences): Settings {
        val defaults = Settings()
        val lastUrl = preferences[Keys.LastPageUrl]
        return Settings(
            searchEngine = SearchEngine.fromId(preferences[Keys.SearchEngine]),
            customTemplate = preferences[Keys.CustomTemplate] ?: defaults.customTemplate,
            searchSuggestions = preferences[Keys.SearchSuggestions] ?: defaults.searchSuggestions,
            blockAds = preferences[Keys.BlockAds] ?: defaults.blockAds,
            hideCookieBanners = preferences[Keys.HideCookieBanners] ?: defaults.hideCookieBanners,
            lastPage = lastUrl?.let { LastPage(it, preferences[Keys.LastPageTitle] ?: "") },
            controlsTipDone = preferences[Keys.ControlsTipDone] ?: defaults.controlsTipDone,
        )
    }

    private fun zoomKey(domain: String) = intPreferencesKey("zoom:${domain.lowercase()}")

    private object Keys {
        val SearchEngine = stringPreferencesKey("searchEngine")
        val CustomTemplate = stringPreferencesKey("customTemplate")
        val SearchSuggestions = booleanPreferencesKey("searchSuggestions")
        val BlockAds = booleanPreferencesKey("blockAds")
        val HideCookieBanners = booleanPreferencesKey("hideCookieBanners")
        val LastPageUrl = stringPreferencesKey("lastPageUrl")
        val LastPageTitle = stringPreferencesKey("lastPageTitle")
        val ControlsTipDone = booleanPreferencesKey("controlsTipDone")
    }

    companion object {
        /** The DataStore's name, so its file is datastore/settings.preferences_pb (SPEC 8.5). */
        const val NAME = "settings"
    }
}

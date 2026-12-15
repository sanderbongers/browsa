package rs.bonge.tvbrowser.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private fun TestScope.store() =
        SettingsStore(
            PreferenceDataStoreFactory.create(scope = backgroundScope) {
                folder.root.resolve("settings.preferences_pb")
            },
        )

    @Test
    fun startsWithTheDefaults() =
        runTest {
            assertEquals(Settings(), store().settings.first())
        }

    @Test
    fun keepsWhatIsSet() =
        runTest {
            val store = store()
            store.setSearchEngine(SearchEngine.Custom)
            store.setCustomTemplate("https://www.startpage.com/do/search?q=%s")
            store.setSearchSuggestions(true)
            store.setBlockAds(false)
            store.setLastPage(LastPage("https://nos.nl/", "NOS"))
            assertEquals(
                Settings(
                    searchEngine = SearchEngine.Custom,
                    customTemplate = "https://www.startpage.com/do/search?q=%s",
                    searchSuggestions = true,
                    blockAds = false,
                    hideCookieBanners = true,
                    lastPage = LastPage("https://nos.nl/", "NOS"),
                ),
                store.settings.first(),
            )
        }

    @Test
    fun keepsZoomPerSite() =
        runTest {
            val store = store()
            store.setZoom("NOS.nl", 125)
            assertEquals(125, store.zoom("nos.nl").first())
            assertNull(store.zoom("bnr.nl").first())
            store.setZoom("nos.nl", null)
            assertNull(store.zoom("nos.nl").first())
        }

    @Test
    fun anUnknownEngineFallsBackToTheDefault() {
        assertEquals(SearchEngine.DuckDuckGo, SearchEngine.fromId("bing"))
        assertEquals(SearchEngine.DuckDuckGo, SearchEngine.fromId(null))
    }
}

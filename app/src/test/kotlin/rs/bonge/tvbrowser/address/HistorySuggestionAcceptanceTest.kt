package rs.bonge.tvbrowser.address

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import rs.bonge.tvbrowser.ViewModelRule
import rs.bonge.tvbrowser.data.bookmarks.BookmarkDatabase
import rs.bonge.tvbrowser.data.history.HistoryDatabase
import rs.bonge.tvbrowser.data.settings.SettingsStore

class HistorySuggestionAcceptanceTest {
    @get:Rule val folder = TemporaryFolder()

    @get:Rule val models = ViewModelRule()

    private val bookmarks = Room.inMemoryDatabaseBuilder<BookmarkDatabase>().setDriver(BundledSQLiteDriver()).build()
    private val history = Room.inMemoryDatabaseBuilder<HistoryDatabase>().setDriver(BundledSQLiteDriver()).build()

    @After
    fun close() {
        models.stop()
        history.close()
        bookmarks.close()
    }

    @Test
    fun commonPrefixesCannotCrowdOutRealHistoryMatches() =
        runTest {
            val settings =
                SettingsStore(
                    PreferenceDataStoreFactory.create(scope = backgroundScope) {
                        folder.root.resolve("settings.preferences_pb")
                    },
                )
            val pinned = "https://home.invalid/"
            val match = "https://radio.invalid/"
            bookmarks.bookmarks().add(pinned, "Home", 1)
            history.history().recordVisit(match, "Harbour", 1)
            repeat(120) { history.history().recordVisit("https://www.radio.invalid/$it", "Radio $it", it + 2L) }

            val model =
                models.track(
                    AddressViewModel(bookmarks.bookmarks(), history.history(), settings) { emptyList() },
                )
            model.type("h")
            // The bookmark makes the result observable even if every history candidate was discarded.
            val rows = model.state.first { it.suggestions.isNotEmpty() }.suggestions
            assertEquals(listOf(pinned, match), rows.map { (it as Suggestion.Page).site.url })
        }
}

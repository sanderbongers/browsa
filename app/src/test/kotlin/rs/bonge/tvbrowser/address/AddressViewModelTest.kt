package rs.bonge.tvbrowser.address

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import rs.bonge.tvbrowser.ViewModelRule
import rs.bonge.tvbrowser.data.bookmarks.BookmarkDatabase
import rs.bonge.tvbrowser.data.history.HistoryDatabase
import rs.bonge.tvbrowser.data.settings.SearchEngine
import rs.bonge.tvbrowser.data.settings.SettingsStore
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AddressViewModelTest {
    @get:Rule val folder = TemporaryFolder()

    @get:Rule
    val models = ViewModelRule()

    private val bookmarkDatabase =
        Room.inMemoryDatabaseBuilder<BookmarkDatabase>().setDriver(BundledSQLiteDriver()).build()
    private val historyDatabase =
        Room.inMemoryDatabaseBuilder<HistoryDatabase>().setDriver(BundledSQLiteDriver()).build()
    private val bookmarks = bookmarkDatabase.bookmarks()
    private val history = historyDatabase.history()
    private val asked = mutableListOf<String>()

    @After
    fun close() {
        models.stop()
        bookmarkDatabase.close()
        historyDatabase.close()
    }

    private fun TestScope.settings() =
        SettingsStore(
            PreferenceDataStoreFactory.create(scope = backgroundScope) {
                folder.root.resolve("settings.preferences_pb")
            },
        )

    private fun TestScope.viewModel(
        settings: SettingsStore,
        answer: suspend (String) -> List<String> = { listOf("engine") },
    ): AddressViewModel {
        val model =
            models.track(
                AddressViewModel(bookmarks, history, settings) { url ->
                    asked += url
                    answer(url)
                },
            )
        backgroundScope.launch { model.state.collect {} }
        return model
    }

    private fun AddressState.rows() =
        suggestions.map {
            when (it) {
                is Suggestion.Page -> it.site.url
                is Suggestion.Search -> "? ${it.query}"
            }
        }

    private suspend fun AddressViewModel.shows(vararg rows: String) {
        state.first { it.rows() == rows.toList() }
    }

    @Test
    fun showsBookmarksThenHistoryThenTheEngine() =
        runTest {
            val settings = settings()
            settings.setSearchSuggestions(true)
            history.recordVisit("https://nos.nl/", "NOS", 1)
            history.recordVisit("https://nos.nl/sport", "Sport", 2)
            bookmarks.add("https://www.nporadio1.nl/", "Radio 1 van NOS", 1)
            bookmarks.add("https://nos.nl/", "NOS", 2)
            bookmarks.add("https://example.com/", "Example", 3)
            val model = viewModel(settings) { listOf("nos journaal", "nos journaal", "nos app") }
            model.type("nos")
            model.shows(
                "https://www.nporadio1.nl/",
                "https://nos.nl/",
                "https://nos.nl/sport",
                "? nos journaal",
                "? nos app",
            )
            assertEquals(listOf("https://duckduckgo.com/ac/?type=list&q=nos"), asked)
        }

    @Test
    fun searchingByTheVisitedTitleFindsARenamedBookmark() =
        runTest {
            val url = "https://radio.invalid/"
            history.recordVisit(url, "Weather forecast", 1)
            bookmarks.add(url, "Home", 1)
            bookmarks.add("https://news.invalid/", "Forecast news", 2)
            val model = viewModel(settings())
            model.type("forecast")
            val pages =
                model.state
                    .first { it.suggestions.isNotEmpty() }
                    .suggestions
                    .filterIsInstance<Suggestion.Page>()
            assertEquals(listOf("Forecast news", "Home"), pages.map { it.site.title })
            assertEquals(url, pages.last().site.url)
        }

    @Test
    fun showsAtMostSixRows() =
        runTest {
            repeat(8) { bookmarks.add("https://nos.nl/$it", "NOS $it", 1) }
            val model = viewModel(settings())
            model.type("nos")
            assertEquals(
                6,
                model.state
                    .first { it.suggestions.isNotEmpty() }
                    .suggestions.size,
            )
        }

    @Test
    fun theEngineGetsNothingWhileSuggestionsAreOff() =
        runTest {
            bookmarks.add("https://nos.nl/", "NOS", 1)
            val model = viewModel(settings())
            model.type("nos")
            model.shows("https://nos.nl/")
            testScheduler.advanceTimeBy(5_000)
            assertEquals(emptyList<String>(), asked)
        }

    @Test
    fun theEngineGetsNoAddresses() =
        runTest {
            val settings = settings()
            settings.setSearchSuggestions(true)
            bookmarks.add("https://nos.nl/geheim", "NOS", 1)
            val model = viewModel(settings)
            model.type("nos.nl/geheim")
            model.shows("https://nos.nl/geheim")
            testScheduler.advanceTimeBy(5_000)
            listOf("nos.n", "192.168.1.", "nas/fotos", "naam:geheim@nas", "www.").forEach {
                model.type(it)
                testScheduler.advanceTimeBy(5_000)
            }
            assertEquals(emptyList<String>(), asked)
            model.type("nos. nieuws")
            model.shows("? engine")
        }

    @Test
    fun aFailingEngineLeavesThePages() =
        runTest {
            val settings = settings()
            settings.setSearchSuggestions(true)
            bookmarks.add("https://nos.nl/", "NOS", 1)
            bookmarks.add("https://example.com/", "Example", 2)
            val model = viewModel(settings) { if ("nos" in it) throw IOException("offline") else listOf("exam") }
            model.type("nos")
            model.shows("https://nos.nl/")
            testScheduler.advanceTimeBy(5_000)
            // The failure did not end the suggestions.
            model.type("exa")
            model.shows("https://example.com/", "? exam")
        }

    @Test
    fun anOldAnswerStaysOnlyAsFarAsItFits() =
        runTest {
            val settings = settings()
            settings.setSearchSuggestions(true)
            val slow = CompletableDeferred<List<String>>()
            val model = viewModel(settings) { if (it.endsWith("=we")) listOf("weer", "webcam") else slow.await() }
            model.type("we")
            model.shows("? weer", "? webcam")
            model.type("wee")
            model.shows("? weer")
            slow.complete(listOf("weer morgen"))
            model.shows("? weer morgen")
            model.type("")
            model.shows()
        }

    @Test
    fun searchesWithTheChosenEngine() =
        runTest {
            val settings = settings()
            val model = viewModel(settings)
            assertEquals("https://duckduckgo.com/?q=caf%C3%A9%20%26%20bar", model.addressFor("café & bar"))
            settings.setSearchEngine(SearchEngine.Kagi)
            assertEquals("https://kagi.com/search?q=weer", model.addressFor(Suggestion.Search("weer")))
            settings.setSearchEngine(SearchEngine.Custom)
            assertEquals("https://duckduckgo.com/?q=weer", model.addressFor("weer"))
            settings.setCustomTemplate("javascript:alert('%s')")
            assertEquals("https://duckduckgo.com/?q=weer", model.addressFor("weer"))
            settings.setCustomTemplate("https://example.com/find/%s?hl=nl")
            assertEquals("https://example.com/find/weer%20nu?hl=nl", model.addressFor("weer nu"))
            assertEquals("https://nos.nl", model.addressFor("nos.nl"))
            assertEquals(null, model.addressFor("javascript:alert(1)"))
        }
}

package rs.bonge.tvbrowser.start

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import rs.bonge.tvbrowser.data.bookmarks.BookmarkDatabase
import rs.bonge.tvbrowser.data.settings.LastPage
import rs.bonge.tvbrowser.data.settings.SettingsStore

@OptIn(ExperimentalCoroutinesApi::class)
class StartViewModelTest {
    @get:Rule val folder = TemporaryFolder()

    private val database =
        Room
            .inMemoryDatabaseBuilder<BookmarkDatabase>()
            .setDriver(BundledSQLiteDriver())
            .build()
    private val dao = database.bookmarks()

    @Before
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun close() {
        Dispatchers.resetMain()
        database.close()
    }

    private fun TestScope.settings() =
        SettingsStore(
            PreferenceDataStoreFactory.create(scope = backgroundScope) {
                folder.root.resolve("settings.preferences_pb")
            },
        )

    @Test
    fun isLoadingUntilTheDataIsRead() =
        runTest {
            val viewModel = StartViewModel(dao, settings())
            assertEquals(StartState(loading = true), viewModel.state.value)
            assertEquals(StartState(), viewModel.state.first { !it.loading })
        }

    @Test
    fun showsBookmarksInOrderAndFollowsChanges() =
        runTest {
            dao.add("https://nos.nl/", "NOS", 1)
            val bnr = dao.add("https://www.bnr.nl/", "", 2)
            val viewModel = StartViewModel(dao, settings())
            val before = viewModel.state.first { !it.loading }
            assertEquals(listOf("NOS", "bnr.nl"), before.bookmarks.map { it.title })
            assertEquals(null, before.continueWith)
            dao.move(bnr, -1)
            val after = viewModel.state.first { it.bookmarks.firstOrNull()?.title == "bnr.nl" }
            assertEquals(listOf("https://www.bnr.nl/", "https://nos.nl/"), after.bookmarks.map { it.url })
        }

    @Test
    fun continuesWithTheLastPage() =
        runTest {
            val settings = settings()
            settings.setLastPage(LastPage("https://nos.nl/nieuws", "Nieuws"))
            val state = StartViewModel(dao, settings).state.first { !it.loading }
            assertEquals("https://nos.nl/nieuws", state.continueWith?.url)
            assertEquals("Nieuws", state.continueWith?.title)
        }

    @Test
    fun namesALastPageWithoutATitleAfterItsDomain() =
        runTest {
            val settings = settings()
            settings.setLastPage(LastPage("https://www.nos.nl/nieuws", ""))
            val state = StartViewModel(dao, settings).state.first { !it.loading }
            assertEquals("nos.nl", state.continueWith?.title)
        }
}

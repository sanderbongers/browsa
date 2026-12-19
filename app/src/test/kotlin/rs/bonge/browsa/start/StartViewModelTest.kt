package rs.bonge.browsa.start

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import rs.bonge.browsa.R
import rs.bonge.browsa.ViewModelRule
import rs.bonge.browsa.data.bookmarks.BookmarkDao
import rs.bonge.browsa.data.bookmarks.BookmarkDatabase
import rs.bonge.browsa.data.settings.LastPage
import rs.bonge.browsa.data.settings.SettingsStore

class StartViewModelTest {
    @get:Rule val folder = TemporaryFolder()

    @get:Rule
    val models = ViewModelRule()

    private val database =
        Room
            .inMemoryDatabaseBuilder<BookmarkDatabase>()
            .setDriver(BundledSQLiteDriver())
            .build()
    private val dao = database.bookmarks()

    @After
    fun close() {
        models.stop()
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
            val viewModel = models.track(StartViewModel(dao, settings()))
            assertEquals(StartState(loading = true), viewModel.state.value)
            assertEquals(StartState(voiceAvailable = false), viewModel.state.first { !it.loading })
        }

    @Test
    fun showsBookmarksInOrderAndFollowsChanges() =
        runTest {
            dao.add("https://nos.nl/", "NOS", 1)
            val bnr = dao.add("https://www.bnr.nl/", "", 2)
            val viewModel = models.track(StartViewModel(dao, settings()))
            val before = viewModel.state.first { !it.loading }
            assertEquals(listOf("NOS", "bnr.nl"), before.bookmarks.map { it.title })
            assertEquals(null, before.continueWith)
            dao.move(bnr, -1)
            val after = viewModel.state.first { it.bookmarks.firstOrNull()?.title == "bnr.nl" }
            assertEquals(listOf("https://www.bnr.nl/", "https://nos.nl/"), after.bookmarks.map { it.url })
        }

    @Test
    fun failedRemovalKeepsTheTileAndCanBeRetried() =
        runTest {
            val id = dao.add("https://nos.nl/", "NOS", 1)
            val retry = CompletableDeferred<Unit>()
            var failing = true
            val unreliable =
                object : BookmarkDao by dao {
                    override suspend fun remove(
                        id: Long,
                        expected: String?,
                    ): Boolean {
                        if (failing) error("Write refused")
                        retry.await()
                        return dao.remove(id, expected)
                    }
                }
            val model = models.track(StartViewModel(unreliable, settings()))
            val tile =
                model.state
                    .first { !it.loading }
                    .bookmarks
                    .single()
            model.remove(tile)
            model.notice.first { it == R.string.bookmark_failed }
            assertEquals("NOS", dao.get(id)?.title)
            failing = false
            val failures = model.failures.value
            val retryNumber = model.remove(tile)
            model.notice.first { it == null }
            assertEquals(failures, model.failures.value)
            assertTrue(model.state.value.completedWrite < retryNumber)
            assertEquals("NOS", dao.get(id)?.title)
            retry.complete(Unit)
            model.state.first { it.completedWrite == retryNumber && it.bookmarks.isEmpty() }
            assertEquals(null, dao.get(id))
            assertEquals(null, model.notice.value)
        }

    @Test
    fun failedRefreshKeepsTheLastGoodRowUntilRetry() =
        runTest {
            val id = dao.add("https://nos.nl/", "NOS", 1)
            var attempts = 0
            val unreliable =
                object : BookmarkDao by dao {
                    override fun observe() =
                        flow {
                            if (++attempts in 2..3) error("Read refused")
                            emit(dao.ordered())
                        }
                }
            val model = models.track(StartViewModel(unreliable, settings()))
            backgroundScope.launch { model.state.collect() }
            val tile =
                model.state
                    .first { !it.loading }
                    .bookmarks
                    .single()
            dao.rename(id, "News")
            val removal = model.remove(tile)
            val retained = model.state.first { it.completedWrite == removal }
            assertEquals(R.string.bookmark_read_failed, model.notice.value)
            assertEquals(3, attempts)
            assertEquals("NOS", retained.bookmarks.single().title)
            model.retryRead()
            model.state.first { it.bookmarks.singleOrNull()?.title == "News" }
            assertEquals(4, attempts)
            assertEquals(null, model.notice.value)
        }

    @Test
    fun coldReadFailureAndCommittedRemovalDoNotOfferStaleTiles() =
        runTest {
            val id = dao.add("https://nos.nl/", "NOS", 1)
            dao.add("https://bnr.nl/", "BNR", 2)
            var refuse = true
            val unreliable =
                object : BookmarkDao by dao {
                    override fun observe() =
                        flow {
                            if (refuse) error("Read refused")
                            emit(dao.ordered())
                        }
                }
            val model = models.track(StartViewModel(unreliable, settings()))
            backgroundScope.launch { model.state.collect() }
            model.notice.first { it == R.string.bookmark_read_failed }
            assertTrue(model.state.value.loading)
            refuse = false
            model.retryRead()
            val tile =
                model.state
                    .first { !it.loading }
                    .bookmarks
                    .first()
            assertEquals(null, model.notice.value)
            refuse = true
            val removal = model.remove(tile)
            val unavailable = model.state.first { it.completedWrite == removal }
            assertEquals(null, dao.get(id))
            assertTrue(unavailable.loading)
            assertTrue(unavailable.bookmarks.isEmpty())
            val rejected = model.remove(tile)
            val stillUnavailable = model.state.first { it.completedWrite == rejected }
            assertTrue(stillUnavailable.loading)
            assertTrue(stillUnavailable.bookmarks.isEmpty())
            refuse = false
            model.retryRead()
            assertEquals(
                "BNR",
                model.state
                    .first { !it.loading }
                    .bookmarks
                    .single()
                    .title,
            )
            assertEquals(null, model.notice.value)
        }

    @Test
    fun continuesWithTheLastPage() =
        runTest {
            val settings = settings()
            settings.setLastPage(LastPage("https://nos.nl/nieuws", "Nieuws"))
            val state = models.track(StartViewModel(dao, settings)).state.first { !it.loading }
            assertEquals("https://nos.nl/nieuws", state.continueWith?.url)
            assertEquals("Nieuws", state.continueWith?.title)
        }

    @Test
    fun namesALastPageWithoutATitleAfterItsDomain() =
        runTest {
            val settings = settings()
            settings.setLastPage(LastPage("https://www.nos.nl/nieuws", ""))
            val state = models.track(StartViewModel(dao, settings)).state.first { !it.loading }
            assertEquals("nos.nl", state.continueWith?.title)
        }
}

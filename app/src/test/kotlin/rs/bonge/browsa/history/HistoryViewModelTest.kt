package rs.bonge.browsa.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import rs.bonge.browsa.R
import rs.bonge.browsa.ViewModelRule
import rs.bonge.browsa.data.history.HistoryDao
import rs.bonge.browsa.data.history.HistoryDatabase
import rs.bonge.browsa.data.history.HistoryEntry

class HistoryViewModelTest {
    @get:Rule val models = ViewModelRule()
    private val db = Room.inMemoryDatabaseBuilder<HistoryDatabase>().setDriver(BundledSQLiteDriver()).build()
    private val dao = db.history()
    private val site = "https://radio.invalid/"

    @After
    fun close() {
        models.stop()
        db.close()
    }

    @Test
    fun sameUrlRevisitedAfterTheQuestionPreservesBothRows() =
        runTest {
            val model = models.track(HistoryViewModel(dao, SavedStateHandle()))
            dao.recordVisit(site, "Radio", 1)
            dao.recordVisit("https://news.invalid/", "News", 2)
            val before = dao.ordered()
            dao.recordVisit(site, "Radio", 1)
            val updated = dao.ordered()
            assertEquals(2, updated.last().visitCount)
            model.remove(before.last())
            assertEquals(R.string.history_changed, model.error.value)
            assertEquals(updated, dao.ordered())
            model.clear(before) {}
            assertEquals(updated, dao.ordered())
            model.clear(updated) {}
            assertNull(model.error.value)
            assertTrue(dao.ordered().isEmpty())
        }

    @Test
    fun failedDeletionLeavesHistoryAvailableForRetry() =
        runTest {
            var refuse = true
            val unreliable =
                object : HistoryDao by dao {
                    override suspend fun clearIfUnchanged(expected: List<HistoryEntry>): Boolean {
                        if (refuse) error("Disk full")
                        return dao.clearIfUnchanged(expected)
                    }
                }
            val model = models.track(HistoryViewModel(unreliable, SavedStateHandle()))
            dao.recordVisit(site, "Radio", 1)
            val before = model.rows.first().entries
            assertEquals(site, before.single().url)
            model.clear(before) {}
            assertEquals(R.string.history_delete_failed, model.error.value)
            assertEquals(before, model.rows.first().entries)
            refuse = false
            model.clear(before) {}
            assertNull(model.error.value)
            assertTrue(dao.ordered().isEmpty())
        }

    @Test
    fun iconsAreForgottenOnlyAfterHistoryIsClearedAndAFailureIsReported() =
        runTest {
            val model = models.track(HistoryViewModel(dao, SavedStateHandle()))
            dao.recordVisit(site, "Radio", 1)
            val before = dao.ordered()
            dao.recordVisit(site, "Radio", 2)
            var rowsLeft: Int? = null
            model.clear(before) { rowsLeft = dao.ordered().size }
            assertNull(rowsLeft)
            model.clear(dao.ordered()) { rowsLeft = dao.ordered().size }
            assertEquals(0, rowsLeft)
            assertNull(model.error.value)

            dao.recordVisit(site, "Radio", 3)
            model.clearAll { error("Bookmarks unreadable") }
            assertEquals(R.string.icons_delete_failed, model.error.value)
            assertTrue(dao.ordered().isEmpty())
        }

    @Test
    fun aLateTitleCanUpdateButCannotRecreateAClearedVisit() =
        runTest {
            val model = models.track(HistoryViewModel(dao, SavedStateHandle()))
            model.visit(site, "")
            model.title(site, "Radio")
            val rows = dao.observe().first { it.singleOrNull()?.title == "Radio" }
            assertEquals(1, rows.single().visitCount)
            model.clear(rows) {}
            model.title(site, "Late")
            model.visit("https://other.invalid/", "Other")
            val current = dao.observe().first { it.any { row -> row.title == "Other" } }
            assertEquals("Other", current.single().title)
            assertTrue(dao.suggest("Late", 6).isEmpty())
        }

    @Test
    fun cancellingClearAfterDeletionCannotRestoreAnUnseenVisit() =
        runTest {
            val deleted = CompletableDeferred<Boolean>()
            val release = CompletableDeferred<Unit>()
            val paused =
                object : HistoryDao by dao {
                    override suspend fun clearIfUnchanged(expected: List<HistoryEntry>): Boolean {
                        val cleared = dao.clearIfUnchanged(expected)
                        deleted.complete(cleared)
                        release.await()
                        return cleared
                    }
                }
            val model = models.track(HistoryViewModel(paused, SavedStateHandle()))
            val pending = "https://unseen.invalid/"
            dao.recordVisit("https://earlier.invalid/", "Earlier", 1)
            val before = dao.ordered()
            model.newVisit(pending)
            val caller = launch { model.clear(before) {} }
            try {
                assertTrue(deleted.await())
                assertTrue(dao.ordered().isEmpty())
                caller.cancel()
            } finally {
                release.complete(Unit)
            }
            caller.join()
            // The Activity's caller is gone; the retained view model receives the reveal.
            model.pageShown(pending, "Unseen")
            model.viewModelScope.coroutineContext.job.children
                .toList()
                .joinAll()
            assertTrue(dao.ordered().isEmpty())
        }
}

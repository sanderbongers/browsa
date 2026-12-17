package rs.bonge.tvbrowser.data.bookmarks

import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookmarkDaoTest {
    private val database =
        Room
            .inMemoryDatabaseBuilder<BookmarkDatabase>()
            .setDriver(BundledSQLiteDriver())
            .build()
    private val dao = database.bookmarks()

    @After
    fun close() = database.close()

    private suspend fun titles() = dao.observe().first().map { it.title }

    private suspend fun positions() = dao.observe().first().map { it.position }

    @Test
    fun addsAfterTheLast() =
        runTest {
            dao.add("https://nos.nl/", "NOS", 1)
            dao.add("https://bnr.nl/", "BNR", 2)
            dao.add("https://dumpert.nl/", "Dumpert", 3)
            assertEquals(listOf("NOS", "BNR", "Dumpert"), titles())
            assertEquals(listOf(0, 1, 2), positions())
        }

    @Test
    fun addingAKnownAddressKeepsTheBookmark() =
        runTest {
            val first = dao.add("https://nos.nl/", "NOS", 1)
            val again = dao.add("https://nos.nl/", "NOS Nieuws", 2)
            assertEquals(first, again)
            assertEquals(listOf("NOS"), titles())
        }

    @Test
    fun removingClosesTheGap() =
        runTest {
            dao.add("https://nos.nl/", "NOS", 1)
            val middle = dao.add("https://bnr.nl/", "BNR", 2)
            dao.add("https://dumpert.nl/", "Dumpert", 3)
            dao.remove(middle)
            assertEquals(listOf("NOS", "Dumpert"), titles())
            assertEquals(listOf(0, 1), positions())
            // The next bookmark goes after the last, not into a hole.
            dao.add("https://wikipedia.org/", "Wikipedia", 4)
            assertEquals(listOf(0, 1, 2), positions())
        }

    @Test
    fun movesOnePlaceAndStopsAtTheEnds() =
        runTest {
            val nos = dao.add("https://nos.nl/", "NOS", 1)
            dao.add("https://bnr.nl/", "BNR", 2)
            val dumpert = dao.add("https://dumpert.nl/", "Dumpert", 3)
            assertTrue(dao.move(nos, 1))
            assertEquals(listOf("BNR", "NOS", "Dumpert"), titles())
            assertTrue(dao.move(dumpert, -1))
            assertEquals(listOf("BNR", "Dumpert", "NOS"), titles())
            assertFalse(dao.move(nos, 1))
            assertEquals(listOf("BNR", "Dumpert", "NOS"), titles())
            assertEquals(listOf(0, 1, 2), positions())
        }

    private suspend fun BookmarkDao.ids() = ordered().map { it.id }

    @Test
    fun dropHandlesGapsWithoutMovingUnrelatedTiles() =
        runTest {
            val ids = (1..3).map { dao.add("https://test.invalid/$it", "Site $it", it.toLong()) }
            ids.forEachIndexed { index, id -> dao.setPosition(id, index + 3) }
            assertFalse(dao.drop(ids, 1, 3))
            assertTrue(dao.drop(ids, 1, 2))
            assertEquals(listOf(ids[0], ids[2], ids[1]), dao.ids())
            assertEquals(listOf(0, 1, 2), positions())
        }

    @Test
    fun anExistingBookmarkSurvivesDuplicateAddAndStaleRemoval() =
        runTest {
            val url = "https://test.invalid/"
            val first = dao.addOnce(url, "Original", 1)
            assertTrue(first.inserted)
            val repeat = dao.addOnce(url, "Other", 2)
            assertFalse(repeat.inserted)
            assertEquals(first.id, repeat.id)
            assertFalse(dao.remove(first.id, "Other"))
            assertEquals(listOf("Original"), titles())
        }

    @Test
    fun dropAcrossSeveralTilesRejectsStaleOrder() =
        runTest {
            val ids = (1..4).map { dao.add("https://test.invalid/$it", "Site $it", it.toLong()) }
            assertTrue(dao.drop(ids, 0, 3))
            val moved = ids.drop(1) + ids.first()
            assertEquals(moved, dao.ids())
            assertEquals(listOf(0, 1, 2, 3), positions())
            assertFalse(dao.drop(ids, 1, 0))
            assertEquals(moved, dao.ids())
            assertTrue(dao.drop(moved, 3, 0))
            assertEquals(ids, dao.ids())
        }

    @Test
    fun failedDropRollsBackEarlierWrites() =
        runTest {
            val ids = (1..3).map { dao.add("https://test.invalid/$it", "Site $it", it.toLong()) }
            database.useWriterConnection { connection ->
                val trigger = """
                    CREATE TRIGGER reject_second BEFORE UPDATE OF position ON bookmarks
                    WHEN old.position = 1 AND (SELECT position FROM bookmarks WHERE title = 'Site 1') = 2
                    BEGIN SELECT RAISE(ABORT, 'second write refused'); END
                """
                connection.usePrepared(trigger) { it.step() }
            }
            val failure = runCatching { dao.drop(ids, 0, 2) }.exceptionOrNull()
            assertTrue(failure.toString(), failure is android.database.SQLException)
            assertEquals(ids, dao.ids())
            assertEquals(listOf(0, 1, 2), positions())
            database.useWriterConnection { connection ->
                connection.usePrepared("DROP TRIGGER reject_second") { it.step() }
            }
            assertTrue(dao.drop(ids, 0, 2))
            assertEquals(ids.drop(1) + ids.first(), dao.ids())
        }

    @Test
    fun renames() =
        runTest {
            val id = dao.add("https://nos.nl/", "NOS", 1)
            dao.rename(id, "Nieuws")
            assertEquals(listOf("Nieuws"), titles())
        }
}

package rs.bonge.tvbrowser.data.bookmarks

import androidx.room3.Room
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

    @Test
    fun renames() =
        runTest {
            val id = dao.add("https://nos.nl/", "NOS", 1)
            dao.rename(id, "Nieuws")
            assertEquals(listOf("Nieuws"), titles())
        }
}

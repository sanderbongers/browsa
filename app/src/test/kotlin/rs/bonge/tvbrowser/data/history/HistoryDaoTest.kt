package rs.bonge.tvbrowser.data.history

import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.temporal.ChronoUnit

class HistoryDaoTest {
    private val database =
        Room
            .inMemoryDatabaseBuilder<HistoryDatabase>()
            .setDriver(BundledSQLiteDriver())
            .build()
    private val dao = database.history()

    @After
    fun close() = database.close()

    private suspend fun suggest(typed: String) = dao.suggest(typed, 6).map { it.title }

    /** Rows in the full-text index that match [typed], whether or not history still has them. */
    private suspend fun indexed(typed: String): Long =
        database.useReaderConnection { connection ->
            connection.usePrepared("SELECT count(*) FROM history_fts WHERE history_fts MATCH ?") {
                it.bindText(1, ftsQuery(typed)!!)
                it.step()
                it.getLong(0)
            }
        }

    @Test
    fun aRepeatVisitUpdatesTheRow() =
        runTest {
            dao.recordVisit("https://nos.nl/", "NOS", 1)
            dao.recordVisit("https://bnr.nl/", "BNR", 2)
            dao.recordVisit("https://nos.nl/", "NOS Nieuws", 3)
            val entries = dao.observe().first()
            assertEquals(listOf("NOS Nieuws", "BNR"), entries.map { it.title })
            assertEquals(listOf(2, 1), entries.map { it.visitCount })
            assertEquals(3L, entries.first().visitedAt)
        }

    @Test
    fun deletesWhatIsPastRetention() =
        runTest {
            val now = Instant.parse("2026-12-15T12:00:00Z")
            dao.recordVisit("https://old.example/", "Old", now.minus(91, ChronoUnit.DAYS).toEpochMilli())
            dao.recordVisit("https://recent.example/", "Recent", now.minus(89, ChronoUnit.DAYS).toEpochMilli())
            assertEquals(1, dao.deleteVisitedBefore(historyCutoff(now)))
            assertEquals(listOf("Recent"), dao.observe().first().map { it.title })
            assertEquals(0L, indexed("old"))
            assertEquals(1L, indexed("recent"))
        }

    @Test
    fun removesAndClears() =
        runTest {
            dao.recordVisit("https://nos.nl/", "NOS", 1)
            dao.recordVisit("https://bnr.nl/", "BNR", 2)
            dao.remove(
                dao
                    .observe()
                    .first()
                    .first { it.title == "NOS" }
                    .id,
            )
            assertEquals(listOf("BNR"), dao.observe().first().map { it.title })
            assertEquals(0L, indexed("nos"))
            dao.clear()
            assertEquals(emptyList<HistoryEntry>(), dao.observe().first())
            assertEquals(0L, indexed("bnr"))
        }

    @Test
    fun suggestsByWordStartsAndAddressParts() =
        runTest {
            dao.recordVisit("https://nos.nl/nieuws", "NOS Nieuws", 1)
            dao.recordVisit("https://www.bnr.nl/podcast/zakendoen", "Zakendoen | BNR Nieuwsradio", 2)
            dao.recordVisit("https://www.dumpert.nl/", "Dumpert", 3)
            dao.recordVisit("https://www.dumpert.nl/", "Dumpert", 4)
            // Word starts in the title, in any order.
            assertEquals(listOf("NOS Nieuws", "Zakendoen | BNR Nieuwsradio"), suggest("nieuws").sorted())
            assertEquals(listOf("Zakendoen | BNR Nieuwsradio"), suggest("bnr zak"))
            // Part of an address, not at a word start.
            assertEquals(listOf("Zakendoen | BNR Nieuwsradio"), suggest("cast/zak"))
            // Most visited first.
            assertEquals("Dumpert", suggest("nl").first())
            // Typed FTS syntax is text, not an operator.
            assertEquals(emptyList<String>(), suggest("nos OR \"dumpert"))
            assertEquals(emptyList<String>(), suggest("100%"))
            // Without words only the address is searched, still with LIKE's wildcards taken as text.
            assertEquals(listOf("Dumpert", "Zakendoen | BNR Nieuwsradio", "NOS Nieuws"), suggest("://"))
            assertEquals(emptyList<String>(), suggest("_"))
            assertEquals(emptyList<String>(), suggest("%"))
            assertEquals(emptyList<String>(), suggest("  "))
        }

    @Test
    fun searchFollowsRenamedTitles() =
        runTest {
            dao.recordVisit("https://example.com/", "Old title", 1)
            dao.recordVisit("https://example.com/", "Weather forecast", 2)
            assertEquals(listOf("Weather forecast"), suggest("weath"))
            assertEquals(emptyList<String>(), suggest("old"))
            assertEquals(0L, indexed("old"))
        }
}

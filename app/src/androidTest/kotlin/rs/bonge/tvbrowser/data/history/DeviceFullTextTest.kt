package rs.bonge.tvbrowser.data.history

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Checks history's full-text search on the device's own SQLite, which the app uses through [AndroidSQLiteDriver]. The
 * host tests use a bundled SQLite, which has more modules: the Chromecast's SQLite 3.39.6 has no FTS5 (SPEC 8.2).
 */
@RunWith(AndroidJUnit4::class)
class DeviceFullTextTest {
    @Test
    fun historySuggestionsWorkOnTheDevice() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val database =
                Room
                    .inMemoryDatabaseBuilder(context, HistoryDatabase::class.java)
                    .setDriver(AndroidSQLiteDriver())
                    .build()
            try {
                val dao = database.history()
                dao.recordVisit("https://www.bnr.nl/podcast/zakendoen", "Zakendoen | BNR Nieuwsradio", 1)
                dao.recordVisit("https://example.com/", "Café Überlingen", 2)

                suspend fun suggest(typed: String) = dao.suggest(typed, 6).map { it.title }
                assertEquals(listOf("Zakendoen | BNR Nieuwsradio"), suggest("bnr zak"))
                // unicode61 folds case and accents, so a TV keyboard's plain letters find them.
                assertEquals(listOf("Café Überlingen"), suggest("cafe uber"))
                assertEquals(listOf("Café Überlingen", "Zakendoen | BNR Nieuwsradio"), suggest("://"))
                // Room's triggers keep the index in step on the device too.
                dao.recordVisit("https://example.com/", "Weather", 3)
                assertEquals(emptyList<String>(), suggest("cafe"))
                dao.remove(
                    dao
                        .observe()
                        .first()
                        .first { it.title == "Weather" }
                        .id,
                )
                dao.clear()
                assertEquals(emptyList<String>(), suggest("bnr"))
            } finally {
                database.close()
            }
        }
}

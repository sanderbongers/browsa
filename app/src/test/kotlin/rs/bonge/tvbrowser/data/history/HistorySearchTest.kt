package rs.bonge.tvbrowser.data.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class HistorySearchTest {
    @Test
    fun quotesEveryWordAsAPrefix() {
        assertEquals("\"nos*\" \"nie*\"", ftsQuery("nos nie"))
        assertEquals("\"bnr*\" \"nl*\"", ftsQuery("bnr.nl"))
        assertEquals("\"weer*\" \"amsterdam*\"", ftsQuery("  weer, \"amsterdam\" "))
        assertNull(ftsQuery(" .:/ "))
    }

    @Test
    fun escapesLikeWildcards() {
        assertEquals("%100\\%%", likePattern("100%"))
        assertEquals("%a\\_b%", likePattern(" a_b "))
        assertEquals("%c:\\\\x%", likePattern("c:\\x"))
    }

    @Test
    fun groupsByDayInTheZone() {
        val zone = ZoneId.of("Europe/Amsterdam")

        fun at(text: String) = ZonedDateTime.parse(text).toInstant().toEpochMilli()
        val entries =
            listOf(
                HistoryEntry(1, "a", "A", at("2026-12-15T00:30+01:00[Europe/Amsterdam]")),
                HistoryEntry(2, "b", "B", at("2026-12-14T23:30+01:00[Europe/Amsterdam]")),
                HistoryEntry(3, "c", "C", at("2026-12-14T08:00+01:00[Europe/Amsterdam]")),
            )
        val days = groupByDay(entries, zone)
        assertEquals(listOf(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 14)), days.map { it.date })
        assertEquals(listOf("B", "C"), days[1].entries.map { it.title })
    }
}

package rs.bonge.tvbrowser.data.history

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** History is kept for 90 days (SPEC S12). */
const val HISTORY_RETENTION_DAYS = 90L

/** The time before which history is deleted, for [HistoryDao.deleteVisitedBefore] when the app starts. */
fun historyCutoff(now: Instant): Long = now.minus(HISTORY_RETENTION_DAYS, ChronoUnit.DAYS).toEpochMilli()

/** One day of history, newest first, for the History screen (SPEC 5.7). */
data class HistoryDayEntries(
    val date: LocalDate,
    val entries: List<HistoryEntry>,
)

/** Splits history, ordered newest first, into days in [zone], keeping the order. */
fun groupByDay(
    entries: List<HistoryEntry>,
    zone: ZoneId,
): List<HistoryDayEntries> =
    entries
        .groupBy { Instant.ofEpochMilli(it.visitedAt).atZone(zone).toLocalDate() }
        .map { (date, dayEntries) -> HistoryDayEntries(date, dayEntries) }

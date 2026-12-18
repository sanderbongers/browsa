package rs.bonge.tvbrowser.data.history

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    /** History, the most recent visit first. */
    @Query("SELECT * FROM history ORDER BY visitedAt DESC, id DESC")
    fun observe(): Flow<List<HistoryEntry>>

    @Query("SELECT * FROM history ORDER BY visitedAt DESC, id DESC")
    suspend fun ordered(): List<HistoryEntry>

    @Transaction
    suspend fun clearIfUnchanged(expected: List<HistoryEntry>): Boolean {
        if (expected.isEmpty() || ordered() != expected) return false
        clear()
        return true
    }

    @Query(
        """
        DELETE FROM history
        WHERE id = :id AND url = :url AND title = :title AND visitedAt = :visitedAt AND visitCount = :count
        """,
    )
    suspend fun removeVisit(
        id: Long,
        url: String,
        title: String,
        visitedAt: Long,
        count: Int,
    ): Int

    @Query("UPDATE history SET title = :title WHERE url = :url AND visitedAt = :visitedAt AND title != :title")
    suspend fun updateTitle(
        url: String,
        visitedAt: Long,
        title: String,
    )

    /** Records a visit: a new row for a new address, otherwise the title, time and count of the existing one. */
    @Transaction
    suspend fun recordVisit(
        url: String,
        title: String,
        visitedAt: Long,
    ) {
        if (updateVisit(url, title, visitedAt) ==
            0
        ) {
            insert(HistoryEntry(url = url, title = title, visitedAt = visitedAt))
        }
    }

    /**
     * Pages for the address overlay's suggestions: those whose title or address has words starting with every typed
     * word, or whose address contains what was typed. Most visited first. Nothing for blank input.
     */
    @Transaction
    suspend fun suggest(
        typed: String,
        limit: Int,
        excluded: Set<String> = emptySet(),
    ): List<HistoryEntry> {
        if (typed.isBlank() || limit <= 0) return emptyList()
        val like = likePattern(typed)
        val match = ftsQuery(typed)
        val results = mutableListOf<HistoryEntry>()
        var offset = 0
        // The index also matches scheme and www prefixes. Apply the limit only to visible matches.
        do {
            val batch = if (match == null) suggestByAddress(like, offset) else suggestMatching(match, like, offset)
            for (row in batch) {
                if (row.url in excluded || !matchesTyped(typed, row.title, row.url)) continue
                results.add(row)
                if (results.size == limit) return results
            }
            offset += batch.size
        } while (batch.size == BATCH_SIZE)
        return results
    }

    /** See [suggest]: [match] is an [ftsQuery] and [like] a [likePattern]. */
    @Query(
        """
        SELECT * FROM history
        WHERE id IN (SELECT rowid FROM history_fts WHERE history_fts MATCH :match) OR url LIKE :like ESCAPE '\'
        ORDER BY visitCount DESC, visitedAt DESC, id DESC
        LIMIT $BATCH_SIZE OFFSET :offset
        """,
    )
    suspend fun suggestMatching(
        match: String,
        like: String,
        offset: Int,
    ): List<HistoryEntry>

    @Query(
        """
        SELECT * FROM history WHERE url LIKE :like ESCAPE '\'
        ORDER BY visitCount DESC, visitedAt DESC, id DESC
        LIMIT $BATCH_SIZE OFFSET :offset
        """,
    )
    suspend fun suggestByAddress(
        like: String,
        offset: Int,
    ): List<HistoryEntry>

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun remove(id: Long)

    @Query("DELETE FROM history")
    suspend fun clear()

    /** Deletes what was last visited before [cutoff] and returns how many rows went. */
    @Query("DELETE FROM history WHERE visitedAt < :cutoff")
    suspend fun deleteVisitedBefore(cutoff: Long): Int

    @Query("UPDATE history SET title = :title, visitedAt = :visitedAt, visitCount = visitCount + 1 WHERE url = :url")
    suspend fun updateVisit(
        url: String,
        title: String,
        visitedAt: Long,
    ): Int

    @Insert
    suspend fun insert(entry: HistoryEntry): Long
}

private const val BATCH_SIZE = 100

package rs.bonge.tvbrowser.data.history

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    /** History, the most recent visit first. */
    @Query("SELECT * FROM history ORDER BY visitedAt DESC")
    fun observe(): Flow<List<HistoryEntry>>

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
    suspend fun suggest(
        typed: String,
        limit: Int,
    ): List<HistoryEntry> {
        if (typed.isBlank()) return emptyList()
        val like = likePattern(typed)
        // Input without words, such as "://", has nothing to match in the full-text index.
        val match = ftsQuery(typed) ?: return suggestByAddress(like, limit)
        return suggestMatching(match, like, limit)
    }

    /** See [suggest]: [match] is an [ftsQuery] and [like] a [likePattern]. */
    @Query(
        """
        SELECT * FROM history
        WHERE id IN (SELECT rowid FROM history_fts WHERE history_fts MATCH :match) OR url LIKE :like ESCAPE '\'
        ORDER BY visitCount DESC, visitedAt DESC
        LIMIT :limit
        """,
    )
    suspend fun suggestMatching(
        match: String,
        like: String,
        limit: Int,
    ): List<HistoryEntry>

    @Query(
        """
        SELECT * FROM history WHERE url LIKE :like ESCAPE '\'
        ORDER BY visitCount DESC, visitedAt DESC
        LIMIT :limit
        """,
    )
    suspend fun suggestByAddress(
        like: String,
        limit: Int,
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

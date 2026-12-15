package rs.bonge.tvbrowser.data.bookmarks

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY position")
    fun observe(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks WHERE url = :url")
    suspend fun find(url: String): Bookmark?

    @Query("SELECT * FROM bookmarks WHERE id = :id")
    suspend fun get(id: Long): Bookmark?

    /** Adds a bookmark after the last one, or returns the existing one's id when [url] is already bookmarked. */
    @Transaction
    suspend fun add(
        url: String,
        title: String,
        createdAt: Long,
    ): Long =
        find(url)?.id ?: insert(Bookmark(url = url, title = title, position = nextPosition(), createdAt = createdAt))

    @Query("UPDATE bookmarks SET title = :title WHERE id = :id")
    suspend fun rename(
        id: Long,
        title: String,
    )

    @Query("UPDATE bookmarks SET iconFile = :iconFile WHERE id = :id")
    suspend fun setIcon(
        id: Long,
        iconFile: String?,
    )

    /** Removes a bookmark and closes the gap, so positions stay 0 to n - 1. */
    @Transaction
    suspend fun remove(id: Long) {
        val bookmark = get(id) ?: return
        delete(id)
        closeGap(bookmark.position)
    }

    /**
     * Moves a bookmark one place left ([step] -1) or right (1) by swapping it with its neighbour. Returns whether it
     * moved: a bookmark at either end stays.
     */
    @Transaction
    suspend fun move(
        id: Long,
        step: Int,
    ): Boolean {
        require(step == -1 || step == 1) { "A bookmark moves one place at a time" }
        val bookmark = get(id) ?: return false
        val neighbour = atPosition(bookmark.position + step) ?: return false
        setPosition(neighbour.id, bookmark.position)
        setPosition(bookmark.id, neighbour.position)
        return true
    }

    @Insert
    suspend fun insert(bookmark: Bookmark): Long

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM bookmarks")
    suspend fun nextPosition(): Int

    @Query("SELECT * FROM bookmarks WHERE position = :position")
    suspend fun atPosition(position: Int): Bookmark?

    @Query("UPDATE bookmarks SET position = :position WHERE id = :id")
    suspend fun setPosition(
        id: Long,
        position: Int,
    )

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE bookmarks SET position = position - 1 WHERE position > :position")
    suspend fun closeGap(position: Int)
}

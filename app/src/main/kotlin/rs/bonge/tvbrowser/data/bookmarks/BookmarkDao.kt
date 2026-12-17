package rs.bonge.tvbrowser.data.bookmarks

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY position, id")
    fun observe(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks WHERE url = :url")
    suspend fun find(url: String): Bookmark?

    @Query("SELECT * FROM bookmarks WHERE id = :id")
    suspend fun get(id: Long): Bookmark?

    /** Adds a bookmark after the last one, or returns the existing one's id when [url] is already bookmarked. */
    suspend fun add(
        url: String,
        title: String,
        createdAt: Long,
    ): Long = addOnce(url, title, createdAt).id

    data class Addition(
        val id: Long,
        val inserted: Boolean,
    )

    @Transaction
    suspend fun addOnce(
        url: String,
        title: String,
        createdAt: Long,
    ): Addition {
        find(url)?.let { return Addition(it.id, false) }
        val id = insert(Bookmark(url = url, title = title, position = nextPosition(), createdAt = createdAt))
        return Addition(id, true)
    }

    @Query("UPDATE bookmarks SET title = :title WHERE id = :id AND (:expected IS NULL OR title = :expected)")
    suspend fun rename(
        id: Long,
        title: String,
        expected: String? = null,
    ): Int

    @Query("UPDATE bookmarks SET iconFile = :iconFile WHERE id = :id")
    suspend fun setIcon(
        id: Long,
        iconFile: String?,
    )

    /** Removes a bookmark and closes the gap, so positions stay 0 to n - 1. */
    @Transaction
    suspend fun remove(
        id: Long,
        expected: String? = null,
    ): Boolean {
        val bookmark = get(id) ?: return false
        if (expected != null && bookmark.title != expected) return false
        delete(id)
        closeGap(bookmark.position)
        return true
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

    @Query("SELECT * FROM bookmarks ORDER BY position, id")
    suspend fun ordered(): List<Bookmark>

    /** Commit a preview only if the underlying row is still the one the user moved. */
    @Transaction
    suspend fun drop(
        original: List<Long>,
        from: Int,
        to: Int,
    ): Boolean {
        val current = ordered()
        if (from !in original.indices || to !in original.indices || current.map { it.id } != original) return false
        for ((index, bookmark) in current.withIndex()) {
            val position =
                when {
                    index !in minOf(from, to)..maxOf(from, to) -> index
                    index == from -> to
                    from < to -> index - 1
                    else -> index + 1
                }
            if (bookmark.position != position) setPosition(bookmark.id, position)
        }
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

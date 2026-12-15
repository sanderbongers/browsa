package rs.bonge.tvbrowser.data.bookmarks

import androidx.room3.Database
import androidx.room3.RoomDatabase

/**
 * Bookmarks, in a file of their own: Android's backup copies whole files, and bookmarks are backed up while history is
 * not (SPEC 8.5).
 */
@Database(entities = [Bookmark::class], version = 1)
abstract class BookmarkDatabase : RoomDatabase() {
    abstract fun bookmarks(): BookmarkDao

    companion object {
        const val FILE = "bookmarks.db"
    }
}

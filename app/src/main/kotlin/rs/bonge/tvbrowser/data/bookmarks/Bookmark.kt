package rs.bonge.tvbrowser.data.bookmarks

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/** A bookmark on the start screen (SPEC 8.1). Tiles are shown in [position] order, from 0. */
@Entity(tableName = "bookmarks", indices = [Index("url", unique = true), Index("position")])
data class Bookmark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    /** The site icon's file name in the app's icon folder, once fetched (SPEC 8.3). */
    val iconFile: String? = null,
    val position: Int,
    /** Milliseconds since the epoch. */
    val createdAt: Long,
)

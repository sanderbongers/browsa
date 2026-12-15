package rs.bonge.tvbrowser.data.history

import androidx.room3.Entity
import androidx.room3.Fts4
import androidx.room3.FtsOptions
import androidx.room3.Index
import androidx.room3.PrimaryKey

/** A page in history (SPEC 8.2): one row per address, updated on every visit. */
@Entity(tableName = "history", indices = [Index("url", unique = true), Index("visitedAt")])
data class HistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    /** The last visit, in milliseconds since the epoch. */
    val visitedAt: Long,
    val visitCount: Int = 1,
)

/**
 * The full-text index over history's titles and addresses, kept in step with [HistoryEntry] by Room's triggers. FTS4,
 * because the Chromecast's SQLite (3.39.6) has no FTS5 (SPEC 8.2). The unicode61 tokenizer folds case and accents
 * beyond ASCII.
 */
@Fts4(contentEntity = HistoryEntry::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "history_fts")
data class HistoryText(
    val title: String,
    val url: String,
)

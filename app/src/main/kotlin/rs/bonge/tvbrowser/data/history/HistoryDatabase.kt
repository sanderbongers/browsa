package rs.bonge.tvbrowser.data.history

import androidx.room3.Database
import androidx.room3.RoomDatabase

/** History, in a file of its own so backup can leave it out (SPEC 8.5). */
@Database(entities = [HistoryEntry::class, HistoryText::class], version = 1)
abstract class HistoryDatabase : RoomDatabase() {
    abstract fun history(): HistoryDao

    companion object {
        const val FILE = "history.db"
    }
}
